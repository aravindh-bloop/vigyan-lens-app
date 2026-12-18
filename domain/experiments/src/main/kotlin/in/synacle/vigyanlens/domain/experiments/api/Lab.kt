package `in`.synacle.vigyanlens.domain.experiments.api

import kotlinx.coroutines.flow.StateFlow

/*
 * The UI-facing lab API (docs/UI_CONTRACT.md). A screen needs only this file: collect [LabController.state] (and
 * [LabController.live] for the graph), draw it, call the actions. All logic, timing, AI, sensors and
 * speech stay behind the controller. Everything here is plain immutable data (English text, ready to show).
 */

enum class LabStatus {
  /** Loading the spec / starting. Show a progress indicator (never longer than ~1 s). */
  LOADING,
  READY,
  /** [LabUiState.error] says why; the lab cannot continue (see [LabError.retryable]). */
  ERROR,
}

/** Where the line in [LabUiState.aiLine] came from. */
enum class AiSource {
  /** The on-device model (works offline). */
  DEVICE,
  /** Our server (only when online and allowed). */
  CLOUD,
}

/** One check mark of the measurement (e.g. "enough swings"). */
data class CheckUi(
  val id: String,
  /** Short name to show next to the tick, e.g. "Swing size". */
  val label: String,
  val passed: Boolean,
  /** What is happening now, e.g. "swing 22° (max 15°)". */
  val detail: String,
  /** What to do when [passed] is false, e.g. "Let go from a hand's width to the side". Empty when passed. */
  val fix: String,
  /** True: [LabUiState.nextEnabled] stays false in a measuring phase until this passes. */
  val blocking: Boolean,
)

/** One measured value, already formatted by code (never format or compute numbers in the UI). */
data class ResultUi(val key: String, val label: String, val value: String, val unit: String)

data class QuizQuestionUi(
  val index: Int,
  val question: String,
  val options: List<String>,
  /** The option the student picked, or null. */
  val chosen: Int?,
  /** The right option: set once [chosen] is set (so the UI can mark it), else null. */
  val correct: Int?,
  /** Why the answer is right: set once [chosen] is set, else null. */
  val explain: String?,
)

data class QuizUi(
  val questions: List<QuizQuestionUi>,
  val answered: Int,
  /** Correct answers so far. */
  val score: Int,
  val allAnswered: Boolean,
)

/** A number the student types (e.g. the string length); the controller validates and stores it. */
data class InputFieldUi(
  val key: String,
  val label: String,
  val unit: String,
  val value: Double?,
  val min: Double,
  val max: Double,
)

data class LabError(
  val message: String,
  /** True: [LabController.restart] or [LabController.retry] may fix it; false: tell the student and go back. */
  val retryable: Boolean,
)

/**
 * Everything the lab screen draws, in one immutable object. Changes only when something visible
 * changes (never at sensor rate; for that use [LabController.live]).
 */
data class LabUiState(
  val status: LabStatus = LabStatus.LOADING,
  val experimentId: String = "",
  val title: String = "",
  val summary: String = "",

  // ---- where we are ----
  val phaseIndex: Int = 0,
  val phaseCount: Int = 9,
  val phase: PhaseKind = PhaseKind.HOOK,
  /** Friendly phase name for the header, e.g. "Predict". */
  val phaseLabel: String = "",

  // ---- the tutor bubble ----
  /** The phase's question or instruction (pre-written, numbers filled in by code). */
  val prompt: String = "",
  /** Pre-written explanation for the current outcome (empty if the phase has none). */
  val explanation: String = "",
  /** [prompt] + [explanation]: the pre-written tutor line. Always present, shown at once. */
  val prewrittenLine: String = "",
  /** The personalised line, **only once it is ready** (swap it in over [prewrittenLine]; no spinner for it). */
  val aiLine: String? = null,
  val aiSource: AiSource? = null,
  /** The student's question that [aiLine] answers, or null when it is a phase line. */
  val askedQuestion: String? = null,
  /** True while an answer to [askedQuestion] is still arriving (show it growing). */
  val aiStreaming: Boolean = false,
  /** What to show in the bubble: [aiLine] if present, else [prewrittenLine]. */
  val tutorLine: String = "",
  val steps: List<String> = emptyList(),

  // ---- prediction ----
  val choices: List<String> = emptyList(),
  val selectedChoice: Int? = null,
  /** From COMPARE on: was the guess right? */
  val predictionCorrect: Boolean? = null,
  /** From COMPARE on: the right choice. */
  val correctChoice: Int? = null,

  // ---- typed inputs (string length ...) ----
  val inputs: List<InputFieldUi> = emptyList(),
  val inputsEditable: Boolean = false,

  // ---- measuring ----
  /** True while sensors run. */
  val measuring: Boolean = false,
  val checks: List<CheckUi> = emptyList(),
  /** True when the live graph should be shown. */
  val showGraph: Boolean = false,
  val results: List<ResultUi> = emptyList(),
  /** Null until a result exists. False: show a "take care with these numbers" note. */
  val resultTrusted: Boolean? = null,
  /** Human-readable notes about the result (empty when all is well). */
  val resultNotes: List<String> = emptyList(),

  // ---- teaching content (the same for every phase; null for lessons without it) ----
  val lesson: LessonContent? = null,

  // ---- quiz and record ----
  val quiz: QuizUi? = null,
  val finished: Boolean = false,
  /** Absolute path of the lab record PDF once [finished] (the JSON sits next to it). */
  val labRecordPath: String? = null,

  // ---- navigation ----
  val canGoBack: Boolean = false,
  /** Can the "Next" button act now? When false, [nextBlockedReason] says why. */
  val nextEnabled: Boolean = true,
  val nextBlockedReason: String? = null,
  /** True on the last phase: the Next button means "Finish" (call [LabController.finish]). */
  val isLastPhase: Boolean = false,
  val canRetry: Boolean = false,

  // ---- speech ----
  val speechMuted: Boolean = false,

  val error: LabError? = null,
)

