package `in`.synacle.vigyanlens

import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.lifecycleScope
import `in`.synacle.vigyanlens.platform.speech.api.Speaker
import `in`.synacle.vigyanlens.platform.speech.api.SpeechInput
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import `in`.synacle.vigyanlens.ai.llm.api.BenchPromptKind
import `in`.synacle.vigyanlens.feature.heroes.debug.LabAutoplayOptions
import `in`.synacle.vigyanlens.navigation.VigyanLensNavHost

/** Single activity; every screen is a Compose destination in [VigyanLensNavHost]. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
  @Inject lateinit var speechInput: SpeechInput
  @Inject lateinit var speaker: Speaker

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    // Debug only: `--es speech_check 1` logs TTS voices and speech recognition support (VL_SPEECH).
    if (BuildConfig.DEBUG && intent?.getStringExtra(EXTRA_SPEECH_CHECK) != null) speechCheck()
    enableEdgeToEdge()
    // Debug only: `adb shell am start -n <pkg>/in.synacle.vigyanlens.MainActivity
    //   --es bench_models qwen3.5-0.8b-int8,gemma-4-e2b-it` opens the LLM bench and runs it.
    val benchModels =
      if (BuildConfig.DEBUG) intent?.getStringExtra(EXTRA_BENCH_MODELS)?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
      else null
    // Debug only: `--es bench_kinds TUTOR` (comma list of BenchPromptKind) limits the prompts.
    val benchKinds =
      if (BuildConfig.DEBUG) intent?.getStringExtra(EXTRA_BENCH_KINDS)?.split(',')
        ?.mapNotNull { k -> BenchPromptKind.entries.firstOrNull { it.name == k.trim().uppercase() } }?.toSet()
      else null
    // Debug only: `--es cloud_check all` opens Cloud check and runs health, tutor and vision.
    val cloudCheck = if (BuildConfig.DEBUG) intent?.getStringExtra(EXTRA_CLOUD_CHECK) else null
    // Debug only: `--es lab_debug phys-pendulum [--ez lab_demo true]` opens the debug lab.
    val lab = if (BuildConfig.DEBUG) intent?.getStringExtra(EXTRA_LAB_DEBUG) else null
    val labDemo = BuildConfig.DEBUG && intent?.getBooleanExtra(EXTRA_LAB_DEMO, false) == true
    // `--ez lab_autoplay true` plays the experiment through the public lab API and logs every phase (VL_DebugLab).
    //   `--ez lab_wait_ai true` waits for the personalised lines, `--ez lab_ask true` asks the tutor a question,
    //   `--ei lab_minutes N` repeats the run for N minutes (thermal run).
    val labAuto =
      if (BuildConfig.DEBUG && intent?.getBooleanExtra(EXTRA_LAB_AUTOPLAY, false) == true)
        LabAutoplayOptions(
          waitForAi = intent.getBooleanExtra(EXTRA_LAB_WAIT_AI, false),
          ask = intent.getBooleanExtra(EXTRA_LAB_ASK, false),
          minutes = intent.getIntExtra(EXTRA_LAB_MINUTES, 0),
        )
      else null
    setContent { VigyanLensNavHost(autoBenchModels = benchModels, autoBenchKinds = benchKinds, autoCloudCheck = cloudCheck != null, autoLab = lab, labDemo = labDemo, labAuto = labAuto) }
  }

  private fun speechCheck() {
    lifecycleScope.launch {
      val caps = withContext(Dispatchers.IO) { speechInput.capabilities() }
      Log.i("VL_SPEECH", "capabilities: $caps")
      val ready = speaker.prepare()
      Log.i("VL_SPEECH", "speaker prepared: $ready, state ${speaker.state.value}")
      if (ready) {
        val t0 = SystemClock.elapsedRealtime()
        speaker.speakStream(flowOf("The pendulum swings back and forth. ", "Gravity pulls it to the middle."))
        Log.i("VL_SPEECH", "spoke two sentences in ${SystemClock.elapsedRealtime() - t0} ms")
      }
    }
  }

  companion object {
    const val EXTRA_SPEECH_CHECK = "speech_check"
    const val EXTRA_LAB_DEBUG = "lab_debug"
    const val EXTRA_LAB_DEMO = "lab_demo"
    const val EXTRA_LAB_AUTOPLAY = "lab_autoplay"
    const val EXTRA_LAB_WAIT_AI = "lab_wait_ai"
    const val EXTRA_LAB_ASK = "lab_ask"
    const val EXTRA_LAB_MINUTES = "lab_minutes"
    const val EXTRA_BENCH_MODELS = "bench_models"
    const val EXTRA_BENCH_KINDS = "bench_kinds"
    const val EXTRA_CLOUD_CHECK = "cloud_check"
  }
}
