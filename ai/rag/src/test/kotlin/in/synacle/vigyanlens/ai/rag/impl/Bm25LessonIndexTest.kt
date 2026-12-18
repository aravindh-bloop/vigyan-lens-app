package `in`.synacle.vigyanlens.ai.rag.impl

import `in`.synacle.vigyanlens.ai.rag.api.LessonChunk
import `in`.synacle.vigyanlens.core.testing.TestAppDispatchers
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Bm25LessonIndexTest {
  private fun root(): File {
    var d = File("").absoluteFile
    while (!File(d, "content/experiments").isDirectory) d = d.parentFile
    return d
  }

  private fun shipped(): List<Pair<String, String>> =
    listOf("experiments", "showlearn").flatMap { dir -> File(root(), "content/$dir").listFiles { f -> f.extension == "json" }.orEmpty().map { dir to it.readText() } }

  @Test
  fun stemmerAndStopWords() {
    assertEquals(listOf("pendulum", "swing", "string"), Tokenizer.tokens("Why does the pendulum swinging on strings?"))
    assertEquals("battery", Tokenizer.stem("batteries"))
    assertEquals("glass", Tokenizer.stem("glass"))
  }

  @Test
  fun rareTermsWinAndLengthIsNormalised() {
    val idx = Bm25(
      listOf(
        LessonChunk("a", "a", "The pendulum swing time depends on string length."),
        LessonChunk("b", "b", "The fan motor turns the blades and the blades push air."),
        LessonChunk("c", "c", "Air air air air air air air air air air air air air air air air."),
      )
    )
    assertEquals("a", idx.search("pendulum length", 3).first().chunk.id)
    assertEquals("b", idx.search("fan blades air", 3).first().chunk.id)
    assertTrue(idx.search("photosynthesis", 3).isEmpty())
  }

  @Test
  fun shippedContentAnswersEverydayQuestions() = runTest {
    val index = Bm25LessonIndex(TestAppDispatchers(StandardTestDispatcher(testScheduler)), ::shipped)
    val pendulum = index.search("why does a longer string swing slower", 3)
    assertTrue(pendulum.isNotEmpty())
    assertTrue(pendulum.first().chunk.source, pendulum.first().chunk.source.startsWith("phys-pendulum"))
    val fan = index.search("how does a ceiling fan cool me", 3)
    assertTrue(fan.first().chunk.source, fan.first().chunk.source.startsWith("ceiling-fan"))
  }

  @Test
  fun chunksNeverCarryPlaceholders() {
    val chunks = shipped().flatMap { (dir, t) -> if (dir == "showlearn") ContentChunker.pack(t) else ContentChunker.experiment(t) }
    assertTrue(chunks.size > 10)
    chunks.forEach { assertFalse(it.text, it.text.contains("{")) }
    assertTrue(chunks.all { it.text.split(' ').size <= 70 })
  }
}
