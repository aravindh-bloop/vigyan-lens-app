package `in`.synacle.vigyanlens.ai.llm.impl

import `in`.synacle.vigyanlens.ai.llm.api.PromptBuilder
import `in`.synacle.vigyanlens.ai.llm.api.TutorLanguage
import `in`.synacle.vigyanlens.ai.llm.api.TutorPrompt
import `in`.synacle.vigyanlens.ai.llm.api.TutorRequest
import javax.inject.Inject

/**
 * Builds tutor prompts within the PERFORMANCE_RULES.md §9 budget. The system prefix is a fixed
 * constant so the engine can keep it in the conversation; everything per turn goes in the user
 * text. Measured values are inserted exactly as code formatted them.
 */
internal class DefaultPromptBuilder @Inject constructor() : PromptBuilder {
  override fun build(request: TutorRequest): TutorPrompt {
    // Compact structured context block (A.3b): one short line per field.
    val head = buildString {
      append("EXP: ").append(request.experimentTitle).append(" | ").append(request.subject)
      append(" | phase ").append(request.phase).append('\n')
      if (request.measured.isNotEmpty()) {
        append("DATA (exact): ")
        request.measured.forEachIndexed { i, m ->
          if (i > 0) append("; ")
          append(m.label).append(" = ").append(m.value)
          if (m.unit.isNotEmpty()) append(' ').append(m.unit)
        }
        append('\n')
      }
    }
    val tail = buildString {
      append("Q: ")
      append(QUESTION_SLOT)
      append('\n')
      append(
        when (request.language) {
          TutorLanguage.EN -> "Reply in English."
          TutorLanguage.TA -> "Reply in Tamil (தமிழ்). If unsure, say \"எனக்குத் தெரியவில்லை.\""
        }
      )
    }

    // Snippets: in rank order while they fit their own 500-token budget.
    var snippetTokens = 0
    val kept = ArrayList<String>()
    for (s in request.snippets) {
      val line = "- [${s.source}] ${s.text.trim()}\n"
      val t = TokenEstimator.estimate(line)
      if (snippetTokens + t > PromptBuilder.MAX_SNIPPET_TOKENS) break
      kept += line
      snippetTokens += t
    }

    val systemTokens = TokenEstimator.estimate(SYSTEM)
    fun assemble(snippets: List<String>, question: String): String = buildString {
      append(head)
      if (snippets.isNotEmpty()) {
        append("NOTES:\n")
        snippets.forEach { append(it) }
      }
      append(tail.replace(QUESTION_SLOT, question))
    }

    // Overall budget: drop the lowest-ranked snippets first, then shorten the question.
    var question = request.question.trim()
    var user = assemble(kept, question)
    while (systemTokens + TokenEstimator.estimate(user) > PromptBuilder.MAX_TOTAL_TOKENS && kept.isNotEmpty()) {
      kept.removeAt(kept.lastIndex)
      user = assemble(kept, question)
    }
    while (systemTokens + TokenEstimator.estimate(user) > PromptBuilder.MAX_TOTAL_TOKENS && question.length > 20) {
      question = question.take((question.length * 0.8).toInt()).trimEnd() + "…"
      user = assemble(kept, question)
    }

    return TutorPrompt(
      system = SYSTEM,
      user = user,
      estimatedSystemTokens = systemTokens,
      estimatedTotalTokens = systemTokens + TokenEstimator.estimate(user),
      droppedSnippets = request.snippets.size - kept.size,
    )
  }

  companion object {
    private const val QUESTION_SLOT = "\u0000Q\u0000"

    /** Fixed system prefix for every tutor turn (<= 100 tokens; checked by a unit test). */
    const val SYSTEM =
      "You are Vigyan, a friendly science tutor for Class 6-8 students in India. " +
        "Answer in 2 short, simple sentences. Use only numbers from DATA; never invent or calculate numbers. " +
        "Explain the science in everyday words. If unsure, say only \"I'm not sure.\" No lists, markdown or emojis."

    /** System prefix for structured (JSON) generations. */
    const val STRUCTURED_SYSTEM =
      "You are a careful science assistant for a school app. Reply with one JSON object only, " +
        "matching the given schema exactly. Keep every text field short. No prose outside the JSON."
  }
}
