package `in`.synacle.vigyanlens.ai.llm.impl

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Debug
import android.os.PowerManager
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.ai.llm.api.BenchEvent
import `in`.synacle.vigyanlens.ai.llm.api.BenchModelResult
import `in`.synacle.vigyanlens.ai.llm.api.BenchPrompt
import `in`.synacle.vigyanlens.ai.llm.api.BenchPromptKind
import `in`.synacle.vigyanlens.ai.llm.api.BenchPromptResult
import `in`.synacle.vigyanlens.ai.llm.api.LlmBench
import `in`.synacle.vigyanlens.ai.llm.api.LlmModels
import `in`.synacle.vigyanlens.ai.llm.api.MeasuredValue
import `in`.synacle.vigyanlens.ai.llm.api.ModelManager
import `in`.synacle.vigyanlens.ai.llm.api.PromptBuilder
import `in`.synacle.vigyanlens.ai.llm.api.TutorLanguage
import `in`.synacle.vigyanlens.ai.llm.api.TutorRequest
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.JsonSchemaLite
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import kotlin.math.max
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Debug-only LLM benchmark (Phase 1.1). For each model: load (GPU, CPU fallback) + warm-up, then
 * every prompt; records load/warm-up time, TTFT, decode tokens/s, peak PSS (sampled every 250 ms),
 * thermal status before/after, backend, full answers and JSON validity. Exports a CSV to
 * `<externalFilesDir>/bench/` and logs each row with tag `VL_BENCH`.
 *
 * Passing an empty prompt list runs the default set from assets `bench/prompts.json`.
 */
