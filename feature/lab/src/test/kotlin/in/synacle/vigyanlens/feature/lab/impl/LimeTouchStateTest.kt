package `in`.synacle.vigyanlens.feature.lab.impl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LimeTouchStateTest {
  @Test fun onlyFlaskHeldOverOpeningCanPour() {
    val home = LimeTouchState(held = LimeTool.FLASK)
    assertFalse(home.canPour(LimeBenchState(), false))
    val aligned = home.copy(flaskX = home.pourTargetX, flaskY = home.pourTargetY)
    assertTrue(aligned.canPour(LimeBenchState(), false))
    assertFalse(aligned.copy(held = LimeTool.NONE).canPour(LimeBenchState(), false))
    assertFalse(aligned.canPour(LimeBenchState(), true))
    assertFalse(aligned.canPour(LimeBenchState().prepareNext(), false))
    assertFalse(aligned.move(0.3f, 0f).canPour(LimeBenchState(), false))
  }

  @Test fun hitTestingDistinguishesApparatusAndEmptySpace() {
    val t = LimeTouchState()
    val b = LimeBenchState()
    assertEquals(LimeTool.FLASK, t.hit(0.79f, 0.65f, b))
    assertEquals(LimeTool.BEAKER, t.hit(t.beakerX, t.beakerBottom - 0.45f, b))
    assertEquals(LimeTool.TUBE, t.hit(0.94f, 0.36f, b))
    assertEquals(LimeTool.CARD, t.hit(0.77f, 0.17f, b))
    assertEquals(LimeTool.NONE, t.hit(0.03f, 0.2f, b))
    assertEquals(LimeTool.STIR, t.hit(t.beakerX, 0.7f, b.prepareNext().prepareNext()))
  }

  @Test fun movingGlasswareIsBoundedAndOtherToolsDoNotMoveIt() {
    val t = LimeTouchState(held = LimeTool.BEAKER).move(-100f, 100f)
    assertEquals(0.22f, t.beakerX, 0f)
    assertEquals(0.87f, t.beakerBottom, 0f)
    val f = t.copy(held = LimeTool.FLASK).move(100f, -100f)
    assertEquals(0.85f, f.flaskX, 0f)
    assertEquals(0.22f, f.flaskY, 0f)
    assertEquals(f, f.move(Float.NaN, 1f))
    val card = f.copy(held = LimeTool.CARD)
    assertEquals(card, card.move(0.1f, 0.1f))
  }

  @Test fun targetAndDropZoneFollowMovedBeaker() {
    val t = LimeTouchState(held = LimeTool.BEAKER).move(0.2f, -0.1f)
    assertTrue(t.acceptsDrop(t.beakerX, t.beakerBottom - 0.2f))
    assertFalse(t.acceptsDrop(0.99f, 0.01f))
    assertFalse(t.acceptsDrop(Float.NaN, 0.5f))
    val f = t.copy(held = LimeTool.FLASK, flaskX = t.pourTargetX, flaskY = t.pourTargetY)
    assertTrue(f.canPour(LimeBenchState(), false))
  }

  @Test fun continuousPourCapsAtSameVolumeAsButton() {
    var b = LimeBenchState()
    repeat(200) { b = b.pour(0.012f) }
    assertEquals(LimeBenchState().prepareNext(), b)
  }

  @Test fun cardSnapsAcrossHighlightAfterBeakerMoves() {
    val bench = LimeBenchState().prepareNext().prepareNext()
    listOf(LimeTouchState(), LimeTouchState(held = LimeTool.BEAKER).move(0.2f, -0.1f)).forEach { t ->
      val edge = t.cardTargetHalfSize - 0.001f
      for (dx in listOf(-edge, 0f, edge)) for (dy in listOf(-edge, 0f, edge)) {
        assertTrue(t.snapsInto(LimeTool.CARD, t.cardTargetX + dx, t.cardTargetY + dy, bench))
      }
      assertFalse(t.snapsInto(LimeTool.CARD, t.cardTargetX + t.cardTargetHalfSize + 0.01f, t.cardTargetY, bench))
      assertFalse(t.snapsInto(LimeTool.CARD, t.cardTargetX, t.cardTargetY, LimeBenchState()))
      assertFalse(t.snapsInto(LimeTool.CARD, Float.NaN, t.cardTargetY, bench))
    }
  }
}
