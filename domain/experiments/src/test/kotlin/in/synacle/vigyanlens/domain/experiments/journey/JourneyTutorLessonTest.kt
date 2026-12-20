package `in`.synacle.vigyanlens.domain.experiments.journey

import `in`.synacle.vigyanlens.ai.llm.api.PromptBuilder
import `in`.synacle.vigyanlens.ai.llm.api.TutorPrompt
import `in`.synacle.vigyanlens.ai.llm.api.TutorRequest
import `in`.synacle.vigyanlens.ai.rag.api.LessonChunk
import `in`.synacle.vigyanlens.core.testing.FakeAiRouter
import `in`.synacle.vigyanlens.core.testing.FakeCloudAi
import `in`.synacle.vigyanlens.core.testing.FakeDeviceProfileProvider
import `in`.synacle.vigyanlens.core.testing.FakeLessonIndex
import `in`.synacle.vigyanlens.core.testing.FakeModelManager
import `in`.synacle.vigyanlens.core.testing.FakeTutorEngine
import `in`.synacle.vigyanlens.core.testing.ManualClock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyTutorLessonTest {
  private fun tutor(index: FakeLessonIndex) =
    JourneyTutor(
      FakeAiRouter(), FakeTutorEngine(), FakeCloudAi(),
      object : PromptBuilder { override fun build(request: TutorRequest) = TutorPrompt("sys", request.question, 10, 20, 0) },
      ManualClock(), index, FakeModelManager(), FakeDeviceProfileProvider(),
    )

  @Test
  fun aMisconceptionNoteComesFirstAndTheTitlePrefixIsRemoved() = runTest {
    val index = FakeLessonIndex(
      listOf(
        LessonChunk("1", "chem/takeaways", "Lime Water: Carbon dioxide turns lime water milky."),
        LessonChunk("2", "chem/misconception1", "Lime Water: Some students think: the milk is bubbles. The milk is a white solid."),
      ),
    )
    val a = tutor(index).lessonAnswer("Lime Water", "isnt the milk just bubbles")
    assertEquals("Some students think: the milk is bubbles. The milk is a white solid.", a)
  }

  @Test
  fun aLongPassageIsCutAtASentenceEnd() = runTest {
    val long = "First sentence about the test. " + "More words here. ".repeat(40)
    val a = tutor(FakeLessonIndex(listOf(LessonChunk("1", "chem/concept", "T: $long")))).lessonAnswer("T", "test")!!
    assertTrue(a.length <= 421)
    assertTrue(a.endsWith("."))
  }

  @Test
  fun nothingMatchingGivesNull() = runTest {
    assertNull(tutor(FakeLessonIndex()).lessonAnswer("Lime Water", "something unrelated"))
  }
}
