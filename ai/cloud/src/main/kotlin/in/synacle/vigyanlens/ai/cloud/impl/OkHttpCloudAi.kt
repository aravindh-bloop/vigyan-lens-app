package `in`.synacle.vigyanlens.ai.cloud.impl

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.ai.cloud.api.CloudAi
import `in`.synacle.vigyanlens.ai.cloud.api.CloudConfig
import `in`.synacle.vigyanlens.ai.cloud.api.CloudException
import `in`.synacle.vigyanlens.ai.cloud.api.CloudPartial
import `in`.synacle.vigyanlens.ai.cloud.api.CloudRequest
import `in`.synacle.vigyanlens.ai.cloud.api.ShowLearnStage
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.Outcome
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Where the on-device cache lives and the per-install session id (seam for JVM tests). */
internal interface CloudStorage {
  val cacheDir: File
  val sessionId: String
}

internal class AndroidCloudStorage @Inject constructor(@ApplicationContext context: Context) : CloudStorage {
  override val cacheDir = File(context.cacheDir, "cloud").apply { mkdirs() }
  override val sessionId: String =
    context.getSharedPreferences("cloud", Context.MODE_PRIVATE).let { p ->
      p.getString("session", null) ?: UUID.randomUUID().toString().also { p.edit().putString("session", it).apply() }
    }
}

/** Pluggable image encoding so JVM tests need no Bitmap. */
internal fun interface ImageEncoder {
  /** Downscale to <= 768 px on the long side and JPEG-encode at q~70. */
  fun encode(bitmap: Bitmap): ByteArray
}

internal class AndroidImageEncoder @Inject constructor() : ImageEncoder {
  override fun encode(bitmap: Bitmap): ByteArray {
    val (w, h) = downscaledSize(bitmap.width, bitmap.height, MAX_SIDE)
    val scaled = if (w == bitmap.width && h == bitmap.height) bitmap else Bitmap.createScaledBitmap(bitmap, w, h, true)
    return ByteArrayOutputStream().use { out ->
      scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
      if (scaled !== bitmap) scaled.recycle()
      out.toByteArray()
    }
  }

  companion object {
    const val MAX_SIDE = 768
    const val JPEG_QUALITY = 70
  }
}

/**
 * [CloudAi] over OkHttp + server-sent events. Timeouts per call: 8 s text, 12 s vision
 * (PERFORMANCE_RULES.md §1). Final results are cached on the device by a hash of the request, so a
 * repeat returns in well under 100 ms with no network. One random session id per install for the
 * server's rate limiter; no student data is sent with it.
 */
