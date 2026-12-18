package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.platform.speech.api.HeardSpeech
import `in`.synacle.vigyanlens.platform.speech.api.Speaker
import `in`.synacle.vigyanlens.platform.speech.api.SpeakerState
import `in`.synacle.vigyanlens.platform.speech.api.SpeechCapabilities
import `in`.synacle.vigyanlens.platform.speech.api.SpeechInput
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** Records what would be spoken; no audio. */
class FakeSpeaker : Speaker {
  override val state = MutableStateFlow(SpeakerState.IDLE)
  override val muted = MutableStateFlow(false)
  val spoken = mutableListOf<String>()
  var skips = 0

  override suspend fun prepare() = true

  override suspend fun speakStream(text: Flow<String>) {
    val sb = StringBuilder()
    text.collect { sb.append(it) }
    speak(sb.toString())
  }

  override fun speak(text: String) {
    if (!muted.value && text.isNotBlank()) spoken += text
  }

  override fun skip() {
    skips++
  }

  override fun setMuted(muted: Boolean) {
    this.muted.value = muted
    if (muted) skip()
  }

  override fun release() {}
}

/** Plays a scripted recognition result. */
class FakeSpeechInput(var heard: List<HeardSpeech> = listOf(HeardSpeech.Partial("why does"), HeardSpeech.Final("why does it swing"))) : SpeechInput {
  override fun capabilities() = SpeechCapabilities("fake", "en-IN", listOf("fake-voice"), recognitionAvailable = true, onDeviceRecognitionAvailable = true)

  override fun listen(): Flow<HeardSpeech> = flowOf(*heard.toTypedArray())
}
