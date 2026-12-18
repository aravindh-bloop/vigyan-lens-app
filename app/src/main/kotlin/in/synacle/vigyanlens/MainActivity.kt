package `in`.synacle.vigyanlens

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import `in`.synacle.vigyanlens.navigation.VigyanLensNavHost

/** Single activity; every screen is a Compose destination in [VigyanLensNavHost]. */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    // Debug only: `adb shell am start -n <pkg>/in.synacle.vigyanlens.MainActivity
    //   --es bench_models qwen3.5-0.8b-int8,gemma-4-e2b-it` opens the LLM bench and runs it.
    val benchModels =
      if (BuildConfig.DEBUG) intent?.getStringExtra(EXTRA_BENCH_MODELS)?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
      else null
    // Debug only: `--es cloud_check all` opens Cloud check and runs health, tutor and vision.
    val cloudCheck = if (BuildConfig.DEBUG) intent?.getStringExtra(EXTRA_CLOUD_CHECK) else null
    setContent { VigyanLensNavHost(autoBenchModels = benchModels, autoCloudCheck = cloudCheck != null) }
  }

  companion object {
    const val EXTRA_BENCH_MODELS = "bench_models"
    const val EXTRA_CLOUD_CHECK = "cloud_check"
  }
}
