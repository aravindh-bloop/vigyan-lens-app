package `in`.synacle.vigyanlens.core.common.api

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull

/**
 * Rules for content files that JSON Schema cannot express (phase order, quiz answers in range,
 * placeholders that name a declared result, box corners in order, unique ids). Pure Kotlin, so
 * the same code runs in the app (SpecValidator at load time), on the server and in
 * `tools/validate-content` (CI). Run the schema first; these rules assume the shape is right and
 * skip anything missing rather than failing twice.
 */
object ContentRules {
  /** The 9 phases, in the only allowed order (MASTER "The 9 phases"). */
  val PHASE_ORDER =
    listOf("hook", "predict", "setup", "measure", "visualize", "analyze", "compare", "apply", "quiz_record")

  private val SUBJECT_PREFIX = mapOf("phys" to "physics", "chem" to "chemistry", "bio" to "biology", "math" to "maths")

  /** `{key}` placeholders in tutor text; code replaces them with measured values. */
  private val PLACEHOLDER = Regex("\\{([A-Za-z][A-Za-z0-9_]*)\\}")

  /** Schema + rules for an experiment spec. [fileName] (without .json) must equal the id when given. */
  fun validateExperiment(schema: JsonSchemaLite, json: String, fileName: String? = null, strict: Boolean = false): List<SchemaViolation> {
    val element = parse(json) ?: return listOf(SchemaViolation("$", "is not valid JSON"))
    val shape = schema.validate(element)
    return if (shape.isNotEmpty()) shape else experimentRules(element.asObject(), fileName, strict)
  }

  /** Schema + rules for a Show & Learn pack. */
  fun validatePack(schema: JsonSchemaLite, json: String, fileName: String? = null): List<SchemaViolation> {
    val element = parse(json) ?: return listOf(SchemaViolation("$", "is not valid JSON"))
    val shape = schema.validate(element)
    return if (shape.isNotEmpty()) shape else packRules(element.asObject(), fileName)
  }

  /** [strict]: also require the teaching sections of the subject's template (shipped content; the app loads leniently). */
  fun experimentRules(spec: JsonObject, fileName: String? = null, strict: Boolean = false): List<SchemaViolation> {
    val out = ArrayList<SchemaViolation>()
    out += TeachingRules.check(spec, strict)
    val id = spec.str("id")
    if (fileName != null && id != null && id != fileName) out += SchemaViolation("$.id", "must match the file name \"$fileName.json\"")
    val subject = spec.str("subject")
    val prefix = id?.substringBefore('-')
    if (prefix != null && prefix != "plan" && SUBJECT_PREFIX[prefix] != subject) {
      out += SchemaViolation("$.id", "prefix \"$prefix-\" does not match subject \"$subject\" (use ${SUBJECT_PREFIX.entries.joinToString { "${it.key}- for ${it.value}" }})")
    }

    val results = spec.arr("results")?.mapNotNull { it.asObject().str("key") }.orEmpty()
    duplicates(results).forEach { out += SchemaViolation("$.results", "key \"$it\" is declared twice") }
    val resultSet = results.toSet()
    duplicates(spec.arr("sceneKeys")?.mapNotNull { it.asObject().str("key") }.orEmpty())
      .forEach { out += SchemaViolation("$.sceneKeys", "key \"$it\" is declared twice") }

    val inputs = spec.arr("inputs")?.mapNotNull { it.str() }?.toSet().orEmpty()
    val phases = spec.arr("phases").orEmpty()
    phases.forEachIndexed { i, el ->
      val p = el.asObject()
      val path = "$.phases[$i]"
      val kind = p.str("kind")
      val expected = PHASE_ORDER.getOrNull(i)
      if (kind != expected) out += SchemaViolation("$path.kind", "must be \"$expected\" (phase ${i + 1} of 9), found \"$kind\"")
      when (kind) {
        "predict" -> {
          val n = p.arr("choices")?.size ?: 0
          if (n < 2) out += SchemaViolation("$path.choices", "a predict phase needs 2 to 5 choices")
          if (p.str("predictionId") == null) out += SchemaViolation("$path.predictionId", "a predict phase needs a predictionId (the measurement uses it to judge the guess)")
        }
        "measure" -> if (p.str("sensor") == null) out += SchemaViolation("$path.sensor", "a measure phase must name its sensor")
      }
      // Any phase may measure (e.g. a second trial in apply); its sensor must be an input.
      p.str("sensor")?.let { sensor ->
        if (sensor !in inputs) out += SchemaViolation("$path.sensor", "\"$sensor\" is not listed in $.inputs")
      }
      p["explanations"]?.let { ex ->
        if (ex is JsonObject && ex.isNotEmpty() && "default" !in ex) out += SchemaViolation("$path.explanations", "needs a \"default\" entry, used when no other outcome matches")
      }
      // Every placeholder must name a declared result, so code can always fill it.
      textsOf(p).forEach { (sub, text) -> checkPlaceholders(text, "$path$sub", resultSet, out) }
    }

    spec.arr("quiz")?.forEachIndexed { i, el -> checkQuiz(el.asObject(), "$.quiz[$i]", out) }
    return out
  }

