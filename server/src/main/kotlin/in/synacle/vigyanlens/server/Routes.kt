package `in`.synacle.vigyanlens.server

import `in`.synacle.vigyanlens.server.providers.Modality
import `in`.synacle.vigyanlens.server.providers.ProviderRequest
import `in`.synacle.vigyanlens.server.providers.ProviderResult
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.header
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondFile
import io.ktor.server.response.respondText
import io.ktor.server.response.respondTextWriter
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import java.io.File
import java.io.Writer
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

/** Upper bounds on what one request may cost (tutor replies stay short, PERFORMANCE_RULES §9). */
private const val TUTOR_MAX_TOKENS = 120
private const val MAX_IMAGE_BYTES = 600_000 // a 768 px JPEG at q~70 is ~60-150 KB
private const val MAX_TEXT_CHARS = 8_000

private const val JSON_SYSTEM =
  "You are the content engine of a science app for Class 6-8 students in India. Reply with exactly one JSON object " +
    "that matches the JSON schema below. Short, simple, correct text. No markdown, no prose outside the JSON.\nSchema:\n"

fun Route.apiRoutes(deps: ServerDeps) {
  get("/health") { call.respondText("""{"status":"ok"}""", ContentType.Application.Json) }

  get("/stats") { call.respondText(json.encodeToString(Stats.serializer(), deps.log.stats()), ContentType.Application.Json) }

  get("/packs/{id}/manifest") {
    val id = call.parameters["id"].orEmpty()
    if (!Regex("^pack-[a-z0-9-]+@[0-9]+$").matches(id)) return@get call.respondText("bad pack id", status = HttpStatusCode.BadRequest)
    val f = File(deps.config.packsDir, "$id/manifest.json")
    if (!f.exists()) return@get call.respondText("not found", status = HttpStatusCode.NotFound)
    call.respondFile(f)
  }

  post("/tutor/stream") {
    val req = call.parse(TutorStreamRequest.serializer()) ?: return@post
    if (req.system.length + req.user.length > MAX_TEXT_CHARS) return@post call.badRequest("prompt too long")
    val max = req.maxTokens.coerceIn(1, TUTOR_MAX_TOKENS)
    val p = ProviderRequest(Modality.TEXT, req.system, req.user, null, max, temperature = 0.3)
    call.streamTask(deps, "tutor", ResponseCache.key("tutor", req.system, req.user, max), p, schema = null)
  }

  post("/vision/showlearn") {
    val req = call.parse(ShowLearnRequest.serializer()) ?: return@post
    val image = call.decodeImage(req.imageJpegBase64) ?: return@post
    val (schema, user, max) =
      when (req.stage) {
        "parts" ->
          Triple(
            Schemas.PARTS,
            "Identify the main object in this photo for a Class 6-8 student" +
              (req.objectHint?.let { " (the app thinks it is: $it)" } ?: "") +
              ". List up to 8 visible parts: short name, one-line role, and its box [x0, y0, x1, y1] normalised 0..1.",
            400,
          )
        "details" ->
          Triple(
            Schemas.DETAILS,
            "The photo shows ${req.objectHint ?: "an everyday object"}. Give an x-ray of its insides as up to 12 simple " +
              "shapes, 3 to 5 short steps of how it works, up to 4 links to physics/chemistry/biology/maths, and 3 quiz questions.",
            700,
          )
        else -> return@post call.badRequest("stage must be parts or details")
      }
    val p = ProviderRequest(Modality.VISION, JSON_SYSTEM + deps.schemas.text(schema), user + language(req.language), image, max, 0.2, json = true)
    call.streamTask(deps, "showlearn-${req.stage}", ResponseCache.key("showlearn", req.stage, req.objectHint, req.language, image), p, schema)
  }

  post("/vision/scan") {
    val req = call.parse(ScanRequest.serializer()) ?: return@post
    val image = req.imageJpegBase64?.let { call.decodeImage(it) ?: return@post }
    val text = req.text?.take(MAX_TEXT_CHARS)
    if (image == null && text.isNullOrBlank()) return@post call.badRequest("send imageJpegBase64 or text")
    val user =
      (if (text != null) "Text read from a school science or maths textbook page:\n\"$text\"\n" else "This photo is a school textbook page.\n") +
        "Give the topic, the school subject (physics, chemistry, biology or maths) and up to 8 short concept tags."
    val p = ProviderRequest(if (image != null) Modality.VISION else Modality.TEXT, JSON_SYSTEM + deps.schemas.text(Schemas.CONCEPTS), user, image, 200, 0.1, json = true)
    call.streamTask(deps, "scan", ResponseCache.key("scan", image, text), p, Schemas.CONCEPTS)
  }

  post("/plan/lesson") {
    val req = call.parse(PlanRequest.serializer()) ?: return@post
    if (req.topic.isBlank() || req.topic.length > 120) return@post call.badRequest("topic must be 1..120 chars")
    val user =
      "Plan a short hands-on lesson for Class 6-8 students on: ${req.topic}" +
        (if (req.tags.isNotEmpty()) " (concepts: ${req.tags.joinToString()})" else "") +
        ". Fill every phase with one or two short sentences a child understands. Pick the generic AR scene that fits best." +
        " Never invent measured numbers." + language(req.language)
    val p = ProviderRequest(Modality.TEXT, JSON_SYSTEM + deps.schemas.text(Schemas.PLAN), user, null, 900, 0.4, json = true)
    call.streamTask(deps, "plan", ResponseCache.key("plan", req.topic.lowercase().trim(), req.tags, req.language), p, Schemas.PLAN)
  }
}

