package `in`.synacle.vigyanlens.feature.heroes.pendulum.measure

import `in`.synacle.vigyanlens.platform.sensors.api.Biquad
import kotlin.math.sqrt

/** What the accelerometer says about a swing. All NaN until there are enough swings. */
data class AccelAnalysis(
  /** Swing period found from the accelerometer alone (an independent second measurement of T). */
  val periodS: Double,
  /** Mean of the highest readings, one per swing: the bottom of the swing, where the string pulls hardest (m/s²). */
  val bottomMs2: Double,
  /** Mean of the lowest readings, one per swing: near the ends of the swing (m/s²). */
  val topMs2: Double,
  /** Number of complete half swings used. */
  val halfSwings: Int,
) {
  val usable: Boolean get() = !periodS.isNaN()

  companion object {
    val NONE = AccelAnalysis(Double.NaN, Double.NaN, Double.NaN, 0)
  }
}

/**
 * Second opinion on the pendulum from the accelerometer (Round 2). The size of the acceleration, |a|, is g at rest, a little
 * more at the bottom of the swing (the string pulls harder while the bob turns the corner at top speed) and a little less
 * at the ends: |a| = g(3 − 2 cos θ0) at the bottom and g cos θ0 at the ends. So |a| rises and falls **twice per swing**; the
 * period is twice the time between rising crossings of its mean. Pure code; preallocated for [capacity] samples; [add]
 * allocates nothing.
 */
class AccelAnalyzer(private val capacity: Int = 3000, private val sampleRateHz: Float = 50f) {
  private val mag = FloatArray(capacity)
  private val ts = LongArray(capacity)
  private val low = FloatArray(capacity)
  private var n = 0

  val size: Int get() = n

  fun reset() {
    n = 0
  }

  fun add(x: Float, y: Float, z: Float, tNs: Long) {
    if (n == capacity) {
      val half = capacity / 2
      System.arraycopy(mag, half, mag, 0, capacity - half)
      System.arraycopy(ts, half, ts, 0, capacity - half)
      n = capacity - half
    }
    mag[n] = sqrt(x * x + y * y + z * z)
    ts[n] = tNs
    n++
  }

  fun analyze(): AccelAnalysis {
    if (n < MIN_SAMPLES) return AccelAnalysis.NONE
    val lp = Biquad.lowPass(sampleRateHz, LOWPASS_HZ)
    val skip = minOf(n - 1, sampleRateHz.toInt())
    var mean = 0.0
    for (i in 0 until n) { low[i] = lp.process(mag[i]); if (i >= skip) mean += low[i] }
    mean /= (n - skip)
    var ss = 0.0
    for (i in skip until n) { val d = low[i] - mean; ss += d * d }
    val rms = sqrt(ss / (n - skip))
    if (rms < MIN_RMS) return AccelAnalysis.NONE
    // Rising crossings of the mean with hysteresis; between two of them: one maximum and one minimum.
    val h = HYSTERESIS * rms
    var armed = false
    var firstCross = -1.0
    var lastCross = -1.0
    var crossings = 0
    var prevCrossIdx = -1
    var maxSum = 0.0; var minSum = 0.0; var cycles = 0
    var curMax = Float.NEGATIVE_INFINITY; var curMin = Float.POSITIVE_INFINITY
    for (i in skip + 1 until n) {
      val a = low[i - 1] - mean; val b = low[i] - mean
      if (prevCrossIdx >= 0) { if (low[i] > curMax) curMax = low[i]; if (low[i] < curMin) curMin = low[i] }
      if (b < -h) armed = true
      if (armed && a < 0 && b >= 0) {
        val t = timeAt((i - 1) + (-a / (b - a)).toFloat())
        if (firstCross < 0) firstCross = t
        lastCross = t
        if (prevCrossIdx >= 0 && curMax > Float.NEGATIVE_INFINITY) { maxSum += curMax; minSum += curMin; cycles++ }
        prevCrossIdx = i
        curMax = Float.NEGATIVE_INFINITY; curMin = Float.POSITIVE_INFINITY
        crossings++
        armed = false
      }
    }
    if (crossings < 3 || cycles < 2) return AccelAnalysis.NONE
    val halfPeriod = (lastCross - firstCross) / (crossings - 1)
    return AccelAnalysis(2 * halfPeriod, maxSum / cycles, minSum / cycles, cycles)
  }

  private fun timeAt(f: Float): Double {
    val i = f.toInt().coerceIn(0, n - 2)
    return (ts[i] + (f - i) * (ts[i + 1] - ts[i])) / 1e9
  }

  companion object {
    const val LOWPASS_HZ = 6f
    const val HYSTERESIS = 0.3f
    /** A resting accelerometer wobbles by ~0.02 m/s²; a 5 degree swing moves |a| by ~0.07. */
    const val MIN_RMS = 0.012
    private const val MIN_SAMPLES = 120
  }
}
