package `in`.synacle.vigyanlens.server.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.preparePost
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import java.util.Base64
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * OpenAI-compatible chat completions with streaming: used for Groq and for the (disabled) credits
 * provider. Vision uses `image_url` with a base64 data URL.
 */
class OpenAiCompatibleProvider(
  override val id: String,
  private val baseUrl: String,
  private val apiKey: String?,
  private val textModel: String?,
  private val visionModel: String?,
  private val switchedOn: Boolean,
  private val client: HttpClient,
  override val costPer1kIn: Double = 0.0,
  override val costPer1kOut: Double = 0.0,
) : AiProvider {
  override val enabled: Boolean
    get() = switchedOn && !apiKey.isNullOrBlank() && !textModel.isNullOrBlank()

  override fun supports(modality: Modality): Boolean =
    when (modality) {
      Modality.TEXT -> !textModel.isNullOrBlank()
      Modality.VISION -> !visionModel.isNullOrBlank()
    }

  override fun model(modality: Modality): String = (if (modality == Modality.VISION) visionModel else textModel) ?: ""

  override suspend fun stream(request: ProviderRequest, onDelta: suspend (String) -> Unit): ProviderResult {
    val model = model(request.modality)
    val body = buildJsonObject {
      put("model", model)
      put("stream", true)
      put("max_tokens", request.maxTokens)
      put("temperature", request.temperature)
      if (request.json) putJsonObject("response_format") { put("type", "json_object") }
      putJsonArray("messages") {
        addJsonObject {
          put("role", "system")
          put("content", request.system)
        }
        addJsonObject {
          put("role", "user")
          if (request.imageJpeg == null) {
            put("content", request.user)
          } else {
            putJsonArray("content") {
              addJsonObject {
                put("type", "text")
                put("text", request.user)
              }
              addJsonObject {
                put("type", "image_url")
                putJsonObject("image_url") { put("url", "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(request.imageJpeg)) }
              }
            }
          }
        }
      }
    }
    val text = StringBuilder()
    var tokensIn = 0
    var tokensOut = 0
    client.preparePost("$baseUrl/chat/completions") {
      header("Authorization", "Bearer $apiKey")
      contentType(ContentType.Application.Json)
      setBody(body.toString())
    }
      .execute { resp ->
        val status = resp.status.value
        if (status !in 200..299) {
          throw ProviderException(
            "$id HTTP $status: ${resp.bodyAsText().take(200)}",
            status,
            isRetryable(status),
            retryAfterMs(resp.headers["retry-after"]),
          )
        }
        resp.bodyAsChannel().forEachSseData { data ->
          val obj = Json.parseToJsonElement(data).jsonObject
          val delta = obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("delta")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
          if (!delta.isNullOrEmpty()) {
            text.append(delta)
            onDelta(delta)
          }
          // Usage arrives on the last chunk (OpenAI: "usage"; Groq: "x_groq.usage").
          val usage = (obj["usage"] as? JsonObject) ?: (obj["x_groq"] as? JsonObject)?.get("usage") as? JsonObject
          usage?.let {
            tokensIn = it["prompt_tokens"]?.jsonPrimitive?.intOrNull ?: tokensIn
            tokensOut = it["completion_tokens"]?.jsonPrimitive?.intOrNull ?: tokensOut
          }
        }
      }
    return ProviderResult(id, model, text.toString(), tokensIn, tokensOut)
  }
}
