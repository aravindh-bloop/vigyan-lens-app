package `in`.synacle.vigyanlens.domain.experiments.api

import kotlinx.coroutines.flow.StateFlow

/** Which kind of 10-stage chapter is running. Keeps one shared Journey contract across Physics and Chemistry (Option B, D-070). */
enum class ExperimentKind { PENDULUM, LIME_WATER }

/** The 10 stages of a chapter, in order (docs/UI_CONTRACT.md, docs/CHEMISTRY_PLAN.md). */
enum class StageKind { LEARN, PREDICT, SETUP, MEASURE, GHOST, DISCOVER, EXPLORE, WHY, QUIZ, RECORD }

/** A generic (x, y) point for multi-series graphs (e.g. clarity % vs breaths). */
data class SeriesPoint(val x: Float, val y: Float)

/** One labelled curve for multi-series graphs (e.g. one curve per gas). */
data class CurveSeriesUi(val label: String, val points: List<SeriesPoint>)

/** Live camera + mic state for the Lime Water Measure stage. */
data class ClarityUi(
  val clarityPct: Float = 100f,
  val breaths: Int = 0,
  /** One of READY, BLOWING, MILKY, NO_CHANGE. */
  val milkState: String = "READY",
  val crossFound: Boolean = false,
  val boxX: Float = 0.5f,
  val boxY: Float = 0.5f,
  val boxSize: Float = 0.30f,
  val flags: List<String> = emptyList(),
  val curve: List<SeriesPoint> = emptyList(),
  val countedByHand: Boolean = false,
  val micActive: Boolean = false,
  val cameraActive: Boolean = false,
  val dbLevel: Float = -60f,
  val message: String? = null,
)

/** DONE = ticked; CURRENT = the next one to do (numbered, highlighted); AVAILABLE = can be opened (done earlier or current); LOCKED = after the current one. */
enum class StageStatus { DONE, CURRENT, AVAILABLE, LOCKED }

data class StageUi(val kind: StageKind, /** 1-based number shown in the circle. */ val number: Int, val title: String, val subtitle: String, val status: StageStatus)

/** One measured trial. All numbers are code-formatted by the engine; show them as given. */
data class TrialUi(
  val no: Int,
  val lengthCm: String = "",
  /** √L in √m, 3 decimals. */
  val sqrtLength: String = "",
  val swings: Int = 0,
  /** "1.452 ± 0.028". */
  val period: String = "",
  /** T squared in s^2, 3 decimals. */
  val periodSquared: String = "",
  /** The measured period in seconds, for drawing (a pendulum that swings with this period). */
  val periodS: Double = 0.0,
  /** Generalised input label (e.g. gas name for Lime Water). */
  val inputLabel: String = "",
  /** Generalised formatted output (e.g. "12 breaths" or "No change"). */
  val outputLabel: String = "",
  /** Generalised numeric output (e.g. breaths to milky, or periodS). */
  val outputValue: Double = 0.0,
  val noChange: Boolean = false,
  val countedByHand: Boolean = false,
  val clarityCurve: List<SeriesPoint> = emptyList(),
  val extras: Map<String, String> = emptyMap(),
)

/** A point for the T against √L graph (plot x = [sqrtLength] in √m, y = [periodS] in s). */
data class GraphPoint(val sqrtLength: Float, val periodS: Float)

enum class GuessVerdict { CLOSE, TOO_HIGH, TOO_LOW }

data class PredictionUi(
  val direction: DirectionUi?,
  val periodGuessS: Double?,
  val periodVerdict: GuessVerdict?,
  /** The formula's period for the guessed length, "1.10". Shown only after the student has guessed. */
  val expectedS: String?,
  val periodExplain: String?,
)

data class DirectionUi(val question: String, val choices: List<String>, val selected: Int?, /** Null until answered. */ val correct: Boolean?, val correctChoice: Int?, val explain: String?)

/** Result of fitting T = k √L through the origin. [warning] is a student-facing message when the data looks wrong (for example, nearly equal periods for different lengths). */
data class FitUi(
  val slope: String,
  val rSquared: String,
  val g: String,
  val errorPercent: String,
  val points: List<GraphPoint>,
  /** The fitted line from the origin to [lineEnd]. */
  val lineEnd: GraphPoint,
  val trusted: Boolean,
  val warning: String?,
)

