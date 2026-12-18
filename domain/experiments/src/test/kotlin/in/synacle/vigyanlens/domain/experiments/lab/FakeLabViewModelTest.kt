package `in`.synacle.vigyanlens.domain.experiments.lab

import `in`.synacle.vigyanlens.core.testing.FakeLabViewModel
import `in`.synacle.vigyanlens.core.testing.FakeSwing
import `in`.synacle.vigyanlens.domain.experiments.api.PhaseKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FakeLabViewModelTest {
  @After
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun playsThePendulumEndToEndWithNoSensors() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val lab = FakeLabViewModel()
    lab.start("phys-pendulum")
    assertEquals(PhaseKind.HOOK, lab.state.value.phase)
    lab.next()
    assertFalse(lab.state.value.nextEnabled) // PREDICT needs an answer
    lab.answerPrediction(1); lab.next()
    assertFalse(lab.state.value.nextEnabled) // SETUP needs the length
    lab.setLength(1.0); lab.next()
    assertEquals(PhaseKind.MEASURE, lab.state.value.phase)
    assertTrue(lab.state.value.measuring)
    advanceTimeBy(1_000); runCurrent()
    assertFalse(lab.state.value.nextEnabled) // swing checks not passed yet
    advanceTimeBy(9_000); runCurrent()
    assertTrue(lab.state.value.checks.all { it.passed })
    assertTrue(lab.state.value.nextEnabled)
    val g = lab.live.value.graph!!
    assertTrue(g.values.size > 50)
    assertEquals(0f, g.timesS.last())
    lab.next()
    assertEquals(PhaseKind.VISUALIZE, lab.state.value.phase)
    assertEquals(4, lab.state.value.results.size)
    lab.next() // ANALYZE: pre-written first, AI line swapped in later
    assertNull(lab.state.value.aiLine)
    assertTrue(lab.state.value.prewrittenLine.contains("2.01 s"))
    advanceTimeBy(3_100); runCurrent()
    assertNotNull(lab.state.value.aiLine)
    assertEquals(lab.state.value.aiLine, lab.state.value.tutorLine)
    lab.next(); lab.next(); lab.next() // COMPARE, APPLY (second swing), QUIZ
    assertEquals(PhaseKind.APPLY, lab.state.value.phase)
    advanceTimeBy(10_000); runCurrent()
    lab.next()
    val s = lab.state.value
    assertEquals(PhaseKind.QUIZ_RECORD, s.phase)
    s.quiz!!.questions.forEach { lab.answerQuiz(it.index, it.index.let { i -> if (i == 1) 0 else 1 }) }
    assertEquals(4, lab.state.value.quiz!!.score)
    lab.finish()
    assertTrue(lab.state.value.finished)
    assertNotNull(lab.state.value.labRecordPath)
    lab.stop()
  }

  @Test
  fun aFailingCheckShowsItsFixUntilRetry() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val lab = FakeLabViewModel(initialPhase = PhaseKind.MEASURE, swing = FakeSwing.TOO_WIDE)
    lab.start("phys-pendulum")
    advanceTimeBy(9_000); runCurrent()
    val c = lab.state.value.checks.first { it.id == "maxAmplitude" }
    assertFalse(c.passed)
    assertTrue(c.fix.contains("too wide"))
    lab.retry()
    advanceTimeBy(9_000); runCurrent()
    assertTrue(lab.state.value.checks.all { it.passed })
    lab.stop()
  }

  @Test
  fun canOpenDirectlyAtAnyPhaseForScreenshots() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    for (phase in PhaseKind.entries) {
      val lab = FakeLabViewModel(initialPhase = phase)
      lab.start("phys-pendulum")
      assertEquals(phase, lab.state.value.phase)
      assertTrue(lab.state.value.prewrittenLine.isNotBlank())
      lab.stop()
    }
    val analyze = FakeLabViewModel(initialPhase = PhaseKind.ANALYZE)
    analyze.start("phys-pendulum")
    assertEquals(4, analyze.state.value.results.size)
    assertNull(analyze.state.value.predictionCorrect) // the verdict is shown from COMPARE on
    val compare = FakeLabViewModel(initialPhase = PhaseKind.COMPARE)
    compare.start("phys-pendulum")
    assertEquals(true, compare.state.value.predictionCorrect)
    compare.stop(); analyze.stop()
    val quiz = FakeLabViewModel(initialPhase = PhaseKind.QUIZ_RECORD)
    quiz.start("phys-pendulum")
    assertEquals(4, quiz.state.value.quiz!!.questions.size)
    assertTrue(quiz.state.value.isLastPhase)
  }

  @Test
  fun askStreamsAnAnswerAndInputIsValidated() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val lab = FakeLabViewModel(initialPhase = PhaseKind.SETUP)
    lab.start("phys-pendulum")
    lab.setLength(50.0)
    assertNotNull(lab.state.value.error)
    lab.dismissError()
    assertNull(lab.state.value.error)
    lab.ask("Why?")
    runCurrent()
    assertTrue(lab.state.value.aiStreaming)
    advanceTimeBy(3_000); runCurrent()
    assertFalse(lab.state.value.aiStreaming)
    assertEquals("Why?", lab.state.value.askedQuestion)
    assertTrue(lab.state.value.aiLine!!.endsWith("takes more time."))
    lab.toggleMute()
    assertTrue(lab.state.value.speechMuted)
    assertTrue(lab.actions.containsAll(listOf("start(phys-pendulum)", "setLength(50.0)", "ask(Why?)", "toggleMute")))
  }
}
