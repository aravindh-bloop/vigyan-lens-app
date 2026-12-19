package `in`.synacle.vigyanlens.feature.heroes.pendulum.measure

import `in`.synacle.vigyanlens.core.testing.FakeSensorService
import `in`.synacle.vigyanlens.core.testing.TestAppDispatchers
import `in`.synacle.vigyanlens.core.testing.TestClock
import `in`.synacle.vigyanlens.platform.sensors.api.SensorType
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** |a| of a swinging phone: g cos(theta) + L theta'^2, so g(3 - 2 cos theta0) at the bottom and g cos theta0 at the ends. */
class AccelAnalyzerTest {
  private val g = 9.8

  private fun accel(t: Double, lengthM: Double, theta0Deg: Double, noise: Random? = null): Double {
    val w = sqrt(g / lengthM)
    val th0 = Math.toRadians(theta0Deg)
    val th = th0 * cos(w * t)
    val thDot = -th0 * w * sin(w * t)
    return g * cos(th) + lengthM * thDot * thDot + (noise?.nextGaussian()?.times(0.02) ?: 0.0)
  }

  private fun run(lengthM: Double, theta0Deg: Double, seconds: Double = 20.0, noisy: Boolean = true): AccelAnalysis {
    val a = AccelAnalyzer(capacity = 3000, sampleRateHz = 50f)
    val rnd = if (noisy) Random(7) else null
    var i = 0
    while (i / 50.0 < seconds) { a.add(0f, 0f, accel(i / 50.0, lengthM, theta0Deg, rnd).toFloat(), (i * 20_000_000L)); i++ }
    return a.analyze()
  }

  @Test
  fun periodFromTheAccelerometerMatchesTheFormula() {
    for ((l, th) in listOf(0.5 to 10.0, 1.0 to 12.0, 0.3 to 14.0)) {
      val expected = 2 * PI * sqrt(l / g) // small-angle period; a 14 degree swing is ~0.4% longer
      val r = run(l, th)
      assertEquals("L=$l", expected, r.periodS, expected * 0.02)
    }
  }

  @Test
  fun bottomAndEndReadingsMatchTheTheory() {
    val r = run(0.5, 10.0)
    val th = Math.toRadians(10.0)
    assertEquals(g * (3 - 2 * cos(th)), r.bottomMs2, 0.06) // 10.10 m/s^2
    assertEquals(g * cos(th), r.topMs2, 0.06) // 9.65 m/s^2
    assertTrue(r.bottomMs2 > g && r.topMs2 < g)
  }

  @Test
  fun aPhoneThatIsNotSwingingGivesNothing() {
    val a = AccelAnalyzer()
    val rnd = Random(1)
    for (i in 0 until 1500) a.add(0f, 0f, (9.8 + rnd.nextGaussian() * 0.01).toFloat(), i * 20_000_000L)
    assertFalse(a.analyze().usable)
    assertFalse(AccelAnalyzer().analyze().usable)
  }

  // ---- inside the measurement: two sensors must agree ----

  private val params = mapOf("sampleRateHz" to 50.0, "maxAmplitudeDeg" to 15.0, "minSwings" to 4.0)

  private fun measurement(sensors: FakeSensorService, scope: kotlinx.coroutines.test.TestScope) =
    PendulumMeasurement(sensors, TestAppDispatchers(StandardTestDispatcher(scope.testScheduler)), TestClock(scope.testScheduler))

  @Test
  fun gyroAndAccelerometerAgreeOnARealSwing() = runTest {
    val sensors = FakeSensorService()
    val lengthM = 0.5
    val period = 2 * PI * sqrt(lengthM / g)
    sensors.pendulum(period, amplitudeDeg = 10.0)
    sensors.signal(SensorType.ACCELEROMETER) { t -> floatArrayOf(0f, 0f, accel(t, lengthM, 10.0).toFloat()) }
    val m = measurement(sensors, this)
    try {
      m.start(params + ("length" to lengthM)); advanceTimeBy(20_000); runCurrent()
    } finally { m.stop() }
    val r = m.result()!!
    assertEquals(period, r.values.getValue("period"), period * 0.02)
    assertEquals(period, r.values.getValue("accelPeriod"), period * 0.03)
    assertTrue(r.values.getValue("bottomAccel") > r.values.getValue("topAccel"))
    assertFalse("sensors_disagree" in r.notes)
  }

  @Test
  fun disagreeingSensorsAreReportedNotHidden() = runTest {
    val sensors = FakeSensorService()
    sensors.pendulum(1.4, amplitudeDeg = 10.0)
    sensors.signal(SensorType.ACCELEROMETER) { t -> floatArrayOf(0f, 0f, accel(t, 1.0, 10.0).toFloat()) } // a 2.0 s pendulum on the accelerometer
    val m = measurement(sensors, this)
    try { m.start(params + ("length" to 0.5)); advanceTimeBy(20_000); runCurrent() } finally { m.stop() }
    assertTrue("sensors_disagree" in m.result()!!.notes)
  }

  @Test
  fun readingsCarryTheLiveAccelerationAndThePeriodError() = runTest {
    val sensors = FakeSensorService()
    sensors.pendulum(1.4, amplitudeDeg = 8.0)
    sensors.signal(SensorType.ACCELEROMETER) { t -> floatArrayOf(0f, 0f, accel(t, 0.49, 8.0).toFloat()) }
    val m = measurement(sensors, this)
    var last: Map<String, Double>? = null
    val job = launch { m.readings.collect { last = it.values } }
    try { m.start(params); advanceTimeBy(15_000); runCurrent() } finally { m.stop(); job.cancel() }
    assertTrue(last!!.getValue("accel_ms2") in 9.0..11.0)
    assertTrue(last!!.getValue("period_se_s") < 0.05)
  }
}
