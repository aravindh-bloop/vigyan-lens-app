package `in`.synacle.vigyanlens.domain.experiments.journey

import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.GuessVerdict
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidation
import `in`.synacle.vigyanlens.domain.experiments.api.StageKind
import `in`.synacle.vigyanlens.domain.experiments.api.StageStatus
import `in`.synacle.vigyanlens.domain.experiments.impl.DefaultSpecValidator
import java.io.File
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyEngineTest {
  private val spec: ExperimentSpec =
    (DefaultSpecValidator { File("../../content/schemas/experiment.schema.json").readText() }.validate(File("../../content/experiments/phys-pendulum.json").readText()) as SpecValidation.Valid).spec

  private val today = LocalDate.of(2026, 12, 19)
  private fun real(l: Double) = 2 * PI * sqrt(l / 9.8)
  private fun trial(l: Double, t: Double = real(l), u: Double = 0.02) = Trial(l, t, 6, u)
  private val good = listOf(trial(0.30), trial(0.20), trial(0.60))

  private fun withAll(p: JourneyProgress = JourneyProgress()) = good.fold(p) { acc, t -> JourneyEngine.withTrial(spec, acc, t) }

  // ---- the fit ----

  @Test
  fun realPeriodsGiveGNearNineEightAndNoWarning() {
    val fit = LengthSweep.fit(good)!!
    assertEquals(9.8, fit.g, 0.05)
    assertTrue(fit.rSquared > 0.999)
    assertNull(fit.warning)
    assertTrue(fit.trusted)
  }

  @Test
  fun nearlyEqualPeriodsForDifferentLengthsAreFlaggedNotPrinted() {
    // The reference app printed r2 = 0.000 and g = 7.02 for this data without a word.
    val bad = listOf(trial(0.20, 1.452), trial(0.30, 1.475), trial(0.60, 1.487))
    val fit = LengthSweep.fit(bad)!!
    assertTrue(fit.warning!!.contains("almost the same"))
    assertFalse(fit.trusted)
    assertTrue(fit.rSquared < 0.2)
  }

  @Test
  fun fitNeedsTwoDifferentTrialsAndIgnoresNonsense() {
    assertNull(LengthSweep.fit(emptyList()))
    assertNull(LengthSweep.fit(listOf(trial(0.3))))
    assertNull(JourneyEngine.withTrial(spec, JourneyProgress(), Trial(0.3, 0.0, 5, 0.0)).trials.firstOrNull())
    assertEquals(3, withAll(JourneyProgress()).trials.size)
    assertEquals(3, JourneyEngine.withTrial(spec, withAll(), trial(0.5)).trials.size) // a fourth trial is ignored
  }

  @Test
  fun guessVerdictIsDecidedInCode() {
    assertEquals(GuessVerdict.CLOSE, PeriodGuess.verdict(1.2, 1.1, 15.0))
    assertEquals(GuessVerdict.TOO_HIGH, PeriodGuess.verdict(2.0, 1.1, 15.0))
    assertEquals(GuessVerdict.TOO_LOW, PeriodGuess.verdict(0.4, 1.1, 15.0))
  }

  @Test
  fun measuringATrialAgainReplacesThatTrialAndKeepsTheOrder() {
    val all = withAll()
    val redo = JourneyEngine.withRedo(all, 1) // the second trial, 20 cm
    val ui = JourneyEngine.state(spec, redo, today)
    assertEquals(2, ui.redoTrialNo)
    assertEquals(20, ui.nextTrialLengthCm)
    val done = JourneyEngine.withTrial(spec, redo, trial(0.20, 1.0))
    assertEquals(3, done.trials.size)
    assertEquals(1.0, done.trials[1].periodS, 1e-9)
    assertEquals(0.20, done.trials[1].lengthM, 1e-9)
    assertNull(done.redoIndex)
    assertEquals(all, JourneyEngine.withRedo(all, 7)) // no such trial: nothing changes
    assertNull(JourneyEngine.withRedo(redo, null).redoIndex)
    assertEquals(0.60, JourneyEngine.withTrial(spec, JourneyEngine.withRedo(all, 2), trial(0.60, 2.0)).trials[2].lengthM, 1e-9)
  }

  // ---- the hub ----

  @Test
  fun hubShowsTenStagesInOrderWithTheChapterHeader() {
    val s = JourneyEngine.state(spec, JourneyProgress(), today)
    assertEquals(StageKind.entries, s.stages.map { it.kind })
    assertEquals(listOf("Learn from the textbook", "Predict", "Set up, with AR"), s.stages.take(3).map { it.title })
    assertEquals(StageStatus.CURRENT, s.stages[0].status)
    assertTrue(s.stages.drop(1).all { it.status == StageStatus.LOCKED })
    assertEquals("Motion and time", s.chapter)
    assertEquals(listOf("15 min", "Motion sensor", "AR"), s.chips)
    assertEquals("Continue: Learn from the textbook", s.continueLabel)
    assertEquals(0f, s.progress, 0f)
    assertNotNull(s.lesson)
    assertEquals(listOf(30, 20, 60), s.trialLengthsCm)
    assertEquals(30, s.nextTrialLengthCm)
  }

  @Test
  fun stagesUnlockOneAfterAnotherAndNeedTheirRequirements() {
    var p = JourneyProgress()
    assertEquals(p, JourneyEngine.open(spec, p, StageKind.PREDICT)) // locked
    p = JourneyEngine.open(spec, p, StageKind.LEARN)
    assertTrue(StageKind.LEARN.name in p.done)
    // predict needs both guesses
    assertEquals(p, JourneyEngine.complete(spec, p, StageKind.PREDICT))
    p = p.copy(direction = 1)
    p = JourneyEngine.withGuess(spec, p, 99.0) // out of range: ignored
    assertNull(p.guessS)
    p = JourneyEngine.withGuess(spec, p, 1.3)
    p = JourneyEngine.complete(spec, p, StageKind.PREDICT)
    p = JourneyEngine.complete(spec, p, StageKind.SETUP)
    // measure needs 3 trials
    assertFalse(JourneyEngine.canComplete(spec, p, StageKind.MEASURE))
    p = withAll(p)
    p = JourneyEngine.complete(spec, p, StageKind.MEASURE)
    val s = JourneyEngine.state(spec, p, today)
    assertEquals(StageKind.GHOST, s.current)
    assertEquals(0.4f, s.progress, 1e-6f)
    assertEquals(listOf(StageStatus.DONE, StageStatus.DONE, StageStatus.DONE, StageStatus.DONE, StageStatus.CURRENT, StageStatus.LOCKED), s.stages.take(6).map { it.status })
    assertEquals("Continue: See your prediction", s.continueLabel)
    // the ghost needs a tick, then discover ticks itself on opening
    p = JourneyEngine.complete(spec, p, StageKind.GHOST)
    p = JourneyEngine.open(spec, p, StageKind.DISCOVER)
    assertTrue(StageKind.DISCOVER.name in p.done)
  }

  @Test
  fun predictionIsJudgedAfterTheGuessAndHidesTheAnswerBefore() {
    val before = JourneyEngine.state(spec, JourneyProgress(), today).prediction
    assertNull(before.expectedS)
    assertNull(before.direction!!.correct)
    assertNull(before.direction!!.explain)
    val after = JourneyEngine.state(spec, JourneyProgress(direction = 1, guessS = 1.2), today).prediction
    assertEquals(true, after.direction!!.correct)
    assertEquals(GuessVerdict.CLOSE, after.periodVerdict)
    assertEquals("1.10", after.expectedS)
    // 1.3 s is 18% above the formula's 1.10 s: outside the 15% tolerance, so it is judged too high (as the reference app's record shows)
    assertEquals(GuessVerdict.TOO_HIGH, JourneyEngine.state(spec, JourneyProgress(direction = 1, guessS = 1.3), today).prediction.periodVerdict)
    val wrong = JourneyEngine.state(spec, JourneyProgress(direction = 0, guessS = 3.0), today).prediction
    assertEquals(false, wrong.direction!!.correct)
    assertEquals(GuessVerdict.TOO_HIGH, wrong.periodVerdict)
  }

  // ---- the lab record ----

  @Test
  fun recordUsesTheRealDateAndTheStudentsOwnNumbers() {
    val p = withAll(JourneyProgress(direction = 1, guessS = 1.3))
    val r = JourneyEngine.state(spec, p, LocalDate.of(2026, 12, 24)).record!!
    assertEquals("24 December 2026", r.date) // never a fixed date
    assertEquals(3, r.observations.size)
    assertEquals(listOf("30", "20", "60"), r.observations.map { it.lengthCm })
    assertEquals("0.548", r.observations[0].sqrtLength)
    assertEquals("1.099 ± 0.020", r.observations[0].period)
    assertEquals("1.209", r.observations[0].periodSquared)
    assertTrue(r.predictionLine!!.contains("\"Slower\"") && r.predictionLine!!.contains("≈ 1.3 s") && r.predictionLine!!.contains("formula: 1.10 s"))
    assertTrue(r.calculation[0], r.calculation[0].startsWith("Slope of the T–√L line: k = 2.007 s/√m (r² = 1.000)"))
    assertTrue(r.calculation[1], r.calculation[1].startsWith("g = 4π² / k² = 39.48 / 4.028 = 9.80 m/s²"))
    assertTrue(r.calculation[2], r.calculation[2].contains("= 0.0%"))
    assertTrue(r.result!!.contains("9.80 m/s²") && !r.result!!.contains("Note:"))
    assertEquals(3, r.graph.size)
    assertTrue(r.plainText.contains("Date: 24 December 2026") && r.plainText.contains("OBSERVATIONS") && r.plainText.contains("PRECAUTIONS AND SOURCES OF ERROR"))
  }

  @Test
  fun aBadSetOfTrialsPutsTheWarningInTheResult() {
    var p = JourneyProgress(direction = 1, guessS = 1.3)
    listOf(trial(0.20, 1.452, 0.028), trial(0.30, 1.475, 0.043), trial(0.60, 1.487, 0.068)).forEach { p = JourneyEngine.withTrial(spec, p, it) }
    val s = JourneyEngine.state(spec, p, today)
    assertFalse(s.fit!!.trusted)
    assertTrue(s.record!!.result!!.contains("Note: The periods are almost the same"))
    assertEquals("1.452 ± 0.028", s.record!!.observations[0].period)
  }

  @Test
  fun recordBeforeTheTrialsHasNoCalculationOrResult() {
    val r = JourneyEngine.state(spec, JourneyProgress(), today).record!!
    assertTrue(r.observations.isEmpty() && r.calculation.isEmpty() && r.result == null)
    assertTrue(r.procedure.size >= 4)
  }
}
