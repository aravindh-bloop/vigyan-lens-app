package `in`.synacle.vigyanlens.ai.llm.impl

import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.ResponseFormat
import com.google.ai.edge.litertlm.SamplerConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.ai.llm.api.LlmBackend
import `in`.synacle.vigyanlens.gallery.common.ImageUtils
import `in`.synacle.vigyanlens.gallery.data.Accelerator
import `in`.synacle.vigyanlens.gallery.data.ConfigKeys
import `in`.synacle.vigyanlens.gallery.data.Model
import `in`.synacle.vigyanlens.gallery.data.ModelDownloadInfo
import `in`.synacle.vigyanlens.gallery.data.createLlmChatConfigs
import `in`.synacle.vigyanlens.gallery.ui.llmchat.LlmChatModelHelper
import `in`.synacle.vigyanlens.gallery.ui.llmchat.LlmModelInstance
import java.io.File
import java.util.concurrent.Executors
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

/**
 * [LlmRuntime] over LiteRT-LM. Gallery's helper (third_party/gallery) creates and frees the
 * engine; conversations are ours, because we need two things the helper does not do:
 * - **prefix reuse** (D-032): one base conversation per system prompt, created with
 *   `prefillPrefaceOnInit`, so the prompt is prefilled once; each turn runs on `base.clone()`;
 * - **constrained JSON**: the schema goes to `sendMessageAsync(responseFormat = json(schema))` on
 *   a conversation created with `enableResponseFormat` (the helper accepted a schema but dropped it).
 *
 * This is the only class in the app that touches Gallery or LiteRT-LM classes.
 */
