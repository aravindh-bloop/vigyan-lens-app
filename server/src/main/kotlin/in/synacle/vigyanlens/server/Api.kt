package `in`.synacle.vigyanlens.server

import kotlinx.serialization.Serializable

// Request bodies. The app's ai/cloud client sends exactly these (see docs/CONTRACTS.md, "Server API").

@Serializable
data class TutorStreamRequest(val system: String, val user: String, val maxTokens: Int = 60, val experimentId: String? = null)

@Serializable
data class ShowLearnRequest(
  val imageJpegBase64: String,
  /** "parts" (fast first result) or "details" (x-ray, steps, links, quiz). */
  val stage: String = "parts",
  val objectHint: String? = null,
  val language: String = "en",
)

@Serializable
data class ScanRequest(val imageJpegBase64: String? = null, val text: String? = null, val language: String = "en")

@Serializable
data class PlanRequest(val topic: String, val tags: List<String> = emptyList(), val language: String = "en")

@Serializable
data class DoneEvent(val provider: String, val model: String, val cached: Boolean, val latencyMs: Long, val repaired: Boolean = false)

@Serializable
data class ErrorEvent(val code: String, val message: String)

@Serializable
data class DeltaEvent(val text: String)
