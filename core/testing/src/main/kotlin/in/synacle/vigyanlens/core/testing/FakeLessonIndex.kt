package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.ai.rag.api.LessonChunk
import `in`.synacle.vigyanlens.ai.rag.api.LessonHit
import `in`.synacle.vigyanlens.ai.rag.api.LessonIndex

/** Returns [hits] for every query (default none) and records the queries. */
class FakeLessonIndex(var hits: List<LessonChunk> = emptyList()) : LessonIndex {
  val queries = mutableListOf<String>()

  override suspend fun search(query: String, k: Int): List<LessonHit> {
    queries += query
    return hits.take(k).mapIndexed { i, c -> LessonHit(c, 1.0 / (i + 1)) }
  }
}
