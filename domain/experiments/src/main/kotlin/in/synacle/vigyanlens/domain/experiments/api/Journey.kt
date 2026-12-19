package `in`.synacle.vigyanlens.domain.experiments.api

import kotlinx.coroutines.flow.StateFlow

/** The 10 stages of a physics chapter, in order (content/templates/physics.json, docs/UI_CONTRACT.md). */
enum class StageKind { LEARN, PREDICT, SETUP, MEASURE, GHOST, DISCOVER, EXPLORE, WHY, QUIZ, RECORD }

/** DONE = ticked; CURRENT = the next one to do (numbered, highlighted); AVAILABLE = can be opened (done earlier or current); LOCKED = after the current one. */
enum class StageStatus { DONE, CURRENT, AVAILABLE, LOCKED }

data class StageUi(val kind: StageKind, /** 1-based number shown in the circle. */ val number: Int, val title: String, val subtitle: String, val status: StageStatus)

/** One measured trial. All numbers are code-formatted by the fit; show them as given. */
data class TrialUi(
  val no: Int,
  val lengthCm: String,
  /** √L in √m, 3 decimals. */
  val sqrtLength: String,
  val swings: Int,
  /** "1.452 ± 0.028". */
  val period: String,
  /** T squared in s^2, 3 decimals. */
  val periodSquared: String,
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

data class JourneyUiState(
  val status: LabStatus = LabStatus.LOADING,
  val error: LabError? = null,
  val experimentId: String = "",
  val title: String = "",
  val summary: String = "",
  /** "Motion and time". */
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
  val setupGuide: List<SetupStep> = emptyList(),
  val explore: List<ExploreTab> = emptyList(),
  /** String lengths to measure, in cm, in order. */
  val trialLengthsCm: List<Int> = emptyList(),
  val trials: List<TrialUi> = emptyList(),
  /** The length of the next trial in cm, or null when all are measured. */
  val nextTrialLengthCm: Int? = null,
  val fit: FitUi? = null,
  val record: RecordUi? = null,
  /** Concept cards, formula, worked examples, ... for the Learn stage. */
  val lesson: LessonContent? = null,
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

  /** "Start again": clears the trials, guesses and ticks. */
  fun startAgain()
}