/** One live number next to the graph. */
data class LiveValue(val key: String, val label: String, val value: Double, val unit: String)

/** A scrolling window of one reading, for a graph. Arrays are read-only; a new object is emitted per update. */
class GraphWindow(
  val label: String,
  val unit: String,
  /** Seconds relative to the newest point (<= 0), oldest first. */
  val timesS: FloatArray,
  val values: FloatArray,
  /** A sensible fixed axis so the graph does not jump around. */
  val axisMin: Float,
  val axisMax: Float,
  val windowS: Float,
)

/** Live sensor view, separate from [LabUiState] because it changes ~15 times a second. */
data class LiveUi(val values: List<LiveValue> = emptyList(), val graph: GraphWindow? = null)

/**
 * What a screen talks to. Implemented by the real `LabViewModel` (Hilt) and by `FakeLabViewModel`
 * (core/testing, no sensors). Rules: no logic in the UI, no blocking calls, every action returns at
 * once, collect the flows lifecycle-aware (`collectAsStateWithLifecycle`).
 */
interface LabController {
  val state: StateFlow<LabUiState>

  /** ~15 Hz while measuring; empty otherwise. Collect it only in the composable that draws the graph. */
  val live: StateFlow<LiveUi>

  /** For the AR scene (WORLD): what the scene should show now. */
  val scene: StateFlow<SceneState>

  /** Starts an experiment by id (e.g. "phys-pendulum"); calling it again with the same id is a no-op. [demo] plays a simulated signal instead of the sensors. */
  fun start(experimentId: String, demo: Boolean = false)

  fun next()

  fun back()

  /** Redo the current measurement trial. */
  fun retry()

  /** Student typed the string length in metres (the controller checks the range). */
  fun setLength(metres: Double)

  /** [choice] is an index into [LabUiState.choices]. */
  fun answerPrediction(choice: Int)

  fun answerQuiz(question: Int, choice: Int)

  /** Saves the lab record (call on the last phase instead of [next]). */
  fun finish()

  /** A free question for the tutor. Answered on the device when possible. */
  fun ask(question: String)

  fun toggleMute()

  fun skipSpeech()

  /** Starts the same experiment again from the first phase. */
  fun restart()

  fun dismissError()
}

/**
 * The lesson pages of an experiment (concept cards, formulas, worked examples, misconceptions, real life,
 * practice, glossary, takeaways, safety). Static: it does not change while the lab runs, so draw it
 * once. All text is final English; worked-example numbers were re-computed by the validator, so show
 * them as written (rule 3 in docs/UI_CONTRACT.md).
 */
data class LessonContent(
  val concepts: List<ConceptCard> = emptyList(),
  val formulas: List<FormulaCard> = emptyList(),
  val workedExamples: List<WorkedExample> = emptyList(),
  val misconceptions: List<Misconception> = emptyList(),
  val realLife: List<RealLifeItem> = emptyList(),
  val practice: List<PracticeItem> = emptyList(),
  val glossary: List<GlossaryTerm> = emptyList(),
  val takeaways: List<String> = emptyList(),
  val safety: List<String> = emptyList(),
  /** "draft" or "reviewed". */
  val reviewStatus: String = "draft",
)
