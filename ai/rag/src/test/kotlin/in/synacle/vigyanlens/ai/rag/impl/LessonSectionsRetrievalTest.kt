package `in`.synacle.vigyanlens.ai.rag.impl

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shipped Pendulum lesson's new sections are chunked and a student's "Why?" finds the right one first. */
class LessonSectionsRetrievalTest {
  private val chunks = ContentChunker.experiment(File("../../content/experiments/phys-pendulum.json").readText())

  /** Sources of the 3 best chunks: the tutor is given a few, so the right section must be among them. */
  private fun top(query: String): String = Bm25(chunks).search(query, 3).joinToString(" ") { it.chunk.source }

  @Test
  fun everyTeachingSectionIsIndexed() {
    val sources = chunks.map { it.source.substringAfter('/') }
    for (prefix in listOf("concept:", "formula", "example", "misconception", "reallife", "practice", "glossary", "takeaways", "safety")) {
      assertTrue("no chunk for $prefix in $sources", sources.any { it.startsWith(prefix) })
    }
  }

  @Test
  fun whyQuestionsLandOnTheMatchingSection() {
    assertTrue("a heavier weight swings faster, is that true -> " + top("a heavier weight swings faster, is that true"), top("a heavier weight swings faster, is that true").contains("misconception"))
    assertTrue("where does the formula for the period come from -> " + top("where does the formula for the period come from"), top("where does the formula for the period come from").contains("formula"))
    assertTrue("what is a seismometer earthquake sensor -> " + top("what is a seismometer earthquake sensor"), top("what is a seismometer earthquake sensor").contains("reallife"))
  }
}
