package `in`.synacle.vigyanlens.domain.experiments.journey

import `in`.synacle.vigyanlens.core.testing.FakeJourneyViewModel
import `in`.synacle.vigyanlens.ai.llm.api.PromptBuilder
import `in`.synacle.vigyanlens.ai.llm.api.TutorPrompt
import `in`.synacle.vigyanlens.ai.llm.api.TutorRequest
import `in`.synacle.vigyanlens.core.testing.FakeAiRouter
import `in`.synacle.vigyanlens.core.testing.FakeCloudAi
import `in`.synacle.vigyanlens.core.testing.FakeLessonIndex
import `in`.synacle.vigyanlens.core.testing.FakeModelManager
import `in`.synacle.vigyanlens.core.testing.FakeDeviceProfileProvider
import `in`.synacle.vigyanlens.core.testing.FakeSensorService
import `in`.synacle.vigyanlens.core.testing.FakeSpeaker
import `in`.synacle.vigyanlens.core.testing.FakeTutorEngine
import `in`.synacle.vigyanlens.core.testing.ManualClock
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementFactory
import `in`.synacle.vigyanlens.core.testing.TestAppDispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import `in`.synacle.vigyanlens.domain.experiments.api.LabStatus
import `in`.synacle.vigyanlens.domain.experiments.api.StageKind
import `in`.synacle.vigyanlens.domain.experiments.impl.DefaultSpecValidator
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyViewModelTest {
  private class MemStore : JourneyStore {
    val data = HashMap<String, JourneyProgress>()

    override fun load(experimentId: String) = data[experimentId]

    override fun save(experimentId: String, progress: JourneyProgress) { data[experimentId] = progress }
  }

  private fun vm(store: JourneyStore = MemStore(), day: LocalDate = LocalDate.of(2026, 12, 19)) =
    JourneyViewModel(
      { id -> File("../../content/experiments/$id.json").takeIf { it.exists() }?.readText() },
      DefaultSpecValidator { File("../../content/schemas/experiment.schema.json").readText() },
      store,
      { day },
      FakeSensorService(),
      MeasurementFactory { _, _, _ -> null },
      TestAppDispatchers(StandardTestDispatcher()),
      FakeSpeaker(),
      JourneyTutor(
        FakeAiRouter(), FakeTutorEngine(), FakeCloudAi(),
        object : PromptBuilder { override fun build(request: TutorRequest) = TutorPrompt("sys", request.question, 10, 20, 0) },
        ManualClock(), FakeLessonIndex(), FakeModelManager(), FakeDeviceProfileProvider(),
      ),
    )

  @Test
  fun progressIsSavedAndComesBackNextTime() {
    val store = MemStore()
    val a = vm(store)
    a.open("phys-pendulum")
    a.openStage(StageKind.LEARN)
    a.answerDirection(1)
    a.guessPeriod(1.2)
    a.completeStage(StageKind.PREDICT)
    a.submitTrial(0.30, 1.1, 6, 0.02)
    val b = vm(store)
    b.open("phys-pendulum")
    assertEquals(StageKind.SETUP, b.state.value.current)
    assertEquals(1, b.state.value.trials.size)
    assertEquals(1.2, b.state.value.prediction.periodGuessS!!, 1e-9)
    b.startAgain()
    assertEquals(StageKind.LEARN, b.state.value.current)
    assertTrue(b.state.value.trials.isEmpty())
    assertNull(store.load("phys-pendulum")!!.direction)
  }

  @Test
  fun unknownChapterIsAnErrorStateNotACrash() {
    val v = vm()
    v.open("nope-nothing")
    assertEquals(LabStatus.ERROR, v.state.value.status)
    assertEquals("This chapter is not on the phone.", v.state.value.error!!.message)
    v.openStage(StageKind.LEARN) // harmless
    v.open("bio-pulse") // a lesson without the journey sections
    assertEquals("This chapter has no lesson journey yet.", v.state.value.error!!.message)
  }

  @Test
  fun lockedStagesAndBadInputAreIgnored() {
    val v = vm()
    v.open("phys-pendulum")
    v.openStage(StageKind.RECORD)
    v.answerDirection(7)
    v.guessPeriod(500.0)
    v.guessPeriod(Double.NaN)
    val s = v.state.value
    assertEquals(0f, s.progress, 0f)
    assertNull(s.prediction.direction!!.selected)
    assertNull(s.prediction.periodGuessS)
  }

  @Test
  fun fakeBehavesLikeTheRealOneForTheHubAndTheFit() {
    val fake = FakeJourneyViewModel(doneStages = 0)
    assertEquals(StageKind.LEARN, fake.state.value.current)
    fake.openStage(StageKind.LEARN)
    assertEquals(StageKind.PREDICT, fake.state.value.current)
    val open = FakeJourneyViewModel(doneStages = 4)
    assertEquals(3, open.state.value.trials.size)
    assertTrue(open.state.value.fit!!.trusted)
    assertEquals(9.8, open.state.value.fit!!.g.toDouble(), 0.1)
    val bad = FakeJourneyViewModel(doneStages = 4, badTrials = true)
    assertTrue(bad.state.value.fit!!.warning!!.contains("almost the same"))
    assertEquals("Review the chapter", FakeJourneyViewModel(doneStages = 10).state.value.continueLabel)
    assertNull(FakeJourneyViewModel(doneStages = 10).state.value.current)
  }
}
