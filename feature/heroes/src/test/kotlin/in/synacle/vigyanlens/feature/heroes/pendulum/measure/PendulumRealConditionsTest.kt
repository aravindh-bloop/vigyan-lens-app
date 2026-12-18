package `in`.synacle.vigyanlens.feature.heroes.pendulum.measure

import `in`.synacle.vigyanlens.core.testing.FakeSensorService
import `in`.synacle.vigyanlens.core.testing.SimulatedSignals
import `in`.synacle.vigyanlens.core.testing.TestAppDispatchers
import `in`.synacle.vigyanlens.core.testing.TestClock
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The conditions of a real hang: a phone in a pouch, a little twist, a door handle that moves. */
class PendulumRealConditionsTest {
  private val fs = 50.0

  /** Builds an analyzer fed with the main swing plus the disturbances; swing on x, then tilted like a pouch. */
  private fun run(
    period: Double,
    amplitudeDeg: Double = 10.0,
    durationS: Double = 20.0,
    damping: Double = 60.0,
    /** conical/elliptical motion: a second horizontal swing, 90 degrees out of phase, as a fraction of the main one */
    ellipse: Double = 0.0,
    /** torsion about the string: slower and slightly smaller than the swing (rad/s amplitude scale) */
    torsion: Double = 0.0,
    /** a rattling pivot: sinusoid in rad/s */
    rattleHz: Double = 0.0,
    rattle: Double = 0.0,
    /** random bumps (rad/s) at random moments */
    bumps: Int = 0,
    bump: Double = 0.0,
    /** time ranges [s] with no samples at all (the sensor hub skipped) */
    dropouts: List<ClosedFloatingPointRange<Double>> = emptyList(),
    noise: Double = 0.02,
    seed: Long = 5,
  ): PendulumAnalysis {
    val g = SimulatedSignals.pendulumGyro(period, amplitudeDeg, fs, durationS, noise, dampingTauS = damping, seed = seed)
    val quarter = SimulatedSignals.pendulumGyro(period, amplitudeDeg * ellipse, fs, durationS, 0.0, dampingTauS = damping, seed = seed + 1) // used shifted by a quarter period
    val tors = SimulatedSignals.pendulumGyro(period * 2.3, 10.0, fs, durationS, 0.0, seed = seed + 2)
    val rnd = java.util.Random(seed)
    val bumpAt = List(bumps) { rnd.nextInt((durationS * fs).toInt()) }.toSet()
    val a = PendulumAnalyzer(capacity = (fs * 60).toInt(), sampleRateHz = fs.toFloat())
    val shift = (period / 4 * fs).toInt()
    val c1 = Math.cos(0.7); val s1 = Math.sin(0.7); val c2 = Math.cos(1.2); val s2 = Math.sin(1.2)
    for (i in 0 until g.size / 3) {
      val t = i / fs
      if (dropouts.any { t in it }) continue
      var x = g[i * 3].toDouble(); var y = g[i * 3 + 1].toDouble(); var z = g[i * 3 + 2].toDouble()
      if (ellipse > 0) y += quarter[((i + shift) % (g.size / 3)) * 3]
      z += torsion * tors[i * 3]
      val r = if (rattleHz > 0) rattle * sin(2 * PI * rattleHz * t) else 0.0
      x += r; y += 0.5 * r
      if (i in bumpAt) { x += bump; y -= bump / 2 }
      // pouch tilt
      val x1 = c1 * x - s1 * y; val y1 = s1 * x + c1 * y
      val y2 = c2 * y1 - s2 * z; val z2 = s2 * y1 + c2 * z
      a.add(x1.toFloat(), y2.toFloat(), z2.toFloat(), (t * 1e9).toLong())
    }
    return a.analyze()
  }

  private fun assertPeriod(expected: Double, r: PendulumAnalysis, tol: Double = 0.01) {
    assertEquals("period (swings=${r.swings} jitter=${r.periodJitter} missed=${r.missedCrossings})", expected, r.periodS, expected * tol)
  }

  @Test
  fun ellipticalOrConicalMotionStillGivesTheRightPeriod() {
    for (e in listOf(0.3, 0.6, 1.0)) assertPeriod(1.42, run(1.42, ellipse = e))
  }

  @Test
  fun strongTwistIsReportedAndDoesNotChangeThePeriod() {
    // Torsion 2.0 x a 10 deg / 3.3 s signal is a bit under the swing rate: still a clearly twisting phone.
    val r = run(1.42, torsion = 2.0)
    assertPeriod(1.42, r)
    assertTrue("twist ${r.twistRatio}", r.twistRatio > PendulumMeasurement.MAX_TWIST)
    val clean = run(1.42)
    assertTrue("clean twist ${clean.twistRatio}", clean.twistRatio < 0.1)
  }

