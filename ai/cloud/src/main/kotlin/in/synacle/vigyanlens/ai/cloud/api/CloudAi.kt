package `in`.synacle.vigyanlens.ai.cloud.api

import android.graphics.Bitmap
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.Outcome
import kotlinx.coroutines.flow.Flow

enum class ShowLearnStage {
  /** Object name + labelled parts (content/schemas/showlearn-parts.schema.json). */
  PARTS,
  /** X-ray scene, how-it-works steps, links, quiz (showlearn-details.schema.json). */
  DETAILS,
}

/** One task for our server. Images are downscaled by the client (<= 768 px, JPEG q~70). */
sealed interface CloudRequest {
  data class Tutor(val system: String, val user: String, val maxTokens: Int = 60) : CloudRequest

  data class ShowLearn(val image: Bitmap, val stage: ShowLearnStage, val objectHint: String? = null, val language: String = "en") :
    CloudRequest

  /** A page photo, or text already read on the device (OCR), to concept tags. */
  data class Scan(val image: Bitmap? = null, val text: String? = null, val language: String = "en") : CloudRequest

  data class PlanLesson(val topic: String, val tags: List<String> = emptyList(), val language: String = "en") : CloudRequest
}

/** What arrives while a cloud task streams. */
sealed interface CloudPartial {
  /** A piece of streamed text (tutor reply, or raw JSON progress for JSON tasks). */
  data class Text(val delta: String) : CloudPartial

  /** The final JSON object, already validated by the server against the shared schema. */
  data class Json(val json: String) : CloudPartial

  data class Done(val provider: String, val cached: Boolean, val latencyMs: Long) : CloudPartial
}

/** The only exception a [CloudAi.stream] flow may fail with. */
class CloudException(val error: AppError) : Exception(error.message)

/** Where our server is; an empty [baseUrl] means no server is configured (cloud off). */
data class CloudConfig(val baseUrl: String)

/**
 * The app's only link to our server (MASTER.md ai/cloud): timeouts on every call (8 s text, 12 s
 * vision), images downscaled before upload, streamed responses, results cached on the device by
 * content hash. No API keys in the app. Implemented by BRAIN.
 */
interface CloudAi {
  val configured: Boolean

  fun stream(request: CloudRequest): Flow<CloudPartial>

  /** Round-trip time to `/health`, or why it failed. */
  suspend fun health(): Outcome<Long>
}
