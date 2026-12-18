package `in`.synacle.vigyanlens.domain.experiments.lab

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentRuntime
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.GraphWindow
import `in`.synacle.vigyanlens.domain.experiments.api.LabController
import `in`.synacle.vigyanlens.domain.experiments.api.LabError
import `in`.synacle.vigyanlens.domain.experiments.api.LabUiState
import `in`.synacle.vigyanlens.domain.experiments.api.LiveUi
import `in`.synacle.vigyanlens.domain.experiments.api.LiveValue
import `in`.synacle.vigyanlens.domain.experiments.api.Measurement
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementFactory
import `in`.synacle.vigyanlens.domain.experiments.api.SceneState
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidation
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidator
import `in`.synacle.vigyanlens.domain.experiments.api.StudentAction
import `in`.synacle.vigyanlens.domain.experiments.impl.LabExtras
import `in`.synacle.vigyanlens.domain.experiments.impl.LabUiMapper
import `in`.synacle.vigyanlens.platform.speech.api.Speaker
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The real [LabController]: loads and validates a spec, builds its measurement, drives the
 * [ExperimentRuntime], maps it to [LabUiState], speaks the tutor line and keeps a 10 s graph
 * window. The UI never sees the runtime, router, sensors or AI. Get it with `hiltViewModel()`.
 */