  fun packRules(pack: JsonObject, fileName: String? = null): List<SchemaViolation> {
    val out = ArrayList<SchemaViolation>()
    val id = pack.str("id")
    if (fileName != null && id != null && id != fileName) out += SchemaViolation("$.id", "must match the file name \"$fileName.json\"")
    val parts = pack.arr("parts").orEmpty()
    duplicates(parts.mapNotNull { it.asObject().str("name")?.lowercase() }).forEach { out += SchemaViolation("$.parts", "part \"$it\" is listed twice") }
    parts.forEachIndexed { i, el -> checkBox(el.asObject().arr("box"), "$.parts[$i].box", out) }
    val xray = pack.arr("xray").orEmpty()
    duplicates(xray.mapNotNull { it.asObject().str("id") }).forEach { out += SchemaViolation("$.xray", "shape id \"$it\" is used twice") }
    xray.forEachIndexed { i, el ->
      val s = el.asObject()
      val motion = s.str("motion")
      if (motion != null && motion != "none" && s.str("axis") == null) out += SchemaViolation("$.xray[$i].axis", "a moving shape (\"$motion\") needs an axis")
    }
    pack.arr("quiz")?.forEachIndexed { i, el -> checkQuiz(el.asObject(), "$.quiz[$i]", out) }
    return out
  }

  private fun checkQuiz(q: JsonObject, path: String, out: MutableList<SchemaViolation>) {
    val options = q.arr("options")?.size ?: return
    val answer = (q["answer"] as? JsonPrimitive)?.intOrNull ?: return
    if (answer !in 0 until options) out += SchemaViolation("$path.answer", "is $answer but there are only $options options (answers count from 0)")
  }

  private fun checkBox(box: JsonArray?, path: String, out: MutableList<SchemaViolation>) {
    val v = box?.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull } ?: return
    if (v.size == 4 && (v[0] >= v[2] || v[1] >= v[3])) out += SchemaViolation(path, "must be [x0, y0, x1, y1] with x0 < x1 and y0 < y1")
  }

  private fun checkPlaceholders(text: String, path: String, results: Set<String>, out: MutableList<SchemaViolation>) {
    for (m in PLACEHOLDER.findAll(text)) {
      val key = m.groupValues[1]
      if (key !in results) out += SchemaViolation(path, "placeholder {$key} is not a declared result (add it to $.results or fix the spelling)")
    }
  }

  /** (sub-path, text) for every student-visible text in a phase. */
  private fun textsOf(p: JsonObject): List<Pair<String, String>> = buildList {
    p.str("tutor")?.let { add(".tutor" to it) }
    p.arr("steps")?.forEachIndexed { i, s -> s.str()?.let { add(".steps[$i]" to it) } }
    p.arr("choices")?.forEachIndexed { i, s -> s.str()?.let { add(".choices[$i]" to it) } }
    (p["explanations"] as? JsonObject)?.forEach { (k, v) -> v.str()?.let { add(".explanations.$k" to it) } }
  }

  private fun duplicates(list: List<String>): Set<String> = list.groupingBy { it }.eachCount().filterValues { it > 1 }.keys

  private fun parse(json: String): JsonElement? = runCatching { Json.parseToJsonElement(json) }.getOrNull()

  private fun JsonElement.asObject(): JsonObject = this as? JsonObject ?: JsonObject(emptyMap())

  private fun JsonElement.str(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

  private fun JsonObject.str(key: String): String? = this[key]?.str()

  private fun JsonObject.arr(key: String): JsonArray? = this[key] as? JsonArray
}
