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
import `in`.synacle.vigyanlens.feature.home.api.HomeToolAction
import `in`.synacle.vigyanlens.platform.ar.ui.ArStageScreen
import `in`.synacle.vigyanlens.platform.ar.ui.LimeArScreen
import `in`.synacle.vigyanlens.platform.ar.ui.PendulumArScreen
import `in`.synacle.vigyanlens.feature.home.impl.HomeScreen
import `in`.synacle.vigyanlens.feature.home.impl.SubjectLessonsScreen
import `in`.synacle.vigyanlens.feature.lab.impl.ChapterRoute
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
          androidx.compose.runtime.LaunchedEffect(Unit) { `in`.synacle.vigyanlens.ServerWarmUp.ping() }
          // Developer tools live in the Home settings sheet (top right), debug builds only.
          val tutorAction = HomeToolAction("Offline AI tutor", "Works with no internet") { navController.navigate(Routes.AI_TUTOR) }
          val tools = listOf(tutorAction) +
            if (BuildConfig.DEBUG)
              listOf(
                HomeToolAction("Old 9-phase lab (debug)", "The previous lab screen") { navController.navigate(Routes.lab("phys-pendulum")) },
                HomeToolAction("AR stage", "ARCore virtual lab with vessels and liquids") { navController.navigate(Routes.AR_STAGE) },
                HomeToolAction("LLM bench", "Measure the on-device models") { navController.navigate(Routes.LLM_BENCH) },
                HomeToolAction("Cloud check", "Test the server connection") { navController.navigate(Routes.CLOUD_CHECK) },
                HomeToolAction("Pendulum lab (debug)", "Plain lab screen with a simulated swing option") { navController.navigate(Routes.DEBUG_LAB) },
              )
            else emptyList()
          HomeScreen(
            onSubjectSelected = { subject ->
              Log.i("VL_Nav", "open ${subject.name}")
              // Show & Learn opens the camera: point at a fan, ask, and learn in AR (docs/SHOWLEARN_PLAN.md). Other subjects list their lessons.
              if (subject == HomeSubject.SHOW_LEARN) navController.navigate(Routes.SHOW_LEARN) else navController.navigate(Routes.subject(subject.name))
            },
            toolActions = tools,
          )
        }
        composable(Routes.CHAPTER) { entry ->
          val chapterId = entry.arguments?.getString("id") ?: "phys-pendulum"
          val context = androidx.compose.ui.platform.LocalContext.current
          val chapterHands = androidx.compose.runtime.remember(chapterId) {
            if (chapterId == "chem-limewater") `in`.synacle.vigyanlens.ar.VisionHandsPort(context) else null
          }
          androidx.compose.runtime.DisposableEffect(chapterHands) { onDispose { chapterHands?.close() } }
          ChapterRoute(
            experimentId = chapterId,
            hands = chapterHands,
            onBack = { navController.popBackStack() },
            onOpenAr = { l, t, g -> navController.navigate(Routes.arPendulum(l, t, g)) },
            onOpenLimeAr = { m, g, nc -> navController.navigate(Routes.arLime(m, g, nc)) },
            debug = BuildConfig.DEBUG,
          )
        }
        composable(Routes.AR_LIME) { entry ->
          val a = entry.arguments
          val ctx = androidx.compose.ui.platform.LocalContext.current
          val hands = androidx.compose.runtime.remember { `in`.synacle.vigyanlens.ar.VisionHandsPort(ctx) }
          val bridge: `in`.synacle.vigyanlens.ar.LimeBreathBridge = androidx.hilt.navigation.compose.hiltViewModel()
          val breathFlow = androidx.compose.runtime.remember(bridge) { bridge.breathEvents() }
          androidx.compose.runtime.DisposableEffect(Unit) { onDispose { hands.close() } }
          LimeArScreen(
            hands = hands,
            breathEvents = breathFlow,
            measuredBreaths = a?.getString("m")?.toFloatOrNull() ?: 10f,
            guessBreaths = a?.getString("g")?.toFloatOrNull() ?: 10f,
            noChange = a?.getString("nc") == "true",
            onClose = { navController.popBackStack() },
          )
        }
        composable(Routes.AR_PENDULUM) { entry ->
          val a = entry.arguments
          val ctx = androidx.compose.ui.platform.LocalContext.current
          val hands = androidx.compose.runtime.remember { `in`.synacle.vigyanlens.ar.VisionHandsPort(ctx) }
          androidx.compose.runtime.DisposableEffect(Unit) { onDispose { hands.close() } }
          PendulumArScreen(
            hands = hands,
            lengthM = a?.getString("l")?.toFloatOrNull() ?: 0.3f,
            measuredPeriodS = a?.getString("t")?.toFloatOrNull() ?: 1.1f,
            guessPeriodS = a?.getString("g")?.toFloatOrNull()?.takeIf { it > 0f },
            onClose = { navController.popBackStack() },
          )
        }
        composable(Routes.AI_TUTOR) { `in`.synacle.vigyanlens.settings.AiTutorScreen(onClose = { navController.popBackStack() }) }
        composable(Routes.SHOW_LEARN) { ShowLearnRoute(onClose = { navController.popBackStack() }) }
        composable(Routes.AR_STAGE) { ArStageScreen(onClose = { navController.popBackStack() }, allowDebugOverlay = BuildConfig.DEBUG) }
        composable(Routes.SUBJECT) { entry ->
          val subject = HomeSubject.entries.firstOrNull { it.name == entry.arguments?.getString("id") } ?: HomeSubject.PHYSICS
          SubjectLessonsScreen(
            subject = subject,
            onBack = { navController.popBackStack() },
            onOpenChapter = { chapter -> chapter.experimentId?.let { navController.navigate(Routes.chapter(it)) } },
          )
        }
        composable(Routes.LAB) { entry -> LabRoute(experimentId = entry.arguments?.getString("id") ?: "phys-pendulum") }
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
  const val AR_STAGE = "ar/stage"
  const val SHOW_LEARN = "showlearn"
  const val AI_TUTOR = "settings/ai-tutor"
  const val CHAPTER = "chapter/{id}"
  const val AR_PENDULUM = "ar/pendulum/{l}/{t}/{g}"
  const val AR_LIME = "ar/lime/{m}/{g}/{nc}"
  const val SUBJECT = "subject/{id}"
  const val LAB = "lab/{id}"
  const val LLM_BENCH = "debug/llm-bench"
  const val CLOUD_CHECK = "debug/cloud-check"
  const val DEBUG_LAB = "debug/lab"

  fun subject(name: String) = "subject/$name"

  fun lab(experimentId: String) = "lab/$experimentId"

  fun chapter(experimentId: String) = "chapter/$experimentId"

  /** [guess] is 0 when the student made no guess. */
  fun arPendulum(lengthM: Float, measuredS: Float, guess: Float) = "ar/pendulum/$lengthM/$measuredS/$guess"

  fun arLime(measuredBreaths: Float, guessBreaths: Float, noChange: Boolean) = "ar/lime/$measuredBreaths/$guessBreaths/$noChange"
}