@HiltViewModel
class LabViewModel
internal constructor(
  private val specs: SpecSource,
  private val runtime: ExperimentRuntime,
  private val validator: SpecValidator,
  private val measurements: MeasurementFactory,
  private val speaker: Speaker,
  private val dispatchers: AppDispatchers,
) : ViewModel(), LabController {
  @Inject
  internal constructor(
    @ApplicationContext context: Context,
    runtime: ExperimentRuntime,
    validator: SpecValidator,
    measurements: MeasurementFactory,
    speaker: Speaker,
    dispatchers: AppDispatchers,
  ) : this(AssetSpecSource(context), runtime, validator, measurements, speaker, dispatchers)

  private val _state = MutableStateFlow(LabUiState())
  override val state: StateFlow<LabUiState> = _state
  private val _live = MutableStateFlow(LiveUi())
  override val live: StateFlow<LiveUi> = _live
  override val scene: StateFlow<SceneState> = runtime.scene

  private var experimentId: String? = null
  private var demo = false
  private var spec: ExperimentSpec? = null
  private var measurement: Measurement? = null
  private var job: Job? = null

  private val muted = MutableStateFlow(false)
  private val localError = MutableStateFlow<LabError?>(null)
  private val dismissed = MutableStateFlow<String?>(null)

  override fun start(experimentId: String, demo: Boolean) {
    if (this.experimentId == experimentId && this.demo == demo && job?.isActive == true) return
    this.experimentId = experimentId
    this.demo = demo
    launchLab()
  }

  override fun restart() {
    if (experimentId != null) launchLab()
  }

  private fun launchLab() {
    val id = experimentId ?: return
    job?.cancel()
    runtime.stop()
    localError.value = null
    dismissed.value = null
    _live.value = LiveUi()
    _state.value = LabUiMapper.loading(id)
    job =
      viewModelScope.launch {
        val json = withContext(dispatchers.io) { specs.load(id) }
        if (json == null) return@launch fail(id, "This experiment is not on the phone.")
        val s =
          when (val v = validator.validate(json)) {
            is SpecValidation.Valid -> v.spec
            is SpecValidation.Invalid -> {
              Log.w(TAG, "spec $id invalid: ${v.errors.take(3)}")
              return@launch fail(id, "This experiment file is not valid.")
            }
          }
        val m = s.measurement?.let { measurements.create(it, demo) { runtime.state.value.inputs["length"] ?: 0.5 } }
        if (s.measurement != null && m == null) return@launch fail(id, "This phone cannot run this experiment yet.")
        spec = s
        measurement = m
        when (val r = runtime.start(s, m)) {
          is Outcome.Err -> return@launch fail(id, r.error.message)
          is Outcome.Ok -> Unit
        }
        Log.i(TAG, "started $id demo=$demo")
        launch { collectState(s, m) }
        launch { collectLive(m) }
      }
  }

  private fun fail(id: String, message: String) {
    _state.value = LabUiMapper.failed(id, message)
  }

  private suspend fun collectState(s: ExperimentSpec, m: Measurement?) {
    var spokenPhase = -1
    var spokenAnswer: String? = null
    combine(runtime.state, muted, localError, dismissed) { rs, mu, le, dis ->
        rs to LabExtras(m != null, m?.inputs.orEmpty(), m?.graph != null, mu, le, dis)
      }
      .collect { (rs, x) ->
        val ui = LabUiMapper.map(s, rs, x)
        if (ui != _state.value) _state.value = ui
        // Speech: each phase's pre-written line once; a finished follow-up answer once.
        if (!x.speechMuted) {
          if (rs.phaseIndex != spokenPhase) {
            spokenPhase = rs.phaseIndex
            speak(ui.prewrittenLine)
          }
          val a = ui.aiLine
          if (rs.question != null && a != null && !ui.aiStreaming && a.isNotEmpty() && a != spokenAnswer) {
            spokenAnswer = a
            speak(a)
          }
        }
      }
  }

  private fun speak(text: String) {
    if (text.isBlank()) return
    viewModelScope.launch {
      if (speaker.prepare()) speaker.speak(text)
    }
  }

  private val ts = FloatArray(MAX_POINTS)
  private val vs = FloatArray(MAX_POINTS)
  private var n = 0

  private suspend fun collectLive(m: Measurement?) {
    val g = m?.graph ?: return
    n = 0
    var lastPublish = 0L
    var t0 = -1L
    runtime.readings.collect { r ->
      if (t0 < 0) t0 = r.timestampMs
      val v = r.values[g.key] ?: return@collect
      if (n == MAX_POINTS) {
        System.arraycopy(ts, 1, ts, 0, MAX_POINTS - 1)
        System.arraycopy(vs, 1, vs, 0, MAX_POINTS - 1)
        n--
      }
      ts[n] = (r.timestampMs - t0).toFloat() // ms since the first reading (fits a Float for hours)
      vs[n] = v.toFloat()
      n++
      if (r.timestampMs - lastPublish >= PUBLISH_MS) {
        lastPublish = r.timestampMs
        val newest = ts[n - 1]
        var from = 0
        while (from < n && (newest - ts[from]) / 1000f > g.windowSeconds) from++
        val cnt = n - from
        val t = FloatArray(cnt) { (ts[from + it] - newest) / 1000f }
        val y = FloatArray(cnt) { vs[from + it] }
        _live.value = LiveUi(listOf(LiveValue(g.key, g.label, v, g.unit)), GraphWindow(g.label, g.unit, t, y, g.axisMin.toFloat(), g.axisMax.toFloat(), g.windowSeconds))
      }
    }
  }

  private fun can(action: String, allowed: Boolean): Boolean {
    if (!allowed) Log.i(TAG, "ignored $action")
    return allowed
  }

  override fun next() {
    val s = _state.value
    if (can("next", s.nextEnabled && !s.isLastPhase)) runtime.onAction(StudentAction.Next)
  }

  override fun finish() {
    val s = _state.value
    if (can("finish", s.nextEnabled && s.isLastPhase)) runtime.onAction(StudentAction.Next)
  }

  override fun back() {
    if (can("back", _state.value.canGoBack)) runtime.onAction(StudentAction.Back)
  }

  override fun retry() {
    if (can("retry", _state.value.canRetry)) runtime.onAction(StudentAction.Retry)
  }

  override fun setLength(metres: Double) {
    val f = measurement?.inputs?.firstOrNull { it.key == "length" } ?: return
    if (metres.isNaN() || metres < f.min || metres > f.max) {
      localError.value = LabError("Please type a ${f.label.lowercase()} between ${trim(f.min)} and ${trim(f.max)} ${f.unit}.", retryable = true)
      return
    }
    localError.value = null
    runtime.onAction(StudentAction.SetInput("length", metres))
  }

  private fun trim(d: Double) = if (d == d.toLong().toDouble()) d.toLong().toString() else d.toString()

  override fun answerPrediction(choice: Int) = runtime.onAction(StudentAction.Predict(choice))

  override fun answerQuiz(question: Int, choice: Int) = runtime.onAction(StudentAction.AnswerQuiz(question, choice))

  override fun ask(question: String) = runtime.onAction(StudentAction.Ask(question))

  override fun toggleMute() {
    val m = !muted.value
    muted.value = m
    speaker.setMuted(m)
  }

  override fun skipSpeech() = speaker.skip()

  override fun dismissError() {
    localError.value = null
    dismissed.value = runtime.state.value.error
  }

  override fun onCleared() {
    job?.cancel()
    runtime.stop()
    speaker.skip()
  }

  private companion object {
    const val TAG = "VL_Lab"
    const val MAX_POINTS = 400
    const val PUBLISH_MS = 66L
  }
}

/** Where spec JSON comes from (assets in the app, a fixture in tests). */
internal fun interface SpecSource {
  fun load(experimentId: String): String?
}

internal class AssetSpecSource(private val context: Context) : SpecSource {
  override fun load(experimentId: String): String? =
    runCatching { context.assets.open("experiments/$experimentId.json").bufferedReader().use { it.readText() } }.getOrNull()
}
