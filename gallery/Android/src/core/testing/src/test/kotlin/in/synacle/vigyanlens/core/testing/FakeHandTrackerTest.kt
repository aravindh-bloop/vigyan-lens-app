package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.ai.vision.api.*
import org.junit.Assert.*
import org.junit.Test

class FakeHandTrackerTest {
  @Test fun lifecycleRejectsLateSyntheticResults() {
    val fake = FakeHandTracker()
    assertEquals(HandTrackingStatus.DISABLED, fake.state.value.status)
    fake.start()
    assertEquals(HandTrackingStatus.SEARCHING, fake.state.value.status)
    val points = List(21) { HandPoint(.5f, .5f, 0f) }
    val output = HandTrackingState(status = HandTrackingStatus.TRACKING,
      hands = listOf(TrackedHand(Handedness.LEFT, .9f, points, points)))
    fake.emit(output)
    assertEquals(21, fake.state.value.hands.single().raw.size)
    fake.stop(); fake.emit(output)
    assertTrue(fake.state.value.hands.isEmpty())
    fake.start(); fake.emit(output); fake.close(); fake.emit(output); fake.start()
    assertEquals(HandTrackingStatus.DISABLED, fake.state.value.status)
  }
  @Test fun failuresAndLossAreScriptable() {
    val fake = FakeHandTracker(); fake.start()
    fake.emit(HandTrackingState(status = HandTrackingStatus.UNAVAILABLE, error = "MODEL_MISSING"))
    assertEquals("MODEL_MISSING", fake.state.value.error)
    fake.emit(HandTrackingState(status = HandTrackingStatus.LOST))
    assertTrue(fake.state.value.hands.isEmpty())
  }
}