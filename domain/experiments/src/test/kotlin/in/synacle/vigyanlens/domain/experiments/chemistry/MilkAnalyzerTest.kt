package `in`.synacle.vigyanlens.domain.experiments.chemistry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MilkAnalyzerTest {
  @Test
  fun clearLiquidStaysAtFullClarity() {
    val a = MilkAnalyzer(milkyThresholdPct = 50f)
    assertTrue(a.lockBaseline(MilkSample(contrast = 0.80f, meanLuma = 180f)))
    repeat(6) {
      val u = a.addSample(MilkSample(contrast = 0.79f, meanLuma = 180f))
      assertEquals(MilkState.BLOWING, u.state)
      assertTrue(u.clarityPct > 95f)
      assertTrue(u.flags.isEmpty())
    }
  }

  @Test
  fun slowlyCloudingCrossTriggersMilkyEvent() {
    val a = MilkAnalyzer(milkyThresholdPct = 50f)
    assertTrue(a.lockBaseline(MilkSample(contrast = 0.80f, meanLuma = 180f)))
    a.recordBreath()
    a.addSample(MilkSample(contrast = 0.65f, meanLuma = 180f))
    a.recordBreath()
    a.addSample(MilkSample(contrast = 0.50f, meanLuma = 180f))
    a.recordBreath()
    var triggered = false
    repeat(8) {
      val u = a.addSample(MilkSample(contrast = 0.25f, meanLuma = 180f))
      if (u.justTurnedMilky) triggered = true
    }
    assertTrue(triggered)
    assertEquals(MilkState.MILKY, a.state)
    assertEquals(3, a.breaths)
    assertTrue(a.curve.isNotEmpty())
  }

  @Test
  fun suddenRoomLightChangePreservesClarityRatio() {
    val a = MilkAnalyzer(milkyThresholdPct = 50f)
    assertTrue(a.lockBaseline(MilkSample(contrast = 0.80f, meanLuma = 180f)))
    // Room dims slightly but ratio contrast stays the same (exposure cancels out).
    val u = a.addSample(MilkSample(contrast = 0.79f, meanLuma = 155f))
    assertEquals(MilkState.BLOWING, u.state)
    assertTrue(u.clarityPct > 95f)
    assertFalse(MilkFlag.TOO_DARK in u.flags)
    assertFalse(MilkFlag.HAND_IN_WAY in u.flags)
  }

  @Test
  fun handInFrontOfGlassSetsFlagWithoutFalseMilky() {
    val a = MilkAnalyzer(milkyThresholdPct = 50f)
    assertTrue(a.lockBaseline(MilkSample(contrast = 0.80f, meanLuma = 180f)))
    val u = a.addSample(MilkSample(contrast = 0.05f, meanLuma = 60f))
    assertTrue(MilkFlag.HAND_IN_WAY in u.flags)
    assertEquals(MilkState.BLOWING, u.state)
  }

  @Test
  fun crossMovedOutOfBoxSetsCrossLostFlag() {
    val a = MilkAnalyzer(milkyThresholdPct = 50f)
    assertTrue(a.lockBaseline(MilkSample(contrast = 0.80f, meanLuma = 180f)))
    a.addSample(MilkSample(contrast = 0.02f, meanLuma = 185f))
    val u = a.addSample(MilkSample(contrast = 0.02f, meanLuma = 185f))
    assertTrue(MilkFlag.CROSS_LOST in u.flags)
    assertEquals(MilkState.BLOWING, u.state)
  }

  @Test
  fun darkRoomReportsTooDark() {
    val a = MilkAnalyzer()
    assertFalse(a.lockBaseline(MilkSample(contrast = 0.70f, meanLuma = 20f)))
    assertTrue(MilkFlag.TOO_DARK in a.flags)
  }

  @Test
  fun maxBreathsMarksControlAsNoChange() {
    val a = MilkAnalyzer(maxBreaths = 5)
    assertTrue(a.lockBaseline(MilkSample(contrast = 0.80f, meanLuma = 180f)))
    repeat(5) { a.recordBreath() }
    assertEquals(MilkState.NO_CHANGE, a.state)
    assertTrue(MilkFlag.NO_CHANGE in a.flags)
  }

  @Test
  fun sampleFromLumaComputesHighContrastForCrossOnWhiteCard() {
    val w = 40
    val h = 40
    val luma = ByteArray(w * h) { 220.toByte() }
    // Draw a dark cross in the middle.
    for (y in 12..27) {
      for (x in 17..22) luma[y * w + x] = 20
    }
    for (x in 12..27) {
      for (y in 17..22) luma[y * w + x] = 20
    }
    val s = MilkAnalyzer.sampleFromLuma(luma, w, h, w, 1, 0.5f, 0.5f, 0.5f)
    assertTrue("Expected high contrast, got ${s.contrast}", s.contrast > 0.7f)
    assertTrue(s.meanLuma > 100f)
  }
}
