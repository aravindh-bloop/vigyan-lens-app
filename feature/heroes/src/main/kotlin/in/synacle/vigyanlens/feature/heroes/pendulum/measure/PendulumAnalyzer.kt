package `in`.synacle.vigyanlens.feature.heroes.pendulum.measure

import `in`.synacle.vigyanlens.platform.sensors.api.Biquad
import `in`.synacle.vigyanlens.platform.sensors.api.Peaks
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** One analysis of the samples so far. All numbers computed here, in plain code. */
data class PendulumAnalysis(
  /** Seconds per full swing (there and back) over the latest swings, or NaN when not enough swings yet. */
  val periodS: Double,
  /** Full swings in the latest window (at most [PendulumAnalyzer.WINDOW_SWINGS]) that the period is averaged over. */
  val swings: Int,
  /** Swing amplitude in degrees over the latest few peaks, so a wide first swing that has since died away no longer counts. */
  val amplitudeDeg: Double,
  /** RMS angular velocity on the swing axis, rad/s (≈ 0 when the phone hangs still). */
  val rmsOmega: Double,
  /** Energy off the swing axis / on it (twist about the string, conical or elliptical motion). */
  val twistRatio: Double,
  /** The zero-crossing fit and the parabolic peak timing disagree by more than 2 %. */
  val estimatesDisagree: Boolean,
  /** Spread of the swing-to-swing times (std / mean); 0 for a clean pendulum, large when the pivot wobbles. */
  val periodJitter: Double = 0.0,
  /** Energy above the pendulum band (rattling pivot) / energy in it. */
  val wobbleRatio: Double = 0.0,
  /** All full swings timed since the start of the trial (not only the latest window). */
  val totalSwings: Int = 0,
  /** Crossings that were not seen and were inferred from the gap (a sign of noise). */
  val missedCrossings: Int = 0,
)

/**
 * Pendulum period from the gyroscope of a phone swinging on a string (Phase 3.1, hardened for real
 * hanging conditions in Round 2):
 * 1. PCA of the 3-axis angular velocity finds the swing axis (the phone's orientation in its pouch
 *    is unknown); projecting onto it rejects twist about the string, whose energy is reported as
 *    [PendulumAnalysis.twistRatio]. Conical/elliptical motion still gives the right period.
 * 2. Mean removed, 2nd-order low-pass at [LOWPASS_HZ]; what the low-pass removes is the "wobble"
 *    (a door handle rattling, a loose pouch), reported as [PendulumAnalysis.wobbleRatio].
 * 3. Rising zero crossings with **hysteresis** (a crossing counts only after the signal went clearly
 *    below zero), so noise near zero cannot make extra crossings; sub-sample timing from sensor
 *    timestamps.
 * 4. **Robust period:** each crossing gets a swing number from its gap to the median gap (so a
 *    missed crossing becomes a 2-swing gap instead of corrupting the fit), outliers are dropped,
 *    and the period is the least-squares slope over the latest [WINDOW_SWINGS] swings. Parabolic
 *    peak timing cross-checks it.
 * Preallocated for [capacity] samples (60 s at 50 Hz by default); [add] allocates nothing and
 * [analyze] only the small result object.
 *
 * The thresholds in [PendulumMeasurement] gates are design values that have **not yet been tuned on
 * a real swing** (see docs/DECISIONS.md D-050).
 */
class PendulumAnalyzer(private val capacity: Int = 3000, private val sampleRateHz: Float = 50f) {
  private val gx = FloatArray(capacity)
  private val gy = FloatArray(capacity)
  private val gz = FloatArray(capacity)
  private val ts = LongArray(capacity)
  private var n = 0

  private val proj = FloatArray(capacity)
  private val raw = FloatArray(capacity)
  private val crossings = FloatArray(MAX_EVENTS)
  private val cross = DoubleArray(MAX_EVENTS)
  private val order = IntArray(MAX_EVENTS)
  private val gaps = DoubleArray(MAX_EVENTS)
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

    // 2. project, low-pass; the part the low-pass removes is the wobble
    val lp = Biquad.lowPass(sampleRateHz, LOWPASS_HZ)
    var sumSq = 0.0
    var sumLow = 0.0
    var sumHigh = 0.0
    val skip = minOf(n - 1, sampleRateHz.toInt()) // filter start-up
    for (i in 0 until n) {
      val v = ((gx[i] - mx) * axis[0] + (gy[i] - my) * axis[1] + (gz[i] - mz) * axis[2]).toFloat()
      raw[i] = v
      proj[i] = lp.process(v)
      sumSq += v.toDouble() * v
      if (i >= skip) {
        sumLow += proj[i].toDouble() * proj[i]
        val h = v - proj[i]
        sumHigh += h.toDouble() * h
      }
    }
    val rms = sqrt(sumSq / n)
    val rmsLow = sqrt(sumLow / (n - skip).coerceAtLeast(1))
    val wobble = if (rmsLow > 0) sqrt(sumHigh / (n - skip).coerceAtLeast(1)) / rmsLow else 0.0

    // 3. rising zero crossings with hysteresis
    val h = HYSTERESIS * rmsLow
    var armed = false
    var c = 0
    for (i in skip + 1 until n) {
      val a = proj[i - 1]; val b = proj[i]
      if (b < -h) armed = true
      if (armed && a < 0f && b >= 0f && c < MAX_EVENTS) {
        crossings[c++] = (i - 1) + a / (a - b)
        armed = false
      }
    }
    if (c < 2 || rms < STILL_RMS) return PendulumAnalysis(Double.NaN, 0, 0.0, rms, twist, false, wobbleRatio = wobble, totalSwings = (c - 1).coerceAtLeast(0))

