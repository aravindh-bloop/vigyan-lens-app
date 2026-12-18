package `in`.synacle.vigyanlens.server.providers

/** What a provider call is for: chooses the model and the failover order. */
enum class Modality {
  TEXT,
  VISION,
}

data class ProviderRequest(
  val modality: Modality,
  val system: String,
  val user: String,
  /** JPEG bytes for vision calls (already downscaled by the app). */
  val imageJpeg: ByteArray? = null,
  val maxTokens: Int,
  val temperature: Double = 0.3,
  /** Ask for a single JSON object (provider JSON mode where available). */
  val json: Boolean = false,
)

data class ProviderResult(
  val provider: String,
  val model: String,
  val text: String,
  val tokensIn: Int,
  val tokensOut: Int,
)

/**
 * A provider failure. [retryable] = rate limit (429), overload (5xx) or network; [retryAfterMs]
 * comes from a Retry-After header when present. [streamed] = some text already reached the
 * client, so we must not fail over to another provider mid-answer.
 */
class ProviderException(
  message: String,
  val status: Int = 0,
  val retryable: Boolean = false,
  val retryAfterMs: Long? = null,
  val streamed: Boolean = false,
) : Exception(message)

/** One AI provider. Implementations stream text deltas through [onDelta]. */
interface AiProvider {
  val id: String

  /** Configured (has a key) and switched on. */
  val enabled: Boolean

  fun supports(modality: Modality): Boolean

  fun model(modality: Modality): String

  /** Estimated USD per 1k tokens in/out; 0 on free tiers. */
  val costPer1kIn: Double
    get() = 0.0

  val costPer1kOut: Double
    get() = 0.0

  suspend fun stream(request: ProviderRequest, onDelta: suspend (String) -> Unit): ProviderResult
}
