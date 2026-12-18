package `in`.synacle.vigyanlens.ai.llm.api

/** One value the app measured, already formatted by code. The prompt quotes it verbatim. */
data class MeasuredValue(val label: String, val value: String, val unit: String = "")

/** A lesson snippet retrieved by ai/rag (empty until Phase 2.6). */
data class LessonSnippet(val source: String, val text: String)

enum class TutorLanguage {
  EN,
  TA,
}

/** Everything the tutor may use for one reply. Numbers are computed by code, never by the LLM. */
data class TutorRequest(
  val experimentTitle: String,
  val subject: String,
  val phase: String,
  val measured: List<MeasuredValue> = emptyList(),
  val snippets: List<LessonSnippet> = emptyList(),
  val question: String,
  val language: TutorLanguage = TutorLanguage.EN,
)

/** A built prompt: the fixed system prefix plus the per-turn user text, with token estimates. */
data class TutorPrompt(
  val system: String,
  val user: String,
  val estimatedSystemTokens: Int,
  val estimatedTotalTokens: Int,
  /** Snippets dropped to stay within budget. */
  val droppedSnippets: Int,
)

/**
 * Builds tutor prompts within budget (PERFORMANCE_RULES.md §9): system <= 100 tokens, snippets
 * <= 500, total <= 1000. The system prefix is identical for every turn so the runtime can reuse
 * it. Implemented by BRAIN.
 */
interface PromptBuilder {
  fun build(request: TutorRequest): TutorPrompt

  companion object {
    const val MAX_SYSTEM_TOKENS = 100
    const val MAX_SNIPPET_TOKENS = 500
    const val MAX_TOTAL_TOKENS = 1000
  }
}
