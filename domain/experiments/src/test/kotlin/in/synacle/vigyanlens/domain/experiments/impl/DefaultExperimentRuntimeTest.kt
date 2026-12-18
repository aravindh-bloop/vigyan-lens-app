package `in`.synacle.vigyanlens.domain.experiments.impl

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
import `in`.synacle.vigyanlens.core.testing.FakeTutorEngine
import `in`.synacle.vigyanlens.core.testing.TestAppDispatchers
import `in`.synacle.vigyanlens.core.testing.TestClock
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.LabRecord
import `in`.synacle.vigyanlens.domain.experiments.api.LabRecordWriter
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementResult
import `in`.synacle.vigyanlens.domain.experiments.api.PhaseKind
import `in`.synacle.vigyanlens.domain.experiments.api.SceneKeys
import `in`.synacle.vigyanlens.domain.experiments.api.StudentAction
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultExperimentRuntimeTest {
  private fun root(): File {
    var d = File("").absoluteFile
    while (!File(d, "content/schemas").isDirectory) d = d.parentFile
    return d
  }

  private val specJson = File(root(), "content/experiments/phys-pendulum.json").readText()
  private val spec = Json.decodeFromString(ExperimentSpec.serializer(), specJson)
  private val validator = DefaultSpecValidator { File(root(), "content/schemas/experiment.schema.json").readText() }

  /** Long string 2.0 m -> 2.84 s; short 0.5 m -> 1.42 s (T = 2 pi sqrt(L/g)). */
  private fun pendulumResult(trials: Int): MeasurementResult? =
    when {
      trials == 0 -> null
      trials == 1 -> MeasurementResult(mapOf("length" to 2.0, "period" to 2.8371, "swings" to 8.0, "gEstimate" to 9.81), emptyMap(), trusted = true)
      else -> MeasurementResult(mapOf("length" to 2.0, "period" to 2.8371, "swings" to 8.0, "shortLength" to 0.5, "shortPeriod" to 1.4186, "periodRatio" to 2.0, "gEstimate" to 9.81), emptyMap(), trusted = true)
    }

  private class Records : LabRecordWriter {
    val written = mutableListOf<LabRecord>()

    override suspend fun write(record: LabRecord): Outcome<String> {
      written += record
      return Outcome.Ok("/records/x.pdf")
    }
  }

  private val prompts =
    object : PromptBuilder {
      override fun build(request: TutorRequest) = TutorPrompt("sys", request.measured.joinToString { "${it.label}=${it.value}" } + " | " + request.question, 10, 20, 0)
    }

  private inner class Rig(scope: TestScope, target: Target = Target.DEVICE) {
    val dispatcher = StandardTestDispatcher(scope.testScheduler)
    val engine = FakeTutorEngine(reply = "Your swing took longer because the string was long.")
    val router = FakeAiRouter { target }
    val cloud = FakeCloudAi()
    val records = Records()
    val lessons = FakeLessonIndex(listOf(`in`.synacle.vigyanlens.ai.rag.api.LessonChunk("c1", "phys-pendulum/analyze", "Pendulum: longer strings swing slower.")))
    val measurement = FakeMeasurement("PendulumMeasurement", ::pendulumResult, correctChoices = mapOf("length_x4" to 1))
    val runtime =
      DefaultExperimentRuntime(
        validator, router, engine, cloud, prompts, records, TestAppDispatchers(dispatcher), TestClock(scope.testScheduler),
        FakeModelManager(ready = setOf("gemma-4-e2b-it")), FakeDeviceProfileProvider(), lessons,
      )

    fun next(times: Int = 1) = repeat(times) { runtime.onAction(StudentAction.Next) }
  }

  @Test
  fun invalidSpecIsRejectedAsAValue() = runTest {
    val r = Rig(this)
    val bad = spec.copy(phases = spec.phases.reversed())
    assertFalse(r.runtime.start(bad, r.measurement).isOk)
    assertFalse(r.runtime.start(spec, null).isOk) // spec needs PendulumMeasurement
  }

  @Test
  fun playsAllNinePhasesShowingThePrewrittenLineInstantly() = runTest {
    val r = Rig(this, Target.PREWRITTEN)
    assertTrue(r.runtime.start(spec, r.measurement).isOk)
    val seen = mutableListOf<PhaseKind>()
    for (i in 0 until 9) {
      val st = r.runtime.state.value
      seen += st.phase
      assertEquals(Target.PREWRITTEN, st.tutor!!.source)
      assertTrue("phase $i has text", st.tutor!!.text.isNotBlank())
      assertEquals(st.phase.name.lowercase(), r.runtime.scene.value.string(SceneKeys.PHASE))
      if (i < 8) r.next()
      runCurrent()
    }
    assertEquals(PhaseKind.entries, seen)
    r.runtime.stop()
  }

  @Test
  fun sensorsRunOnlyInPhasesThatMeasure() = runTest {
    val r = Rig(this, Target.PREWRITTEN)
    r.runtime.start(spec, r.measurement)
    r.next(3) // -> MEASURE
    runCurrent()
    assertTrue(r.measurement.running)
    assertTrue(r.runtime.scene.value.bool(SceneKeys.MEASURING))
    r.next() // -> VISUALIZE
    assertFalse(r.measurement.running)
    assertFalse(r.runtime.scene.value.bool(SceneKeys.MEASURING))
    r.next(3) // -> APPLY (second trial)
    runCurrent()
    assertTrue(r.measurement.running)
    assertEquals(2, r.measurement.trials)
    r.next()
    assertFalse(r.measurement.running)
    r.runtime.stop()
  }

  @Test
  fun placeholdersAreFilledWithCodeFormattedNumbersAndUnknownOnesAreLeftOut() = runTest {
    val r = Rig(this, Target.PREWRITTEN)
    r.runtime.start(spec, r.measurement)
    // Before any result, the analyze sentence with {length}/{period} is left out entirely.
    assertFalse(r.runtime.prewritten(5).contains("{"))
    assertFalse(r.runtime.prewritten(5).contains("?"))
    r.next(3)
    runCurrent()
    r.next(2) // -> ANALYZE, after MEASURE captured the result
    val text = r.runtime.state.value.tutor!!.text
    assertTrue(text, text.contains("With a 2.00 m string, one full swing took 2.84 s."))
    assertTrue(text, text.contains("timed 8 swings"))
    r.runtime.stop()
  }

  @Test
  fun predictionIsJudgedInCodeAndPicksTheMatchingExplanation() = runTest {
    for ((choice, key) in listOf(1 to "correct", 2 to "incorrect")) {
      val r = Rig(this, Target.PREWRITTEN)
      r.runtime.start(spec, r.measurement)
      r.next() // PREDICT
      r.runtime.onAction(StudentAction.Predict(choice))
      r.next(2)
      runCurrent()
      r.next(3) // -> COMPARE
      assertEquals(choice == 1, r.runtime.state.value.predictionCorrect)
      assertTrue(r.runtime.state.value.tutor!!.text.contains(spec.phases[6].explanations.getValue(key).substring(0, 20)))
      r.runtime.stop()
    }
  }

  @Test
  fun personalisedLineIsPrefetchedAndSwappedInWithoutEverBlocking() = runTest {
    val r = Rig(this, Target.DEVICE)
    r.runtime.start(spec, r.measurement)
    advanceUntilIdle() // preload on HOOK
    assertEquals(1, r.engine.loadCount)
    assertEquals(listOf("lab:phys-pendulum"), r.engine.holds)
    r.runtime.onAction(StudentAction.Next)
    r.runtime.onAction(StudentAction.Predict(1))
    r.next(2) // MEASURE
    runCurrent()
    r.next() // VISUALIZE: result exists -> prefetch starts for ANALYZE, COMPARE, APPLY
    advanceUntilIdle()
    r.next() // ANALYZE: personalised line ready, shown at once
    val st = r.runtime.state.value
    assertEquals(Target.DEVICE, st.tutor!!.source)
    assertEquals("Your swing took longer because the string was long.", st.tutor!!.text)
    assertTrue(r.engine.maxTokensSeen.all { it == 40 })
    assertTrue(r.engine.prompts.first().contains("Time for one swing=2.84"))
    r.runtime.stop()
    assertTrue(r.engine.holds.isEmpty())
  }

  @Test
  fun aLineWithAnInventedNumberIsRejectedAndThePrewrittenOneStays() = runTest {
    val r = Rig(this, Target.DEVICE)
    r.engine.reply = "Your pendulum took 3.7 seconds per swing."
    r.runtime.start(spec, r.measurement)
    advanceUntilIdle()
    r.next(3)
    runCurrent()
    r.next()
    advanceUntilIdle()
    r.next()
    // The device line was rejected; the next target in the chain (cloud) had no invented number.
    assertEquals(Target.CLOUD, r.runtime.state.value.tutor!!.source)
    assertFalse(r.runtime.state.value.tutor!!.text.contains("3.7"))
    r.runtime.stop()

    // When every AI line invents a number, the pre-written line stays.
    val both = Rig(this, Target.DEVICE)
    both.engine.reply = "Your pendulum took 3.7 seconds per swing."
    both.cloud.reply = { listOf(`in`.synacle.vigyanlens.ai.cloud.api.CloudPartial.Text("It was 12.5 s.")) }
    both.runtime.start(spec, both.measurement)
    advanceUntilIdle()
    both.next(3)
    runCurrent()
    both.next()
    advanceUntilIdle()
    both.next()
    assertEquals(Target.PREWRITTEN, both.runtime.state.value.tutor!!.source)
    both.runtime.stop()
  }

  @Test
  fun airplaneModeRunsEndToEndWithZeroAiCalls() = runTest {
    val r = Rig(this, Target.PREWRITTEN)
    r.runtime.start(spec, r.measurement)
    r.next()
    r.runtime.onAction(StudentAction.Predict(1))
    r.next(2); runCurrent(); r.next(4); runCurrent(); r.next() // -> QUIZ_RECORD
    advanceUntilIdle()
    spec.quiz.forEachIndexed { i, q -> r.runtime.onAction(StudentAction.AnswerQuiz(i, q.answer)) }
    r.next() // finish
    advanceUntilIdle()
    val st = r.runtime.state.value
    assertTrue(st.finished)
    assertEquals(spec.quiz.size, st.quizScore)
    assertEquals("/records/x.pdf", st.labRecordPath)
    assertTrue(r.engine.prompts.isEmpty())
    assertTrue(r.cloud.requests.isEmpty())
    val rec = r.records.written.single()
    assertEquals(true, rec.predictionCorrect)
    assertTrue(rec.results.any { it.label == "Time for one swing" && it.value == "2.84" && it.unit == "s" })
    assertTrue(rec.results.any { it.label.startsWith("Long swing") && it.value == "2.00" })
    r.runtime.stop()
  }

  @Test
  fun followUpQuestionStreamsFromTheRoutedTargetAndOfflineGivesAnEmptyLine() = runTest {
    val r = Rig(this, Target.CLOUD)
    r.runtime.start(spec, r.measurement)
    r.runtime.onAction(StudentAction.Ask("Why does it swing?"))
    advanceUntilIdle()
    val st = r.runtime.state.value
    assertEquals(Target.CLOUD, st.tutor!!.source)
    assertEquals("Gravity pulls the bob back to the middle.", st.tutor!!.text)
    assertTrue(r.lessons.queries.single().contains("Why does it swing?"))
    val sent = (r.cloud.requests.single() as `in`.synacle.vigyanlens.ai.cloud.api.CloudRequest.Tutor).user
    assertTrue(sent, sent.contains("Why does it swing?"))
    assertFalse(st.tutor!!.streaming)
    r.runtime.stop()

    val off = Rig(this, Target.PREWRITTEN)
    off.runtime.start(spec, off.measurement)
    off.runtime.onAction(StudentAction.Ask("Why?"))
    advanceUntilIdle()
    assertEquals("", off.runtime.state.value.tutor!!.text)
    off.runtime.stop()
  }

  @Test
  fun inputsAndActionsReachTheMeasurement() = runTest {
    val r = Rig(this, Target.PREWRITTEN)
    r.runtime.start(spec, r.measurement)
    r.runtime.onAction(StudentAction.SetInput("length", 0.5))
    r.runtime.onAction(StudentAction.Tap("phone"))
    r.next(3)
    runCurrent()
    assertEquals(0.5, r.measurement.startParams.last().getValue("length"), 0.0)
    assertEquals(50.0, r.measurement.startParams.last().getValue("sampleRateHz"), 0.0)
    assertTrue(r.measurement.actions.any { it is StudentAction.Tap })
    assertNull(r.runtime.state.value.result)
    r.runtime.stop()
  }
}
