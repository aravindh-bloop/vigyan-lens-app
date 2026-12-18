package `in`.synacle.vigyanlens.feature.heroes.pendulum.measure

import `in`.synacle.vigyanlens.core.testing.SimulatedSignals
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendulumAnalyzerTest {
  /** Feeds a simulated gyro (swing on x) rotated into an arbitrary phone orientation. */
  private fun run(
    periodS: Double,
    amplitudeDeg: Double = 10.0,
    durationS: Double = 15.0,
    noise: Double = 0.02,
    twist: Double = 0.0,
    rateHz: Double = 50.0,
    jitterNs: Long = 0,
    seed: Long = 1,
  ): PendulumAnalysis {
    val g = SimulatedSignals.pendulumGyro(periodS, amplitudeDeg, rateHz, durationS, noise, twistRadPerS = twist, seed = seed)
    val a = PendulumAnalyzer(capacity = (rateHz * 60).toInt(), sampleRateHz = rateHz.toFloat())
    val rnd = java.util.Random(seed)
    // Phone hangs tilted in its pouch: rotate (x,y,z) by fixed angles so the swing is not on one axis.
    val c1 = Math.cos(0.6); val s1 = Math.sin(0.6); val c2 = Math.cos(1.1); val s2 = Math.sin(1.1)
    for (i in 0 until g.size / 3) {
      val x = g[i * 3].toDouble(); val y = g[i * 3 + 1].toDouble(); val z = g[i * 3 + 2].toDouble()
      val x1 = c1 * x - s1 * y; val y1 = s1 * x + c1 * y
      val y2 = c2 * y1 - s2 * z; val z2 = s2 * y1 + c2 * z
      val t = (i * 1e9 / rateHz).toLong() + if (jitterNs > 0) (rnd.nextGaussian() * jitterNs).toLong() else 0
      a.add(x1.toFloat(), y2.toFloat(), z2.toFloat(), t)
    }
    return a.analyze()
  }

  /** Phase 3.1 target: < 1 % period error on simulated signals. */
  @Test
  fun periodWithin1PercentAcrossLengthsNoiseAndOrientation() {
    for (period in listOf(0.9, 1.42, 2.0, 2.84)) {
      val r = run(period)
      assertEquals("T=$period", period, r.periodS, period * 0.01)
    }
  }

  @Test
  fun withinOnePercentUnderSensorTimestampJitterAndHeavyNoise() {
    val r = run(1.42, noise = 0.08, jitterNs = 2_000_000, seed = 9)
    assertEquals(1.42, r.periodS, 0.0142)
  }

  @Test
  fun twistAroundTheStringIsRejectedButReported() {
    val steady = run(1.42)
    assertTrue(steady.twistRatio < 0.1)
    // Torsion about the string (an axis perpendicular to the swing axis): slower and smaller than
    // the swing, as a phone in a pouch twists (3 s, 10 degrees). The period is still right.
    val g = SimulatedSignals.pendulumGyro(1.42, 10.0, 50.0, 15.0, 0.02, seed = 3)
    val torsion = SimulatedSignals.pendulumGyro(3.0, 10.0, 50.0, 15.0, 0.0, seed = 4)
    val a = PendulumAnalyzer()
    for (i in 0 until g.size / 3) a.add(g[i * 3], g[i * 3 + 1], g[i * 3 + 2] + torsion[i * 3], i * 20_000_000L)
    val r = a.analyze()
    assertEquals(1.42, r.periodS, 0.0142)
    assertTrue("twist ${r.twistRatio}", r.twistRatio > 0.1)
  }

  @Test
  fun amplitudeSwingsAndStillness() {
    val r = run(1.42, amplitudeDeg = 10.0, durationS = 12.0)
    assertEquals(10.0, r.amplitudeDeg, 1.5) // damped: a little under the start amplitude
    assertTrue("swings ${r.swings}", r.swings >= 6)
    val wide = run(1.42, amplitudeDeg = 25.0)
    assertTrue(wide.amplitudeDeg > 15)
    val still = run(1.42, amplitudeDeg = 0.0, noise = 0.005)
    assertTrue(still.periodS.isNaN())
    assertTrue(still.rmsOmega < PendulumAnalyzer.STILL_RMS)
  }

  @Test
  fun estimatesAgreeOnCleanSignals() {
    assertFalse(run(1.42).estimatesDisagree)
    assertTrue(abs(run(2.0).periodS - 2.0) < 0.02)
  }
}
