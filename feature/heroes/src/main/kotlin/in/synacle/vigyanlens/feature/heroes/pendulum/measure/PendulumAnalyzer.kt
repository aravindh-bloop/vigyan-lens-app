package `in`.synacle.vigyanlens.feature.heroes.pendulum.measure

import `in`.synacle.vigyanlens.platform.sensors.api.Biquad
import `in`.synacle.vigyanlens.platform.sensors.api.Peaks
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sqrt

/** One analysis of the samples so far. All numbers computed here, in plain code. */
data class PendulumAnalysis(
  /** Seconds per full swing (there and back), or NaN when not enough swings yet. */
  val periodS: Double,
  /** Full swings timed (rising zero crossings - 1). */
  val swings: Int,
  /** Swing amplitude in degrees (from angular-velocity peaks and the period). */
  val amplitudeDeg: Double,
  /** RMS angular velocity on the swing axis, rad/s (≈ 0 when the phone hangs still). */
  val rmsOmega: Double,
  /** Energy off the swing axis / on it (twist around the string, wobble). */
  val twistRatio: Double,
  /** The zero-crossing fit and the parabolic peak timing disagree by more than 2 %. */
  val estimatesDisagree: Boolean,
)

/**
 * Pendulum period from the gyroscope of a phone swinging on a string (Phase 3.1):
 * 1. PCA of the 3-axis angular velocity finds the swing axis (the phone's orientation in its
 *    pouch is unknown); projecting onto it rejects twist about the string, whose energy is
 *    reported as [PendulumAnalysis.twistRatio].
 * 2. Mean removed, 2nd-order low-pass at [LOWPASS_HZ] (pendulum periods 0.5–3 s are 0.3–2 Hz).
 * 3. Rising zero crossings, sub-sample by linear interpolation **on sensor timestamps**, then a
 *    least-squares fit t_k = t_0 + k·T over all crossings; parabolic peak timing as a cross-check.
 * Preallocated for [capacity] samples (60 s at 50 Hz by default); [add] and [analyze] allocate
 * nothing except the small result object.
 */
class PendulumAnalyzer(private val capacity: Int = 3000, private val sampleRateHz: Float = 50f) {
  private val gx = FloatArray(capacity)
  private val gy = FloatArray(capacity)
  private val gz = FloatArray(capacity)
  private val ts = LongArray(capacity)
  private var n = 0

  private val proj = FloatArray(capacity)
  private val crossings = FloatArray(MAX_EVENTS)
  private val peaks = FloatArray(MAX_EVENTS)
  private val axis = DoubleArray(3)
  private val cov = DoubleArray(9)
  private val tmp = DoubleArray(3)

  val size: Int
    get() = n

  fun reset() {
    n = 0
  }

  /** One gyro sample (rad/s) at sensor time [tNs]. Oldest samples are dropped when full. */
  fun add(x: Float, y: Float, z: Float, tNs: Long) {
    if (n == capacity) {
      // Keep the newest half; rare (only after a minute of swinging).
      val half = capacity / 2
      System.arraycopy(gx, half, gx, 0, capacity - half)
      System.arraycopy(gy, half, gy, 0, capacity - half)
      System.arraycopy(gz, half, gz, 0, capacity - half)
      System.arraycopy(ts, half, ts, 0, capacity - half)
      n = capacity - half
    }
    gx[n] = x
    gy[n] = y
    gz[n] = z
    ts[n] = tNs
    n++
  }

  /** The current swing axis (unit vector, phone coordinates) after the last [analyze]. */
  fun axis(i: Int): Double = axis[i]

