package `in`.synacle.vigyanlens.domain.experiments.journey

import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentKind
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.GuessVerdict
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidation
import `in`.synacle.vigyanlens.domain.experiments.api.StageKind
import `in`.synacle.vigyanlens.domain.experiments.impl.DefaultSpecValidator
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LimeWaterJourneyTest {
  private val spec: ExperimentSpec =
    (DefaultSpecValidator { File("../../content/schemas/experiment.schema.json").readText() }
      .validate(File("../../content/experiments/chem-limewater.json").readText()) as SpecValidation.Valid).spec

  private val today = LocalDate.of(2026, 12, 19)

  @Test
  fun limeWaterLoadsAsChemistryKindWithThreeGasInputs() {
    val s = JourneyEngine.state(spec, JourneyProgress(), today)
    assertEquals(ExperimentKind.LIME_WATER, s.kind)
    assertEquals(10, s.stages.size)
    assertEquals(listOf("Plain air (hand pump)", "Normal breath at rest", "Breath after 20 jumps"), s.trialInputLabels)
    assertEquals("Plain air (hand pump)", s.nextTrialLabel)
    assertEquals("breaths", s.predictUnit)
    assertTrue(s.chips.contains("Camera"))
    assertTrue(s.chips.contains("Microphone"))
    assertNotNull(s.lesson)
  }

  @Test
  fun noChangeControlTrialIsValidAndSaved() {
    var p = JourneyProgress(direction = 2, guessS = 10.0)
    p = JourneyEngine.withChemistryTrial(
      spec,
      p,
      Trial(inputLabel = "Plain air (hand pump)", breaths = 15, noChange = true, countedByHand = true, curve = listOf(SavedPoint(0f, 100f), SavedPoint(15f, 98f))),
    )
    val s = JourneyEngine.state(spec, p, today)
    assertEquals(1, s.trials.size)
    assertTrue(s.trials[0].noChange)
    assertEquals("No change", s.trials[0].outputLabel)
    assertTrue(s.trials[0].countedByHand)
    assertEquals("Normal breath at rest", s.nextTrialLabel)
  }

  @Test
  fun guessIsJudgedAgainstMeasuredTrial2WithNoFormulaBefore() {
    val before = JourneyEngine.state(spec, JourneyProgress(direction = 2, guessS = 10.0), today)
    assertNull(before.prediction.expectedS)
    assertNull(before.prediction.periodVerdict)

    var p = JourneyProgress(direction = 2, guessS = 10.0)
    p = JourneyEngine.withChemistryTrial(spec, p, Trial(inputLabel = "Plain air (hand pump)", breaths = 15, noChange = true))
    p = JourneyEngine.withChemistryTrial(spec, p, Trial(inputLabel = "Normal breath at rest", breaths = 10, noChange = false))
    p = JourneyEngine.withChemistryTrial(spec, p, Trial(inputLabel = "Breath after 20 jumps", breaths = 6, noChange = false))

    val after = JourneyEngine.state(spec, p, today)
    assertEquals("10", after.prediction.expectedS)
    assertEquals(GuessVerdict.CLOSE, after.prediction.periodVerdict)
    assertEquals(3, after.curves.size)
    assertTrue(after.record!!.result!!.contains("calcium carbonate"))
    assertTrue(after.record!!.plainText.contains("No change"))
  }

  @Test
  fun redoReplacesSelectedChemistryTrialAndKeepsOrder() {
    var p = JourneyProgress()
    p = JourneyEngine.withChemistryTrial(spec, p, Trial(inputLabel = "Plain air (hand pump)", breaths = 15, noChange = true))
    p = JourneyEngine.withChemistryTrial(spec, p, Trial(inputLabel = "Normal breath at rest", breaths = 12, noChange = false))
    p = JourneyEngine.withChemistryTrial(spec, p, Trial(inputLabel = "Breath after 20 jumps", breaths = 8, noChange = false))
    val redo = JourneyEngine.withRedo(p, 1)
    assertEquals(2, JourneyEngine.state(spec, redo, today).redoTrialNo)
    val replaced = JourneyEngine.withChemistryTrial(spec, redo, Trial(inputLabel = "Normal breath at rest", breaths = 9, noChange = false, countedByHand = true))
    assertEquals(3, replaced.trials.size)
    assertEquals(9, replaced.trials[1].breaths)
    assertTrue(replaced.trials[1].countedByHand)
    assertNull(replaced.redoIndex)
  }

  @Test
  fun stagesRequireThreeTrialsBeforeMeasureCanComplete() {
    var p = JourneyProgress()
    p = JourneyEngine.open(spec, p, StageKind.LEARN)
    p = p.copy(direction = 2)
    p = JourneyEngine.withGuess(spec, p, 8.0)
    p = JourneyEngine.complete(spec, p, StageKind.PREDICT)
    p = JourneyEngine.complete(spec, p, StageKind.SETUP)
    assertEquals(p, JourneyEngine.complete(spec, p, StageKind.MEASURE))
    p = JourneyEngine.withChemistryTrial(spec, p, Trial(inputLabel = "Plain air (hand pump)", breaths = 12, noChange = true))
    p = JourneyEngine.withChemistryTrial(spec, p, Trial(inputLabel = "Normal breath at rest", breaths = 8, noChange = false))
    p = JourneyEngine.withChemistryTrial(spec, p, Trial(inputLabel = "Breath after 20 jumps", breaths = 5, noChange = false))
    p = JourneyEngine.complete(spec, p, StageKind.MEASURE)
    assertEquals(StageKind.GHOST, JourneyEngine.state(spec, p, today).current)
  }
}
