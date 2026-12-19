package `in`.synacle.vigyanlens.feature.heroes.pendulum.measure

import `in`.synacle.vigyanlens.core.testing.FakeSensorService
import `in`.synacle.vigyanlens.core.testing.TestAppDispatchers
import `in`.synacle.vigyanlens.core.testing.TestClock
import `in`.synacle.vigyanlens.domain.experiments.api.StudentAction
import `in`.synacle.vigyanlens.platform.sensors.api.SensorType
import kotlin.math.PI
import kotlin.math.sqrt
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PendulumMeasurementTest {
  private val params = mapOf("sampleRateHz" to 50.0, "maxAmplitudeDeg" to 15.0, "minSwings" to 4.0, "factor_length_x4_0" to 1.0, "factor_length_x4_1" to 2.0, "factor_length_x4_2" to 4.0, "factor_length_x4_3" to 0.5)

  private fun period(lengthM: Double) = 2 * PI * sqrt(lengthM / 9.81)

  @Test
  fun twoTrialsGivePeriodsRatioGAndTheJudgedPrediction() = runTest {
    val sensors = FakeSensorService()
    val m = PendulumMeasurement(sensors, TestAppDispatchers(StandardTestDispatcher(testScheduler)), TestClock(testScheduler))
    assertNull(m.result())
    // Trial 1: 1.00 m string.
    sensors.pendulum(period(1.0), amplitudeDeg = 10.0)
    m.onAction(StudentAction.SetInput("length", 1.0))
    m.start(params)
    advanceTimeBy(20_000); runCurrent()
    assertEquals(2, sensors.activeStreams) // gyroscope + accelerometer
    assertTrue(m.gates.value.all { it.passed })
    m.stop()
    runCurrent()
    assertEquals(0, sensors.activeStreams)
    assertEquals(listOf(SensorType.GYROSCOPE to 50, SensorType.ACCELEROMETER to 50), sensors.requestedRates)
    // Trial 2: 0.25 m string, length typed after the swing started.
    sensors.pendulum(period(0.25), amplitudeDeg = 10.0)
    m.start(params)
    m.onAction(StudentAction.SetInput("length", 0.25))
    advanceTimeBy(15_000); runCurrent()
    m.stop()
    val r = m.result()!!
    assertEquals(period(1.0), r.values.getValue("period"), period(1.0) * 0.01)
    assertEquals(period(0.25), r.values.getValue("shortPeriod"), period(0.25) * 0.01)
    assertEquals(2.0, r.values.getValue("periodRatio"), 0.03)
    assertEquals(9.81, r.values.getValue("gEstimate"), 0.25)
    assertEquals(0.25, r.values.getValue("shortLength"), 0.0)
    assertTrue(r.trusted)
    assertEquals(1, m.correctChoice("length_x4")) // "about 2 times as long"
    assertNull(m.correctChoice("unknown"))
  }

  @Test
  fun gatesCatchWideSwingsTooFewSwingsAndAStillPhone() = runTest {
    val sensors = FakeSensorService()
    val m = PendulumMeasurement(sensors, TestAppDispatchers(StandardTestDispatcher(testScheduler)), TestClock(testScheduler))
    sensors.pendulum(1.42, amplitudeDeg = 30.0)
    m.start(params)
    advanceTimeBy(3_000); runCurrent()
    assertFalse(m.gates.value.first { it.id.startsWith("minSwings") }.passed)
    advanceTimeBy(12_000); runCurrent()
    assertFalse(m.gates.value.first { it.id.startsWith("maxAmplitude") }.passed)
    assertEquals("tooWide", m.scene.value.string("gate"))
    m.stop()
    assertFalse(m.result()!!.trusted)

    sensors.pendulum(1.42, amplitudeDeg = 0.0, noiseStd = 0.003)
    m.reset()
    m.start(params)
    advanceTimeBy(10_000); runCurrent()
    assertFalse(m.gates.value.first { it.id == "swinging" }.passed)
    assertEquals("notSwinging", m.scene.value.string("gate"))
    m.stop()
  }

  @Test
  fun predictionWithOneTrialUsesTheSquareRootLaw() = runTest {
    val sensors = FakeSensorService()
    val m = PendulumMeasurement(sensors, TestAppDispatchers(StandardTestDispatcher(testScheduler)), TestClock(testScheduler))
    sensors.pendulum(period(0.5), amplitudeDeg = 10.0)
    m.start(params + ("length" to 0.5))
    advanceTimeBy(15_000); runCurrent()
    m.stop()
    assertEquals(1, m.correctChoice("length_x4"))
    assertEquals(9.81, m.result()!!.values.getValue("gEstimate"), 0.25)
  }
}
