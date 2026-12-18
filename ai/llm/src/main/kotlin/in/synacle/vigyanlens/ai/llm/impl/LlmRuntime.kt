package `in`.synacle.vigyanlens.ai.llm.impl

import android.graphics.Bitmap
import `in`.synacle.vigyanlens.ai.llm.api.LlmBackend

/**
 * The narrow seam between our engine and the reused Gallery/LiteRT-LM code, so the engine's
 * rules (single flight, caps, unload) are unit-tested with a fake runtime. Every call except
 * [stop] runs on the engine's dedicated model thread.
 */
internal interface LlmRuntime {
  /** Loads the model file. Returns null on success or an error message. */
  fun load(path: String, backend: LlmBackend, supportImage: Boolean, maxContextTokens: Int): String?

  /**
   * Makes [systemPrompt] the prefix of the next [send]. The first time a prefix is seen it is
   * prefilled once into a base conversation; every later turn starts from a copy of that base, so
   * the prefix is not processed again (D-032). [structured] turns accept a JSON schema.
   */
  fun usePrefix(systemPrompt: String, structured: Boolean)

  /** Streams a reply; exactly one of onDone/onError is called at the end (also after [stop]). */
  fun send(text: String, image: Bitmap?, maxOutputTokens: Int, jsonSchema: String?, listener: Listener)

  /** Cancels the running [send]; safe from any thread. */
  fun stop()

  fun unload()

  interface Listener {
    fun onChunk(text: String)

    fun onDone()

    fun onError(message: String)
  }
}
