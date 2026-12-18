package `in`.synacle.vigyanlens.ai.llm.api

import kotlinx.coroutines.flow.Flow

/** One bench prompt from content/bench/prompts.json. */
data class BenchPrompt(val id: String, val request: TutorRequest, val maxTokens: Int = 60)

/** One prompt's measured result. All times measured in code on the phone. */
data class BenchPromptResult(
  val promptId: String,
  val language: TutorLanguage,
  val timeToFirstTokenMs: Long,
  val decodeTokensPerSecond: Double,
  val outputTokens: Int,
  val totalMs: Long,
  val answer: String,
)

/** One model's measured bench run. */
data class BenchModelResult(
  val modelId: String,
  val fileBytes: Long,
  val backend: LlmBackend?,
  val loadMs: Long,
  val warmupMs: Long,
  val peakPssMb: Int,
  val thermalBefore: String,
  val thermalAfter: String,
  val prompts: List<BenchPromptResult>,
  val error: String? = null,
)

sealed interface BenchEvent {
  data class Progress(val modelId: String, val message: String) : BenchEvent

  data class ModelDone(val result: BenchModelResult) : BenchEvent

  /** All models done; [csvPath] is the exported CSV in app storage. */
  data class Finished(val results: List<BenchModelResult>, val csvPath: String?) : BenchEvent
}

/** Debug-only LLM benchmark (Phase 1.1). Implemented by BRAIN. */
interface LlmBench {
  fun run(modelIds: List<String>, prompts: List<BenchPrompt>): Flow<BenchEvent>
}
