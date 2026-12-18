package `in`.synacle.vigyanlens.feature.heroes.debug

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.ai.llm.api.LlmLoadState
import `in`.synacle.vigyanlens.ai.llm.api.TutorEngine
import `in`.synacle.vigyanlens.ai.router.api.AiRouter
import `in`.synacle.vigyanlens.ai.router.api.RouteDecision
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.DeviceProfile
import `in`.synacle.vigyanlens.core.common.api.DeviceProfileProvider
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentRuntime
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.RuntimeState
import `in`.synacle.vigyanlens.domain.experiments.api.SceneState
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidation
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidator
import `in`.synacle.vigyanlens.domain.experiments.api.StudentAction
import `in`.synacle.vigyanlens.feature.heroes.pendulum.measure.DemoPendulumSensors
import `in`.synacle.vigyanlens.feature.heroes.pendulum.measure.PendulumMeasurement
import `in`.synacle.vigyanlens.platform.sensors.api.SensorService
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import `in`.synacle.vigyanlens.feature.heroes.pendulum.measure.PendulumDemoScript
import kotlinx.coroutines.withContext

/**
 * Debug-only lab (Phase 3.1, behind BuildConfig.DEBUG): runs a hero spec through all 9 phases
 * with real sensors (or the demo signal), the on-device tutor via the router, and a text dump of
 * SceneState instead of the WORLD side's AR scene. Not the teammate's lab UI.
 */
@HiltViewModel
class DebugLabViewModel
@Inject
constructor(
  @ApplicationContext private val context: Context,
  private val runtime: ExperimentRuntime,
  private val validator: SpecValidator,
  private val sensors: SensorService,
  private val dispatchers: AppDispatchers,
  private val clock: MonotonicClock,
  private val router: AiRouter,
  private val engine: TutorEngine,
  private val device: DeviceProfileProvider,
) : ViewModel() {
  val state: StateFlow<RuntimeState> = runtime.state
  val scene: StateFlow<SceneState> = runtime.scene
  val lastDecision: StateFlow<RouteDecision?> = router.lastDecision
  val engineState: StateFlow<LlmLoadState> = engine.state
  val profile: StateFlow<DeviceProfile> = device.profile
  val spec = MutableStateFlow<ExperimentSpec?>(null)
  val error = MutableStateFlow<String?>(null)
  val demo = MutableStateFlow(false)

  /** Plays the experiment's demo script (pendulum only so far), logging every phase to VL_DebugLab. */
  fun autoplay() {
    viewModelScope.launch {
      while (spec.value == null && error.value == null) delay(100)
      val log = launch {
        var lastPhase = -1
        var lastText = ""
        runtime.state.collect { s ->
          val t = s.tutor
          if (s.phaseIndex != lastPhase || (t != null && !t.streaming && t.text != lastText)) {
            lastPhase = s.phaseIndex
            lastText = t?.text ?: ""
            Log.i(TAG, "phase ${s.phaseIndex + 1} ${s.phase} [${t?.source}] ${t?.text}")
          }
        }
      }
      for ((wait, action) in PendulumDemoScript.steps) {
        delay(wait)
        act(action)
        if (action == StudentAction.Next) {
          val s = runtime.state.value
          Log.i(TAG, "gates ${s.gates.joinToString { "${it.id}=${it.passed} (${it.detail})" }}")
          s.result?.let { r -> Log.i(TAG, "result trusted=${r.trusted} ${r.values} notes=${r.notes}") }
        }
      }
      delay(2_000)
      val s = runtime.state.value
      Log.i(TAG, "finished=${s.finished} prediction=${s.prediction} correct=${s.predictionCorrect} quiz=${s.quizScore} record=${s.labRecordPath}")
      log.cancel()
    }
  }

  fun start(experimentId: String, demoMode: Boolean) {
    if (spec.value != null) return
    demo.value = demoMode
    viewModelScope.launch {
      val json = withContext(dispatchers.io) { runCatching { context.assets.open("experiments/$experimentId.json").bufferedReader().use { it.readText() } }.getOrNull() }
      if (json == null) {
        error.value = "no spec experiments/$experimentId.json"
        return@launch
      }
      val s = when (val v = validator.validate(json)) {
        is SpecValidation.Valid -> v.spec
        is SpecValidation.Invalid -> {
          error.value = v.errors.joinToString("\n") { "${it.path}: ${it.message}" }
          return@launch
        }
      }
      spec.value = s
      val measurement =
        when (s.measurement) {
          "PendulumMeasurement" ->
            PendulumMeasurement(if (demoMode) DemoPendulumSensors { runtime.state.value.inputs["length"] ?: 0.5 } else sensors, dispatchers, clock)
          null -> null
          else -> {
            error.value = "${s.measurement} is not built yet"
            return@launch
          }
        }
      when (val r = runtime.start(s, measurement)) {
        is Outcome.Err -> error.value = r.error.message
        is Outcome.Ok -> Log.i(TAG, "started ${s.id} (demo=$demoMode)")
      }
    }
  }

  fun act(a: StudentAction) {
    Log.i(TAG, "action $a")
    runtime.onAction(a)
  }

  override fun onCleared() {
    runtime.stop()
  }

  private companion object {
    const val TAG = "VL_DebugLab"
  }
}
