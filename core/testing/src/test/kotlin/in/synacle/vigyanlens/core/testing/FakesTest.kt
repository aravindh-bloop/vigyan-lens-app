package `in`.synacle.vigyanlens.core.testing

import app.cash.turbine.test
import `in`.synacle.vigyanlens.ai.llm.api.LlmBackend
import `in`.synacle.vigyanlens.ai.llm.api.LlmModel
import `in`.synacle.vigyanlens.ai.vision.api.Hand
import `in`.synacle.vigyanlens.platform.camera.api.FrameSize
import `in`.synacle.vigyanlens.platform.sensors.api.SensorType
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FakesTest {
  private val model = LlmModel("m", "M", "m.litertlm", "https://example.invalid/m", 1, null, 4, false, LlmBackend.CPU)

  @Test
  fun tutorStreamsCannedTextAndCapsTokens() = runTest {
    val tutor = FakeTutorEngine(reply = "one two three four five")
    tutor.load(model)
    assertTrue(tutor.isLoaded)
    val chunks = tutor.generate("p", maxTokens = 3).toList()
    assertEquals(listOf("one", " two", " three"), chunks)
    assertEquals(3, tutor.maxTokensSeen.single())
  }

  @Test
  fun tutorClampsMaxTokensToHardCap() = runTest {
    val tutor = FakeTutorEngine()
    tutor.generate("p", maxTokens = 500).toList()
    assertEquals(120, tutor.maxTokensSeen.single())
  }

  @Test
  fun tutorCancelStopsTheRunningGeneration() = runTest {
    val tutor = FakeTutorEngine(reply = "a b c d e f g h", chunkDelayMs = 10)
    val got = mutableListOf<String>()
    val job = launch { tutor.generate("p").collect { got += it } }
    advanceTimeBy(35)
    tutor.cancel()
    job.join()
    assertTrue("got ${got.size}", got.size in 3..4)
    assertTrue(tutor.lastStats.value!!.cancelled)
  }

  @Test
  fun pendulumGyroZeroCrossingsMatchPeriod() {
    val rate = 100.0
    val period = 1.42
    val data = SimulatedSignals.pendulumGyro(period, 20.0, rate, 20.0, noiseStd = 0.0)
    val crossings = mutableListOf<Double>()
    for (i in 1 until data.size / 3) {
      val a = data[(i - 1) * 3]
      val b = data[i * 3]
      if (a < 0 && b >= 0) crossings += (i - 1 + a / (a - b)) / rate
    }
    val measured = (crossings.last() - crossings.first()) / (crossings.size - 1)
    assertEquals(period, measured, 0.005)
  }

  @Test
  fun tiltQuaternionEncodesPitch() {
    val q = SimulatedSignals.tiltQuaternion(30.0)
    val pitch = Math.toDegrees(2 * atan2(q[0].toDouble(), q[3].toDouble()))
    assertEquals(30.0, pitch, 1e-4)
  }

  @Test
  fun sensorStreamRegistersOnlyWhileCollected() = runTest {
    val sensors = FakeSensorService()
    assertEquals(0, sensors.activeStreams)
    sensors.stream(SensorType.GYROSCOPE, 50).test {
      awaitItem()
      assertEquals(1, sensors.activeStreams)
      cancelAndIgnoreRemainingEvents()
    }
    assertEquals(0, sensors.activeStreams)
    assertEquals(SensorType.GYROSCOPE to 50, sensors.requestedRates.single())
  }

  @Test
  fun cameraFramesDecodeBackToThePulseRed() = runTest {
    val camera = FakeCameraHub(rgbAt = { intArrayOf(200, 30, 20) })
    val frame = camera.frames("pulse", FrameSize(64, 48), 30).take(1).toList().single()
    val y = frame.y.buffer.get(0).toInt() and 0xFF
    val v = frame.v.buffer.get(0).toInt() and 0xFF
    val red = y + 1.402 * (v - 128)
    assertTrue("red=$red", abs(red - 200) < 2)
  }

  @Test
  fun syntheticPinchBringsThumbToIndex() {
    val open = SyntheticHands.hand(0.5f, 0.6f)
    val pinch = SyntheticHands.hand(0.5f, 0.6f, pinch = true)
    fun gap(h: Hand) = hypot(h.x(Hand.THUMB_TIP) - h.x(Hand.INDEX_TIP), h.y(Hand.THUMB_TIP) - h.y(Hand.INDEX_TIP))
    assertTrue(gap(pinch) < gap(open) / 3)
  }

  @Test
  fun pourRollsTheHand() {
    val seq = SyntheticHands.pour(0.5f, 0.5f, 0f, 90f, frames = 10)
    fun angle(h: Hand) =
      Math.toDegrees(atan2((h.y(Hand.MIDDLE_TIP) - h.y(Hand.WRIST)).toDouble(), (h.x(Hand.MIDDLE_TIP) - h.x(Hand.WRIST)).toDouble()))
    val delta = angle(seq.last().hands.single()) - angle(seq.first().hands.single())
    assertEquals(90.0, delta, 0.5)
  }

  @Test
  fun fakeSceneRecordsDistinctStates() {
    val scene = FakeArScene()
    val s = `in`.synacle.vigyanlens.domain.experiments.api.SceneState.of("bench" to "setup")
    scene.update(s, 16)
    scene.update(s, 16)
    assertEquals(1, scene.updates.size)
    assertFalse(scene.updates.isEmpty())
  }
}
