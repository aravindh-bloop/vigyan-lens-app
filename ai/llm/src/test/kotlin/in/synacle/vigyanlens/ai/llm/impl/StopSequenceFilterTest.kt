package `in`.synacle.vigyanlens.ai.llm.impl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StopSequenceFilterTest {
  private fun run(chunks: List<String>, stops: List<String> = StopSequenceFilter.TUTOR): Pair<String, Boolean> {
    val f = StopSequenceFilter(stops)
    val out = StringBuilder()
    for (c in chunks) out.append(f.accept(c))
    out.append(f.flush())
    return out.toString() to f.stopped
  }

  @Test
  fun passesTextWithoutStops() {
    assertEquals("Gravity pulls the bob down." to false, run(listOf("Gravity", " pulls", " the bob", " down.")))
  }

  @Test
  fun stopsAtMarkerSplitAcrossChunks() {
    val (text, stopped) = run(listOf("It swings.", "<end_", "of_turn>", " junk"))
    assertEquals("It swings.", text)
    assertTrue(stopped)
  }

  @Test
  fun stopsAtInventedStudentTurn() {
    assertEquals("Because of gravity.", run(listOf("Because of gravity.\nStu", "dent: and why?")).first)
  }

  @Test
  fun earliestStopWins() {
    assertEquals("a", run(listOf("a<|im_end|>b<end_of_turn>")).first)
  }
}