@Singleton
internal class OkHttpCloudAi
@Inject
constructor(
  private val config: CloudConfig,
  private val dispatchers: AppDispatchers,
  private val encoder: ImageEncoder,
  storage: CloudStorage,
) : CloudAi {
  private val base = OkHttpClient.Builder().connectTimeout(3, TimeUnit.SECONDS).retryOnConnectionFailure(true).build()
  private val cacheDir = storage.cacheDir.apply { mkdirs() }
  private val sessionId: String = storage.sessionId

  override val configured: Boolean
    get() = config.baseUrl.isNotBlank()

  override suspend fun health(): Outcome<Long> =
    withContext(dispatchers.io) {
      if (!configured) return@withContext Outcome.Err(AppError.Unavailable("no server configured"))
      val t0 = System.nanoTime()
      try {
        base.newBuilder().callTimeout(3, TimeUnit.SECONDS).build().newCall(Request.Builder().url(config.baseUrl.trimEnd('/') + "/health").build()).execute().use {
          if (it.isSuccessful) Outcome.Ok((System.nanoTime() - t0) / 1_000_000) else Outcome.Err(AppError.Unavailable("HTTP ${it.code}"))
        }
      } catch (e: IOException) {
        Outcome.Err(mapIo(e))
      }
    }

  override fun stream(request: CloudRequest): Flow<CloudPartial> =
    flow {
      if (!configured) throw CloudException(AppError.Unavailable("no server configured"))
      val (path, body, timeoutMs, isJson) = encode(request)
      val key = sha256(path + "\u0000" + body)
      val cached = File(cacheDir, key)
      if (cached.exists()) {
        val t0 = System.nanoTime()
        val value = cached.readText()
        emit(if (isJson) CloudPartial.Json(value) else CloudPartial.Text(value))
        emit(CloudPartial.Done("device-cache", cached = true, latencyMs = (System.nanoTime() - t0) / 1_000_000))
        return@flow
      }
      val http = base.newBuilder().callTimeout(timeoutMs, TimeUnit.MILLISECONDS).readTimeout(timeoutMs, TimeUnit.MILLISECONDS).build()
      // Evidence for the offline proof (tools/offline-test.md): every real network request, path only, never content.
      Log.i("VL_Cloud", "network request $path")
      val call =
        http.newCall(
          Request.Builder()
            .url(config.baseUrl.trimEnd('/') + path)
            .header("X-Session-Id", sessionId)
            .header("Accept", "text/event-stream")
            .post(body.toRequestBody(JSON_MEDIA))
            .build()
        )
      val text = StringBuilder()
      var result: String? = null
      try {
        call.execute().use { resp ->
          if (resp.code == 429) throw CloudException(AppError.Unavailable("rate limited"))
          if (resp.code == 400) throw CloudException(AppError.Invalid(resp.body?.string()?.take(200) ?: "bad request"))
          if (!resp.isSuccessful) throw CloudException(AppError.Unavailable("HTTP ${resp.code}"))
          val source = resp.body?.source() ?: throw CloudException(AppError.Unavailable("empty body"))
          val parser = SseParser()
          while (true) {
            currentCoroutineContext().ensureActive()
            val line = source.readUtf8Line() ?: break
            val (event, data) = parser.line(line) ?: continue
            when (event) {
              "delta" -> {
                val d = Json.parseToJsonElement(data).jsonObject["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                text.append(d)
                emit(CloudPartial.Text(d))
              }
              "result" -> {
                result = data
                emit(CloudPartial.Json(data))
              }
              "done" -> {
                val o = Json.parseToJsonElement(data).jsonObject
                val final = if (isJson) result else text.toString()
                if (final != null) store(key, final)
                emit(CloudPartial.Done(o.str("provider") ?: "?", o["cached"]?.jsonPrimitive?.booleanOrNull ?: false, o["latencyMs"]?.jsonPrimitive?.longOrNull ?: 0))
                return@use
              }
              "error" -> throw CloudException(mapServerError(Json.parseToJsonElement(data).jsonObject))
            }
          }
        }
      } catch (e: IOException) {
        call.cancel()
        throw CloudException(mapIo(e))
      }
    }
      .flowOn(dispatchers.io)

  private data class Encoded(val path: String, val body: String, val timeoutMs: Long, val json: Boolean)

  private fun encode(r: CloudRequest): Encoded =
    when (r) {
      is CloudRequest.Tutor ->
        Encoded(
          "/tutor/stream",
          buildJsonObject {
            put("system", r.system)
            put("user", r.user)
            put("maxTokens", r.maxTokens.coerceIn(1, 120))
          }.toString(),
          TEXT_TIMEOUT_MS,
          false,
        )
      is CloudRequest.ShowLearn ->
        Encoded(
          "/vision/showlearn",
          buildJsonObject {
            put("imageJpegBase64", b64(encoder.encode(r.image)))
            put("stage", if (r.stage == ShowLearnStage.PARTS) "parts" else "details")
            r.objectHint?.let { put("objectHint", it) }
          }.toString(),
          VISION_TIMEOUT_MS,
          true,
        )
      is CloudRequest.Scan ->
        Encoded(
          "/vision/scan",
          buildJsonObject {
            r.image?.let { put("imageJpegBase64", b64(encoder.encode(it))) }
            r.text?.let { put("text", it) }
          }.toString(),
          if (r.image != null) VISION_TIMEOUT_MS else TEXT_TIMEOUT_MS,
          true,
        )
      is CloudRequest.PlanLesson ->
        Encoded(
          "/plan/lesson",
          buildJsonObject {
            put("topic", r.topic)
            putJsonArray("tags") { r.tags.forEach { add(it) } }
          }.toString(),
          // Planning streams a longer JSON; the server holds the provider to 8 s, we allow the
          // stream plus a validation round-trip.
          VISION_TIMEOUT_MS,
          true,
        )
    }

  private fun store(key: String, value: String) {
    File(cacheDir, key).writeText(value)
    val files = cacheDir.listFiles() ?: return
    if (files.size > MAX_CACHE_FILES) files.sortedBy { it.lastModified() }.take(files.size - MAX_CACHE_FILES).forEach { it.delete() }
  }

  private fun JsonObject.str(k: String) = this[k]?.jsonPrimitive?.contentOrNull

  companion object {
    const val TEXT_TIMEOUT_MS = 8_000L
    const val VISION_TIMEOUT_MS = 12_000L
    private const val MAX_CACHE_FILES = 300
    private val JSON_MEDIA = "application/json".toMediaType()

    private fun b64(bytes: ByteArray): String = java.util.Base64.getEncoder().encodeToString(bytes)

    fun sha256(s: String): String = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    internal fun mapIo(e: IOException): AppError =
      when (e) {
        is UnknownHostException, is ConnectException -> AppError.Offline(e.message ?: "offline")
        is InterruptedIOException -> AppError.Timeout(e.message ?: "timed out")
        else -> AppError.Unavailable(e.message ?: "network error")
      }

    internal fun mapServerError(o: JsonObject): AppError {
      val msg = o["message"]?.jsonPrimitive?.contentOrNull ?: "server error"
      return when (o["code"]?.jsonPrimitive?.contentOrNull) {
        "timeout" -> AppError.Timeout(msg)
        "invalid" -> AppError.Invalid(msg)
        else -> AppError.Unavailable(msg)
      }
    }
  }
}
