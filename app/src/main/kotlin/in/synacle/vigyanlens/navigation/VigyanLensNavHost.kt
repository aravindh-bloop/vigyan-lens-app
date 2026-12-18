package `in`.synacle.vigyanlens.navigation

import `in`.synacle.vigyanlens.ai.llm.api.BenchPromptKind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import `in`.synacle.vigyanlens.BuildConfig
import `in`.synacle.vigyanlens.R
import `in`.synacle.vigyanlens.debugtools.CloudCheckScreen
import `in`.synacle.vigyanlens.debugtools.LlmBenchScreen
import `in`.synacle.vigyanlens.feature.heroes.debug.DebugLabScreen
import `in`.synacle.vigyanlens.feature.heroes.debug.LabAutoplayOptions

/**
 * App navigation. Destinations are added as feature modules land; the theme moves to
 * core/designsystem when the WORLD side ships it.
 */
@Composable
fun VigyanLensNavHost(
  autoBenchModels: List<String>? = null,
  autoBenchKinds: Set<BenchPromptKind>? = null,
  autoCloudCheck: Boolean = false,
  autoLab: String? = null,
  labDemo: Boolean = false,
  labAuto: LabAutoplayOptions? = null,
) {
  val navController = rememberNavController()
  MaterialTheme(colorScheme = darkColorScheme()) {
    Surface(modifier = Modifier.fillMaxSize()) {
      NavHost(navController = navController, startDestination = when {
          autoBenchModels != null -> Routes.LLM_BENCH
          autoCloudCheck -> Routes.CLOUD_CHECK
          autoLab != null -> Routes.DEBUG_LAB
          else -> Routes.HOME
        }) {
        composable(Routes.HOME) {
          ShellHome(
            onBench = { navController.navigate(Routes.LLM_BENCH) },
            onCloud = { navController.navigate(Routes.CLOUD_CHECK) },
            onLab = { navController.navigate(Routes.DEBUG_LAB) },
          )
        }
        // Developer tools: compiled out of release by R8 (BuildConfig.DEBUG is a constant).
        if (BuildConfig.DEBUG) {
          composable(Routes.LLM_BENCH) { LlmBenchScreen(autoRunModels = autoBenchModels, autoRunKinds = autoBenchKinds) }
          composable(Routes.CLOUD_CHECK) { CloudCheckScreen(autoRun = autoCloudCheck) }
          composable(Routes.DEBUG_LAB) { DebugLabScreen(experimentId = autoLab ?: "phys-pendulum", demo = labDemo, auto = labAuto) }
        }
      }
    }
  }
}

object Routes {
  const val HOME = "home"
  const val LLM_BENCH = "debug/llm-bench"
  const val CLOUD_CHECK = "debug/cloud-check"
  const val DEBUG_LAB = "debug/lab"
}

@Composable
private fun ShellHome(onBench: () -> Unit, onCloud: () -> Unit, onLab: () -> Unit) {
  Column(
    modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
    Text(stringResource(R.string.app_tagline), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.shell_placeholder), style = MaterialTheme.typography.bodyMedium)
    if (BuildConfig.DEBUG) {
      OutlinedButton(onClick = onBench) { Text(stringResource(R.string.debug_tools) + ": LLM Bench") }
      OutlinedButton(onClick = onCloud) { Text(stringResource(R.string.debug_tools) + ": Cloud check") }
      OutlinedButton(onClick = onLab) { Text(stringResource(R.string.debug_tools) + ": Pendulum lab") }
    }
  }
}
