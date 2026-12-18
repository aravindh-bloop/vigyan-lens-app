package `in`.synacle.vigyanlens.ai.llm.api

/**
 * The on-device LLM catalogue. Sizes and SHA-256 come from the Hugging Face file listings at the
 * pinned commits (2026-12-18). Which model each device tier uses is decided from measured bench
 * numbers (docs/PERF.md, docs/DECISIONS.md), not from this list.
 */
object LlmModels {
  private fun hf(repo: String, commit: String, file: String) =
    "https://huggingface.co/$repo/resolve/$commit/$file?download=true"

  /** Qwen3.5 2B int8, Apache-2.0, not gated. HIGH-tier candidate. */
  val QWEN35_2B =
    LlmModel(
      id = "qwen3.5-2b-int8",
      displayName = "Qwen3.5 2B (int8)",
      fileName = "Qwen3.5-2B_int8.litertlm",
      downloadUrl = hf("litert-community/Qwen3.5-2B", "35ec147741659e16b156be7b46c35b2a624cb80a", "Qwen3.5-2B_int8.litertlm"),
      sizeBytes = 2_119_843_840,
      sha256 = "c2438cb9c050220e667366b4beeca4daac56e693b226420674f53fc40f007c49",
      minRamGb = 6,
      supportsImage = false,
      preferredBackend = LlmBackend.GPU,
    )

  /** Gemma 3 1B int4. Gated on Hugging Face (licence + token), so sideload only for now. MID-tier candidate. */
  val GEMMA3_1B =
    LlmModel(
      id = "gemma3-1b-it-int4",
      displayName = "Gemma 3 1B (int4)",
      fileName = "gemma3-1b-it-int4.litertlm",
      downloadUrl = hf("litert-community/Gemma3-1B-IT", "a9bd85643f05cdb1e5cd5af7ba4e74b0e8210ca0", "gemma3-1b-it-int4.litertlm"),
      sizeBytes = 584_417_280,
      sha256 = "1325ae366d31950f137c9c357b9fa89448b176d76998180c08ceaca78bba98be",
      minRamGb = 4,
      supportsImage = false,
      preferredBackend = LlmBackend.GPU,
    )

  /** Gemma 4 E2B. Not gated. HIGH-tier candidate. */
  val GEMMA4_E2B =
    LlmModel(
      id = "gemma-4-e2b-it",
      displayName = "Gemma 4 E2B",
      fileName = "gemma-4-E2B-it.litertlm",
      downloadUrl = hf("litert-community/gemma-4-E2B-it-litert-lm", "c6a1202a829ddd234650c1adaebfa7215c935c8b", "gemma-4-E2B-it.litertlm"),
      sizeBytes = 2_481_831_936,
      sha256 = "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
      minRamGb = 8,
      supportsImage = true,
      preferredBackend = LlmBackend.GPU,
    )

  /** Qwen3.5 0.8B int8, Apache-2.0, not gated. Extra MID/LOW candidate. */
  val QWEN35_0_8B =
    LlmModel(
      id = "qwen3.5-0.8b-int8",
      displayName = "Qwen3.5 0.8B (int8)",
      fileName = "Qwen3.5-0.8B_int8.litertlm",
      downloadUrl = hf("litert-community/Qwen3.5-0.8B", "3c9bcc8abb15bb26e89ed2b046b9cc800a606760", "Qwen3.5-0.8B_int8.litertlm"),
      sizeBytes = 964_657_152,
      sha256 = "d6702088983b3a997db5299558a37d2fd924a94daf2b09bd42c4e618c6f694a4",
      minRamGb = 4,
      supportsImage = false,
      preferredBackend = LlmBackend.GPU,
    )

  /** Qwen3.5 2B vision-language int8, Apache-2.0, not gated. HIGH-tier multimodal candidate. */
  val QWEN35_2B_VL =
    LlmModel(
      id = "qwen3.5-2b-vl-int8",
      displayName = "Qwen3.5 2B VL (int8)",
      fileName = "Qwen3.5-2B-VL_int8.litertlm",
      downloadUrl = hf("litert-community/Qwen3.5-2B", "35ec147741659e16b156be7b46c35b2a624cb80a", "Qwen3.5-2B-VL_int8.litertlm"),
      sizeBytes = 3_152_429_056,
      sha256 = "90ece8de37537b757ef21075a7d17c14bc11ac29793dada058a5be7c3fe03ccc",
      minRamGb = 8,
      supportsImage = true,
      preferredBackend = LlmBackend.GPU,
    )

  val ALL: List<LlmModel> = listOf(QWEN35_2B, GEMMA3_1B, GEMMA4_E2B, QWEN35_2B_VL, QWEN35_0_8B)

  fun byId(id: String): LlmModel? = ALL.firstOrNull { it.id == id }
}
