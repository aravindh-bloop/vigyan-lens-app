package `in`.synacle.vigyanlens.core.testing

import androidx.lifecycle.ViewModel
import `in`.synacle.vigyanlens.domain.experiments.api.ClarityUi
import `in`.synacle.vigyanlens.domain.experiments.api.CurveSeriesUi
import `in`.synacle.vigyanlens.domain.experiments.api.DirectionUi
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentKind
import `in`.synacle.vigyanlens.domain.experiments.api.ExploreTab
import `in`.synacle.vigyanlens.domain.experiments.api.FitUi
import `in`.synacle.vigyanlens.domain.experiments.api.GraphPoint
import `in`.synacle.vigyanlens.domain.experiments.api.GuessVerdict
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyController
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyUiState
import `in`.synacle.vigyanlens.domain.experiments.api.LabStatus
import `in`.synacle.vigyanlens.domain.experiments.api.PredictionUi
import `in`.synacle.vigyanlens.domain.experiments.api.RecordUi
import `in`.synacle.vigyanlens.domain.experiments.api.SeriesPoint
import `in`.synacle.vigyanlens.domain.experiments.api.SetupStep
import `in`.synacle.vigyanlens.domain.experiments.api.StageKind
import `in`.synacle.vigyanlens.domain.experiments.api.StageStatus
import `in`.synacle.vigyanlens.domain.experiments.api.StageUi
import `in`.synacle.vigyanlens.domain.experiments.api.QuizQuestionUi
import `in`.synacle.vigyanlens.domain.experiments.api.QuizUi
import `in`.synacle.vigyanlens.domain.experiments.api.SensorCard
import `in`.synacle.vigyanlens.domain.experiments.api.TextbookPage
import `in`.synacle.vigyanlens.domain.experiments.api.TiltUi
import `in`.synacle.vigyanlens.domain.experiments.api.TrialRunUi
import `in`.synacle.vigyanlens.domain.experiments.api.AiSource
import `in`.synacle.vigyanlens.domain.experiments.api.TutorUi
import `in`.synacle.vigyanlens.domain.experiments.api.TrialUi
import `in`.synacle.vigyanlens.domain.experiments.api.WhyUi
import `in`.synacle.vigyanlens.domain.experiments.api.WorkedExample
import `in`.synacle.vigyanlens.domain.experiments.journey.LengthSweep
import `in`.synacle.vigyanlens.domain.experiments.journey.Trial
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * For the UI developer: the Pendulum chapter hub with no sensors, content file or storage. [doneStages] opens the hub with
 * that many stages already ticked (0 to 10), so you can build every state; actions behave like the real controller
 * (sequential unlock, 3 trials, fit and record appear). **Every number here is made up** (periods follow the formula for
 * 20, 30 and 60 cm), so never present them as a student's measurement. [badTrials] = the three periods are almost equal
 * (the case the fit must warn about).
 */
