package `in`.synacle.vigyanlens.ai.llm.impl

import android.content.Context
import android.graphics.Bitmap
import com.google.ai.edge.litertlm.Contents
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.ai.llm.api.LlmBackend
import `in`.synacle.vigyanlens.gallery.data.Accelerator
import `in`.synacle.vigyanlens.gallery.data.ConfigKeys
import `in`.synacle.vigyanlens.gallery.data.Model
import `in`.synacle.vigyanlens.gallery.data.ModelDownloadInfo
import `in`.synacle.vigyanlens.gallery.data.createLlmChatConfigs
import `in`.synacle.vigyanlens.gallery.runtime.EXTRA_CONTEXT_MAX_OUTPUT_TOKENS
import `in`.synacle.vigyanlens.gallery.ui.llmchat.LlmChatModelHelper
import javax.inject.Inject

/**
 * [LlmRuntime] over the reused Gallery LiteRT-LM helper (third_party/gallery). This is the only
 * place in the app that touches Gallery or LiteRT-LM classes.
 */
internal class GalleryLlmRuntime @Inject constructor(@ApplicationContext private val context: Context) :
  LlmRuntime {
  private var model: Model? = null
  private var supportImage = false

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
      systemInstruction = Contents.of(DefaultPromptBuilder.SYSTEM),
      enableResponseFormat = true,
    )
    if (error == null) {
      model = m
      this.supportImage = supportImage
    }
    return error
  }

  override fun resetConversation(systemPrompt: String) {
    val m = model ?: return
    LlmChatModelHelper.resetConversation(
      model = m,
      supportImage = supportImage,
      systemInstruction = Contents.of(systemPrompt),
      enableResponseFormat = true,
    )
  }

  override fun send(text: String, image: Bitmap?, maxOutputTokens: Int, jsonSchema: String?, listener: LlmRuntime.Listener) {
    val m = model ?: return listener.onError("model not loaded")
    LlmChatModelHelper.runInference(
      model = m,
      input = text,
      resultListener = { partial, done, _ -> if (done) listener.onDone() else if (partial.isNotEmpty()) listener.onChunk(partial) },
      cleanUpListener = {},
      onError = { listener.onError(it) },
      images = listOfNotNull(image),
      extraContext = mapOf(EXTRA_CONTEXT_MAX_OUTPUT_TOKENS to maxOutputTokens.toString()),
      responseJsonSchema = jsonSchema,
    )
  }

  override fun stop() {
    model?.let { LlmChatModelHelper.stopResponse(it) }
  }

  override fun unload() {
    val m = model ?: return
    LlmChatModelHelper.cleanUp(m) {}
    model = null
  }

  companion object {
    private const val TASK_ID = "vigyan_tutor"
    // Low temperature: short factual explanations, not creative writing.
    private const val TOP_K = 40
    private const val TOP_P = 0.9f
    private const val TEMPERATURE = 0.4f
  }
}
