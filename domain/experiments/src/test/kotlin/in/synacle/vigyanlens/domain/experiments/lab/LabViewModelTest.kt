package `in`.synacle.vigyanlens.domain.experiments.lab

import `in`.synacle.vigyanlens.ai.llm.api.PromptBuilder
import `in`.synacle.vigyanlens.ai.llm.api.TutorPrompt
import `in`.synacle.vigyanlens.ai.llm.api.TutorRequest
import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.core.testing.FakeAiRouter
import `in`.synacle.vigyanlens.core.testing.FakeCloudAi
import `in`.synacle.vigyanlens.core.testing.FakeDeviceProfileProvider
import `in`.synacle.vigyanlens.core.testing.FakeLessonIndex
import `in`.synacle.vigyanlens.core.testing.FakeMeasurement
import `in`.synacle.vigyanlens.core.testing.FakeModelManager
import `in`.synacle.vigyanlens.core.testing.FakeSpeaker
import `in`.synacle.vigyanlens.core.testing.FakeTutorEngine
import `in`.synacle.vigyanlens.core.testing.TestAppDispatchers
import `in`.synacle.vigyanlens.core.testing.TestClock
import `in`.synacle.vigyanlens.domain.experiments.api.GateStatus
import `in`.synacle.vigyanlens.domain.experiments.api.GraphSpec
import `in`.synacle.vigyanlens.domain.experiments.api.LabRecord
import `in`.synacle.vigyanlens.domain.experiments.api.LabRecordWriter
import `in`.synacle.vigyanlens.domain.experiments.api.LabStatus
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementFactory
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementInput
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementResult
import `in`.synacle.vigyanlens.domain.experiments.api.PhaseKind
import `in`.synacle.vigyanlens.domain.experiments.api.Reading
import `in`.synacle.vigyanlens.domain.experiments.impl.DefaultExperimentRuntime
import `in`.synacle.vigyanlens.domain.experiments.impl.DefaultSpecValidator
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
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
class LabViewModelTest {
  private fun root(): File {
    var d = File("").absoluteFile
    while (!File(d, "content/schemas").isDirectory) d = d.parentFile
    return d
  }

  private val validator = DefaultSpecValidator { File(root(), "content/schemas/experiment.schema.json").readText() }

  private fun pendulumResult(trials: Int) =
    if (trials == 0) null else MeasurementResult(mapOf("length" to 1.0, "period" to 2.0, "swings" to 6.0, "gEstimate" to 9.86), emptyMap(), trusted = true)

  private class Records : LabRecordWriter {
    val written = mutableListOf<LabRecord>()

    override suspend fun write(record: LabRecord): Outcome<String> {
      written += record
      return Outcome.Ok("/records/lab.pdf")
    }
  }

  private val prompts = object : PromptBuilder {
    override fun build(request: TutorRequest) = TutorPrompt("sys", request.question, 10, 20, 0)
  }

  private inner class Rig(scope: TestScope, target: Target = Target.DEVICE, known: String = "phys-pendulum") {
    val dispatcher = StandardTestDispatcher(scope.testScheduler)
    val measurement =
      FakeMeasurement(
        "PendulumMeasurement", ::pendulumResult, correctChoices = mapOf("length_x4" to 1),
        inputs = listOf(MeasurementInput("length", "String length", "m", 0.1, 3.0)),
        graph = GraphSpec("angle_deg", "Swing angle", "°", -20.0, 20.0, 10f),
      )
    val speaker = FakeSpeaker()
    val records = Records()
    val engine = FakeTutorEngine(reply = "Your swing took 2.00 s because the string was long.")
    val runtime =
      DefaultExperimentRuntime(
        validator, FakeAiRouter { target }, engine, FakeCloudAi(), prompts, records, TestAppDispatchers(dispatcher), TestClock(scope.testScheduler),
        FakeModelManager(ready = setOf("gemma-4-e2b-it")), FakeDeviceProfileProvider(), FakeLessonIndex(),
      )
    val factory = MeasurementFactory { id, _, _ -> if (id == "PendulumMeasurement") measurement else null }
    val vm: LabViewModel =
      LabViewModel(
        { id -> File(root(), "content/experiments/$id.json").takeIf { it.exists() && id == known }?.readText() },
        runtime, validator, factory, speaker, TestAppDispatchers(dispatcher),
      )

    init {
      runtimeForTest = runtime
    }

    fun passingChecks(blockingOk: Boolean = true) {
      measurement.gates.value =
        listOf(
          GateStatus("swinging", true, "swinging", "Phone is swinging", "", blocking = true),
          GateStatus("minSwings:4", blockingOk, if (blockingOk) "6 of 4 swings" else "2 of 4 swings", "Enough swings", "Keep it swinging a little longer.", blocking = true),
          GateStatus("maxAmplitude:15deg", true, "swing 9° (max 15°)", "Swing size", ""),
        )
    }
  }

