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

/** Google Gemini `streamGenerateContent` over SSE. Free tier: cost 0. */
class GeminiProvider(
  private val apiKey: String?,
  private val textModel: String,
  private val visionModel: String,
  private val client: HttpClient,
  private val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta",
) : AiProvider {
  override val id = "gemini"
  override val enabled: Boolean
    get() = !apiKey.isNullOrBlank()

  override fun supports(modality: Modality) = true

  override fun model(modality: Modality) = if (modality == Modality.VISION) visionModel else textModel

  override suspend fun stream(request: ProviderRequest, onDelta: suspend (String) -> Unit): ProviderResult {
    val model = model(request.modality)
    val body = buildJsonObject {
      putJsonObject("systemInstruction") { putJsonArray("parts") { addJsonObject { put("text", request.system) } } }
      putJsonArray("contents") {
        addJsonObject {
          put("role", "user")
          putJsonArray("parts") {
            request.imageJpeg?.let { img ->
              addJsonObject {
                putJsonObject("inline_data") {
                  put("mime_type", "image/jpeg")
                  put("data", Base64.getEncoder().encodeToString(img))
                }
              }
            }
            addJsonObject { put("text", request.user) }
          }
        }
      }
      putJsonObject("generationConfig") {
        put("maxOutputTokens", request.maxTokens)
        put("temperature", request.temperature)
        if (request.json) put("responseMimeType", "application/json")
        // Short answers: no hidden "thinking" budget eating the output tokens.
        putJsonObject("thinkingConfig") { put("thinkingBudget", 0) }
      }
    }
    val text = StringBuilder()
    var tokensIn = 0
    var tokensOut = 0
    client.preparePost("$baseUrl/models/$model:streamGenerateContent?alt=sse") {
      header("x-goog-api-key", apiKey)
      contentType(ContentType.Application.Json)
      setBody(body.toString())
    }
      .execute { resp ->
        val status = resp.status.value
        if (status !in 200..299) {
          throw ProviderException("gemini HTTP $status: ${resp.bodyAsText().take(200)}", status, isRetryable(status), retryAfterMs(resp.headers["retry-after"]))
        }
        resp.bodyAsChannel().forEachSseData { data ->
          val obj = Json.parseToJsonElement(data).jsonObject
          obj["candidates"]?.jsonArray?.firstOrNull()?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray?.forEach { p ->
            val t = p.jsonObject["text"]?.jsonPrimitive?.contentOrNull
            if (!t.isNullOrEmpty()) {
              text.append(t)
              onDelta(t)
            }
          }
          (obj["usageMetadata"] as? JsonObject)?.let {
            tokensIn = it["promptTokenCount"]?.jsonPrimitive?.intOrNull ?: tokensIn
            tokensOut = it["candidatesTokenCount"]?.jsonPrimitive?.intOrNull ?: tokensOut
          }
        }
      }
    return ProviderResult(id, model, text.toString(), tokensIn, tokensOut)
  }
}
