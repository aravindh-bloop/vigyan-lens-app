package `in`.synacle.vigyanlens.platform.speech.api

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

enum class SpeakerState {
  /** No usable en-IN/en voice, or the engine failed to start. */
  UNAVAILABLE,
  IDLE,
  SPEAKING,
}

/** What the phone offers, for the debug screen and docs (no network voices are used). */
data class SpeechCapabilities(
  val ttsEngine: String?,
  val ttsLocale: String?,
  /** Names of installed offline voices for the chosen locale. */
  val offlineVoices: List<String>,
  val recognitionAvailable: Boolean,
  val onDeviceRecognitionAvailable: Boolean,
)

/**
 * Text to speech for the tutor (MASTER platform/speech; English only, D-037). Speaks a streamed
 * reply sentence by sentence, starting with the **first complete sentence** instead of waiting
 * for the whole reply (PERFORMANCE_RULES §9). Mute and skip act at once. Bind [prepare] /
 * [release] to the screen lifecycle. Implemented by BRAIN.
 */
interface Speaker {
  val state: StateFlow<SpeakerState>

  val muted: StateFlow<Boolean>

  /** Starts the TTS engine (en-IN, falling back to en). Idempotent. */
  suspend fun prepare(): Boolean

  /** Speaks each sentence of [text] as soon as it is complete; returns when all is spoken or skipped. */
  suspend fun speakStream(text: Flow<String>)

  /** Queues [text] (whole sentences). */
  fun speak(text: String)

  /** Stops the current sentence and drops the queue, immediately. */
  fun skip()

  /** Muting also skips whatever is playing. */
  fun setMuted(muted: Boolean)

  fun release()
}

sealed interface HeardSpeech {
  data class Partial(val text: String) : HeardSpeech

  data class Final(val text: String) : HeardSpeech

  /** Input level in dB for a mic animation. */
  data class Level(val rmsDb: Float) : HeardSpeech

  data class Failed(val reason: String) : HeardSpeech
}

/**
 * Speech to text for questions (en-IN), on-device recognition preferred (API 31+ when the phone
 * has it), otherwise the platform recogniser with "prefer offline". Listening runs only while
 * [listen] is collected; cancel to stop at once. Needs RECORD_AUDIO. Implemented by BRAIN.
 */
interface SpeechInput {
  fun capabilities(): SpeechCapabilities

  fun listen(): Flow<HeardSpeech>
}
