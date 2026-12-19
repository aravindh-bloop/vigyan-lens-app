package `in`.synacle.vigyanlens.domain.experiments.journey

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.domain.experiments.api.CheckUi
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.Measurement
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementFactory
import `in`.synacle.vigyanlens.domain.experiments.api.TiltUi
import `in`.synacle.vigyanlens.domain.experiments.api.TrialRunUi
import `in`.synacle.vigyanlens.platform.sensors.api.SensorService
import `in`.synacle.vigyanlens.platform.sensors.api.SensorType
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyController
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyUiState
import `in`.synacle.vigyanlens.domain.experiments.api.LabError
import `in`.synacle.vigyanlens.domain.experiments.api.LabStatus
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidation
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidator
import `in`.synacle.vigyanlens.domain.experiments.api.StageKind
import `in`.synacle.vigyanlens.domain.experiments.lab.AssetSpecSource
import `in`.synacle.vigyanlens.domain.experiments.lab.SpecSource
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json

/** Where a chapter's progress is kept between visits (the student's guesses, trials and ticks). */
internal interface JourneyStore {
  fun load(experimentId: String): JourneyProgress?

  fun save(experimentId: String, progress: JourneyProgress)
}

internal class PrefsJourneyStore(context: Context) : JourneyStore {
  private val prefs = context.getSharedPreferences("journey", Context.MODE_PRIVATE)
  private val json = Json { ignoreUnknownKeys = true }

  override fun load(experimentId: String): JourneyProgress? =
    prefs.getString(experimentId, null)?.let { runCatching { json.decodeFromString(JourneyProgress.serializer(), it) }.getOrNull() }

  override fun save(experimentId: String, progress: JourneyProgress) {
    prefs.edit().putString(experimentId, json.encodeToString(JourneyProgress.serializer(), progress)).apply()
  }
}