class FakeJourneyViewModel(
  doneStages: Int = 0,
  private val badTrials: Boolean = false,
  private val limeWater: Boolean = false,
) : ViewModel(), JourneyController {
  private val done = StageKind.entries.take(doneStages.coerceIn(0, 10)).map { it.name }.toMutableSet()
  private var direction: Int? = if (doneStages >= 2) 1 else null
  private var guess: Double? = if (doneStages >= 2) 1.2 else null
  private val trials = mutableListOf<Trial>().apply { if (doneStages >= 4) addAll(sample()) }
  val actions = mutableListOf<String>()
  private val quiz = mutableMapOf<Int, Int>()
  private var run = TrialRunUi()
  private var tilt = TiltUi()

  private var tutor = TutorUi()
  private val _state = MutableStateFlow(build())
  override val state: StateFlow<JourneyUiState> = _state

  private fun sample() = listOf(0.30, 0.20, 0.60).map { l -> Trial(l, if (badTrials) 1.45 + l * 0.05 else 2 * PI * sqrt(l / 9.8), 6, 0.03) }

  override fun open(experimentId: String) { actions += "open($experimentId)"; publish() }

  override fun openStage(kind: StageKind) {
    actions += "openStage($kind)"
    if (kind.ordinal <= current() && kind in setOf(StageKind.LEARN, StageKind.WHY, StageKind.RECORD, StageKind.DISCOVER) && canTick(kind)) done += kind.name
    publish()
  }

  override fun completeStage(kind: StageKind) { actions += "completeStage($kind)"; if (kind.ordinal <= current() && canTick(kind)) done += kind.name; publish() }

  override fun answerDirection(choice: Int) { actions += "answerDirection($choice)"; if (choice in 0..2) direction = choice; publish() }

  override fun guessPeriod(seconds: Double) { actions += "guessPeriod($seconds)"; if (seconds in 0.2..5.0) guess = seconds; publish() }

  override fun submitTrial(lengthM: Double, periodS: Double, swings: Int, uncertaintyS: Double) {
    actions += "submitTrial($lengthM)"; if (trials.size < 3) trials += Trial(lengthM, periodS, swings, uncertaintyS); publish()
  }

  override fun answerQuiz(question: Int, choice: Int) { actions += "answerQuiz($question,$choice)"; quiz[question] = choice; if (quiz.size >= 4) done += StageKind.QUIZ.name; publish() }

  override fun startTrial(demo: Boolean) {
    actions += "startTrial($demo)"
    val l = listOf(0.30, 0.20, 0.60).getOrNull(trials.size) ?: return
    trials += Trial(l, if (badTrials) 1.45 + l * 0.05 else 2 * PI * sqrt(l / 9.8), 6, 0.03)
    run = TrialRunUi(message = "Trial saved (fake).", swings = 6, periodS = trials.last().periodS)
    publish()
  }

  override fun stopTrial() { actions += "stopTrial" }

  override fun startTilt() { actions += "startTilt"; tilt = TiltUi(true, 6.5f, true, true, 15); publish() }

  override fun stopTilt() { actions += "stopTilt"; tilt = TiltUi(); publish() }

  override fun calibrateHang() { actions += "calibrateHang"; tilt = TiltUi(true, 0f, true, true, 15); publish() }

  override fun askTutor(question: String) { actions += "askTutor($question)"; tutor = TutorUi(question, "A longer string means a slower swing, because gravity pulls the bob back more gently along a longer path. (fake answer)", false, AiSource.DEVICE); publish() }

  override fun speak(text: String) { actions += "speak" }

  override fun stopSpeaking() { actions += "stopSpeaking" }

  override fun redoTrial(no: Int) { actions += "redoTrial($no)"; if (no in 1..trials.size) trials.removeAt(no - 1); publish() }

  override fun cancelRedo() { actions += "cancelRedo" }

  private val chemTrials = mutableListOf<TrialUi>()
  private var clarity = ClarityUi()

  override fun startChemistryTrial(demo: Boolean) {
    actions += "startChemistryTrial($demo)"
    clarity = clarity.copy(cameraActive = !demo, crossFound = demo, milkState = if (demo) "BLOWING" else "READY")
    publish()
  }

  override fun stopChemistryTrial() { actions += "stopChemistryTrial"; clarity = clarity.copy(cameraActive = false, micActive = false); publish() }

  override fun updateCrossBox(x: Float, y: Float, size: Float) { clarity = clarity.copy(boxX = x, boxY = y, boxSize = size); publish() }

  override fun confirmCrossSeen() { actions += "confirmCrossSeen"; clarity = clarity.copy(crossFound = true, milkState = "BLOWING"); publish() }

  override fun feedCrossContrast(contrast: Float, meanLuma: Float) { actions += "feedCrossContrast" }

  override fun addManualBreath() { actions += "addManualBreath"; clarity = clarity.copy(breaths = clarity.breaths + 1, countedByHand = true); publish() }

  override fun markMilkyNow() { actions += "markMilkyNow"; clarity = clarity.copy(milkState = "MILKY", clarityPct = 40f, countedByHand = true); publish() }

  override fun finishNoChangeTrial() { actions += "finishNoChangeTrial"; clarity = clarity.copy(milkState = "NO_CHANGE"); publish() }

  override fun submitChemistryTrial(inputLabel: String, breaths: Int, curve: List<SeriesPoint>, noChange: Boolean, countedByHand: Boolean) {
    actions += "submitChemistryTrial($inputLabel)"
    if (chemTrials.size < 3) {
      chemTrials += TrialUi(chemTrials.size + 1, inputLabel = inputLabel, outputLabel = if (noChange) "No change" else "$breaths breaths", outputValue = breaths.toDouble(), noChange = noChange, countedByHand = countedByHand, clarityCurve = curve)
    }
    publish()
  }

  override fun startAgain() { actions += "startAgain"; done.clear(); trials.clear(); chemTrials.clear(); quiz.clear(); direction = null; guess = null; run = TrialRunUi(); clarity = ClarityUi(); publish() }

  private fun current() = StageKind.entries.indexOfFirst { it.name !in done }.let { if (it < 0) 10 else it }

  private fun canTick(kind: StageKind) = when (kind) {
    StageKind.PREDICT -> direction != null && guess != null
    StageKind.MEASURE, StageKind.DISCOVER, StageKind.WHY, StageKind.RECORD -> trials.size >= 3
    else -> true
  }

  private fun publish() { _state.value = build() }

  private fun f(v: Double, d: Int) = String.format(Locale.US, "%.${d}f", v)

  private fun build(): JourneyUiState {
    val titles = listOf("Learn from the textbook", "Predict", "Set up, with AR", "Measure", "See your prediction", "Discover the law", "Explore the ideas", "Why?", "Quiz", "Lab record")
    val subs = listOf("The page, the idea and T = 2π√(L/g)", "Faster or slower? Guess the period", "Step by step: pouch, 30 cm, hang, small angle", "Your phone is the pendulum: it times every swing", "The Prediction Ghost, in AR", "3 lengths · T against √L · find g", "Weight, swing size, length, gravity, energy, real life", "Your tutor explains, using your own numbers", "Four questions", "A practical record, ready to hand in")
    val cur = current()
    val stages = StageKind.entries.mapIndexed { i, k -> StageUi(k, i + 1, titles[i], subs[i], when { k.name in done -> StageStatus.DONE; i == cur -> StageStatus.CURRENT; i < cur -> StageStatus.AVAILABLE; else -> StageStatus.LOCKED }) }
    val rows = trials.mapIndexed { i, t -> TrialUi(i + 1, f(t.lengthM * 100, 0), f(sqrt(t.lengthM), 3), t.swings, "${f(t.periodS, 3)} ± ${f(t.uncertaintyS, 3)}", f(t.periodS * t.periodS, 3), t.periodS) }
    val fit = if (trials.size >= 3) LengthSweep.fit(trials) else null
    val pts = trials.map { GraphPoint(sqrt(it.lengthM).toFloat(), it.periodS.toFloat()) }
    val fitUi = fit?.let { FitUi(f(it.k, 3), f(it.rSquared, 3), f(it.g, 2), f(it.errorPercent, 1), pts, GraphPoint(0.85f, (it.k * 0.85).toFloat()), it.trusted, it.warning) }
    val g = guess
    val prediction = PredictionUi(
      DirectionUi("You make the string longer. Does the pendulum swing faster, slower or the same?", listOf("Faster", "Slower", "The same"), direction, direction?.let { it == 1 }, if (direction != null) 1 else null, if (direction != null) "A longer string means each swing takes longer." else null),
      g, g?.let { if (kotlin.math.abs(it - 1.10) / 1.10 <= 0.15) GuessVerdict.CLOSE else if (it > 1.10) GuessVerdict.TOO_HIGH else GuessVerdict.TOO_LOW }, if (g != null) "1.10" else null, if (g != null) "The formula gives about 1.10 s for 30 cm." else null,
    )
    val record = RecordUi(
      "Simple Pendulum", "19 December 2026", "To study how the time period of a simple pendulum depends on its length, and to find g.", "A smartphone, a string, a rigid support, a measuring tape and the VIGYAN LENS app.",
      "For small swings, T = 2π√(L/g).", listOf("Hang the phone from the support.", "Pull it a little and let go.", "The app records T.", "Repeat for three lengths."), rows, null, pts,
      fit?.let { listOf("Slope of the T–√L line: k = ${f(it.k, 3)} s/√m (r² = ${f(it.rSquared, 3)}).", "g = 4π² / k² = ${f(4 * PI * PI, 2)} / ${f(it.k * it.k, 3)} = ${f(it.g, 2)} m/s².", "Percentage error = ${f(it.errorPercent, 1)}%.") }.orEmpty(),
      fit?.let { "The value of g found is ${f(it.g, 2)} m/s², within ${f(it.errorPercent, 1)}% of 9.8 m/s²." }, listOf("Keep the swing small.", "Measure L to the middle of the phone.", "Let go gently."), listOf("The phone is not a point mass.", "Air resistance."), "Fake record (made-up numbers)",
    )
    if (limeWater) {
      val gases = listOf("Plain air (hand pump)", "Normal breath at rest", "Breath after 20 jumps")
      val lTitles = listOf("Learn from the textbook", "Predict", "Set up, with AR", "Measure", "See your prediction", "Discover the law", "Explore the ideas", "Why?", "Quiz", "Lab record")
      val lSubs = listOf("The test, the precipitate, and the balanced equation", "Which gas turns it milky fastest? Guess the breaths", "Glass, cross card, straw, dry phone stand, safety first", "Your phone watches the glass: it counts breaths and sees the milk", "Two glass tubes in AR: measured vs your guess", "3 gases · clarity curves · balanced atom count", "Settling, stirring, extra CO₂, egg shells, chalk", "Your tutor explains, using your own three trials", "Four questions", "Observations, 3-gas curves, equation, PDF share")
      val lStages = StageKind.entries.mapIndexed { i, k -> StageUi(k, i + 1, lTitles[i], lSubs[i], when { k.name in done -> StageStatus.DONE; i == cur -> StageStatus.CURRENT; i < cur -> StageStatus.AVAILABLE; else -> StageStatus.LOCKED }) }
      val fakeCurves = chemTrials.map { CurveSeriesUi(it.inputLabel, it.clarityCurve) }
      return JourneyUiState(
        status = LabStatus.READY, kind = ExperimentKind.LIME_WATER, experimentId = "chem-limewater",
        title = "Lime Water: catching carbon dioxide", summary = "Fake chemistry chapter for previews and tests.",
        chapter = "Chemical changes", chips = listOf("15 min", "Camera", "Microphone", "AR"), progress = done.size / 10f,
        stages = lStages, current = StageKind.entries.getOrNull(cur), continueLabel = if (cur >= 10) "Review the chapter" else "Continue: ${lTitles[cur]}",
        prediction = PredictionUi(DirectionUi("Which gas will turn the lime water milky fastest?", gases, direction, direction?.let { it == 2 }, if (direction != null) 2 else null, null), guess, null, null, null),
        predictUnit = "breaths", predictMin = 1f, predictMax = 40f, predictStep = 1f, predictHasFormula = false,
        trialInputLabels = gases, trials = chemTrials.toList(), nextTrialLabel = gases.getOrNull(chemTrials.size),
        curves = fakeCurves, clarity = clarity, tutor = tutor,
      )
    }
    return JourneyUiState(
      status = LabStatus.READY, experimentId = "phys-pendulum", title = "The Simple Pendulum", summary = "Your phone becomes the pendulum. Predict, measure it for real, see the physics in AR, and discover T = 2π√(L/g) yourself.",
      chapter = "Motion and time", chips = listOf("15 min", "Motion sensor", "AR"), progress = done.size / 10f, stages = stages, current = StageKind.entries.getOrNull(cur),
      continueLabel = if (cur >= 10) "Review the chapter" else "Continue: ${titles[cur]}", prediction = prediction,
      setupGuide = listOf(SetupStep("pouch", "Put the phone in a pouch", "Slide the phone into a cloth pouch and tie two strings in a V.", "A tight pouch stops twisting."), SetupStep("length", "Choose the string length", "Use 30 cm, then 20 cm, then 60 cm.", "")),
      explore = listOf(ExploreTab("weight", "Weight does not matter", "A heavier bob does not swing faster.", "A feather and a cannonball fall together in a vacuum.", "Time 10 swings with and without extra coins.", WorkedExample("A 0.2 kg and a 1 kg bob on 0.50 m. Find T.", listOf("T = 2π√(0.50 / 9.8)", "= 1.42"), "T = 1.42 s for both", "s"))),
      trialLengthsCm = listOf(30, 20, 60), trials = rows, nextTrialLengthCm = listOf(30, 20, 60).getOrNull(trials.size), fit = fitUi, record = record, lesson = null, run = run, tilt = tilt, tutor = tutor,
      textbook = TextbookPage("The Simple Pendulum", "Chapter: Motion and time", listOf("A pendulum is a weight hanging from a string.", "One full swing is called the period, T.", "T = 2π√(L/g)."), "T depends on L and g only."),
      sensors = listOf(SensorCard("gyro", "Gyroscope", "How fast the phone turns.", "Times every swing.", "Rock the phone.")),
      why = WhyUi("Gravity pulls the bob back; a longer string means a slower swing.", direction?.let { if (it == 1) "You were right." else "A longer string swings more slowly." }, g?.let { "The formula gives about 1.10 s." }, listOf("T depends on L and g.", "Mass does not matter.", "Keep swings small.")),
      quiz = QuizUi(List(4) { i -> QuizQuestionUi(i, "Fake question ${i + 1}?", listOf("A", "B", "C"), quiz[i], if (quiz[i] != null) 1 else null, if (quiz[i] != null) "Because." else null) }, quiz.size, quiz.count { it.value == 1 }, quiz.size == 4),
    )
  }
}
