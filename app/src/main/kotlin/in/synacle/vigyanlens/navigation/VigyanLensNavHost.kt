package `in`.synacle.vigyanlens.navigation

import android.util.Log
import `in`.synacle.vigyanlens.ai.llm.api.BenchPromptKind
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import `in`.synacle.vigyanlens.BuildConfig
import `in`.synacle.vigyanlens.R
import `in`.synacle.vigyanlens.core.designsystem.api.VigyanTheme
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.core.designsystem.api.VlIconButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlSpacing
import `in`.synacle.vigyanlens.debugtools.CloudCheckScreen
import `in`.synacle.vigyanlens.debugtools.LlmBenchScreen
import `in`.synacle.vigyanlens.feature.heroes.debug.DebugLabScreen
import `in`.synacle.vigyanlens.feature.heroes.debug.LabAutoplayOptions
import `in`.synacle.vigyanlens.feature.home.api.HomeSubject
import `in`.synacle.vigyanlens.feature.home.impl.HomeScreen
import `in`.synacle.vigyanlens.feature.lab.impl.LabRoute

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
  VigyanTheme {
    Surface(modifier = Modifier.fillMaxSize(), color = VlColors.Cream) {
      NavHost(
        navController = navController,
        startDestination = when {
          autoBenchModels != null -> Routes.LLM_BENCH
          autoCloudCheck -> Routes.CLOUD_CHECK
          autoLab != null -> Routes.DEBUG_LAB
          else -> Routes.HOME
        },
      ) {
        composable(Routes.HOME) {
          Box(Modifier.fillMaxSize()) {
            HomeScreen(
              onSubjectSelected = { subject ->
                Log.i("VL_Nav", "home subject ${subject.name}")
                if (subject == HomeSubject.PHYSICS) navController.navigate(Routes.LAB)
              },
            )
            if (BuildConfig.DEBUG) {
              DebugToolsMenu(
                onBench = { navController.navigate(Routes.LLM_BENCH) },
                onCloud = { navController.navigate(Routes.CLOUD_CHECK) },
                onLab = { navController.navigate(Routes.DEBUG_LAB) },
              )
            }
          }
        }
        composable(Routes.LAB) { LabRoute(experimentId = "phys-pendulum") }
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
  const val LAB = "lab"
  const val LLM_BENCH = "debug/llm-bench"
  const val CLOUD_CHECK = "debug/cloud-check"
  const val DEBUG_LAB = "debug/lab"
}

@Composable
private fun BoxScope.DebugToolsMenu(onBench: () -> Unit, onCloud: () -> Unit, onLab: () -> Unit) {
  var expanded by remember { mutableStateOf(false) }
  Box(
    modifier = Modifier
      .align(Alignment.BottomStart)
      .navigationBarsPadding()
      .padding(start = VlSpacing.screen, bottom = 130.dp),
  ) {
    VlIconButton(
      label = stringResource(R.string.debug_tools),
      onClick = { expanded = true },
      containerColor = VlColors.Cream,
    ) {
      Text("⋯", style = MaterialTheme.typography.titleLarge, color = VlColors.Ink)
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      DropdownMenuItem(text = { Text("LLM Bench") }, onClick = { expanded = false; onBench() })
      DropdownMenuItem(text = { Text("Cloud check") }, onClick = { expanded = false; onCloud() })
      DropdownMenuItem(text = { Text("Pendulum lab") }, onClick = { expanded = false; onLab() })
    }
  }
}