internal class DefaultLlmBench
@Inject
constructor(
  @ApplicationContext private val context: Context,
  private val engine: LiteRtTutorEngine,
  private val models: ModelManager,
  private val prompts: PromptBuilder,
  private val dispatchers: AppDispatchers,
) : LlmBench {
  private val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager

  override fun run(modelIds: List<String>, prompts: List<BenchPrompt>, kinds: Set<BenchPromptKind>): Flow<BenchEvent> =
    flow {
      val set = prompts.ifEmpty { loadDefaultPrompts() }.filter { it.kind in kinds }
      val results = ArrayList<BenchModelResult>()
      for ((i, id) in modelIds.withIndex()) {
        if (i > 0) {
          emit(BenchEvent.Progress(id, "cooling down ${COOLDOWN_MS / 1000} s"))
          delay(COOLDOWN_MS)
        }
        val r = runModel(id, set) { emit(BenchEvent.Progress(id, it)) }
        results += r
        emit(BenchEvent.ModelDone(r))
      }
      emit(BenchEvent.Finished(results, writeCsv(results)))
    }
      .flowOn(dispatchers.default)

  private suspend fun runModel(id: String, set: List<BenchPrompt>, progress: suspend (String) -> Unit): BenchModelResult =
    coroutineScope {
      val model = LlmModels.byId(id) ?: return@coroutineScope failed(id, "unknown model")
      val path = models.localPath(id) ?: return@coroutineScope failed(id, "not downloaded")
      val thermalBefore = thermal()
      var peakPssKb = 0L
      val sampler = launch(dispatchers.io) {
        while (isActive) {
          peakPssKb = max(peakPssKb, Debug.getPss())
          delay(250)
        }
      }
      try {
        engine.unload()
        progress("loading ${model.displayName}")
        val load = engine.load(model)
        val timings = engine.lastLoadTimings
        if (!load.isOk || timings == null) {
          return@coroutineScope failed(id, load.errorOrNull()?.message ?: "load failed", File(path).length())
        }
        val out = ArrayList<BenchPromptResult>()
        for (p in set) {
          progress("${p.id} (${p.kind})")
          out += runPrompt(p, model.supportsImage)
        }
        engine.unload()
        BenchModelResult(
          modelId = id,
          fileBytes = File(path).length(),
          backend = timings.backend,
          loadMs = timings.loadMs,
          warmupMs = timings.warmupMs,
          peakPssMb = (peakPssKb / 1024).toInt(),
          thermalBefore = thermalBefore,
          thermalAfter = thermal(),
          prompts = out,
        )
      } finally {
        sampler.cancel()
      }
    }

  private suspend fun runPrompt(p: BenchPrompt, vision: Boolean): BenchPromptResult {
    val language = p.request?.language ?: TutorLanguage.EN
    if (p.kind != BenchPromptKind.TUTOR && p.imageAsset != null && !vision) {
      return BenchPromptResult(p.id, language, 0, 0.0, 0, 0, "(skipped: model has no vision input)", p.kind, null)
    }
    val answer = StringBuilder()
    var valid: Boolean? = null
    try {
      when (p.kind) {
        BenchPromptKind.TUTOR -> {
          val built = prompts.build(requireNotNull(p.request) { "tutor prompt ${p.id} has no request" })
          engine.generate(built.user, p.maxTokens).collect { answer.append(it) }
        }
        BenchPromptKind.IMAGE_JSON,
        BenchPromptKind.PAGE_JSON -> {
          val schema = asset("schemas/${p.jsonSchemaAsset}")
          val image = p.imageAsset?.let { loadImage(it) }
          engine.generateStructured(requireNotNull(p.rawPrompt), schema, image, p.maxTokens).collect { answer.append(it) }
          // Same deterministic clean-up the app applies before validating (enum case, fences).
          val validator = JsonSchemaLite(schema)
          val obj = JsonSchemaLite.extractJsonObject(answer.toString())?.let { validator.normalize(it) }
          valid = obj != null && validator.validate(obj).isEmpty()
        }
      }
    } catch (e: Exception) {
      answer.append(" [error: ${e.message}]")
      if (p.kind != BenchPromptKind.TUTOR) valid = false
    }
    val s = engine.lastStats.value
    return BenchPromptResult(
      promptId = p.id,
      language = language,
      timeToFirstTokenMs = s?.timeToFirstTokenMs ?: 0,
      decodeTokensPerSecond = s?.tokensPerSecond ?: 0.0,
      outputTokens = s?.outputTokens ?: 0,
      totalMs = s?.totalMs ?: 0,
      answer = answer.toString().trim(),
      kind = p.kind,
      jsonValid = valid,
    )
  }

  private fun failed(id: String, why: String, bytes: Long = 0) =
    BenchModelResult(id, bytes, null, 0, 0, 0, thermal(), thermal(), emptyList(), error = why)

  private fun thermal(): String =
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
      when (power.currentThermalStatus) {
        PowerManager.THERMAL_STATUS_NONE -> "NONE"
        PowerManager.THERMAL_STATUS_LIGHT -> "LIGHT"
        PowerManager.THERMAL_STATUS_MODERATE -> "MODERATE"
        PowerManager.THERMAL_STATUS_SEVERE -> "SEVERE"
        PowerManager.THERMAL_STATUS_CRITICAL -> "CRITICAL"
        else -> "EMERGENCY+"
      }
    } else "n/a"

  private suspend fun asset(path: String): String = withContext(dispatchers.io) { context.assets.open(path).bufferedReader().readText() }

  /** Decodes a test image and downscales it to <= 768 px on the long side. */
  private suspend fun loadImage(name: String): Bitmap =
    withContext(dispatchers.io) {
      val raw = context.assets.open(name).use { BitmapFactory.decodeStream(it) }
      val scale = MAX_IMAGE_SIDE.toFloat() / max(raw.width, raw.height)
      if (scale >= 1f) raw
      else Bitmap.createScaledBitmap(raw, (raw.width * scale).toInt(), (raw.height * scale).toInt(), true)
    }

  private suspend fun loadDefaultPrompts(): List<BenchPrompt> = parsePrompts(asset("bench/prompts.json"))

  private suspend fun writeCsv(results: List<BenchModelResult>): String? =
    withContext(dispatchers.io) {
      val dir = context.getExternalFilesDir("bench") ?: return@withContext null
      val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
      val file = File(dir, "llm-bench-$stamp.csv")
      val rows = toCsv(results, android.os.Build.MODEL, android.os.Build.VERSION.SDK_INT)
      file.writeText(rows.joinToString("\n"))
      rows.forEach { Log.i(LOG_TAG, it) }
      Log.i(LOG_TAG, "CSV written to ${file.absolutePath}")
      file.absolutePath
    }

  companion object {
    const val LOG_TAG = "VL_BENCH"
    private const val COOLDOWN_MS = 15_000L
    private const val MAX_IMAGE_SIDE = 768

    val CSV_HEADER =
      "device,api,model_id,file_bytes,backend,load_ms,warmup_ms,peak_pss_mb,thermal_before,thermal_after," +
        "prompt_id,kind,lang,ttft_ms,decode_tok_s,output_tokens,total_ms,json_valid,error,answer"

    internal fun toCsv(results: List<BenchModelResult>, device: String, api: Int): List<String> {
      fun q(s: String) = "\"" + s.replace("\"", "\"\"").replace("\n", " ") + "\""
      val rows = arrayListOf(CSV_HEADER)
      for (r in results) {
        val head = listOf(q(device), api, r.modelId, r.fileBytes, r.backend ?: "", r.loadMs, r.warmupMs, r.peakPssMb, r.thermalBefore, r.thermalAfter)
        if (r.prompts.isEmpty()) rows += (head + listOf("", "", "", "", "", "", "", "", q(r.error ?: ""), "")).joinToString(",")
        for (p in r.prompts) {
          rows +=
            (head +
                listOf(
                  p.promptId,
                  p.kind,
                  p.language,
                  p.timeToFirstTokenMs,
                  "%.2f".format(Locale.US, p.decodeTokensPerSecond),
                  p.outputTokens,
                  p.totalMs,
                  p.jsonValid?.toString() ?: "",
                  q(r.error ?: ""),
                  q(p.answer),
                ))
              .joinToString(",")
        }
      }
      return rows
    }

    /** Parses content/bench/prompts.json (format documented in that file). */
    internal fun parsePrompts(json: String): List<BenchPrompt> {
      val root = Json.parseToJsonElement(json).jsonObject
      return root.getValue("prompts").jsonArray.map { el ->
        val o = el.jsonObject
        val kind = BenchPromptKind.valueOf(o.str("kind") ?: "TUTOR")
        val request =
          o["request"]?.jsonObject?.let { r ->
            TutorRequest(
              experimentTitle = r.str("experiment") ?: "",
              subject = r.str("subject") ?: "",
              phase = r.str("phase") ?: "analyze",
              measured =
                r["measured"]?.jsonArray?.map { mv ->
                  val m = mv.jsonObject
                  MeasuredValue(m.str("label") ?: "", m.str("value") ?: "", m.str("unit") ?: "")
                } ?: emptyList(),
              question = r.str("question") ?: "",
              language = if (r.str("language") == "ta") TutorLanguage.TA else TutorLanguage.EN,
            )
          }
        BenchPrompt(
          id = o.str("id")!!,
          kind = kind,
          request = request,
          rawPrompt = o.str("prompt"),
          jsonSchemaAsset = o.str("schema"),
          imageAsset = o.str("image"),
          maxTokens = o["maxTokens"]?.jsonPrimitive?.intOrNull ?: 60,
        )
      }
    }

    private fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
  }
}