  @Test
  fun aMildRattleIsFilteredAWholeRattleIsReported() {
    val clean = run(1.42)
    val mild = run(1.42, rattleHz = 6.0, rattle = 0.15)
    assertPeriod(1.42, mild) // the low-pass removes it
    assertTrue("mild ${mild.wobbleRatio} > clean ${clean.wobbleRatio}", mild.wobbleRatio > clean.wobbleRatio)
    // A strong rattle (about half the swing rate) is still measured correctly.
    val strong = run(1.42, rattleHz = 6.0, rattle = 0.4)
    assertPeriod(1.42, strong, 0.03)
    // A rattle bigger than the swing itself ruins the period, but it must be flagged so the student is told.
    val absurd = run(1.42, rattleHz = 6.0, rattle = 0.9)
    assertTrue("flagged: wobble ${absurd.wobbleRatio} jitter ${absurd.periodJitter}", absurd.wobbleRatio > PendulumMeasurement.MAX_WOBBLE || absurd.periodJitter > PendulumMeasurement.MAX_JITTER)
  }

  @Test
  fun bumpsOnTheHandleDoNotCreateExtraSwings() {
    val r = run(1.42, bumps = 12, bump = 0.4, durationS = 25.0)
    assertPeriod(1.42, r, 0.015)
  }

  @Test
  fun missedSamplesDoNotCorruptThePeriod() {
    val r = run(1.42, dropouts = listOf(6.0..6.6, 11.0..11.4))
    assertPeriod(1.42, r, 0.015)
  }

  @Test
  fun aWideSwingThatHasDiedDownStopsCountingAsTooWide() {
    // 28 degrees decaying with tau 6 s: wide at the start, within 15 degrees later.
    val early = run(1.42, amplitudeDeg = 28.0, damping = 6.0, durationS = 6.0)
    val late = run(1.42, amplitudeDeg = 28.0, damping = 6.0, durationS = 20.0)
    assertTrue("early ${early.amplitudeDeg}", early.amplitudeDeg > 15)
    assertTrue("late ${late.amplitudeDeg}", late.amplitudeDeg < 15)
    assertEquals(1.42, late.periodS, 0.03) // pendulum period depends a little on amplitude, so a wider tolerance
  }

  @Test
  fun aSmallSwingIsStillSeen() {
    val r = run(1.42, amplitudeDeg = 3.0, noise = 0.005)
    assertPeriod(1.42, r, 0.015)
    assertTrue(r.rmsOmega > PendulumAnalyzer.STILL_RMS)
  }

  @Test
  fun aPhoneThatIsJustCarriedAroundIsNotASwing() {
    // random drift, no periodic motion
    val a = PendulumAnalyzer()
    val rnd = java.util.Random(3)
    var w = 0.0
    for (i in 0 until 1000) {
      w = 0.97 * w + rnd.nextGaussian() * 0.03
      a.add(w.toFloat(), (w / 2).toFloat(), 0f, (i * 20_000_000L))
    }
    val r = a.analyze()
    // Either no period at all, or a very irregular one.
    assertTrue("period ${r.periodS} jitter ${r.periodJitter}", r.periodS.isNaN() || r.periodJitter > PendulumMeasurement.MAX_JITTER)
  }

  // ---- gates and their fixes through PendulumMeasurement ----

  private fun measurement(sensors: FakeSensorService, scope: kotlinx.coroutines.test.TestScope) =
    PendulumMeasurement(sensors, TestAppDispatchers(StandardTestDispatcher(scope.testScheduler)), TestClock(scope.testScheduler))

  /** Runs [body], then always stops the measurement (an unstopped fake sensor streams forever and would hang runTest). */
  private suspend fun PendulumMeasurement.using(body: suspend () -> Unit) {
    try {
      body()
    } finally {
      stop()
    }
  }

  private val params = mapOf("sampleRateHz" to 50.0, "maxAmplitudeDeg" to 15.0, "minSwings" to 4.0)