    // 4. robust period over the latest window
    for (k in 0 until c) cross[k] = timeAt(crossings[k])
    val first = maxOf(0, c - 1 - WINDOW_SWINGS)
    val m = c - first
    val fit = robustPeriod(cross, first, m)
    val period = fit.period
    val jitter = fit.jitter
    val missed = fit.missed

    // Cross-check: parabolic peak timing over the latest window.
    val peakCount = Peaks.findMaxima(proj, n, 0f, (sampleRateHz * MIN_PERIOD_S * 0.6f).toInt(), peaks)
    var firstPeak = 0
    while (firstPeak < peakCount && peaks[firstPeak] < skip) firstPeak++
    val lastPeaks = minOf(peakCount - firstPeak, WINDOW_SWINGS + 1)
    val pk0 = peakCount - lastPeaks
    val periodPk = if (lastPeaks >= 3) slope(peaks, pk0, lastPeaks) else Double.NaN
    val disagree = !periodPk.isNaN() && abs(periodPk - period) / period > 0.02

    // Amplitude over the latest three peaks (omega peak * T / 2pi)
    var ampSum = 0.0
    val ampN = minOf(3, lastPeaks)
    for (k in peakCount - ampN until peakCount) ampSum += abs(proj[peaks[k].toInt().coerceIn(0, n - 1)].toDouble())
    val omegaAmp = if (ampN > 0) ampSum / ampN else rms * sqrt(2.0)
    val amplitudeDeg = Math.toDegrees(omegaAmp * period / (2 * PI))
    return PendulumAnalysis(period, m - 1 - fit.dropped, amplitudeDeg, rms, twist, disagree, jitter, wobble, c - 1, missed)
  }

  private class Fit(val period: Double, val jitter: Double, val missed: Int, val dropped: Int)

  /**
   * Swing numbers from gaps vs the median gap, outlier rejection, least-squares slope. [t] holds
   * crossing times (s); uses t[from until from + count].
   */
  private fun robustPeriod(t: DoubleArray, from: Int, count: Int): Fit {
    for (k in 1 until count) gaps[k - 1] = t[from + k] - t[from + k - 1]
    val g = count - 1
    java.util.Arrays.sort(gaps, 0, g)
    val median = if (g % 2 == 1) gaps[g / 2] else (gaps[g / 2 - 1] + gaps[g / 2]) / 2
    // swing numbers
    order[0] = 0
    var missed = 0
    for (k in 1 until count) {
      val d = t[from + k] - t[from + k - 1]
      val steps = (d / median).roundToInt().coerceAtLeast(1)
      if (steps > 1) missed += steps - 1
      order[k] = order[k - 1] + steps
    }
    var p = lsSlope(t, from, count, null)
    // drop crossings whose time is more than 20 % of a period from the fit, then refit once
    var dropped = 0
    val keep = BooleanArray(count) { true }
    val t0 = lsIntercept(t, from, count, p)
    for (k in 0 until count) {
      if (abs(t[from + k] - (t0 + p * order[k])) > OUTLIER_FRAC * p) {
        keep[k] = false
        dropped++
      }
    }
    if (dropped > 0 && count - dropped >= 2) p = lsSlope(t, from, count, keep) else dropped = 0
    // jitter: spread of single-swing gaps
    var cnt = 0; var s = 0.0; var s2 = 0.0
    for (k in 1 until count) {
      if (order[k] - order[k - 1] == 1) {
        val d = t[from + k] - t[from + k - 1]
        s += d; s2 += d * d; cnt++
      }
    }
    val jit = if (cnt >= 2) { val mean = s / cnt; sqrt(((s2 / cnt) - mean * mean).coerceAtLeast(0.0)) / mean } else 0.0
    return Fit(p, jit, missed, dropped)
  }

  /** Slope of time vs swing number (seconds per swing). */
  private fun lsSlope(t: DoubleArray, from: Int, count: Int, keep: BooleanArray?): Double {
    var m = 0; var sk = 0.0; var st = 0.0; var skk = 0.0; var skt = 0.0
    for (k in 0 until count) {
      if (keep != null && !keep[k]) continue
      val x = order[k].toDouble()
      val y = t[from + k]
      m++; sk += x; st += y; skk += x * x; skt += x * y
    }
    return (m * skt - sk * st) / (m * skk - sk * sk)
  }

  private fun lsIntercept(t: DoubleArray, from: Int, count: Int, slope: Double): Double {
    var sx = 0.0; var sy = 0.0
    for (k in 0 until count) { sx += order[k]; sy += t[from + k] }
    return (sy - slope * sx) / count
  }

  /** Least-squares slope (seconds per event) of event times vs event number for fractional indices. */
  private fun slope(idx: FloatArray, from: Int, count: Int): Double {
    var sk = 0.0; var st = 0.0; var skk = 0.0; var skt = 0.0
    for (k in 0 until count) {
      val tm = timeAt(idx[from + k])
      sk += k; st += tm; skk += k.toDouble() * k; skt += k * tm
    }
    return (count * skt - sk * st) / (count * skk - sk * sk)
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
    const val STILL_RMS = 0.02 // rad/s: a real gyro rests at a few mrad/s
    /** Latest swings the period and the "enough swings" count use. */
    const val WINDOW_SWINGS = 10
    /** A crossing counts only after the signal fell below -HYSTERESIS x rms. */
    const val HYSTERESIS = 0.3f
    private const val OUTLIER_FRAC = 0.2
    private const val MIN_SAMPLES = 100
    private const val MAX_EVENTS = 256
    private val EMPTY = PendulumAnalysis(Double.NaN, 0, 0.0, 0.0, 0.0, false)
  }
}
