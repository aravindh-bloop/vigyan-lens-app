package `in`.synacle.vigyanlens.domain.experiments.api

import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.core.common.api.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** The tutor bubble: text so far, where it came from, and whether it is still streaming. */
data class TutorLine(
  val text: String,
  val source: Target,
  val streaming: Boolean,
)

/** Everything the lab screen needs to draw, as one immutable state. */
data class RuntimeState(
  val experimentId: String = "",
  val phaseIndex: Int = 0,
  val phase: PhaseKind = PhaseKind.HOOK,
  val tutor: TutorLine? = null,
  val choices: List<String> = emptyList(),
  val prediction: Int? = null,
  val latestReading: Reading? = null,
  val gates: List<GateStatus> = emptyList(),
  val result: MeasurementResult? = null,
  val quizAnswers: Map<Int, Int> = emptyMap(),
  /** Correct answers so far, once the quiz has started. */
  val quizScore: Int? = null,
  /** Whether the prediction was right (COMPARE onwards), or null if not judged. */
  val predictionCorrect: Boolean? = null,
  /** Numbers the student typed (SetInput), e.g. "length" = 0.5. */
  val inputs: Map<String, Double> = emptyMap(),
  val finished: Boolean = false,
  /** Path of the saved lab record (JSON + PDF) once QUIZ_RECORD completes. */
  val labRecordPath: String? = null,
  /** The phase's question/instruction with numbers filled in by code. */
  val prompt: String = "",
  /** [prompt] plus the pre-written explanation for the current outcome. Always set. */
  val prewrittenLine: String = "",
  /** The personalised line or follow-up answer; null until one is ready ([tutor] shows it when set). */
  val aiLine: TutorLine? = null,
  /** The student's follow-up question that [aiLine] answers. */
  val question: String? = null,
  /** From COMPARE on: the right choice of the PREDICT phase. */
  val correctChoice: Int? = null,
  /** Why the lab cannot continue or what failed (measurement did not start, record not saved). */
  val error: String? = null,
)

/**
 * Plays any [ExperimentSpec] through the 9 phases (MASTER.md domain/experiments). Emits
 * [SceneState] for the WORLD side's [ArScene], receives [StudentAction]s, runs the [Measurement],
 * computes results in code, asks the tutor for personalised lines through the AI router and falls
 * back to pre-written text. Implemented by BRAIN.
 */
interface ExperimentRuntime {
  val state: StateFlow<RuntimeState>

  val scene: StateFlow<SceneState>

  /** The measurement's readings, at most ~30 per second; for graphs. Nothing is emitted unless collected. */
  val readings: Flow<Reading>

  /**
   * Starts [spec] at the HOOK phase. [measurement] may be null for lessons without a sensor step.
   * The caller (lab screen) owns the lifecycle and must call [stop] when it leaves.
   */
  suspend fun start(spec: ExperimentSpec, measurement: Measurement?): Outcome<Unit>

  fun onAction(action: StudentAction)

  /** Stops measurement, generation and prefetch; releases everything. */
  fun stop()
}