  @Test
  fun everyFailingGateSaysWhatIsWrongAndHowToFixIt() = runTest {
    val sensors = FakeSensorService()
    val m = measurement(sensors, this)
    sensors.pendulum(1.42, amplitudeDeg = 30.0)
    m.using {
    m.start(params)
    advanceTimeBy(4_000); runCurrent()
    val g = m.gates.value.associateBy { it.id.substringBefore(':') }
    assertEquals(listOf("swinging", "minSwings", "maxAmplitude", "twist", "steadyPivot"), m.gates.value.map { it.id.substringBefore(':') })
    assertTrue(g.values.all { it.label.isNotBlank() })
    assertFalse(g.getValue("minSwings").passed)
    assertEquals("Keep it swinging a little longer.", g.getValue("minSwings").fix)
    advanceTimeBy(8_000); runCurrent()
    val wide = m.gates.value.first { it.id.startsWith("maxAmplitude") }
    assertFalse(wide.passed)
    assertTrue(wide.fix, wide.fix.contains("too big") && wide.fix.contains("Retry"))
    assertTrue(wide.blocking)
    }

    // a clean swing passes everything and carries no fixes
    sensors.pendulum(1.42, amplitudeDeg = 9.0)
    m.reset()
    m.using {
      m.start(params)
      advanceTimeBy(15_000); runCurrent()
      assertTrue(m.gates.value.joinToString { "${it.id}=${it.passed}:${it.detail}" }, m.gates.value.all { it.passed })
      assertTrue(m.gates.value.all { it.fix.isNotBlank() }) // the fix text exists; the UI shows it only when failing
    }
    assertEquals(true, m.result()!!.trusted)
  }

  @Test
  fun twistingPhoneShowsTheTwistFixAndMarksTheResultUntrusted() = runTest {
    val sensors = FakeSensorService()
    val m = measurement(sensors, this)
    // 8 degree swing on x; the phone also twists about the string (z): slower, with 0.9 x the swing's rate amplitude.
    // (A twist stronger than the swing itself cannot be told apart from the swing by a gyro alone: D-053.)
    val w = 2 * PI / 1.42; val wt = 2 * PI / 3.3
    sensors.signal(`in`.synacle.vigyanlens.platform.sensors.api.SensorType.GYROSCOPE) { t ->
      floatArrayOf((-Math.toRadians(8.0) * w * sin(w * t)).toFloat(), 0f, (0.9 * Math.toRadians(8.0) * w * sin(wt * t)).toFloat())
    }
    m.using {
      m.start(params)
      advanceTimeBy(20_000); runCurrent()
      val twist = m.gates.value.first { it.id == "twist" }
      assertFalse("twist gate must fail, detail=${twist.detail}", twist.passed)
      assertTrue(twist.fix.contains("twist", ignoreCase = true) && twist.fix.contains("Retry"))
      assertFalse(twist.blocking)
      assertTrue("a twisting phone still gets a period", m.gates.value.first { it.id.startsWith("minSwings") }.passed)
    }
    assertEquals(false, m.result()!!.trusted)
  }

  @Test
  fun aSecondTrialWithTheSameTypedLengthIsNotCountedAsALengthComparison() = runTest {
    val sensors = FakeSensorService()
    val m = measurement(sensors, this)
    sensors.pendulum(2.0, amplitudeDeg = 8.0)
    m.using { m.start(params + ("length" to 1.0)); advanceTimeBy(15_000); runCurrent() }
    sensors.pendulum(1.0, amplitudeDeg = 8.0)
    m.using { m.start(params + ("length" to 1.0)); advanceTimeBy(15_000); runCurrent() }
    val r = m.result()!!
    assertFalse("short length must be missing, was ${r.values}", "shortLength" in r.values)
    assertEquals(2.0, r.values.getValue("periodRatio"), 0.1)
  }

  @Test
  fun threeLengthsGiveThreeDifferentPeriodsAndAGoodFit() = runTest {
    // Same measurement object, three trials, periods of a real pendulum: T = 2 pi sqrt(L / 9.81).
    val sensors = FakeSensorService()
    val m = measurement(sensors, this)
    for (l in listOf(0.2, 0.3, 0.6)) {
      sensors.pendulum(2 * PI * kotlin.math.sqrt(l / 9.81), amplitudeDeg = 8.0)
      m.using { m.start(params + ("length" to l)); advanceTimeBy(15_000); runCurrent() }
    }
    val r = m.result()!!
    val periods = Regex("[0-9.]+").findAll(r.values.entries.joinToString { "${it.key}=${it.value}" }).count()
    assertTrue("values ${r.values}", periods > 0)
    val g = r.values["gEstimate"]
    assertTrue("g from the fit must be near 9.81, was $g (values ${r.values})", g != null && kotlin.math.abs(g - 9.81) < 0.8)
  }
}