private fun language(code: String) = if (code == "ta") " Write all text fields in Tamil." else ""

private suspend fun <T> ApplicationCall.parse(serializer: kotlinx.serialization.KSerializer<T>): T? =
  try {
    json.decodeFromString(serializer, receiveText())
  } catch (e: Exception) {
    badRequest("invalid body: ${e.message?.take(120)}")
    null
  }

private suspend fun ApplicationCall.badRequest(msg: String) =
  respondText(json.encodeToString(ErrorEvent.serializer(), ErrorEvent("invalid", msg)), ContentType.Application.Json, HttpStatusCode.BadRequest)

private suspend fun ApplicationCall.decodeImage(b64: String): ByteArray? {
  val bytes =
    try {
      Base64.getDecoder().decode(b64)
    } catch (e: IllegalArgumentException) {
      badRequest("image is not base64")
      return null
    }
  if (bytes.size > MAX_IMAGE_BYTES) {
    badRequest("image too large (${bytes.size} bytes); downscale to <= 768 px JPEG q~70")
    return null
  }
  return bytes
}

private fun Writer.event(name: String, data: String) {
  write(sseEvent(name, data))
  flush()
}

/**
 * One SSE event. Every line of [data] gets its own `data:` prefix (SSE spec); a provider's
 * pretty-printed JSON otherwise reaches the client as just its first line.
 */
internal fun sseEvent(name: String, data: String): String = buildString {
  append("event: ").append(name).append('\n')
  for (line in data.split('\n')) append("data: ").append(line.removeSuffix("\r")).append('\n')
  append('\n')
}

/**
 * Runs one AI task and streams it as server-sent events:
 * `delta` (text as it arrives), `result` (validated JSON, JSON tasks only), then `done` or `error`.
 * Cache hit -> replayed instantly. Invalid JSON -> one repair retry -> error.
 */
