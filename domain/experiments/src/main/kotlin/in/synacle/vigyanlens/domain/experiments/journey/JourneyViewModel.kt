package `in`.synacle.vigyanlens.domain.experiments.journey

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.domain.experiments.api.CheckUi
import `in`.synacle.vigyanlens.domain.experiments.api.ClarityUi
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentKind
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.Measurement
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementFactory
import `in`.synacle.vigyanlens.domain.experiments.api.SeriesPoint
import `in`.synacle.vigyanlens.domain.experiments.api.TiltUi
import `in`.synacle.vigyanlens.domain.experiments.api.TrialRunUi
import `in`.synacle.vigyanlens.domain.experiments.api.AiSource
import `in`.synacle.vigyanlens.domain.experiments.api.RunPhase
import `in`.synacle.vigyanlens.domain.experiments.api.TutorUi
import `in`.synacle.vigyanlens.domain.experiments.chemistry.BreathCounter
import `in`.synacle.vigyanlens.domain.experiments.chemistry.MilkAnalyzer
import `in`.synacle.vigyanlens.domain.experiments.chemistry.MilkSample
import `in`.synacle.vigyanlens.domain.experiments.chemistry.MilkState
import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.platform.speech.api.Speaker
import `in`.synacle.vigyanlens.platform.sensors.api.AudioLevelSource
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
  private val speaker: Speaker,
  private val tutor: JourneyTutor,
  private val audioLevels: AudioLevelSource? = null,
) : ViewModel(), JourneyController {
  @Inject
  internal constructor(
    @ApplicationContext context: Context,
    validator: SpecValidator,
    sensors: SensorService,
    measurements: MeasurementFactory,
    dispatchers: AppDispatchers,
    speaker: Speaker,
    tutor: JourneyTutor,
    audioLevels: AudioLevelSource,
  ) : this(AssetSpecSource(context), validator, PrefsJourneyStore(context), { LocalDate.now() }, sensors, measurements, dispatchers, speaker, tutor, audioLevels)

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
    viewModelScope.launch(dispatchers.default) { speaker.prepare() }
    publish()
  }

  override fun openStage(kind: StageKind) {
    update { JourneyEngine.open(it, progress, kind) }
    if (kind == StageKind.WHY) prefetchFeedback()
  }

  override fun completeStage(kind: StageKind) = update { JourneyEngine.complete(it, progress, kind) }

  override fun answerDirection(choice: Int) = update { s -> if (choice in 0 until (s.predictions?.direction?.choices?.size ?: 0)) progress.copy(direction = choice) else progress }

  override fun guessPeriod(seconds: Double) = update { JourneyEngine.withGuess(it, progress, seconds) }

  override fun submitTrial(lengthM: Double, periodS: Double, swings: Int, uncertaintyS: Double) = update { JourneyEngine.withTrial(it, progress, Trial(lengthM, periodS, swings, uncertaintyS)) }

  override fun answerQuiz(question: Int, choice: Int) = update { JourneyEngine.withQuizAnswer(it, progress, question, choice) }

  override fun redoTrial(no: Int) = update { JourneyEngine.withRedo(progress, no - 1) }

  override fun cancelRedo() = update { JourneyEngine.withRedo(progress, null) }

  override fun startAgain() {
    stopTrial()
    stopChemistryTrial()
    update { JourneyProgress() }
  }

  // ---- Lime Water (chemistry) live measurement ----

  private val milkAnalyzer = MilkAnalyzer()
  // The virtual bench accepts spoken sounds as well as blows; duration and
  // quiet-gap checks still count each sustained sound only once.
  private val breathCounter = BreathCounter(minLowBandRatio = 0f)
  private var chemJob: Job? = null
  private var chemDemoJob: Job? = null
  private var lastMilkSample: MilkSample? = null
  private var chemState = ClarityUi()
  private var chemDemoMode = false
  private var chemCountedByHand = false
  private var chemCameraActive = false
  private var chemMicActive = false
  private var chemDbLevel = -60f

  override fun startChemistryTrial(demo: Boolean) {
    val s = spec ?: return
    if (JourneyEngine.kind(s) != ExperimentKind.LIME_WATER) return
    val label = JourneyEngine.state(s, progress, today()).nextTrialLabel ?: return
    stopChemistryTrial()
    milkAnalyzer.reset()
    breathCounter.reset()
    chemDemoMode = demo
    chemCountedByHand = false
    chemCameraActive = !demo
    chemMicActive = false
    lastMilkSample = null
    milkAnalyzer.lockBaseline(MilkSample(contrast = 0.8f, meanLuma = 180f))
    if (demo) {
      chemState = ClarityUi(cameraActive = false, micActive = false, crossFound = true, message = "Demo running for $label (AR virtual run).")
      publishClarity()
      chemDemoJob = viewModelScope.launch(dispatchers.default) {
        val maxB = if ((progress.redoIndex ?: progress.trials.size) == 0) 15 else 30
        for (b in 1..maxB) {
          kotlinx.coroutines.delay(320)
          val done = applyVirtualArBreath(label, countedByHand = false, isDemo = true)
          if (done) return@launch
        }
        milkAnalyzer.markNoChange()
        saveCurrentChemistryTrial(label, noChange = true, countedByHand = false)
      }
      return
    }
    chemState = ClarityUi(cameraActive = true, micActive = false, crossFound = true)
    val trialIdx = progress.redoIndex ?: progress.trials.size
    val prompt = when (trialIdx) {
      0 -> "AR beaker ready. Tap Pump plain air to bubble room air into the clear lime water."
      1 -> "AR beaker ready. Blow gently toward the mic or tap Blow into AR straw."
      else -> "AR beaker ready. Do 20 jumps, then blow toward the mic or tap Blow into AR straw."
    }
    setChemistryMicrophoneEnabled(true)
    publishClarity(prompt)
  }

  override fun setChemistryMicrophoneEnabled(enabled: Boolean) {
    if (!chemCameraActive || chemDemoMode) return
    chemJob?.cancel(); chemJob = null
    chemMicActive = false
    val audio = audioLevels
    val currentSpec = spec ?: return
    val label = JourneyEngine.state(currentSpec, progress, today()).nextTrialLabel ?: return
    if (enabled && audio != null && audio.hasPermission()) {
      breathCounter.reset()
      chemMicActive = true
      chemJob = viewModelScope.launch(dispatchers.default) {
        audio.levels().collect { sample ->
          chemDbLevel = sample.rmsDbfs
          if (breathCounter.process(sample)) {
            applyVirtualArBreath(label, countedByHand = chemCountedByHand, isDemo = false)
          } else {
            publishClarity()
          }
        }
      }
    }
    publishClarity()
  }

  /**
   * Advances the virtual AR beaker by one breath/pump (so no physical chemicals or glasses are
   * required). Plain air stays almost clear; breath at rest clouds steadily; breath after 20 jumps
   * clouds faster. Returns true if the trial auto-completed.
   */
  private fun applyVirtualArBreath(label: String, countedByHand: Boolean, isDemo: Boolean): Boolean {
    val trialIdx = progress.redoIndex ?: progress.trials.size
    val dropPct = when (trialIdx) { 0 -> 0.5f; 1 -> 5.8f; else -> 9.5f }
    val nextContrast = (milkAnalyzer.baselineContrast * ((milkAnalyzer.clarityPct - dropPct).coerceAtLeast(6f) / 100f))
    // Feed enough virtual frames so the analyzer's smoothing & confirm frames update immediately.
    var justMilky = false
    repeat(3) {
      val u = milkAnalyzer.addSample(MilkSample(nextContrast, 180f))
      if (u.justTurnedMilky) justMilky = true
    }
    val bu = milkAnalyzer.recordBreath()
    chemDbLevel = -24f
    if (justMilky || bu.state == MilkState.MILKY) {
      say("Stop! The virtual lime water turned milky after ${milkAnalyzer.breaths} breaths.")
      saveCurrentChemistryTrial(label, noChange = false, countedByHand = countedByHand)
      return true
    }
    if (bu.state == MilkState.NO_CHANGE) {
      saveCurrentChemistryTrial(label, noChange = true, countedByHand = countedByHand)
      return true
    }
    val tag = when {
      isDemo -> "Demo"
      countedByHand -> "AR touch"
      else -> "Mic breath"
    }
    publishClarity("$tag ${milkAnalyzer.breaths} for $label — clarity ${milkAnalyzer.clarityPct.toInt()}%.")
    return false
  }

  override fun stopChemistryTrial() {
    chemJob?.cancel(); chemJob = null
    chemDemoJob?.cancel(); chemDemoJob = null
    chemMicActive = false
    chemCameraActive = false
    chemState = chemState.copy(micActive = false, cameraActive = false)
    _state.value = _state.value.copy(clarity = chemState)
  }

  override fun updateCrossBox(x: Float, y: Float, size: Float) {
    chemState = chemState.copy(
      boxX = x.coerceIn(0.15f, 0.85f),
      boxY = y.coerceIn(0.15f, 0.85f),
      boxSize = size.coerceIn(0.15f, 0.55f),
    )
    _state.value = _state.value.copy(clarity = chemState)
  }

  override fun confirmCrossSeen() {
    val sample = lastMilkSample ?: MilkSample(contrast = 0.75f, meanLuma = 160f)
    val locked = milkAnalyzer.lockBaseline(sample)
    if (locked) {
      chemState = chemState.copy(crossFound = true)
      say("Cross locked. Now blow gently through the straw.")
      publishClarity("Cross locked at 100% clarity. Start blowing gently.")
    } else {
      val reason = if (milkAnalyzer.flags.any { it.name == "TOO_DARK" }) "It looks too dark. Add steady light." else "Could not find the black cross inside the box. Move the box or use the manual buttons."
      publishClarity(reason)
    }
  }

  override fun feedCrossContrast(contrast: Float, meanLuma: Float) {
    if (chemDemoMode || !chemCameraActive) return
    val s = spec ?: return
    val label = JourneyEngine.state(s, progress, today()).nextTrialLabel ?: return
    val sample = MilkSample(contrast = contrast, meanLuma = meanLuma)
    lastMilkSample = sample
    val u = milkAnalyzer.addSample(sample)
    if (u.justTurnedMilky) {
      say("Stop! The lime water turned milky after ${milkAnalyzer.breaths} breaths.")
      saveCurrentChemistryTrial(label, noChange = false, countedByHand = chemCountedByHand)
    } else {
      publishClarity()
    }
  }

  override fun addManualBreath() {
    val s = spec ?: return
    val label = JourneyEngine.state(s, progress, today()).nextTrialLabel ?: return
    chemCountedByHand = true
    if (milkAnalyzer.baselineContrast <= 0f) {
      milkAnalyzer.lockBaseline(MilkSample(contrast = 0.8f, meanLuma = 180f))
    }
    applyVirtualArBreath(label, countedByHand = true, isDemo = false)
  }

  override fun markMilkyNow() {
    val s = spec ?: return
    val label = JourneyEngine.state(s, progress, today()).nextTrialLabel ?: return
    chemCountedByHand = true
    milkAnalyzer.markMilkyManual()
    saveCurrentChemistryTrial(label, noChange = false, countedByHand = true)
  }

  override fun finishNoChangeTrial() {
    val s = spec ?: return
    val label = JourneyEngine.state(s, progress, today()).nextTrialLabel ?: return
    milkAnalyzer.markNoChange()
    saveCurrentChemistryTrial(label, noChange = true, countedByHand = chemCountedByHand)
  }

  override fun submitChemistryTrial(inputLabel: String, breaths: Int, curve: List<SeriesPoint>, noChange: Boolean, countedByHand: Boolean) =
    update {
      JourneyEngine.withChemistryTrial(
        it,
        progress,
        Trial(
          inputLabel = inputLabel,
          breaths = breaths,
          noChange = noChange,
          countedByHand = countedByHand,
          curve = curve.map { p -> SavedPoint(p.x, p.y) },
        ),
      )
    }

  private fun saveCurrentChemistryTrial(label: String, noChange: Boolean, countedByHand: Boolean) {
    val breaths = milkAnalyzer.breaths
    val pts = milkAnalyzer.curve.map { SeriesPoint(it.breaths, it.clarityPct) }
    stopChemistryTrial()
    submitChemistryTrial(label, breaths, pts, noChange, countedByHand)
    val msg =
      if (noChange) "Trial saved: $label stayed clear ($breaths breaths, control)."
      else "Trial saved: $label turned milky after $breaths breaths" + (if (countedByHand) " (counted by hand)." else ".")
    publishClarity(msg)
  }

  private fun publishClarity(message: String? = chemState.message) {
    chemState = chemState.copy(
      clarityPct = milkAnalyzer.clarityPct,
      breaths = milkAnalyzer.breaths,
      milkState = milkAnalyzer.state.name,
      flags = milkAnalyzer.flags.map { it.name },
      curve = milkAnalyzer.curve.map { SeriesPoint(it.breaths, it.clarityPct) },
      countedByHand = chemCountedByHand,
      micActive = chemMicActive,
      cameraActive = chemCameraActive,
      dbLevel = chemDbLevel,
      message = message,
    )
    _state.value = _state.value.copy(clarity = chemState)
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
    phase = RunPhase.HANG; stillSince = 0L; swingStartedMs = 0L; stillness = 0f
    runSeconds = (s.params["trialSeconds"] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 15
    tilt.reset()
    startTilt()
    setRun(TrialRunUi(running = true, phase = RunPhase.HANG, secondsLeft = runSeconds))
    say("Hang the phone from the string and let it hang still.")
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
          advancePhase()
          pushRun()
          if (phase == RunPhase.SWING && (secondsLeft() <= 0 || (r.values["swings"] ?: 0.0) >= MAX_SWINGS)) stopTrial()
        }
      }
  }

  private var phase = RunPhase.IDLE
  private var stillSince = 0L
  private var swingStartedMs = 0L
  private var stillness = 0f

  /** Hang (wait until still, then take that as the hanging position), pull (wait for the first full swing), swing (timed). */
  private fun advancePhase() {
    val now = System.currentTimeMillis()
    val recent = angles.takeLast(15)
    val still = recent.size >= 15 && (recent.max() - recent.min()) < STILL_DEG
    val swings = (lastValues["swings"] ?: 0.0).toInt()
    when (phase) {
      RunPhase.HANG -> {
        // Already swinging (a student who let go early, or the simulated swing): time it, do not wait for stillness that never comes.
        if (swings >= 2) { phase = RunPhase.SWING; swingStartedMs = now; say("Swinging. Keep still and let it swing.") }
        else if (still) { if (stillSince == 0L) stillSince = now } else stillSince = 0L
        stillness = if (stillSince == 0L) 0f else ((now - stillSince) / STILL_MS.toFloat()).coerceIn(0f, 1f)
        if (stillness >= 1f) { tilt.calibrate(); phase = RunPhase.PULL; say("Good. Now pull the phone gently to one side, less than fifteen degrees, and let go.") }
      }
      RunPhase.PULL -> if (swings >= 1) { phase = RunPhase.SWING; swingStartedMs = now; say("Swinging. Keep still and let it swing.") }
      else -> Unit
    }
  }

  private fun secondsLeft() = if (swingStartedMs == 0L) runSeconds else (runSeconds - (System.currentTimeMillis() - swingStartedMs) / 1000).toInt().coerceAtLeast(0)

  private fun pushRun() {
    val v = lastValues
    setRun(
      TrialRunUi(
        running = true,
        phase = phase,
        preAngleDeg = tilt.angleDeg.takeIf { tilt.calibrated },
        stillness = stillness,
        angleDeg = (v["angle_deg"] ?: 0.0).toFloat(),
        swings = (v["swings"] ?: 0.0).toInt(),
        periodS = v["period_s"]?.takeIf { !it.isNaN() },
        accelMs2 = (v["accel_ms2"] ?: 0.0).toFloat(),
        secondsLeft = secondsLeft(),
        checks = if (phase == RunPhase.SWING) gateList else emptyList(),
        graph = angles.toList(),
      ),
    )
  }

  override fun stopTrial() {
    val m = measurement ?: return
    runJob?.cancel(); runJob = null
    m.stop()
    measurement = null
    stopTilt()
    phase = RunPhase.IDLE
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
      say("Trial saved. The swing time is ${"%.2f".format(java.util.Locale.US, period)} seconds.")
    } else {
      msg = "This trial was not saved. " + (fix ?: "Keep the phone swinging for at least $needed swings.") + " Try again."
      say("That trial was not saved. " + (fix ?: "Let it swing a little longer."))
    }
    setRun(TrialRunUi(message = msg, checks = gateList, graph = angles.toList(), swings = swings, periodS = period))
  }

  private fun say(text: String) = speaker.speak(text)

  override fun speak(text: String) = speaker.speak(text)

  override fun stopSpeaking() = speaker.skip()

  // ---- the AI tutor ----

  private var tutorJob: Job? = null

  override fun askTutor(question: String) {
    val s = spec ?: return
    val q = question.trim().take(200)
    if (q.isEmpty()) return
    tutorJob?.cancel()
    setTutor(TutorUi(question = q, streaming = true))
    tutorJob = viewModelScope.launch(dispatchers.default) {
      val r = tutor.ask(s, progress, q) { partial, t -> setTutor(TutorUi(q, partial, true, source(t))) }
      if (r != null) { setTutor(TutorUi(q, r.first, false, source(r.second))); return@launch }
      val lesson = tutor.lessonAnswer(s.title, q)
      setTutor(if (lesson != null) TutorUi(q, lesson, false, null, fromLesson = true) else TutorUi(q, "", false, null, failed = true))
    }
  }

  /** Personal feedback on the student's three trials, produced once when they open the Why? page. */
  private fun prefetchFeedback() {
    val s = spec ?: return
    if (progress.trials.size < JourneyEngine.trialCount(s) || tutorJob?.isActive == true || _state.value.tutor.answer.isNotEmpty()) return
    tutorJob = viewModelScope.launch(dispatchers.default) {
      tutor.feedback(s, progress)?.let { setTutor(TutorUi(null, it.first, false, source(it.second))) }
    }
  }

  private fun source(t: Target) = if (t == Target.CLOUD) AiSource.CLOUD else AiSource.DEVICE

  private fun setTutor(t: TutorUi) { _state.value = _state.value.copy(tutor = t) }

  private fun setRun(r: TrialRunUi) { run = r; _state.value = _state.value.copy(run = r) }

  // ---- tilt (live, from the accelerometer) ----

  private val tilt = TiltTracker(autoCalibrate = false)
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
    speaker.skip()
    stopTilt()
    stopChemistryTrial()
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
    _state.value = JourneyEngine.state(spec ?: return, progress, today()).copy(run = run, tilt = _state.value.tilt, clarity = chemState, tutor = _state.value.tutor)
  }

  private companion object {
    const val STILL_DEG = 2.0f
    const val STILL_MS = 2000L
    const val MAX_SWINGS = 12.0
  }
}
