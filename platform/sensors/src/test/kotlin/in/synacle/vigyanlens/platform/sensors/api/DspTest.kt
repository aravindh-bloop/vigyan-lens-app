package `in`.synacle.vigyanlens.platform.sensors.api

import `in`.synacle.vigyanlens.core.testing.SimulatedSignals
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DspTest {
  private fun sine(freq: Double, fs: Double, n: Int, amp: Double = 1.0, phase: Double = 0.0) =
    FloatArray(n) { (amp * sin(2 * PI * freq * it / fs + phase)).toFloat() }

  /** Peak amplitude of the last half of [x] after filtering. */
  private fun gainAfter(filter: (Float) -> Float, x: FloatArray): Float {
    val y = FloatArray(x.size) { filter(x[it]) }
    return y.drop(y.size / 2).maxOf { abs(it) }
  }

  @Test
  fun ringBufferKeepsTheNewestInOrder() {
    val r = FloatRingBuffer(3)
    for (v in 1..5) r.push(v.toFloat())
    assertEquals(3, r.size)
    assertEquals(listOf(3f, 4f, 5f), (0 until r.size).map { r[it] })
    assertEquals(5f, r.last())
    val dst = FloatArray(3)
    assertEquals(3, r.copyTo(dst))
    assertEquals(3f, dst[0])
  }

  @Test
  fun bandPassKeepsThePassBandAndRejectsTheRest() {
    val fs = 30f // pulse: 30 fps camera
    fun gain(f: Double) = BandPass(fs, 0.7f, 3f).let { bp -> gainAfter({ bp.process(it) }, sine(f, fs.toDouble(), 3000)) }
    assertTrue("1.2 Hz pass ${gain(1.2)}", gain(1.2) > 0.85f)
    assertTrue("0.1 Hz drift ${gain(0.1)}", gain(0.1) < 0.1f)
    assertTrue("10 Hz noise ${gain(10.0)}", gain(10.0) < 0.15f)
  }

  @Test
  fun lowPassAndHighPassHaveMinus3dBAtCutoff() {
    val fs = 100f
    val lp = Biquad.lowPass(fs, 5f)
    assertEquals(0.707f, gainAfter({ lp.process(it) }, sine(5.0, 100.0, 4000)), 0.03f)
    val hp = Biquad.highPass(fs, 5f)
    assertEquals(0.707f, gainAfter({ hp.process(it) }, sine(5.0, 100.0, 4000)), 0.03f)
  }

  @Test
  fun movingAverageIsTheMeanOfTheWindow() {
    val m = MovingAverage(4)
    assertEquals(1f, m.process(1f))
    m.process(2f); m.process(3f)
    assertEquals(2.5f, m.process(4f))
    assertEquals(3.5f, m.process(5f))
  }

  @Test
  fun fftFindsTheToneBin() {
    val n = 256
    val fs = 64.0
    val fft = Fft(n)
    val re = sine(5.0, fs, n) // 5 Hz -> bin 5 * 256 / 64 = 20
    val im = FloatArray(n)
    fft.transform(re, im)
    val mag = FloatArray(n / 2 + 1)
    fft.magnitudes(re, im, mag)
    assertEquals(20, mag.indices.maxBy { mag[it] })
    assertEquals(n / 2f, mag[20], 0.5f) // amplitude 1 sine -> n/2
  }

  @Test
  fun parabolicPeakIsSubSample() {
    // Samples of a parabola with its true peak at 10.3.
    val x = FloatArray(21) { -((it - 10.3f) * (it - 10.3f)) }
    val out = FloatArray(4)
    assertEquals(1, Peaks.findMaxima(x, x.size, -100f, 3, out))
    assertEquals(10.3f, out[0], 1e-4f)
  }

  @Test
  fun maximaRespectMinDistanceAndThreshold() {
    val fs = 50.0
    val x = sine(1.0, fs, 500) // 10 peaks, 50 samples apart
    val out = FloatArray(32)
    val n = Peaks.findMaxima(x, x.size, 0.5f, 30, out)
    assertEquals(10, n)
    for (i in 1 until n) assertEquals(50f, out[i] - out[i - 1], 0.05f)
  }

  /** Target from Phase 3.1: period error < 1% on simulated pendulum signals. */
  @Test
  fun zeroCrossingsTimeASimulatedPendulumWithin1Percent() {
    for (period in listOf(0.9, 1.42, 2.0)) {
      val fs = 50.0
      val g = SimulatedSignals.pendulumGyro(period, 12.0, fs, 20.0, noiseStd = 0.02, seed = 7)
      val x = FloatArray(g.size / 3) { g[it * 3] }
      val lp = Biquad.lowPass(fs.toFloat(), 4f)
      for (i in x.indices) x[i] = lp.process(x[i])
      val zc = FloatArray(64)
      val n = Peaks.risingZeroCrossings(x, x.size, (0.5 * period * fs).toInt(), zc)
      assertTrue("crossings $n", n >= 8)
      val measured = (zc[n - 1] - zc[1]) / (n - 2) / fs // skip the filter's start-up crossing
      assertEquals("period $period", period, measured, period * 0.01)
    }
  }

  @Test
  fun oneEuroSmoothsJitterButFollowsMoves() {
    val f = OneEuroFilter(minCutoffHz = 1f, beta = 0.05f)
    var t = 0.0
    var y = 0f
    val rnd = java.util.Random(1)
    var maxJitter = 0f
    repeat(200) {
      y = f.filter((rnd.nextGaussian() * 0.5).toFloat(), t)
      if (it > 50) maxJitter = maxOf(maxJitter, abs(y))
      t += 1 / 60.0
    }
    assertTrue("jitter $maxJitter", maxJitter < 0.3f)
    repeat(60) {
      y = f.filter(10f, t)
      t += 1 / 60.0
    }
    assertEquals(10f, y, 0.2f)
  }
}
