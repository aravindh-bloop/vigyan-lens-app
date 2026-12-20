package `in`.synacle.vigyanlens.domain.showlearn

import `in`.synacle.vigyanlens.ai.llm.api.PromptBuilder
import `in`.synacle.vigyanlens.ai.llm.api.TutorPrompt
import `in`.synacle.vigyanlens.ai.llm.api.TutorRequest
import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.core.testing.FakeAiRouter
import `in`.synacle.vigyanlens.core.testing.FakeCloudAi
import `in`.synacle.vigyanlens.core.testing.FakeDeviceProfileProvider
import `in`.synacle.vigyanlens.core.testing.FakeModelManager
import `in`.synacle.vigyanlens.core.testing.FakeSpeaker
import `in`.synacle.vigyanlens.core.testing.FakeSpeechInput
import `in`.synacle.vigyanlens.core.testing.FakeTutorEngine
import `in`.synacle.vigyanlens.domain.showlearn.api.AnswerSource
import `in`.synacle.vigyanlens.domain.showlearn.api.ObjectLesson
import `in`.synacle.vigyanlens.domain.showlearn.api.ObjectLessons
import `in`.synacle.vigyanlens.domain.showlearn.api.ShowLearnViewModel
import `in`.synacle.vigyanlens.domain.showlearn.api.ShowPhase
import `in`.synacle.vigyanlens.domain.showlearn.impl.AliasMatch
import `in`.synacle.vigyanlens.domain.showlearn.impl.DefaultObjectTutor
import `in`.synacle.vigyanlens.domain.showlearn.impl.ObjectLessonParsing
import `in`.synacle.vigyanlens.platform.speech.api.HeardSpeech
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ObjectTutorAndViewModelTest {
  private val fan = ObjectLessonParsing.lesson(File("../../content/showlearn/ceiling-fan.json").readText())
  private val prompts = object : PromptBuilder { override fun build(request: TutorRequest) = TutorPrompt("sys", request.question, 10, 20, 0) }
  private val dispatcher = StandardTestDispatcher()

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  private fun tutor(target: Target, reply: String) =
    DefaultObjectTutor(FakeAiRouter({ target }), FakeTutorEngine(reply = reply, chunkDelayMs = 0), FakeCloudAi(), prompts, FakeModelManager(setOf("gemma-4-e2b-it")), FakeDeviceProfileProvider(), `in`.synacle.vigyanlens.core.testing.TestAppDispatchers(dispatcher))

  private val lessons = object : ObjectLessons {
    override fun all() = listOf(fan)
    override fun find(label: String?): ObjectLesson? = label?.let { if (AliasMatch.matches(it, fan.aliases)) fan else null }
  }

  @Test
  fun theDeviceAnswersAndLoadsTheModelItself() = runTest(dispatcher) {
    val a = tutor(Target.DEVICE, "The tilted blades push air down. That moving air cools you.").ask(fan, "why does it make wind?")
    assertEquals(AnswerSource.DEVICE, a.source)
    assertTrue(a.text.startsWith("The tilted blades"))
  }

  @Test
  fun anAnswerWithAnInventedNumberIsRejected() = runTest(dispatcher) {
    val a = tutor(Target.DEVICE, "A fan spins at 350 turns a minute. It pushes air.").ask(fan, "why does it make wind and push air?")
    assertTrue(a.source != AnswerSource.DEVICE)
    assertTrue(a.text, !a.text.contains("350"))
  }

  @Test
  fun noAiAtAllStillGivesALessonAnswer() = runTest(dispatcher) {
    val a = tutor(Target.PREWRITTEN, "unused.").ask(fan, "what is inside the motor?")
    assertEquals(AnswerSource.LESSON, a.source)
    assertTrue(a.text.isNotBlank())
  }

  private fun vm(speech: FakeSpeechInput = FakeSpeechInput(), target: Target = Target.PREWRITTEN) =
    ShowLearnViewModel(lessons, tutor(target, "Blades push air down."), FakeSpeaker(), speech)

  @Test
  fun aSureFanSightingOpensTheAskBarAndAnUnknownObjectDoesNot() = runTest(dispatcher) {
    val v = vm()
    v.onSpotted("lampshade")
    assertEquals(ShowPhase.SCAN, v.state.value.phase)
    assertNotNull(v.state.value.message)
    v.onSpotted("electric fan")
    assertEquals(ShowPhase.ASK, v.state.value.phase)
    assertEquals("ceiling-fan", v.state.value.lesson?.id)
  }

  @Test
  fun theManualChipAppearsAfterAWhileAndOpensTheFanLesson() = runTest(dispatcher) {
    val v = vm()
    assertTrue(!v.state.value.manualOffer)
    advanceUntilIdle()
    assertTrue(v.state.value.manualOffer)
    v.teachAnyway()
    assertEquals(ShowPhase.ASK, v.state.value.phase)
  }

  @Test
  fun aSpokenQuestionIsSentAndTheLessonTeachesWithAnAnswer() = runTest(dispatcher) {
    val v = vm(FakeSpeechInput(listOf(HeardSpeech.Partial("why does"), HeardSpeech.Final("why does it make wind"))))
    v.onSpotted("fan")
    v.startVoice()
    advanceUntilIdle()
    val s = v.state.value
    assertEquals(ShowPhase.TEACH, s.phase)
    assertEquals("why does it make wind", s.askedQuestion)
    assertEquals(AnswerSource.LESSON, s.answerSource)
    assertTrue(s.answer.isNotBlank())
    assertEquals(fan.steps.lastIndex, s.step)
  }

  @Test
  fun quizScoresAndScanAgainResets() = runTest(dispatcher) {
    val v = vm()
    v.onSpotted("fan"); v.submit(); advanceUntilIdle()
    v.openQuiz()
    v.answerQuiz(fan.quiz[0].answerIndex)
    assertEquals(1, v.state.value.quizScore)
    v.scanAgain()
    assertEquals(ShowPhase.SCAN, v.state.value.phase)
    assertEquals(null, v.state.value.lesson)
  }
}