private suspend fun ApplicationCall.streamTask(deps: ServerDeps, task: String, cacheKey: String, request: ProviderRequest, schema: String?) {
  val session = request.headerSession(this)
  if (!deps.limiter.tryAcquire(session)) {
    deps.log.add(RequestRecord(RequestLog.now(), task, "-", "-", 0, 0, 0, false, 0.0, "rate_limited"))
    respondText(json.encodeToString(ErrorEvent.serializer(), ErrorEvent("rate_limited", "too many requests; try again in a minute")), ContentType.Application.Json, HttpStatusCode.TooManyRequests)
    return
  }
  val t0 = System.currentTimeMillis()
  deps.cache.get(cacheKey)?.let { cached ->
    respondTextWriter(ContentType.Text.EventStream) {
      if (schema == null) event("delta", json.encodeToString(DeltaEvent.serializer(), DeltaEvent(cached))) else event("result", cached)
      event("done", json.encodeToString(DoneEvent.serializer(), DoneEvent("cache", "-", true, System.currentTimeMillis() - t0)))
    }
    deps.log.add(RequestRecord(RequestLog.now(), task, "cache", "-", 0, 0, System.currentTimeMillis() - t0, true, 0.0, "ok"))
    return
  }
  respondTextWriter(ContentType.Text.EventStream) {
    val writer = this
    var result: ProviderResult? = null
    var repaired = false
    try {
      result = deps.chainFor(request.modality).stream(request) { d -> withContext(Dispatchers.IO) { writer.event("delta", json.encodeToString(DeltaEvent.serializer(), DeltaEvent(d))) } }
      var final = result.text
      if (schema != null) {
        var (obj, problems) = deps.schemas.check(schema, result.text)
        if (obj == null) {
          // One repair retry: show the model its own reply and what is wrong.
          repaired = true
          val fix =
            request.copy(
              user = "Your previous reply did not match the schema. Problems: " +
                problems.take(8).joinToString("; ") { "${it.path} ${it.message}" } +
                "\nPrevious reply:\n${result.text.take(4000)}\nReturn the corrected JSON object only.",
            )
          writer.event("repair", "{}")
          result = deps.chainFor(fix.modality).stream(fix) { d -> withContext(Dispatchers.IO) { writer.event("delta", json.encodeToString(DeltaEvent.serializer(), DeltaEvent(d))) } }
          val second = deps.schemas.check(schema, result.text)
          obj = second.first
          problems = second.second
        }
        if (obj == null) {
          writer.event("error", json.encodeToString(ErrorEvent.serializer(), ErrorEvent("invalid", "model JSON failed validation after one repair: " + problems.take(3).joinToString { it.path + " " + it.message })))
          deps.log.add(record(task, result, t0, deps, "invalid_json"))
          return@respondTextWriter
        }
        final = obj
        writer.event("result", obj)
      }
      deps.cache.put(cacheKey, final)
      writer.event("done", json.encodeToString(DoneEvent.serializer(), DoneEvent(result.provider, result.model, false, System.currentTimeMillis() - t0, repaired)))
      deps.log.add(record(task, result, t0, deps, "ok"))
    } catch (e: AllProvidersFailedException) {
      val code = if (e.message?.contains("timed out") == true) "timeout" else "unavailable"
      writer.event("error", json.encodeToString(ErrorEvent.serializer(), ErrorEvent(code, e.message ?: "unavailable")))
      deps.log.add(RequestRecord(RequestLog.now(), task, result?.provider ?: "-", result?.model ?: "-", 0, 0, System.currentTimeMillis() - t0, false, 0.0, code))
    }
  }
}

private fun record(task: String, r: ProviderResult, t0: Long, deps: ServerDeps, status: String): RequestRecord {
  val p = deps.providers.firstOrNull { it.id == r.provider }
  val cost = (p?.costPer1kIn ?: 0.0) * r.tokensIn / 1000 + (p?.costPer1kOut ?: 0.0) * r.tokensOut / 1000
  return RequestRecord(RequestLog.now(), task, r.provider, r.model, r.tokensIn, r.tokensOut, System.currentTimeMillis() - t0, false, cost, status)
}

private fun ProviderRequest.headerSession(call: ApplicationCall): String =
  call.request.header("X-Session-Id")?.take(64)?.takeIf { it.isNotBlank() } ?: "anonymous"