internal class GalleryLlmRuntime @Inject constructor(@ApplicationContext private val context: Context) :
  LlmRuntime {
  private var model: Model? = null
  private var engine: Engine? = null
  private var sampler: SamplerConfig? = null
  private val bases = HashMap<String, Conversation>()
  private var prefix: Conversation? = null
  private var prefixSpec: Pair<String, Boolean>? = null
  private var structured = false

  private val lock = Any() // a cancel racing a close crashes natively
  @Volatile private var active: Conversation? = null
  // Conversation.close() must not run on a LiteRT-LM callback thread (it would join itself).
  private val closer = Executors.newSingleThreadExecutor { r -> Thread(r, "llm-close").apply { isDaemon = true } }

  override fun load(path: String, backend: LlmBackend, supportImage: Boolean, maxContextTokens: Int): String? {
    val accelerator =
      when (backend) {
        LlmBackend.CPU -> Accelerator.CPU
        LlmBackend.GPU -> Accelerator.GPU
        LlmBackend.NPU -> Accelerator.NPU
      }
    val m =
      Model(
        name = "vigyan-tutor",
        downloadInfo = ModelDownloadInfo(localModelFilePathOverride = path),
        configs =
          createLlmChatConfigs(
            defaultMaxToken = maxContextTokens,
            defaultTopK = TOP_K,
            defaultTopP = TOP_P,
            defaultTemperature = TEMPERATURE,
            accelerators = listOf(accelerator),
          ),
        supportImage = supportImage,
      )
    m.preProcess()
    // The vision encoder follows the text backend: Gallery defaults it to GPU, which fails on
    // phones where we chose CPU (measured: "Failed to invoke the compiled model" on Adreno 610).
    m.configValues = m.configValues + (ConfigKeys.VISION_ACCELERATOR.label to accelerator.label)
    var error: String? = null
    LlmChatModelHelper.initialize(
      context = context,
      model = m,
      taskId = TASK_ID,
      supportImage = supportImage,
      supportAudio = false,
      onDone = { error = it.ifEmpty { null } },
      systemInstruction = null,
    )
    if (error != null) return error
    val instance = m.instance as? LlmModelInstance ?: return "engine not created"
    // The helper's own conversation is unused: free it.
    synchronized(instance.conversationLock) {
      runCatching { instance.conversation?.close() }
      instance.conversation = null
    }
    model = m
    engine = instance.engine
    val debuggable = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    reusePrefix = !(debuggable && File(context.filesDir, "debug_no_prefix_reuse").exists())
    Log.i(TAG, "prefix reuse ${if (reusePrefix) "on" else "OFF (debug A/B switch)"}")
    sampler =
      if (backend == LlmBackend.NPU) null
      else SamplerConfig(topK = TOP_K, topP = TOP_P.toDouble(), temperature = TEMPERATURE.toDouble())
    return null
  }

  /**
   * Debug A/B switch for measuring prefix reuse (D-032): in a debuggable build, the file
   * `files/debug_no_prefix_reuse` makes every turn a fresh conversation that prefills the prefix
   * again (the pre-D-032 behaviour). Read once per model load.
   */
  private var reusePrefix = true

  override fun usePrefix(systemPrompt: String, structured: Boolean) {
    val e = engine ?: return
    if (!reusePrefix) {
      prefixSpec = systemPrompt to structured
      prefix = null
      this.structured = structured
      return
    }
    val key = (if (structured) "J|" else "T|") + systemPrompt
    prefix =
      bases.getOrPut(key) {
        val t0 = SystemClock.elapsedRealtime()
        newConversation(e, systemPrompt, structured, prefill = true)
          .also {
            // Measured prefix size and prefill time, for PERF.md (logcat VL_LlmRuntime).
            Log.i(TAG, "prefix prefilled: ${runCatching { it.getTokenCount() }.getOrDefault(-1)} tokens in ${SystemClock.elapsedRealtime() - t0} ms (structured=$structured)")
          }
      }
    this.structured = structured
  }

  private fun newConversation(e: Engine, systemPrompt: String, structured: Boolean, prefill: Boolean): Conversation =
    e.createConversation(
      ConversationConfig(
        systemInstruction = Contents.of(systemPrompt),
        samplerConfig = sampler,
        prefillPrefaceOnInit = prefill,
        enableResponseFormat = structured,
      )
    )

  override fun send(text: String, image: Bitmap?, maxOutputTokens: Int, jsonSchema: String?, listener: LlmRuntime.Listener) {
    val turn =
      try {
        val base = prefix
        val spec = prefixSpec
        val e = engine
        when {
          base != null -> base.clone()
          !reusePrefix && spec != null && e != null -> newConversation(e, spec.first, spec.second, prefill = false)
          else -> return listener.onError("model not loaded")
        }
      } catch (e: Exception) {
        return listener.onError("conversation failed: ${e.message}")
      }
    active = turn
    val contents = ArrayList<Content>(2)
    if (image != null) contents += Content.ImageBytes(ImageUtils.encodeTga(image))
    contents += Content.Text(text)
    val format = if (structured && jsonSchema != null) ResponseFormat.json(jsonSchema) else null

    fun finish() {
      synchronized(lock) { if (active === turn) active = null }
      closer.execute { synchronized(lock) { runCatching { turn.close() } } }
    }
    try {
      turn.sendMessageAsync(
        Contents.of(contents),
        object : MessageCallback {
          override fun onMessage(message: Message) {
            val t = message.toString()
            if (t.isNotEmpty()) listener.onChunk(t)
          }

          override fun onDone() {
            finish()
            listener.onDone()
          }

          override fun onError(throwable: Throwable) {
            finish()
            if (throwable is CancellationException) listener.onDone()
            else listener.onError(throwable.message ?: "inference failed")
          }
        },
        mapOf("enable_thinking" to false),
        maxOutputToken = maxOutputTokens,
        responseFormat = format,
      )
    } catch (e: Exception) {
      finish()
      listener.onError(e.message ?: "send failed")
    }
  }

  override fun stop() {
    synchronized(lock) {
      try {
        active?.cancelProcess()
      } catch (e: Exception) {
        Log.w(TAG, "cancel failed: ${e.message}")
      }
    }
  }

  override fun unload() {
    stop()
    synchronized(lock) {
      active = null
      for (c in bases.values) runCatching { c.close() }
    }
    bases.clear()
    prefix = null
    prefixSpec = null
    engine = null
    val m = model ?: return
    LlmChatModelHelper.cleanUp(m) {}
    model = null
  }

  companion object {
    private const val TAG = "VL_LlmRuntime"
    private const val TASK_ID = "vigyan_tutor"
    // Low temperature: short factual explanations, not creative writing.
    private const val TOP_K = 40
    private const val TOP_P = 0.9f
    private const val TEMPERATURE = 0.4f
  }
}
