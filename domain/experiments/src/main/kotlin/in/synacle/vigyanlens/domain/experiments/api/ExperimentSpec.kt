package `in`.synacle.vigyanlens.domain.experiments.api

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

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
  val title: LocalizedText,
  val conceptTags: List<String>,
  /** e.g. "pack-phys-pendulum@1"; null for planned lessons that use generic AR kit scenes. */
  val assetPack: String? = null,
  /** Measurement class id, e.g. "PendulumMeasurement"; null when there is no sensor step. */
  val measurement: String? = null,
  /** ArScene id, e.g. "PendulumScene", or a generic AR kit scene id for planned lessons. */
  val arScene: String,
  val inputs: List<InputKind>,
  val offlineReady: Boolean,
  /** Exactly 9, in [PhaseKind] order. */
  val phases: List<Phase>,
  /** 3-5 questions. */
  val quiz: List<QuizItem>,
  /** Every SceneState key this experiment emits, documented for the WORLD side. */
  val sceneKeys: List<SceneKeySpec> = emptyList(),
  /** Real-world quantities used by the measurement, e.g. lengths to try (cm). */
  val params: Map<String, JsonElement> = emptyMap(),
)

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
   * (e.g. "{period_s}"); the LLM never computes these numbers.
   */
  val tutor: LocalizedText,
  /** Extra pre-written lines (hints, step instructions) shown in order. */
  val steps: List<LocalizedText> = emptyList(),
  /** Answer choices (PREDICT, and optional choices elsewhere). */
  val choices: List<LocalizedText> = emptyList(),
  /** Initial SceneState values for this phase, merged over the previous phase's state. */
  val arState: Map<String, JsonPrimitive> = emptyMap(),
  /** Sensor used in this phase (MEASURE). */
  val sensor: InputKind? = null,
  /** Quality gate ids, e.g. "minSwings:4", "noiseFloorCalibrated". */
  val qualityGates: List<String> = emptyList(),
  /** True when the tutor may personalise this line with the student's numbers. */
  val personalize: Boolean = false,
)

@Serializable
data class QuizItem(
  val q: LocalizedText,
  val options: List<LocalizedText>,
  /** Index into [options]. */
  val answer: Int,
  val explain: LocalizedText? = null,
)

@Serializable
data class SceneKeySpec(
  val key: String,
  /** "float", "int", "bool" or "string". */
  val type: String,
  val description: String,
)

/**
 * Text in English and Tamil. In JSON either an object `{"en": "...", "ta": "..."}` or a plain
 * string (English only, allowed for planned lessons; built-in specs must have Tamil).
 */
@Serializable(with = LocalizedTextSerializer::class)
data class LocalizedText(val en: String, val ta: String? = null) {
  fun get(language: Language): String =
    when (language) {
      Language.EN -> en
      Language.TA -> ta ?: en
    }
}

enum class Language {
  EN,
  TA,
}

object LocalizedTextSerializer : KSerializer<LocalizedText> {
  override val descriptor: SerialDescriptor = buildClassSerialDescriptor("LocalizedText")

  override fun deserialize(decoder: Decoder): LocalizedText {
    val input = decoder as? JsonDecoder ?: error("LocalizedText supports JSON only")
    return when (val element = input.decodeJsonElement()) {
      is JsonPrimitive -> LocalizedText(en = element.content)
      is JsonObject ->
        LocalizedText(
          en = element["en"]?.jsonPrimitive?.contentOrNull ?: "",
          ta = element["ta"]?.jsonPrimitive?.contentOrNull,
        )
      else -> error("LocalizedText must be a string or an object")
    }
  }

  override fun serialize(encoder: Encoder, value: LocalizedText) {
    val output = encoder as? JsonEncoder ?: error("LocalizedText supports JSON only")
    output.encodeJsonElement(
      buildJsonObject {
        put("en", value.en)
        value.ta?.let { put("ta", it) }
      }
    )
  }
}
