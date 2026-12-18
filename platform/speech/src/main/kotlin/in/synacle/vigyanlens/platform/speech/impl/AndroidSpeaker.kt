package `in`.synacle.vigyanlens.platform.speech.impl

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.platform.speech.api.SpeakerState
import `in`.synacle.vigyanlens.platform.speech.api.Speaker
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [Speaker] over Android TextToSpeech. Prefers an installed **offline** en-IN voice, then any
 * offline English voice; network voices are never chosen (offline-first, and no student text
 * leaves the phone through the TTS engine).
 */
@Singleton
internal class AndroidSpeaker @Inject constructor(@ApplicationContext private val context: Context) : Speaker {
  private val _state = MutableStateFlow(SpeakerState.IDLE)
  override val state: StateFlow<SpeakerState> = _state
  private val _muted = MutableStateFlow(false)
  override val muted: StateFlow<Boolean> = _muted

  private var tts: TextToSpeech? = null
  private val initLock = Mutex()
  private val ids = AtomicInteger(0)
  private val pending = AtomicInteger(0)
  @Volatile private var idle: CompletableDeferred<Unit>? = null

  override suspend fun prepare(): Boolean =
    initLock.withLock {
      if (tts != null) return@withLock _state.value != SpeakerState.UNAVAILABLE
      val engine = suspendCancellableCoroutine { cont ->
        var t: TextToSpeech? = null
        t = TextToSpeech(context) { status -> cont.resume(if (status == TextToSpeech.SUCCESS) t else null) }
      }
      if (engine == null) {
        _state.value = SpeakerState.UNAVAILABLE
        return@withLock false
      }
      val voice = chooseVoice(engine)
      if (voice != null) engine.voice = voice else engine.language = Locale.ENGLISH
      engine.setSpeechRate(0.95f)
      engine.setOnUtteranceProgressListener(
        object : UtteranceProgressListener() {
          override fun onStart(utteranceId: String) {
            _state.value = SpeakerState.SPEAKING
            Log.i(TAG, "speaking $utteranceId")
          }

          override fun onDone(utteranceId: String) {
            Log.i(TAG, "spoken $utteranceId")
            finished()
          }

          @Deprecated("Deprecated in Java")
          override fun onError(utteranceId: String) = finished()

          override fun onStop(utteranceId: String, interrupted: Boolean) = finished()
        }
      )
      tts = engine
      Log.i(TAG, "TTS ready: engine=${engine.defaultEngine} voice=${voice?.name ?: "default en"}")
      _state.value = SpeakerState.IDLE
      true
    }

  private fun finished() {
    if (pending.decrementAndGet() <= 0) {
      pending.set(0)
      _state.value = SpeakerState.IDLE
      idle?.complete(Unit)
    }
  }

  override suspend fun speakStream(text: Flow<String>) {
    if (!prepare()) return
    val splitter = SentenceSplitter()
    text.collect { chunk -> splitter.feed(chunk).forEach(::speak) }
    splitter.flush()?.let(::speak)
    if (pending.get() > 0) (idle ?: CompletableDeferred<Unit>().also { idle = it }).await()
  }

  override fun speak(text: String) {
    val t = tts ?: return
    if (_muted.value || text.isBlank()) return
    if (pending.getAndIncrement() == 0) idle = CompletableDeferred()
    val id = "vl-${ids.incrementAndGet()}"
    Log.i(TAG, "queue $id (${text.length} chars, offline voice)") // never the text itself
    t.speak(text, TextToSpeech.QUEUE_ADD, null, id)
  }

  override fun skip() {
    tts?.stop() // drops the queue at once; onStop may not fire for queued items
    pending.set(0)
    _state.value = if (tts == null) _state.value else SpeakerState.IDLE
    idle?.complete(Unit)
  }

  override fun setMuted(muted: Boolean) {
    _muted.value = muted
    if (muted) skip()
  }

  override fun release() {
    skip()
    tts?.shutdown()
    tts = null
  }

  companion object {
    private const val TAG = "VL_Speech"
    private val EN_IN = Locale("en", "IN")

    /** Offline en-IN, else offline English; never a network voice. */
    fun chooseVoice(t: TextToSpeech): Voice? {
      val voices = runCatching { t.voices }.getOrNull().orEmpty().filter { !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
      return voices.filter { it.locale == EN_IN }.minByOrNull { it.latency }
        ?: voices.filter { it.locale.language == "en" }.minByOrNull { it.latency }
    }
  }
}