  fun analyze(): PendulumAnalysis {
    if (n < MIN_SAMPLES) return EMPTY
    // 1. covariance and principal axis (power iteration)
    var mx = 0.0; var my = 0.0; var mz = 0.0
    for (i in 0 until n) { mx += gx[i]; my += gy[i]; mz += gz[i] }
    mx /= n; my /= n; mz /= n
    cov.fill(0.0)
    for (i in 0 until n) {
      val a = gx[i] - mx; val b = gy[i] - my; val c = gz[i] - mz
      cov[0] += a * a; cov[1] += a * b; cov[2] += a * c
      cov[4] += b * b; cov[5] += b * c; cov[8] += c * c
    }
    cov[3] = cov[1]; cov[6] = cov[2]; cov[7] = cov[5]
    axis[0] = 1.0; axis[1] = 1.0; axis[2] = 1.0
    repeat(50) {
      for (r in 0..2) tmp[r] = cov[r * 3] * axis[0] + cov[r * 3 + 1] * axis[1] + cov[r * 3 + 2] * axis[2]
      val norm = sqrt(tmp[0] * tmp[0] + tmp[1] * tmp[1] + tmp[2] * tmp[2])
      if (norm == 0.0) return EMPTY
      for (r in 0..2) axis[r] = tmp[r] / norm
    }
    val total = cov[0] + cov[4] + cov[8]
    val main = axis[0] * (cov[0] * axis[0] + cov[1] * axis[1] + cov[2] * axis[2]) +
      axis[1] * (cov[3] * axis[0] + cov[4] * axis[1] + cov[5] * axis[2]) +
      axis[2] * (cov[6] * axis[0] + cov[7] * axis[1] + cov[8] * axis[2])
    val twist = if (main > 0) (total - main) / main else 0.0

    // 2. project, remove mean, low-pass
    val lp = Biquad.lowPass(sampleRateHz, LOWPASS_HZ) // allocated per analysis (2x/s), not per sample
    var sumSq = 0.0
    for (i in 0 until n) {
      val v = ((gx[i] - mx) * axis[0] + (gy[i] - my) * axis[1] + (gz[i] - mz) * axis[2]).toFloat()
      proj[i] = lp.process(v)
      sumSq += v.toDouble() * v
    }
    val rms = sqrt(sumSq / n)
    // Skip the filter's start-up (first second).
    val skip = minOf(n - 1, sampleRateHz.toInt())

    // 3. rising zero crossings (fractional index) -> timestamps -> least-squares period
    val minGap = (sampleRateHz * MIN_PERIOD_S * 0.5f).toInt().coerceAtLeast(1)
    var c = 0
    for (i in skip + 1 until n) {
      val a = proj[i - 1]; val b = proj[i]
      if (a < 0f && b >= 0f && c < MAX_EVENTS) {
        val frac = a / (a - b)
        if (c > 0 && (i - 1 + frac) - crossings[c - 1] < minGap) continue
        crossings[c++] = (i - 1) + frac
      }
    }
    if (c < 2 || rms < STILL_RMS) return PendulumAnalysis(Double.NaN, 0, 0.0, rms, twist, false)
    val periodZc = slopeSeconds(crossings, c)

    // Cross-check: parabolic-interpolated peaks of the projected signal.
    val peakCount = Peaks.findMaxima(proj, n, 0f, (sampleRateHz * MIN_PERIOD_S * 0.6f).toInt(), peaks)
    var firstPeak = 0
    while (firstPeak < peakCount && peaks[firstPeak] < skip) firstPeak++
    val usable = peakCount - firstPeak
    var ampSum = 0.0
    for (k in firstPeak until peakCount) ampSum += abs(proj[peaks[k].toInt()].toDouble())
    val omegaAmp = if (usable > 0) ampSum / usable else 0.0
    val periodPk = if (usable >= 2) slopeSeconds(peaks, peakCount, firstPeak) else Double.NaN
    val disagree = !periodPk.isNaN() && abs(periodPk - periodZc) / periodZc > 0.02
    val period = if (!periodPk.isNaN() && !disagree) (periodZc * (c - 1) + periodPk * (usable - 1)) / (c + usable - 2) else periodZc
    val amplitudeDeg = Math.toDegrees(omegaAmp * period / (2 * PI))
    return PendulumAnalysis(period, c - 1, amplitudeDeg, rms, twist, disagree)
  }

  /** Least-squares slope (seconds per event) of event times vs event number. */
  private fun slopeSeconds(idx: FloatArray, count: Int, from: Int = 0): Double {
    val m = count - from
    var sk = 0.0; var st = 0.0; var skk = 0.0; var skt = 0.0
    for (k in 0 until m) {
      val t = timeAt(idx[from + k])
      sk += k; st += t; skk += k.toDouble() * k; skt += k * t
    }
    return (m * skt - sk * st) / (m * skk - sk * sk)
  }

  /** Seconds at a fractional sample index, interpolated between sensor timestamps. */
  private fun timeAt(f: Float): Double {
    val i = f.toInt().coerceIn(0, n - 2)
    val frac = f - i
    return (ts[i] + frac * (ts[i + 1] - ts[i])) / 1e9
  }

  companion object {
    const val LOWPASS_HZ = 3f
    const val MIN_PERIOD_S = 0.5f
    const val STILL_RMS = 0.05 // rad/s
    private const val MIN_SAMPLES = 100
    private const val MAX_EVENTS = 256
    private val EMPTY = PendulumAnalysis(Double.NaN, 0, 0.0, 0.0, 0.0, false)
  }
}
