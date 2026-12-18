package `in`.synacle.vigyanlens.domain.experiments.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

/**
 * One experiment, as stored in `content/experiments/<id>.json` (MASTER.md "Experiment spec
 * format"). The runtime plays any spec through the same 9 phases, so a new experiment never needs
 * new screens. The JSON schema is `content/schemas/experiment.schema.json`.
 */
@Serializable
data class ExperimentSpec(
  /** `<subject>-<name>`, e.g. "phys-pendulum". */
  val id: String,
  val version: Int,
  val subject: Subject,
  val classLevel: List<Int>,
  val title: String,
  /** One sentence: what the student will find out. */
  val summary: String,
  val conceptTags: List<String>,
  /** e.g. "pack-phys-pendulum@1"; null for planned lessons that use generic AR kit scenes. */
  val assetPack: String? = null,
  /** Measurement class id, e.g. "PendulumMeasurement"; null when there is no sensor step. */
  val measurement: String? = null,
  /** ArScene id, e.g. "PendulumScene", or a generic AR kit scene id for planned lessons. */
  val arScene: String,
  val inputs: List<InputKind>,
  val offlineReady: Boolean,
  /** Values the Measurement computes; text uses them as `{key}` placeholders. */
  val results: List<ResultSpec> = emptyList(),
  /** Exactly 9, in [PhaseKind] order. */
  val phases: List<Phase>,
  /** 3-5 questions. */
  val quiz: List<QuizItem>,
  /** Every SceneState key this experiment emits, documented for the WORLD side. */
  val sceneKeys: List<SceneKeySpec> = emptyList(),
  /** Numbers the Measurement reads (thresholds, rates); code owns their meaning. */
  val params: Map<String, JsonElement> = emptyMap(),
)

/** One computed value: `{key}` in text, a row in the lab record, an exact number for the tutor. */
@Serializable
data class ResultSpec(val key: String, val label: String, val unit: String, val decimals: Int)

@Serializable
enum class Subject {
  @SerialName("physics") PHYSICS,
  @SerialName("chemistry") CHEMISTRY,
  @SerialName("biology") BIOLOGY,
  @SerialName("maths") MATHS,
}

@Serializable
enum class InputKind {
  @SerialName("gyro") GYRO,
  @SerialName("accel") ACCEL,
  @SerialName("rotation") ROTATION,
  @SerialName("magnetometer") MAGNETOMETER,
  @SerialName("mic") MIC,
  @SerialName("camera") CAMERA,
  @SerialName("torch") TORCH,
  @SerialName("hands") HANDS,
  @SerialName("touch") TOUCH,
}

/** The 9 phases, fixed order, every experiment. */
@Serializable
enum class PhaseKind {
  /** A question or surprise that sets up the concept. */
  @SerialName("hook") HOOK,
  /** The student commits to a guess. */
  @SerialName("predict") PREDICT,
  /** Place the AR scene, get the apparatus ready. */
  @SerialName("setup") SETUP,
  /** The sensor or hand interaction runs; live readings shown. */
  @SerialName("measure") MEASURE,
  /** The AR shows what the numbers mean. */
  @SerialName("visualize") VISUALIZE,
  /** Code computes the result; the tutor explains it. */
  @SerialName("analyze") ANALYZE,
  /** Prediction vs result, and why they differ. */
  @SerialName("compare") COMPARE,
  /** A real-world link or a second trial with one thing changed. */
  @SerialName("apply") APPLY,
  /** 3-5 questions and a lab record. */
  @SerialName("quiz_record") QUIZ_RECORD,
}

@Serializable
data class Phase(
  val kind: PhaseKind,
  /**
   * Pre-written tutor line. May contain `{placeholders}` that code fills from the measured result
   * (e.g. "{period}", a key of [ExperimentSpec.results]); the LLM never computes these numbers.
   */
  val tutor: String,
  /** Extra pre-written lines (hints, step instructions) shown in order. */
  val steps: List<String> = emptyList(),
  /** Answer choices (PREDICT, and optional choices elsewhere). */
  val choices: List<String> = emptyList(),
  /** PREDICT: the question id the Measurement uses to find the correct choice. */
  val predictionId: String? = null,
  /** Initial SceneState values for this phase, merged over the previous phase's state. */
  val arState: Map<String, JsonPrimitive> = emptyMap(),
  /** Sensor used in this phase (MEASURE). */
  val sensor: InputKind? = null,
  /** Quality gate ids, e.g. "minSwings:4", "noiseFloorCalibrated". */
  val qualityGates: List<String> = emptyList(),
  /** True when the tutor may personalise this line with the student's numbers. */
  val personalize: Boolean = false,
  /** Pre-written explanations by outcome ("correct", "incorrect", ..., always "default"). */
  val explanations: Map<String, String> = emptyMap(),
)

@Serializable
data class QuizItem(
  val q: String,
  val options: List<String>,
  /** Index into [options]. */
  val answer: Int,
  /** Why the right answer is right. */
  val explain: String,
)

@Serializable
data class SceneKeySpec(
  val key: String,
  /** "float", "int", "bool" or "string". */
  val type: String,
  val description: String,
)
