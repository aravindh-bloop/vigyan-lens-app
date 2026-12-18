package `in`.synacle.vigyanlens.domain.experiments.api

import `in`.synacle.vigyanlens.core.common.api.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * One live reading for the UI (throttled to <= 30 Hz) and the scene. [values] keys are documented
 * per measurement, e.g. "angle_deg", "period_s".
 */
data class Reading(val timestampMs: Long, val values: Map<String, Double>)

/**
 * A quality gate's live status, e.g. id "minSwings:4", passed false, "2 of 4 swings". [label] and
 * [fix] are what the student reads ("Swing size" / "Let go from a hand's width to the side");
 * [blocking] gates must pass before the measuring phase can end.
 */
data class GateStatus(
  val id: String,
  val passed: Boolean,
  val detail: String,
  val label: String = "",
  val fix: String = "",
  val blocking: Boolean = false,
)

/** A number the student types for this measurement (e.g. the string length in metres). */
data class MeasurementInput(val key: String, val label: String, val unit: String, val min: Double, val max: Double)

/** The reading to plot while measuring, and a fixed axis for it. */
data class GraphSpec(val key: String, val label: String, val unit: String, val axisMin: Double, val axisMax: Double, val windowSeconds: Float = 10f)

/**
 * The computed result of a measurement. All numbers come from plain tested code, never from an AI
 * model. [values] feed the tutor prompt and the `{placeholders}` in pre-written text.
 */
data class MeasurementResult(
  val values: Map<String, Double>,
  val units: Map<String, String>,
  /** True when every quality gate passed. */
  val trusted: Boolean,
  /** Machine-readable notes, e.g. "twist_rejected:3". */
  val notes: List<String> = emptyList(),
)

/**
 * Sensor data in, result out (MASTER.md domain/experiments). One implementation per experiment,
 * e.g. PendulumMeasurement. Implemented by BRAIN.
 *
 * Lifecycle: [start] registers sensors (only during the MEASURE phase), [stop] releases them.
 * Calling [start] again begins a new trial; results accumulate until [reset].
 */
interface Measurement {
  /** Matches the spec's `measurement` field. */
  val id: String

  val readings: Flow<Reading>

  val gates: StateFlow<List<GateStatus>>

  /** Numbers the student must/may type, e.g. the pendulum's string length. */
  val inputs: List<MeasurementInput>
    get() = emptyList()

  /** Which reading to plot live, or null for no graph. */
  val graph: GraphSpec?
    get() = null

  /** Scene keys this measurement updates live (merged into the runtime's SceneState). */
  val scene: StateFlow<SceneState>

  suspend fun start(params: Map<String, Double> = emptyMap()): Outcome<Unit>

  fun stop()

  /** Student actions relevant to the measurement (e.g. Pour into a vessel, SetInput). */
  fun onAction(action: StudentAction) {}

  /** The result so far, or null before enough data. */
  fun result(): MeasurementResult?

  /**
   * Which choice of the PREDICT phase with [predictionId] is right, decided in code from the
   * result (e.g. "length_x4" -> index of "about 2 times as long"). Null if unknown.
   */
  fun correctChoice(predictionId: String): Int? = null

  /**
   * Outcome key for [phase]'s pre-written `explanations` (e.g. "milky", "too_few_swings"). Null
   * means the runtime's own choice: COMPARE uses "correct"/"incorrect", others "default".
   */
  fun outcome(phase: PhaseKind): String? = null

  fun reset()
}
