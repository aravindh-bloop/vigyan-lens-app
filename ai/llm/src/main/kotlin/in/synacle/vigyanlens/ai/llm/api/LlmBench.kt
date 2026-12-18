package `in`.synacle.vigyanlens.ai.llm.api

import kotlinx.coroutines.flow.Flow

enum class BenchPromptKind {
  /** Tutor reply through the real PromptBuilder. */
  TUTOR,
  /** Image + prompt -> Show & Learn JSON (parts, x-ray, steps). */
  IMAGE_JSON,
  /** Page image or OCR text -> concept tags JSON. */
  PAGE_JSON,
}

/**
 * One bench prompt from content/bench/prompts.json. For JSON kinds, [rawPrompt] is sent as is,
 * [jsonSchemaAsset] names a file under content/schemas and [imageAsset] a test image (our own,
 * tools/test-images; never student photos).
 */
data class BenchPrompt(
  val id: String,
  val kind: BenchPromptKind = BenchPromptKind.TUTOR,
  val request: TutorRequest? = null,
  val rawPrompt: String? = null,
  val jsonSchemaAsset: String? = null,
  val imageAsset: String? = null,
  val maxTokens: Int = 60,
)

/** One prompt's measured result. All times measured in code on the phone. */
data class BenchPromptResult(
  val promptId: String,
  val language: TutorLanguage,
  val timeToFirstTokenMs: Long,
  val decodeTokensPerSecond: Double,
  val outputTokens: Int,
  val totalMs: Long,
  val answer: String,
  val kind: BenchPromptKind = BenchPromptKind.TUTOR,
  /** For JSON kinds: did the reply parse and pass the schema checks? null for tutor prompts. */
  val jsonValid: Boolean? = null,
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
) {
  /** Share of JSON prompts whose reply was valid, or null when none ran. */
  val jsonValidityRate: Double?
    get() {
      val json = prompts.filter { it.jsonValid != null }
      return if (json.isEmpty()) null else json.count { it.jsonValid == true }.toDouble() / json.size
    }
}

sealed interface BenchEvent {
  data class Progress(val modelId: String, val message: String) : BenchEvent

  data class ModelDone(val result: BenchModelResult) : BenchEvent

  /** All models done; [csvPath] is the exported CSV in app storage. */
  data class Finished(val results: List<BenchModelResult>, val csvPath: String?) : BenchEvent
}

/** Debug-only LLM benchmark (Phase 1.1). Implemented by BRAIN. */
interface LlmBench {
  /** Runs [prompts] (or the bundled set when empty), keeping only prompts of [kinds]. */
  fun run(
    modelIds: List<String>,
    prompts: List<BenchPrompt>,
    kinds: Set<BenchPromptKind> = BenchPromptKind.entries.toSet(),
  ): Flow<BenchEvent>
}
