@file:OptIn(ExperimentalSerializationApi::class)

package `in`.synacle.vigyanlens.domain.experiments.api

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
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
  // ---- teaching sections (content/templates; all optional so older specs still load) ----
  val concepts: List<ConceptCard> = emptyList(),
  val formulas: List<FormulaCard> = emptyList(),
  @SerialName("worked_examples") val workedExamples: List<WorkedExample> = emptyList(),
  val misconceptions: List<Misconception> = emptyList(),
  @SerialName("real_life") val realLife: List<RealLifeItem> = emptyList(),
  val practice: List<PracticeItem> = emptyList(),
  val glossary: List<GlossaryTerm> = emptyList(),
  val takeaways: List<String> = emptyList(),
  val safety: List<String> = emptyList(),
  val review: ReviewInfo? = null,
  // ---- the 10-stage journey (physics template) ----
  @EncodeDefault(EncodeDefault.Mode.NEVER) val chapter: String = "",
  @EncodeDefault(EncodeDefault.Mode.NEVER) val minutes: Int = 0,
  @SerialName("trial_lengths_cm") val trialLengthsCm: List<Double> = emptyList(),
  @SerialName("trial_inputs") val trialInputs: TrialInputsSpec? = null,
  val journey: List<JourneyStageSpec> = emptyList(),
  val predictions: PredictionsSpec? = null,
  @SerialName("setup_guide") val setupGuide: List<SetupStep> = emptyList(),
  val explore: List<ExploreTab> = emptyList(),
  val record: RecordSpec? = null,
  val textbook: TextbookPage? = null,
  val why: WhyText? = null,
  val sensors: List<SensorCard> = emptyList(),
)

/** [kind] is one of learn, predict, setup, measure, ghost, discover, explore, why, quiz, record. */
@Serializable data class JourneyStageSpec(val kind: String, val title: String, val subtitle: String)

@Serializable data class DirectionQuestion(val question: String, val choices: List<String>, val answer: Int, val explain: String)

@Serializable
data class PeriodQuestion(
  val question: String,
  val lengthM: Double,
  val unit: String,
  val min: Double,
  val max: Double,
  val tolerancePct: Double = 15.0,
  val expect: WorkedCalc,
  val explain: String,
)

@Serializable data class TrialInputsSpec(val label: String, val unit: String = "", val values: List<String>)

@Serializable
data class ValueQuestion(
  val question: String,
  val unit: String,
  val min: Double,
  val max: Double,
  val step: Double = 1.0,
  val tolerancePct: Double = 15.0,
  val expect: WorkedCalc? = null,
  val explain: String,
)

@Serializable data class PredictionsSpec(val direction: DirectionQuestion, val period: PeriodQuestion? = null, val value: ValueQuestion? = null)

@Serializable
data class SetupStep(
  val id: String,
  val title: String,
  val text: String,
  @EncodeDefault(EncodeDefault.Mode.NEVER) val tip: String = "",
  @SerialName("why_it_matters") @EncodeDefault(EncodeDefault.Mode.NEVER) val whyItMatters: String = "",
  @SerialName("common_mistake") @EncodeDefault(EncodeDefault.Mode.NEVER) val commonMistake: String = "",
  @EncodeDefault(EncodeDefault.Mode.NEVER) val picture: String = "",
)

/** The textbook page of the Learn stage. */
@Serializable
data class TextbookPage(
  val title: String,
  @SerialName("page_label") @EncodeDefault(EncodeDefault.Mode.NEVER) val pageLabel: String = "",
  val paragraphs: List<String>,
  @SerialName("key_idea") val keyIdea: String,
  @SerialName("diagram_hint") @EncodeDefault(EncodeDefault.Mode.NEVER) val diagramHint: String = "",
)

/** Pre-written Why? text. The right-or-wrong verdict is decided in code; this is what to say about it. */
@Serializable
data class WhyText(
  @SerialName("big_idea") val bigIdea: String,
  @SerialName("direction_right") val directionRight: String,
  @SerialName("direction_wrong") val directionWrong: String,
  @SerialName("period_close") val periodClose: String,
  @SerialName("period_high") val periodHigh: String,
  @SerialName("period_low") val periodLow: String,
  val remember: List<String>,
)