/** The chapter hub for the UI: [JourneyController] over the pure [JourneyEngine]. Get it with `hiltViewModel()`. */
@HiltViewModel
class JourneyViewModel
internal constructor(
  private val specs: SpecSource,
  private val validator: SpecValidator,
  private val store: JourneyStore,
  private val today: () -> LocalDate,
  private val sensors: SensorService,
  private val measurements: MeasurementFactory,
  private val dispatchers: AppDispatchers,
) : ViewModel(), JourneyController {
  @Inject
  internal constructor(
    @ApplicationContext context: Context,
    validator: SpecValidator,
    sensors: SensorService,
    measurements: MeasurementFactory,
    dispatchers: AppDispatchers,
  ) : this(AssetSpecSource(context), validator, PrefsJourneyStore(context), { LocalDate.now() }, sensors, measurements, dispatchers)

  private val _state = MutableStateFlow(JourneyUiState())
  override val state: StateFlow<JourneyUiState> = _state
  private var spec: ExperimentSpec? = null
  private var progress = JourneyProgress()

  override fun open(experimentId: String) {
    if (spec?.id == experimentId) return
    val raw = specs.load(experimentId)
    val v = raw?.let { validator.validate(it) }
    val loaded = (v as? SpecValidation.Valid)?.spec
    if (loaded == null) {
      _state.value = JourneyUiState(status = LabStatus.ERROR, experimentId = experimentId, error = LabError(if (raw == null) "This chapter is not on the phone." else "This chapter file is not valid.", retryable = false))
      return
    }
    if (loaded.journey.size != StageKind.entries.size) {
      _state.value = JourneyUiState(status = LabStatus.ERROR, experimentId = experimentId, error = LabError("This chapter has no lesson journey yet.", retryable = false))
      return
    }
    spec = loaded
    progress = store.load(experimentId) ?: JourneyProgress()
    publish()
  }

  override fun openStage(kind: StageKind) = update { JourneyEngine.open(it, progress, kind) }

  override fun completeStage(kind: StageKind) = update { JourneyEngine.complete(it, progress, kind) }

  override fun answerDirection(choice: Int) = update { s -> if (choice in 0 until (s.predictions?.direction?.choices?.size ?: 0)) progress.copy(direction = choice) else progress }

  override fun guessPeriod(seconds: Double) = update { JourneyEngine.withGuess(it, progress, seconds) }

  override fun submitTrial(lengthM: Double, periodS: Double, swings: Int, uncertaintyS: Double) = update { JourneyEngine.withTrial(it, progress, Trial(lengthM, periodS, swings, uncertaintyS)) }

  override fun answerQuiz(question: Int, choice: Int) = update { JourneyEngine.withQuizAnswer(it, progress, question, choice) }

  override fun startAgain() {
    stopTrial()
    update { JourneyProgress() }
  }

  // ---- a live trial on the phone's sensors ----

  private var measurement: Measurement? = null
  private var runJob: Job? = null
  private var run = TrialRunUi()
  private var lastValues: Map<String, Double> = emptyMap()
  private var gateList: List<CheckUi> = emptyList()
  private var blockingFailing: String? = null
  private val angles = ArrayDeque<Float>()
  private var runLengthM = 0.0
  private var startedMs = 0L
  private var runSeconds = 15

  override fun startTrial(demo: Boolean) {
    val s = spec ?: return
    if (run.running) return
    val lengthCm = JourneyEngine.state(s, progress, today()).nextTrialLengthCm ?: return
    val id = s.measurement ?: return setRun(TrialRunUi(message = "This chapter cannot measure yet."))
    runLengthM = lengthCm / 100.0
    val m = measurements.create(id, demo) { runLengthM } ?: return setRun(TrialRunUi(message = "This phone cannot run this measurement yet."))
    measurement = m
    angles.clear(); lastValues = emptyMap(); gateList = emptyList(); blockingFailing = null
    runSeconds = (s.params["trialSeconds"] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 15
    startedMs = System.currentTimeMillis()
    setRun(TrialRunUi(running = true, secondsLeft = runSeconds))
    val params = s.params.mapNotNull { (k, v) -> (v as? JsonPrimitive)?.doubleOrNull?.let { k to it } }.toMap() + ("length" to runLengthM)
    runJob =
      viewModelScope.launch(dispatchers.default) {
        when (val r = m.start(params)) {
          is Outcome.Err -> { setRun(TrialRunUi(message = r.error.message)); return@launch }
          else -> Unit
        }
        launch { m.gates.collect { g -> gateList = g.map { CheckUi(it.id, it.label.ifBlank { it.id }, it.passed, it.detail, if (it.passed) "" else it.fix, it.blocking) }; blockingFailing = g.firstOrNull { it.blocking && !it.passed }?.fix; pushRun() } }
        m.readings.collect { r ->
          lastValues = r.values
          angles.addLast((r.values["angle_deg"] ?: 0.0).toFloat())
          while (angles.size > 150) angles.removeFirst()
          pushRun()
          if (secondsLeft() <= 0) stopTrial()
        }
      }
  }

  private fun secondsLeft() = (runSeconds - (System.currentTimeMillis() - startedMs) / 1000).toInt().coerceAtLeast(0)

  private fun pushRun() {
    val v = lastValues
    setRun(
      TrialRunUi(
        running = true,
        angleDeg = (v["angle_deg"] ?: 0.0).toFloat(),
        swings = (v["swings"] ?: 0.0).toInt(),
        periodS = v["period_s"]?.takeIf { !it.isNaN() },
        accelMs2 = (v["accel_ms2"] ?: 0.0).toFloat(),
        secondsLeft = secondsLeft(),
        checks = gateList,
        graph = angles.toList(),
      ),
    )
  }

  override fun stopTrial() {
    val m = measurement ?: return
    runJob?.cancel(); runJob = null
    m.stop()
    measurement = null
    val s = spec
    val v = lastValues
    val period = v["period_s"]?.takeIf { !it.isNaN() }
    val swings = (v["swings"] ?: 0.0).toInt()
    val needed = ((s?.params?.get("minSwings") as? JsonPrimitive)?.doubleOrNull ?: 4.0).toInt()
    val fix = blockingFailing
    val msg: String
    if (period != null && swings >= needed && fix == null) {
      val se = v["period_se_s"]?.takeIf { !it.isNaN() } ?: (period * 0.02)
      submitTrial(runLengthM, period, swings, se)
      msg = "Trial saved: T = ${"%.2f".format(java.util.Locale.US, period)} s from $swings swings."
    } else msg = "This trial was not saved. " + (fix ?: "Keep the phone swinging for at least $needed swings.") + " Try again."
    setRun(TrialRunUi(message = msg, checks = gateList, graph = angles.toList(), swings = swings, periodS = period))
  }

  private fun setRun(r: TrialRunUi) { run = r; _state.value = _state.value.copy(run = r) }

  // ---- tilt (live, from the accelerometer) ----

  private val tilt = TiltTracker()
  private var tiltJob: Job? = null

  override fun startTilt() {
    if (tiltJob != null || !sensors.isAvailable(SensorType.ACCELEROMETER)) return
    tilt.reset()
    tiltJob =
      viewModelScope.launch(dispatchers.default) {
        var n = 0
        sensors.stream(SensorType.ACCELEROMETER, 25).collect { e ->
          tilt.add(e.values[0], e.values[1], e.values[2])
          if (++n % 3 == 0) publishTilt(true)
        }
      }
    publishTilt(true)
  }

  override fun stopTilt() { tiltJob?.cancel(); tiltJob = null; publishTilt(false) }

  override fun calibrateHang() { tilt.calibrate(); publishTilt(tiltJob != null) }

  private fun publishTilt(active: Boolean) {
    val a = tilt.angleDeg
    val max = (spec?.params?.get("maxAmplitudeDeg") as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 15
    _state.value = _state.value.copy(tilt = TiltUi(active, a, tilt.calibrated, a != null && a <= max, max))
  }

  override fun onCleared() {
    stopTilt()
    measurement?.stop()
    super.onCleared()
  }

  private fun update(next: (ExperimentSpec) -> JourneyProgress) {
    val s = spec ?: return
    val n = next(s)
    if (n == progress) return
    progress = n
    store.save(s.id, n)
    publish()
  }

  private fun publish() {
    _state.value = JourneyEngine.state(spec ?: return, progress, today()).copy(run = run, tilt = _state.value.tilt)
  }
}
