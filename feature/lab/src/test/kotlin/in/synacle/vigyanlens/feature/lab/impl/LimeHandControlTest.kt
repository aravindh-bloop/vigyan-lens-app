package `in`.synacle.vigyanlens.feature.lab.impl

import `in`.synacle.vigyanlens.platform.ar.api.ManipulationCommand
import `in`.synacle.vigyanlens.platform.ar.api.PinchPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LimeHandControlTest {
  private val bench = LimeBenchState()
  private fun command(t: Long, phase: PinchPhase, x: Float = 0.79f, y: Float = 0.65f, roll: Float = 0f) = ManipulationCommand(t, phase, x, y, roll)

  @Test fun openPinchMoveTiltReleaseDrivesTheFlask() {
    val h = LimeHandControl()
    var t = LimeTouchState()
    t = h.update(command(10, PinchPhase.OPEN), true, 10, t, bench)
    t = h.update(command(20, PinchPhase.START), true, 20, t, bench)
    assertEquals(LimeTool.FLASK, t.held)
    t = h.update(command(30, PinchPhase.HOLD, t.pourTargetX, t.pourTargetY, 35f), true, 30, t, bench)
    assertTrue(t.canPour(bench, false))
    assertEquals(35f, h.tilt, 0.01f)
    t = h.update(command(40, PinchPhase.RELEASE), true, 40, t, bench)
    assertEquals(LimeTool.NONE, t.held)
    assertFalse(t.canPour(bench, false))
  }

  @Test fun closedHandCannotGrabOnEntryOrAfterLossWithoutOpening() {
    val h = LimeHandControl()
    var t = h.update(command(10, PinchPhase.HOLD), true, 10, LimeTouchState(), bench)
    assertEquals(LimeTool.NONE, t.held)
    t = h.update(command(20, PinchPhase.OPEN), true, 20, t, bench)
    t = h.update(command(30, PinchPhase.START), true, 30, t, bench)
    assertEquals(LimeTool.FLASK, t.held)
    t = h.update(command(30, PinchPhase.HOLD), false, 40, t, bench)
    assertFalse(h.visible)
    t = h.update(command(50, PinchPhase.HOLD), true, 50, t, bench)
    assertEquals(LimeTool.NONE, t.held)
  }

  @Test fun staleFutureAndInvalidCommandsCancelImmediately() {
    listOf(command(1, PinchPhase.HOLD), command(999, PinchPhase.HOLD), command(400, PinchPhase.HOLD, Float.NaN)).forEach { bad ->
      val h = LimeHandControl()
      var t = h.update(command(10, PinchPhase.OPEN), true, 10, LimeTouchState(), bench)
      t = h.update(command(20, PinchPhase.START), true, 20, t, bench)
      t = h.update(bad, true, 400, t, bench)
      assertEquals(LimeTool.NONE, t.held)
      assertFalse(h.visible)
      assertEquals(0f, h.tilt, 0f)
    }
  }

  @Test fun tubeDropPreparesOnlyOnceAndOnlyInsideBeaker() {
    val b = bench.prepareNext()
    val h = LimeHandControl()
    var t = h.update(command(10, PinchPhase.OPEN, 0.94f, 0.36f), true, 10, LimeTouchState(), b)
    t = h.update(command(20, PinchPhase.START, 0.94f, 0.36f), true, 20, t, b)
    assertEquals(LimeTool.TUBE, t.held)
    t = h.update(command(30, PinchPhase.RELEASE, 0.34f, 0.5f), true, 30, t, b)
    assertTrue(h.prepare)
    h.update(command(30, PinchPhase.RELEASE, 0.34f, 0.5f), true, 35, t, b)
    assertFalse(h.prepare)
  }

  @Test fun gasRequiresPinchAndReleaseInsideItsOwnControl() {
    val h = LimeHandControl()
    var t = h.update(command(10, PinchPhase.OPEN, 0.1f, 0.93f), true, 10, LimeTouchState(), bench)
    t = h.update(command(20, PinchPhase.START, 0.1f, 0.93f), true, 20, t, bench)
    assertFalse(h.gas)
    h.update(command(30, PinchPhase.RELEASE, 0.1f, 0.93f), true, 30, t, bench)
    assertTrue(h.gas)
  }

  @Test fun cardSnapsAtHighlightEdgeWithoutReleaseAndDoesNotPrepareTwice() {
    val b = bench.prepareNext().prepareNext()
    val h = LimeHandControl()
    var t = LimeTouchState()
    t = h.update(command(10, PinchPhase.OPEN, 0.77f, 0.17f), true, 10, t, b)
    t = h.update(command(20, PinchPhase.START, 0.77f, 0.17f), true, 20, t, b)
    assertEquals(LimeTool.CARD, t.held)
    val x = t.cardTargetX + t.cardTargetHalfSize - 0.001f
    val y = t.cardTargetY
    t = h.update(command(30, PinchPhase.HOLD, x, y), true, 30, t, b)
    assertTrue(h.prepare)
    assertEquals(LimeTool.NONE, t.held)
    t = h.update(command(40, PinchPhase.HOLD, x, y), true, 40, t, b.prepareNext())
    assertFalse(h.prepare)
    h.update(command(50, PinchPhase.RELEASE, x, y), true, 50, t, b.prepareNext())
    assertFalse(h.prepare)
  }

  @Test fun rollCrossingBoundaryDoesNotSuddenlyPour() {
    val h = LimeHandControl()
    var t = h.update(command(10, PinchPhase.OPEN, roll = 179f), true, 10, LimeTouchState(), bench)
    t = h.update(command(20, PinchPhase.START, roll = 179f), true, 20, t, bench)
    h.update(command(30, PinchPhase.HOLD, roll = -179f), true, 30, t, bench)
    assertEquals(2f, h.tilt, 0.01f)
  }

  @Test fun cardStillPlacesWhenMailboxSkipsReleaseFrame() {
    val b = bench.prepareNext().prepareNext()
    val h = LimeHandControl()
    var t = LimeTouchState()
    t = h.update(command(10, PinchPhase.OPEN, 0.77f, 0.17f), true, 10, t, b)
    t = h.update(command(20, PinchPhase.START, 0.77f, 0.17f), true, 20, t, b)
    assertEquals(LimeTool.CARD, t.held)
    // HandInteraction keeps only the latest frame: RELEASE can be replaced by OPEN
    // before the workbench polls it. Opening over the beaker must still place the card.
    t = h.update(command(40, PinchPhase.OPEN, t.cardTargetX, t.cardTargetY), true, 40, t, b)
    assertTrue(h.prepare)
    assertEquals(LimeTool.NONE, t.held)
    h.update(command(50, PinchPhase.OPEN, t.cardTargetX, t.cardTargetY), true, 50, t, b.prepareNext())
    assertFalse(h.prepare)
  }

  @Test fun briefTrackingLossKeepsCardUntilFreshOpenHandPlacesIt() {
    val b = bench.prepareNext().prepareNext()
    val h = LimeHandControl()
    var t = h.update(command(10, PinchPhase.OPEN, 0.77f, 0.17f), true, 10, LimeTouchState(), b)
    t = h.update(command(20, PinchPhase.START, 0.77f, 0.17f), true, 20, t, b)
    t = h.update(command(0, PinchPhase.CANCEL), false, 100, t, b)
    assertEquals(LimeTool.CARD, t.held)
    assertFalse(h.visible)
    assertFalse(h.prepare)
    t = h.update(command(200, PinchPhase.CANCEL, t.cardTargetX, t.cardTargetY), true, 200, t, b)
    assertEquals(LimeTool.CARD, t.held)
    assertFalse(h.prepare)
    t = h.update(command(250, PinchPhase.OPEN, t.cardTargetX, t.cardTargetY), true, 250, t, b)
    assertTrue(h.prepare)
    assertEquals(LimeTool.NONE, t.held)
  }

  @Test fun prolongedTrackingLossCancelsCardWithoutPlacingIt() {
    val b = bench.prepareNext().prepareNext()
    val h = LimeHandControl()
    var t = h.update(command(10, PinchPhase.OPEN, 0.77f, 0.17f), true, 10, LimeTouchState(), b)
    t = h.update(command(20, PinchPhase.START, 0.77f, 0.17f), true, 20, t, b)
    t = h.update(null, false, 100, t, b)
    assertEquals(LimeTool.CARD, t.held)
    t = h.update(null, false, 621, t, b)
    assertEquals(LimeTool.NONE, t.held)
    assertFalse(h.prepare)
    h.update(command(630, PinchPhase.OPEN, t.cardTargetX, t.cardTargetY), true, 630, t, b)
    assertFalse(h.prepare)
  }
}
