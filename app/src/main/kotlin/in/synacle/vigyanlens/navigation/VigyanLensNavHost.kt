package `in`.synacle.vigyanlens.navigation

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
import `in`.synacle.vigyanlens.debugtools.LlmBenchScreen

/**
 * App navigation. Destinations are added as feature modules land; the theme moves to
 * core/designsystem when the WORLD side ships it.
 */
@Composable
fun VigyanLensNavHost(autoBenchModels: List<String>? = null) {
  val navController = rememberNavController()
  MaterialTheme(colorScheme = darkColorScheme()) {
    Surface(modifier = Modifier.fillMaxSize()) {
      NavHost(navController = navController, startDestination = if (autoBenchModels != null) Routes.LLM_BENCH else Routes.HOME) {
        composable(Routes.HOME) { ShellHome(onDebugTools = { navController.navigate(Routes.LLM_BENCH) }) }
        // Developer tools: compiled out of release by R8 (BuildConfig.DEBUG is a constant).
        if (BuildConfig.DEBUG) {
          composable(Routes.LLM_BENCH) { LlmBenchScreen(autoRunModels = autoBenchModels) }
        }
      }
    }
  }
}

object Routes {
  const val HOME = "home"
  const val LLM_BENCH = "debug/llm-bench"
}

@Composable
private fun ShellHome(onDebugTools: () -> Unit) {
  Column(
    modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineLarge)
    Text(stringResource(R.string.app_tagline), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.shell_placeholder), style = MaterialTheme.typography.bodyMedium)
    if (BuildConfig.DEBUG) {
      OutlinedButton(onClick = onDebugTools) { Text(stringResource(R.string.debug_tools) + ": LLM Bench") }
    }
  }
}
