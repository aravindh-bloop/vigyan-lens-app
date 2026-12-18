package `in`.synacle.vigyanlens.ai.rag.api

/** One searchable piece of lesson content (a few sentences). */
data class LessonChunk(
  val id: String,
  /** Where it came from, e.g. "phys-pendulum/analyze" or "ceiling-fan/steps". */
  val source: String,
  val text: String,
)

data class LessonHit(val chunk: LessonChunk, val score: Double)

/**
 * Local retrieval over our own lesson content (specs, Show & Learn packs), for grounding the
 * tutor (PERFORMANCE_RULES §9: retrieved context <= 500 tokens). BM25 today; the interface stays
 * the same if an embedding index is added later. Fully offline. Implemented by BRAIN.
 */
interface LessonIndex {
  /** Top [k] chunks for [query], best first; empty when nothing matches. Builds the index on first use. */
  suspend fun search(query: String, k: Int = 3): List<LessonHit>
}