/** The school-style lab record. Sections that depend on the student's numbers are empty until there are 3 trials. */
data class RecordUi(
  val title: String,
  /** The real date, "19 December 2026". */
  val date: String,
  val aim: String,
  val apparatus: String,
  val theory: String,
  val procedure: List<String>,
  val observations: List<TrialUi>,
  /** "Prediction before the experiment: a longer string swings Slower; period of a 30 cm pendulum ≈ 1.3 s (formula: 1.10 s)." */
  val predictionLine: String?,
  val graph: List<GraphPoint>,
  val calculation: List<String>,
  val result: String?,
  val precautions: List<String>,
  val sourcesOfError: List<String>,
  /** Plain text of the whole record, for Share. */
  val plainText: String,
)

/** The "Why?" page text, chosen in code from the student's own answers. */
data class WhyUi(val bigIdea: String, val directionLine: String?, val periodLine: String?, val remember: List<String>)

/** Where a trial is: hang the phone and wait until it is still, pull it aside, then it swings and is timed. */
enum class RunPhase { IDLE, HANG, PULL, SWING }

/** The AI tutor in the chapter: [answer] fills in as it streams; [source] says where it came from (the device works offline). */
data class TutorUi(val question: String? = null, val answer: String = "", val streaming: Boolean = false, val source: AiSource? = null, val failed: Boolean = false,
  /** No AI could answer, so [answer] is the best-matching passage of the lesson itself. */
  val fromLesson: Boolean = false,
)

/** A live trial on the Measure stage. */
data class TrialRunUi(
  val running: Boolean = false,
  val phase: RunPhase = RunPhase.IDLE,
  /** How far the hanging phone is pulled aside right now (from the tilt sensor), degrees; null until the hanging position is set. */
  val preAngleDeg: Float? = null,
  /** 0..1: how long the phone has been still while hanging (1 = ready). */
  val stillness: Float = 0f,
  /** Swing angle in degrees (positive to the right). */
  val angleDeg: Float = 0f,
  val swings: Int = 0,
  val periodS: Double? = null,
  /** Size of the acceleration the phone feels, m/s² (about 9.8 at rest, a little more at the bottom of a swing). */
  val accelMs2: Float = 0f,
  val secondsLeft: Int = 0,
  /** The checks with the reason and the fix for each failing one. */
  val checks: List<CheckUi> = emptyList(),
  /** The last ~10 s of swing angle, oldest first, for the graph. */
  val graph: List<Float> = emptyList(),
  /** "Trial saved: T = 1.10 s" or why it was not saved. */
  val message: String? = null,
)

/** How far the hanging phone is tilted from its resting (hanging) position, from the accelerometer. */
data class TiltUi(val active: Boolean = false, val angleDeg: Float? = null, val calibrated: Boolean = false, /** Under the small-angle limit. */ val ok: Boolean = false, val maxDeg: Int = 15)

data class JourneyUiState(
  val status: LabStatus = LabStatus.LOADING,
  val error: LabError? = null,
  val kind: ExperimentKind = ExperimentKind.PENDULUM,
  val experimentId: String = "",
  val title: String = "",
  val summary: String = "",
  /** "Motion and time" or "Chemical changes". */
  val chapter: String = "",
  /** e.g. "15 min", "Motion sensor", "AR". */
  val chips: List<String> = emptyList(),
  /** Done stages / 10. */
  val progress: Float = 0f,
  val stages: List<StageUi> = emptyList(),
  /** The stage the Continue button opens; null when all 10 are done. */
  val current: StageKind? = null,
  /** "Continue: Explore the ideas", or "Review the chapter" when done. */
  val continueLabel: String = "",
  val prediction: PredictionUi = PredictionUi(null, null, null, null, null),
  val predictQuestion: String = "",
  val predictUnit: String = "s",
  val predictMin: Float = 0.2f,
  val predictMax: Float = 3.0f,
  val predictStep: Float = 0f,
  val predictHasFormula: Boolean = true,
  val setupGuide: List<SetupStep> = emptyList(),
  val explore: List<ExploreTab> = emptyList(),
  /** String lengths to measure, in cm, in order (pendulum). */
  val trialLengthsCm: List<Int> = emptyList(),
  /** Generalised input labels (e.g. the 3 gases for Lime Water). */
  val trialInputLabels: List<String> = emptyList(),
  val trials: List<TrialUi> = emptyList(),
  /** The length of the next trial in cm, or null when all are measured. */
  val nextTrialLengthCm: Int? = null,
  /** The label of the next trial (e.g. "Normal breath at rest"), or null when all are measured. */
  val nextTrialLabel: String? = null,
  /** 1-based number of the trial being measured again, or null. */
  val redoTrialNo: Int? = null,
  val fit: FitUi? = null,
  /** Per-trial clarity curves for multi-series graphs (Lime Water). */
  val curves: List<CurveSeriesUi> = emptyList(),
  val record: RecordUi? = null,
  /** Concept cards, formula, worked examples, ... for the Learn stage. */
  val lesson: LessonContent? = null,
  val textbook: TextbookPage? = null,
  val sensors: List<SensorCard> = emptyList(),
  val why: WhyUi? = null,
  val quiz: QuizUi? = null,
  val run: TrialRunUi = TrialRunUi(),
  val tilt: TiltUi = TiltUi(),
  val clarity: ClarityUi = ClarityUi(),
  val tutor: TutorUi = TutorUi(),
)