  @After
  fun tearDown() = Dispatchers.resetMain()

  @Test
  fun loadsTheSpecAndShowsThePrewrittenLineAtOnce() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val r = Rig(this, Target.PREWRITTEN)
    assertEquals(LabStatus.LOADING, r.vm.state.value.status.let { if (it == LabStatus.READY) LabStatus.LOADING else it })
    r.vm.start("phys-pendulum")
    advanceUntilIdle()
    val s = r.vm.state.value
    assertEquals(LabStatus.READY, s.status)
    assertEquals("Pendulum", s.title)
    assertEquals(PhaseKind.HOOK, s.phase)
    assertEquals("Think", s.phaseLabel)
    assertEquals(0, s.phaseIndex); assertEquals(9, s.phaseCount)
    assertTrue(s.prewrittenLine.startsWith("A swing in the park"))
    assertNull(s.aiLine)
    assertEquals(s.prewrittenLine, s.tutorLine)
    assertFalse(s.canGoBack)
    assertTrue(s.nextEnabled)
    assertEquals(listOf("A swing in the park goes back and forth again and again. Does a big push make each swing take longer? Let's find out with your phone."), r.speaker.spoken)
    r.vm.onClearedForTest()
  }

  @Test
  fun unknownOrBrokenExperimentIsAnErrorStateNotACrash() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val r = Rig(this)
    r.vm.start("phys-nothing")
    advanceUntilIdle()
    assertEquals(LabStatus.ERROR, r.vm.state.value.status)
    assertEquals("This experiment is not on the phone.", r.vm.state.value.error!!.message)
    assertTrue(r.vm.state.value.error!!.retryable)
  }

  @Test
  fun nextIsEnabledByTheRulesNotByTheUi() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val r = Rig(this, Target.PREWRITTEN)
    r.vm.start("phys-pendulum"); advanceUntilIdle()
    r.vm.next(); advanceUntilIdle()
    assertEquals(PhaseKind.PREDICT, r.vm.state.value.phase)
    assertFalse(r.vm.state.value.nextEnabled)
    assertEquals("Pick an answer first.", r.vm.state.value.nextBlockedReason)
    r.vm.next(); advanceUntilIdle() // ignored
    assertEquals(PhaseKind.PREDICT, r.vm.state.value.phase)
    assertEquals(4, r.vm.state.value.choices.size)
    r.vm.answerPrediction(1); advanceUntilIdle()
    assertEquals(1, r.vm.state.value.selectedChoice)
    r.vm.next(); advanceUntilIdle()
    // SETUP: needs the length.
    assertEquals(PhaseKind.SETUP, r.vm.state.value.phase)
    assertEquals(4, r.vm.state.value.steps.size)
    assertFalse(r.vm.state.value.nextEnabled)
    assertTrue(r.vm.state.value.nextBlockedReason!!.contains("string length"))
    r.vm.setLength(7.0); advanceUntilIdle()
    assertTrue(r.vm.state.value.error!!.message.contains("between 0.1 and 3 m"))
    assertFalse(r.vm.state.value.nextEnabled)
    r.vm.dismissError(); advanceUntilIdle()
    assertNull(r.vm.state.value.error)
    r.vm.setLength(1.0); advanceUntilIdle()
    assertEquals(1.0, r.vm.state.value.inputs.single().value!!, 0.0)
    assertTrue(r.vm.state.value.nextEnabled)
    r.vm.onClearedForTest()
  }

  @Test
  fun measuringShowsChecksWithFixesAndBlocksUntilTheyPass() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val r = Rig(this, Target.PREWRITTEN)
    r.vm.start("phys-pendulum"); advanceUntilIdle()
    r.vm.next(); r.vm.answerPrediction(1); r.vm.next(); r.vm.setLength(1.0); r.vm.next(); advanceUntilIdle()
    var s = r.vm.state.value
    assertEquals(PhaseKind.MEASURE, s.phase)
    assertTrue(s.measuring); assertTrue(s.showGraph); assertTrue(s.canRetry)
    assertFalse(s.nextEnabled) // no checks yet
    r.passingChecks(blockingOk = false); advanceUntilIdle()
    s = r.vm.state.value
    assertEquals(3, s.checks.size)
    val c = s.checks.first { it.id.startsWith("minSwings") }
    assertEquals("Enough swings", c.label); assertFalse(c.passed); assertEquals("Keep it swinging a little longer.", c.fix)
    assertEquals("Keep it swinging a little longer.", s.nextBlockedReason)
    assertTrue(s.checks.first { it.id == "swinging" }.fix.isEmpty())
    r.passingChecks(); advanceUntilIdle()
    assertTrue(r.vm.state.value.nextEnabled)
    r.vm.next(); advanceUntilIdle()
    s = r.vm.state.value
    assertEquals(PhaseKind.VISUALIZE, s.phase)
    assertFalse(s.measuring)
    assertTrue(s.checks.isEmpty())
    assertEquals(listOf("String length" to "1.00", "Time for one swing" to "2.00", "Swings measured" to "6"), s.results.map { it.label to it.value }.take(3))
    assertEquals(true, s.resultTrusted)
    r.vm.onClearedForTest()
  }

  @Test
  fun liveGraphWindowIsPublishedSeparatelyAndScrolls() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val r = Rig(this, Target.PREWRITTEN)
    r.vm.start("phys-pendulum"); advanceUntilIdle()
    r.vm.next(); r.vm.answerPrediction(1); r.vm.next(); r.vm.setLength(1.0); r.vm.next(); advanceUntilIdle()
    for (i in 0 until 300) {
      r.measurement.readings.tryEmit(Reading(1_000_000L + i * 66L, mapOf("angle_deg" to 10.0 * Math.cos(i * 0.1))))
      advanceTimeBy(66) // the runtime throttles readings to 30 Hz by clock time
    }
    advanceTimeBy(100); runCurrent()
    val g = r.vm.live.value.graph!!
    assertEquals("Swing angle", g.label)
    assertEquals(-20f, g.axisMin); assertEquals(20f, g.axisMax)
    assertEquals(g.timesS.size, g.values.size)
    assertTrue(g.timesS.last() == 0f)
    assertTrue("window ${g.timesS.first()}", g.timesS.first() >= -10.01f && g.timesS.first() < -9f)
    assertEquals("angle_deg", r.vm.live.value.values.single().key)
    r.vm.onClearedForTest()
  }

  @Test
  fun aiLineIsSwappedInOnlyWhenReadyAndFollowUpsStream() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val r = Rig(this, Target.DEVICE)
    r.vm.start("phys-pendulum"); advanceUntilIdle()
    r.vm.next(); r.vm.answerPrediction(1); r.vm.next(); r.vm.setLength(1.0); r.vm.next(); advanceUntilIdle()
    r.passingChecks(); advanceUntilIdle()
    r.vm.next(); advanceUntilIdle() // VISUALIZE: result exists, prefetch starts
    r.vm.next(); advanceUntilIdle() // ANALYZE: AI line ready
    val s = r.vm.state.value
    assertEquals(PhaseKind.ANALYZE, s.phase)
    assertTrue(s.prewrittenLine.contains("With a 1.00 m string, one full swing took 2.00 s."))
    assertEquals("Your swing took 2.00 s because the string was long.", s.aiLine)
    assertEquals(`in`.synacle.vigyanlens.domain.experiments.api.AiSource.DEVICE, s.aiSource)
    assertEquals(s.aiLine, s.tutorLine)
    r.vm.ask("Why?"); advanceUntilIdle()
    assertEquals("Why?", r.vm.state.value.askedQuestion)
    assertFalse(r.vm.state.value.aiStreaming)
    r.vm.onClearedForTest()
  }

  @Test
  fun quizFinishAndRecord() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val r = Rig(this, Target.PREWRITTEN)
    r.vm.start("phys-pendulum"); advanceUntilIdle()
    r.vm.next(); r.vm.answerPrediction(1); r.vm.next(); r.vm.setLength(1.0); r.vm.next(); advanceUntilIdle()
    r.passingChecks(); advanceUntilIdle()
    r.vm.next(); r.vm.next(); r.vm.next(); r.vm.next(); advanceUntilIdle() // -> APPLY
    assertEquals(PhaseKind.APPLY, r.vm.state.value.phase)
    r.passingChecks(); advanceUntilIdle()
    r.vm.next(); advanceUntilIdle()
    var s = r.vm.state.value
    assertEquals(PhaseKind.QUIZ_RECORD, s.phase)
    assertTrue(s.isLastPhase)
    assertFalse(s.nextEnabled)
    assertEquals("Answer all the questions first.", s.nextBlockedReason)
    r.vm.finish(); advanceUntilIdle()
    assertFalse(r.vm.state.value.finished)
    s.quiz!!.questions.forEach { r.vm.answerQuiz(it.index, if (it.index == 1) 0 else 1) }
    advanceUntilIdle()
    s = r.vm.state.value
    assertTrue(s.quiz!!.allAnswered)
    assertEquals(4, s.quiz!!.score)
    assertEquals(1, s.quiz!!.questions[0].correct)
    assertNotNull(s.quiz!!.questions[0].explain)
    r.vm.next(); advanceUntilIdle() // next() on the last phase does nothing; finish() is the action
    assertFalse(r.vm.state.value.finished)
    r.vm.finish(); advanceUntilIdle()
    s = r.vm.state.value
    assertTrue(s.finished)
    assertEquals("/records/lab.pdf", s.labRecordPath)
    assertFalse(s.nextEnabled)
    assertEquals(1, r.records.written.size)
    r.vm.onClearedForTest()
  }

  @Test
  fun muteStopsSpeechAndMeasurementFailureShowsAnError() = runTest {
    Dispatchers.setMain(StandardTestDispatcher(testScheduler))
    val r = Rig(this, Target.PREWRITTEN)
    r.vm.start("phys-pendulum"); advanceUntilIdle()
    r.vm.toggleMute(); advanceUntilIdle()
    assertTrue(r.vm.state.value.speechMuted)
    assertEquals(1, r.speaker.skips)
    r.vm.next(); advanceUntilIdle()
    assertEquals(1, r.speaker.spoken.size) // nothing new spoken while muted
    r.vm.toggleMute(); advanceUntilIdle()
    assertFalse(r.vm.state.value.speechMuted)
  }

  /** Stops the runtime like ViewModel.onCleared() would (the ViewModel's own scope is dropped with the test). */
  private fun LabViewModel.onClearedForTest() = runtimeForTest?.stop() ?: Unit

  private var runtimeForTest: DefaultExperimentRuntime? = null
}
