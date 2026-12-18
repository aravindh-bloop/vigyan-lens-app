package `in`.synacle.vigyanlens.ai.llm.api

import android.graphics.Bitmap
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class LlmBackend {
  CPU,
  GPU,
  NPU,
}

/**
 * An on-device model we know how to run. Models are never in the APK: they are downloaded on
 * demand (opt-in, Wi-Fi only by default) and verified by size and SHA-256.
 */
data class LlmModel(
  /** Stable id, e.g. "gemma3-1b-it-int4". */
  val id: String,
  val displayName: String,
  val fileName: String,
  val downloadUrl: String,
  val sizeBytes: Long,
  /** Lower-case hex SHA-256 of the file, or null until we have measured it. */
  val sha256: String?,
  val minRamGb: Int,
  val supportsImage: Boolean,
  val preferredBackend: LlmBackend,
)

sealed interface LlmLoadState {
  data object Unloaded : LlmLoadState

  data class Loading(val model: LlmModel) : LlmLoadState

  data class Loaded(val model: LlmModel, val backend: LlmBackend, val loadMs: Long) : LlmLoadState

  data class Failed(val model: LlmModel, val error: AppError) : LlmLoadState
}

/** Timing of the last finished generation, measured in code (for the bench and the HUD). */
data class GenerationStats(
  val promptChars: Int,
  val outputTokens: Int,
  val timeToFirstTokenMs: Long,
  val totalMs: Long,
  /** Decode speed: output tokens after the first, per second of decoding. */
  val tokensPerSecond: Double,
  val cancelled: Boolean,
)

/**
 * The on-device tutor (MASTER.md ai/llm). Implemented by BRAIN over LiteRT-LM.
 *
 * Rules (PERFORMANCE_RULES.md §9): one generation at a time (a new [generate] cancels the
 * previous one); replies are short (default 60 tokens, hard cap 120); always streamed.
 *
 * Lifecycle (PERFORMANCE_RULES §8, D-033): lab and tutor screens call [hold] while they are open
 * (preloading with [load] on the experiment intro screen), so the model stays loaded between
 * questions. When the last hold closes the model unloads after a short grace period; with no hold
 * at all it unloads after 30 s idle. It always unloads on `onTrimMemory(RUNNING_LOW+)` or at
 * thermal status SEVERE+, holds or not.
 */
interface TutorEngine {
  val state: StateFlow<LlmLoadState>

  val isLoaded: Boolean

  val lastStats: StateFlow<GenerationStats?>

  /** Loads and warms up [model] off the main thread. No-op if it is already loaded. */
  suspend fun load(model: LlmModel): Outcome<Unit>

  suspend fun unload()

  /**
   * Streams text chunks for [prompt]. [maxTokens] is clamped to 1..120. Cancelling the collector
   * stops generation. The flow completes normally when generation ends or is cancelled by a newer
   * request; it fails only with [LlmException] carrying an [AppError].
   */
  fun generate(prompt: String, maxTokens: Int = DEFAULT_MAX_TOKENS): Flow<String>

  /**
   * Structured output for on-device Show & Learn, page-to-concepts and lesson planning: the reply
   * is constrained to [jsonSchema] where the runtime supports constrained decoding (otherwise the
   * caller validates and repairs once). [image] must already be downscaled (<= 768 px long side)
   * and needs a model with [LlmModel.supportsImage] loaded. [maxTokens] is clamped to
   * 1..[STRUCTURED_MAX_TOKENS_CAP]. Same single-flight and cancel rules as [generate].
   */
  fun generateStructured(
    prompt: String,
    jsonSchema: String,
    image: Bitmap? = null,
    maxTokens: Int = STRUCTURED_DEFAULT_MAX_TOKENS,
  ): Flow<String>

  /** Stops the current generation, if any. */
  fun cancel()

  /**
   * Keeps the loaded model in memory until the returned handle is closed (bind it to a screen's
   * lifecycle). Does not load anything by itself. Closing twice is a no-op.
   */
  fun hold(owner: String): AutoCloseable

  companion object {
    const val DEFAULT_MAX_TOKENS = 60
    /** Cap for tutor lines shown inside an experiment (A.3d); free questions use the default. */
    const val IN_EXPERIMENT_MAX_TOKENS = 40
    const val MAX_TOKENS_CAP = 120
    const val STRUCTURED_DEFAULT_MAX_TOKENS = 384
    const val STRUCTURED_MAX_TOKENS_CAP = 768
  }
}

/** The only exception a [TutorEngine.generate] flow may fail with. */
class LlmException(val error: AppError) : Exception(error.message)
