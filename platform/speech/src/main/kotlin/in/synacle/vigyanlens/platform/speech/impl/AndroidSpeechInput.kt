package `in`.synacle.vigyanlens.platform.speech.impl

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.platform.speech.api.HeardSpeech
import `in`.synacle.vigyanlens.platform.speech.api.SpeechCapabilities
import `in`.synacle.vigyanlens.platform.speech.api.SpeechInput
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

/** [SpeechInput] over SpeechRecognizer: the on-device recogniser when available (API 31+). */
@Singleton
internal class AndroidSpeechInput @Inject constructor(@ApplicationContext private val context: Context, private val dispatchers: AppDispatchers) : SpeechInput {
  private fun onDeviceAvailable() =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)

  override fun capabilities(): SpeechCapabilities {
    // Probe TTS voices with a short-lived engine (debug/diagnostics only; may take ~1 s).
    val latch = CountDownLatch(1)
    var ok = false
    val tts = TextToSpeech(context) { ok = it == TextToSpeech.SUCCESS; latch.countDown() }
    latch.await(5, TimeUnit.SECONDS)
    val voice = if (ok) AndroidSpeaker.chooseVoice(tts) else null
    val offline = if (ok) runCatching { tts.voices }.getOrNull().orEmpty().filter { !it.isNetworkConnectionRequired && it.locale == voice?.locale }.map { it.name } else emptyList()
    val engine = if (ok) tts.defaultEngine else null
    tts.shutdown()
    return SpeechCapabilities(
      ttsEngine = engine,
      ttsLocale = voice?.locale?.toLanguageTag(),
      offlineVoices = offline,
      recognitionAvailable = SpeechRecognizer.isRecognitionAvailable(context),
      onDeviceRecognitionAvailable = onDeviceAvailable(),
    )
  }

  override fun listen(): Flow<HeardSpeech> =
    callbackFlow {
        val recognizer =
          if (onDeviceAvailable()) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
          else SpeechRecognizer.createSpeechRecognizer(context)
        recognizer.setRecognitionListener(
          object : RecognitionListener {
            override fun onPartialResults(partialResults: Bundle) {
              first(partialResults)?.let { trySend(HeardSpeech.Partial(it)) }
            }

            override fun onResults(results: Bundle) {
              trySend(first(results)?.let { HeardSpeech.Final(it) } ?: HeardSpeech.Failed("nothing heard"))
              close()
            }

            override fun onError(error: Int) {
              trySend(HeardSpeech.Failed(reason(error)))
              close()
            }

            override fun onRmsChanged(rmsdB: Float) {
              trySend(HeardSpeech.Level(rmsdB))
            }

            override fun onReadyForSpeech(params: Bundle?) {}

            override fun onBeginningOfSpeech() {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {}

            override fun onEvent(eventType: Int, params: Bundle?) {}
          }
        )
        recognizer.startListening(
          Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale("en", "IN").toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
          }
        )
        awaitClose {
          recognizer.cancel()
          recognizer.destroy()
        }
      }
      .flowOn(dispatchers.main) // SpeechRecognizer must be used on the main thread

  private fun first(b: Bundle): String? = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.ifEmpty { null }

  private fun reason(e: Int) =
    when (e) {
      SpeechRecognizer.ERROR_NO_MATCH -> "no match"
      SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "no speech"
      SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "microphone permission missing"
      SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "needs network on this phone"
      SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "en-IN not available"
      else -> "recogniser error $e"
    }
}
