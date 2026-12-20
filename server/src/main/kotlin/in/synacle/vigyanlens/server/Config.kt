package `in`.synacle.vigyanlens.server

import java.io.File

/**
 * Server configuration from environment variables (and `server/.env` for local runs, which is
 * git-ignored). Keys never appear in code, logs or the repo.
 */
data class Config(
  val port: Int = 8080,
  val groqApiKey: String? = null,
  // Provider model lists change; these were checked against each key's /models list on
  // 2026-12-18 (D-034). Groq then offered no vision model, so Groq vision is off by default.
  val groqTextModel: String = "qwen/qwen3.8-27b",
  val groqVisionModel: String? = null,
  val geminiApiKey: String? = null,
  val geminiTextModel: String = "gemini-3.1-flash-lite",
  val geminiVisionModel: String = "gemini-3.1-flash-lite",
  /** The hackathon credits provider stays wired but off until we choose to spend credits. */
  val creditsEnabled: Boolean = false,
  val creditsBaseUrl: String? = null,
  val creditsApiKey: String? = null,
  val creditsTextModel: String? = null,
  val creditsVisionModel: String? = null,
  /** USD per 1000 tokens, so the spend cap counts this provider (OpenRouter lists prices per million). */
  val creditsCostInPer1k: Double = 0.0,
  val creditsCostOutPer1k: Double = 0.0,
  /** Global spend cap in USD across paid providers; free tiers count as 0. */
  val spendCapUsd: Double = 5.0,
  val rateLimitPerMinute: Int = 20,
  val textTimeoutMs: Long = 8_000,
  val visionTimeoutMs: Long = 12_000,
  val schemaDir: File = File("content/schemas"),
  val dataDir: File = File("server/data"),
  val packsDir: File = File("server/packs"),
  /** FAKE_PROVIDER=true runs with a scripted provider and no keys (app development, demos). */
  val fakeProvider: Boolean = false,
) {
  companion object {
    fun fromEnv(env: Map<String, String> = System.getenv() + dotEnv(File("server/.env"))): Config {
      fun s(k: String) = env[k]?.trim()?.takeIf { it.isNotEmpty() }
      val d = Config()
      return Config(
        port = s("PORT")?.toIntOrNull() ?: d.port,
        groqApiKey = s("GROQ_API_KEY"),
        groqTextModel = s("GROQ_TEXT_MODEL") ?: d.groqTextModel,
        groqVisionModel = s("GROQ_VISION_MODEL") ?: d.groqVisionModel,
        geminiApiKey = s("GEMINI_API_KEY"),
        geminiTextModel = s("GEMINI_TEXT_MODEL") ?: d.geminiTextModel,
        geminiVisionModel = s("GEMINI_VISION_MODEL") ?: d.geminiVisionModel,
        creditsEnabled = s("CREDITS_ENABLED")?.toBoolean() ?: false,
        creditsBaseUrl = s("CREDITS_BASE_URL"),
        creditsApiKey = s("CREDITS_API_KEY"),
        creditsTextModel = s("CREDITS_TEXT_MODEL"),
        creditsVisionModel = s("CREDITS_VISION_MODEL"),
        creditsCostInPer1k = s("CREDITS_COST_IN_PER_1K")?.toDoubleOrNull() ?: d.creditsCostInPer1k,
        creditsCostOutPer1k = s("CREDITS_COST_OUT_PER_1K")?.toDoubleOrNull() ?: d.creditsCostOutPer1k,
        spendCapUsd = s("SPEND_CAP_USD")?.toDoubleOrNull() ?: d.spendCapUsd,
        rateLimitPerMinute = s("RATE_LIMIT_PER_MINUTE")?.toIntOrNull() ?: d.rateLimitPerMinute,
        schemaDir = s("SCHEMA_DIR")?.let(::File) ?: d.schemaDir,
        dataDir = s("DATA_DIR")?.let(::File) ?: d.dataDir,
        packsDir = s("PACKS_DIR")?.let(::File) ?: d.packsDir,
        fakeProvider = s("FAKE_PROVIDER")?.toBoolean() ?: false,
      )
    }

    /** Minimal KEY=VALUE parser for a local .env file (no interpolation). */
    fun dotEnv(file: File): Map<String, String> {
      if (!file.exists()) return emptyMap()
      return file.readLines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && '=' in it }
        .associate { line ->
          val k = line.substringBefore('=').trim()
          val v = line.substringAfter('=').trim().removeSurrounding("\"").removeSurrounding("'")
          k to v
        }
    }
  }
}