/** [sensor] is one of gyro, accel, rotation, gravity, touch, camera, mic, torch. */
@Serializable
data class SensorCard(
  val sensor: String,
  val title: String,
  @SerialName("what_it_measures") val whatItMeasures: String,
  @SerialName("how_we_use_it") val howWeUseIt: String,
  @SerialName("try_it") val tryIt: String,
)

@Serializable
data class QuickCheck(val question: String, val options: List<String>, val answer: Int, val explain: String)

@Serializable
data class ExploreTab(
  val id: String,
  val title: String,
  val idea: String,
  val fact: String,
  @SerialName("try_it") val tryIt: String,
  @SerialName("go_deeper") val goDeeper: WorkedExample,
  @EncodeDefault(EncodeDefault.Mode.NEVER) val more: String = "",
  @SerialName("quick_check") val quickCheck: QuickCheck? = null,
)

/** The fixed parts of the school-style lab record. Observations, graph, calculation and result are built in code. */
@Serializable
data class RecordSpec(
  val aim: String,
  val apparatus: String,
  val theory: String,
  val procedure: List<String>,
  val precautions: List<String>,
  @SerialName("sources_of_error") val sourcesOfError: List<String>,
)

@Serializable
data class ConceptCard(
  val id: String,
  val title: String,
  @SerialName("simple_explanation") val simpleExplanation: String,
  @EncodeDefault(EncodeDefault.Mode.NEVER) val analogy: String = "",
  @EncodeDefault(EncodeDefault.Mode.NEVER) @SerialName("diagram_hint") val diagramHint: String = "",
  @SerialName("key_terms") val keyTerms: List<String> = emptyList(),
)

@Serializable data class FormulaSymbol(val symbol: String, val meaning: String, val unit: String)

/** [expression] is plain ASCII for code; [display] is the pretty form to draw (falls back to [expression]). */
@Serializable
data class FormulaCard(
  val name: String,
  val expression: String,
  @EncodeDefault(EncodeDefault.Mode.NEVER) val display: String = "",
  val symbols: List<FormulaSymbol>,
  @EncodeDefault(EncodeDefault.Mode.NEVER) @SerialName("derivation_or_origin") val origin: String = "",
  @EncodeDefault(EncodeDefault.Mode.NEVER) @SerialName("when_it_applies") val whenItApplies: String = "",
  @EncodeDefault(EncodeDefault.Mode.NEVER) val limits: String = "",
  /** "math" (default when empty) or "chemical". */
  @EncodeDefault(EncodeDefault.Mode.NEVER) val kind: String = "",
)

/** The numbers were re-computed by the validator; draw [steps] and [answer] as written. */
@Serializable
data class WorkedExample(
  val problem: String,
  val steps: List<String>,
  val answer: String,
  @EncodeDefault(EncodeDefault.Mode.NEVER) val unit: String = "",
  /** For the validator only (the UI ignores it). */
  val calc: WorkedCalc? = null,
  val qualitative: Boolean = false,
)

@Serializable data class WorkedCalc(val expression: String, val expect: Double, val tolerancePct: Double = 1.0)

@Serializable
data class Misconception(
  @SerialName("wrong_idea") val wrongIdea: String,
  @EncodeDefault(EncodeDefault.Mode.NEVER) @SerialName("why_students_think_it") val whyStudentsThinkIt: String = "",
  @SerialName("why_wrong") val whyWrong: String,
  @EncodeDefault(EncodeDefault.Mode.NEVER) @SerialName("quick_test") val quickTest: String = "",
)

@Serializable data class RealLifeItem(val where: String, @SerialName("how_it_connects") val howItConnects: String)

/** [difficulty] is "easy", "medium" or "hard". */
@Serializable
data class PracticeItem(val difficulty: String, val question: String, @EncodeDefault(EncodeDefault.Mode.NEVER) val hint: String = "", val answer: String, val explanation: String)

@Serializable data class GlossaryTerm(val term: String, val meaning: String)

/** `status` is "draft" until a human has reviewed the lesson; the UI may show a "draft" tag. */
@Serializable data class ReviewInfo(val status: String, val reviewer: String = "", val date: String = "")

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