/**
 * The chapter hub and its 10 stages (Round 2, from the reference app). Draw [JourneyUiState.stages] as the list, open a stage's page
 * with [openStage], and collect state with collectAsStateWithLifecycle. Logic (fits, verdicts, record text) is all in code; the UI
 * only draws. The Measure stage runs the sensor through [LabController]; each finished trial is then submitted here with [submitTrial].
 */
interface JourneyController {
  val state: StateFlow<JourneyUiState>

  fun open(experimentId: String)

  /** Opens a stage. View-only stages (Learn, Why, Record) are ticked when opened; locked stages are ignored. */
  fun openStage(kind: StageKind)

  /** Ticks a stage that has no automatic end (Setup, Ghost, Explore, Quiz). Ignored while its requirements are not met. */
  fun completeStage(kind: StageKind)

  fun answerDirection(choice: Int)

  /** The student's guess of the period for the content's guess length, in seconds. Out-of-range guesses are ignored. */
  fun guessPeriod(seconds: Double)

  /** One finished measurement. [uncertaintyS] is the spread of the swing times. Ignored once all trials are in. */
  fun submitTrial(lengthM: Double, periodS: Double, swings: Int, uncertaintyS: Double)

  /** Answers one question of the Quiz stage; the stage is ticked when all are answered. */
  fun answerQuiz(question: Int, choice: Int)

  /**
   * Starts the next trial: the phone's sensors time the swing for the next string length. It stops by itself after a set time, or
   * with [stopTrial]. A good trial is saved automatically (no need to call [submitTrial]); a bad one is not, and [TrialRunUi.message] says why.
   * [demo] plays a simulated swing (debug builds, no sensors needed).
   */
  fun startTrial(demo: Boolean = false)

  fun stopTrial()

  /** Starts the live tilt reading (Set up and Measure pages). Stop it when the page closes. */
  fun startTilt()

  fun stopTilt()

  /** "The phone is hanging still now": takes the current position as the zero for the tilt. */
  fun calibrateHang()

  /** Asks the AI tutor a question about this chapter. The answer streams into [JourneyUiState.tutor]; it works offline (on-device) and never blocks. */
  fun askTutor(question: String)

  /** Reads [text] aloud (offline voice). Mute and skip follow the phone's voice settings. */
  fun speak(text: String)

  fun stopSpeaking()

  /** "Start again": clears the trials, guesses and ticks. */
  /** Measure trial [no] (1-based) again: the next good trial replaces it. */
  fun redoTrial(no: Int)

  /** Leaves redo mode without measuring. */
  fun cancelRedo()

  // ---- Lime Water (chemistry) measurement hooks ----
  fun startChemistryTrial(demo: Boolean = false) {}

  fun stopChemistryTrial() {}

  fun setChemistryMicrophoneEnabled(enabled: Boolean) {}

  fun updateCrossBox(x: Float, y: Float, size: Float) {}

  fun confirmCrossSeen() {}

  fun feedCrossContrast(contrast: Float, meanLuma: Float) {}

  fun addManualBreath() {}

  fun markMilkyNow() {}

  fun finishNoChangeTrial() {}

  fun submitChemistryTrial(inputLabel: String, breaths: Int, curve: List<SeriesPoint>, noChange: Boolean, countedByHand: Boolean) {}

  fun startAgain()
}
