package `in`.synacle.vigyanlens.core.common.api

import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/**
 * Rules for the teaching sections of an experiment spec (concepts, formulas, worked examples,
 * practice, glossary, takeaways, review). Pure Kotlin: shared by the app, the server and
 * `tools/validate-content`. The required sections per subject mirror `content/templates/<subject>.json`
 * (a test checks they agree).
 */
object TeachingRules {
  /** section -> (min, max). */
  private val COMMON = mapOf("concepts" to (3 to 8), "misconceptions" to (2 to 6), "real_life" to (2 to 6), "practice" to (6 to 8), "glossary" to (4 to 30), "takeaways" to (4 to 6))

  /** Required sections per subject, with counts. */
  val REQUIRED: Map<String, Map<String, Pair<Int, Int>>> =
    mapOf(
      "physics" to COMMON + mapOf("formulas" to (1 to 4), "worked_examples" to (2 to 3), "journey" to (10 to 10), "setup_guide" to (3 to 6), "explore" to (5 to 7), "predictions" to (1 to 1), "record" to (1 to 1), "textbook" to (1 to 1), "why" to (1 to 1), "sensors" to (3 to 5)),
      "chemistry" to COMMON + mapOf("formulas" to (1 to 4), "worked_examples" to (2 to 3), "safety" to (2 to 6), "journey" to (10 to 10), "setup_guide" to (3 to 6), "explore" to (5 to 7), "predictions" to (1 to 1), "record" to (1 to 1), "textbook" to (1 to 1), "why" to (1 to 1), "sensors" to (3 to 5)),
      "biology" to COMMON,
      "maths" to COMMON + mapOf("formulas" to (1 to 4), "worked_examples" to (2 to 3)),
    )

  /** Names that may appear in a formula expression without being a declared symbol. */
  private val FORMULA_WORDS = setOf("pi", "sqrt", "sin", "cos", "tan", "log", "ln", "exp", "abs")

  private val BOARD_NAMES = Regex("\\b(ncert|cbse|icse|state board)\\b", RegexOption.IGNORE_CASE)

  /** Mandatory English-only check: no Indic, Arabic, Cyrillic or CJK characters anywhere. */
  private fun foreignScript(c: Int) = c in 0x0900..0x0DFF || c in 0x0600..0x06FF || c in 0x0400..0x04FF || c in 0x4E00..0x9FFF

  fun check(spec: JsonObject, strict: Boolean): List<SchemaViolation> {
    val out = ArrayList<SchemaViolation>()
    scanText(spec, "$", out)
    val subject = (spec["subject"] as? JsonPrimitive)?.contentOrNull
    if (strict) requiredSections(spec, subject, out)
    formulas(spec, out)
    workedExamples(spec, out)
    journey(spec, out)
    predictions(spec, out)
    practice(spec, out)
    glossary(spec, out)
    longSentences(spec, out)
    return out
  }

  /** Human-review reminders (CI prints them; they never fail the build). */
  fun warnings(spec: JsonObject, id: String): List<String> {
    val status = ((spec["review"] as? JsonObject)?.get("status") as? JsonPrimitive)?.contentOrNull
    return when {
      spec["review"] == null && spec["concepts"] != null -> listOf("$id: has teaching sections but no review block")
      status == "draft" -> listOf("$id: review.status = draft (a human must check every formula, unit and number)")
      else -> emptyList()
    }
  }

  // ---- text hygiene ----

  private fun scanText(e: JsonElement, path: String, out: MutableList<SchemaViolation>) {
    when (e) {
      is JsonObject -> e.forEach { (k, v) -> scanText(v, "$path.$k", out) }
      is JsonArray -> e.forEachIndexed { i, v -> scanText(v, "$path[$i]", out) }
      is JsonPrimitive ->
        if (e.isString) {
          val t = e.content
          if (t.codePoints().anyMatch { foreignScript(it) }) out += SchemaViolation(path, "contains non-English script (English only, D-037)")
          if (t.contains("tamil", ignoreCase = true)) out += SchemaViolation(path, "mentions Tamil (English only, D-037)")
          BOARD_NAMES.find(t)?.let { out += SchemaViolation(path, "names a board (\"${it.value}\"); keep content generic") }
        }
    }
  }

  private fun requiredSections(spec: JsonObject, subject: String?, out: MutableList<SchemaViolation>) {
    val req = REQUIRED[subject] ?: return
    for ((name, range) in req) {
      val n = (spec[name] as? JsonArray)?.size ?: if (spec[name] is JsonObject) 1 else 0 // predictions and record are single objects
      if (n == 0) out += SchemaViolation("$.$name", "required for $subject lessons (${range.first} to ${range.second} items)")
      else if (n < range.first || n > range.second) out += SchemaViolation("$.$name", "needs ${range.first} to ${range.second} items, has $n")
    }
    if (spec["review"] == null) out += SchemaViolation("$.review", "required: {status: draft|reviewed}")
  }

  // ---- formulas ----

  private fun formulas(spec: JsonObject, out: MutableList<SchemaViolation>) {
    (spec["formulas"] as? JsonArray)?.forEachIndexed { i, el ->
      val f = el as? JsonObject ?: return@forEachIndexed
      val path = "$.formulas[$i]"
      val symbols = (f["symbols"] as? JsonArray).orEmpty().mapNotNull { ((it as? JsonObject)?.get("symbol") as? JsonPrimitive)?.contentOrNull }
      val dup = symbols.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
      dup.forEach { out += SchemaViolation("$path.symbols", "symbol \"$it\" is defined twice") }
      val expr = (f["expression"] as? JsonPrimitive)?.contentOrNull ?: return@forEachIndexed
      // A chemical equation ("kind": "chemical") has formulas, not algebra symbols: only the symbols list is checked for duplicates.
      if ((f["kind"] as? JsonPrimitive)?.contentOrNull == "chemical") return@forEachIndexed
      Regex("[A-Za-z_][A-Za-z0-9_]*").findAll(expr).map { it.value }.filter { it !in FORMULA_WORDS && it !in symbols }.distinct().forEach {
        out += SchemaViolation("$path.expression", "symbol \"$it\" is used in \"$expr\" but not defined in symbols")
      }
      symbols.filter { s -> !Regex("(?<![A-Za-z0-9_])${Regex.escape(s)}(?![A-Za-z0-9_])").containsMatchIn(expr) }.forEach {
        out += SchemaViolation("$path.symbols", "symbol \"$it\" is defined but not used in \"$expr\"")
      }
    }
  }

  // ---- journey and predictions ----

  /** The 10 stages of the chapter hub, in this order (docs/UI_CONTRACT.md). */
  val JOURNEY_KINDS = listOf("learn", "predict", "setup", "measure", "ghost", "discover", "explore", "why", "quiz", "record")

  private fun journey(spec: JsonObject, out: MutableList<SchemaViolation>) {
    val kinds = (spec["journey"] as? JsonArray)?.mapNotNull { ((it as? JsonObject)?.get("kind") as? JsonPrimitive)?.contentOrNull } ?: return
    if (kinds != JOURNEY_KINDS) out += SchemaViolation("$.journey", "stages must be exactly ${JOURNEY_KINDS.joinToString()} in this order, found ${kinds.joinToString()}")
  }

  private fun predictions(spec: JsonObject, out: MutableList<SchemaViolation>) {
    val preds = spec["predictions"] as? JsonObject ?: return
    val period = preds["period"] as? JsonObject
    val value = preds["value"] as? JsonObject
    if (period == null && value == null) {
      out += SchemaViolation("$.predictions", "needs either a \"period\" or a \"value\" numeric guess")
      return
    }
    val (path, p) = if (period != null) "$.predictions.period" to period else "$.predictions.value" to value!!
    val min = (p["min"] as? JsonPrimitive)?.doubleOrNull
    val max = (p["max"] as? JsonPrimitive)?.doubleOrNull
    if (min != null && max != null && min >= max) out += SchemaViolation(path, "min must be below max")
    val calc = p["expect"] as? JsonObject ?: return
    val expression = (calc["expression"] as? JsonPrimitive)?.contentOrNull ?: return
    val expect = (calc["expect"] as? JsonPrimitive)?.doubleOrNull ?: return
    val tol = ((calc["tolerancePct"] as? JsonPrimitive)?.doubleOrNull ?: 1.0) / 100.0
    val v = Arithmetic.eval(expression)
    if (v == null) out += SchemaViolation("$path.expect.expression", "cannot be evaluated: \"$expression\"")
    else if (abs(v - expect) > abs(expect) * tol + 1e-12) out += SchemaViolation("$path.expect", "\"$expression\" is ${"%.6g".format(v)} but the lesson says ${"%.6g".format(expect)}")
    if (min != null && max != null && expect !in min..max) out += SchemaViolation(path, "the expected value ${"%.4g".format(expect)} is outside min..max")
  }

  // ---- worked examples (the Worked examples section and each Explore tab's "go deeper") ----

  private fun workedExamples(spec: JsonObject, out: MutableList<SchemaViolation>) {
    (spec["worked_examples"] as? JsonArray)?.forEachIndexed { i, el -> (el as? JsonObject)?.let { checkExample(it, "$.worked_examples[$i]", out) } }
    (spec["explore"] as? JsonArray)?.forEachIndexed { i, el -> ((el as? JsonObject)?.get("go_deeper") as? JsonObject)?.let { checkExample(it, "$.explore[$i].go_deeper", out) } }
  }

  private fun checkExample(w: JsonObject, path: String, out: MutableList<SchemaViolation>) {
    run {
      val qualitative = (w["qualitative"] as? JsonPrimitive)?.contentOrNull == "true"
      val calc = w["calc"] as? JsonObject
      if (calc == null) {
        if (!qualitative) out += SchemaViolation("$path.calc", "a numeric worked example needs calc {expression, expect} so it can be re-computed (or set qualitative: true)")
        return@run
      }
      val expression = (calc["expression"] as? JsonPrimitive)?.contentOrNull ?: return@run
      val expect = (calc["expect"] as? JsonPrimitive)?.doubleOrNull ?: return@run
      val tol = ((calc["tolerancePct"] as? JsonPrimitive)?.doubleOrNull ?: 1.0) / 100.0
      val value = Arithmetic.eval(expression)
      if (value == null) {
        out += SchemaViolation("$path.calc.expression", "cannot be evaluated: \"$expression\" (use numbers, + - * / ^, sqrt(), pi, brackets)")
        return@run
      }
      if (abs(value - expect) > abs(expect) * tol + 1e-12) {
        out += SchemaViolation("$path.calc", "\"$expression\" is ${"%.6g".format(value)} but the lesson says ${"%.6g".format(expect)}")
      }
      // the written answer must contain the expected number
      val answer = (w["answer"] as? JsonPrimitive)?.contentOrNull.orEmpty()
      val numbers = Regex("-?\\d+(?:\\.\\d+)?").findAll(answer).mapNotNull { it.value.toDoubleOrNull() }.toList()
      if (numbers.none { abs(it - expect) <= abs(expect) * maxOf(tol, 0.02) + 1e-9 }) {
        out += SchemaViolation("$path.answer", "\"$answer\" does not contain the computed value ${"%.4g".format(expect)}")
      }
    }
  }

  // ---- practice and glossary ----

  private fun practice(spec: JsonObject, out: MutableList<SchemaViolation>) {
    val items = (spec["practice"] as? JsonArray).orEmpty()
    items.forEachIndexed { i, el ->
      val p = el as? JsonObject ?: return@forEachIndexed
      val difficulty = (p["difficulty"] as? JsonPrimitive)?.contentOrNull
      val hint = (p["hint"] as? JsonPrimitive)?.contentOrNull
      if ((difficulty == "medium" || difficulty == "hard") && hint.isNullOrBlank()) out += SchemaViolation("$.practice[$i].hint", "medium and hard questions need a hint")
    }
    if (items.size >= 6) {
      val levels = items.mapNotNull { ((it as? JsonObject)?.get("difficulty") as? JsonPrimitive)?.contentOrNull }.toSet()
      if (levels.size < 3) out += SchemaViolation("$.practice", "needs easy, medium and hard questions (has ${levels.joinToString()})")
    }
  }

  /** Every key term on a concept card must be defined in the glossary. */
  private fun glossary(spec: JsonObject, out: MutableList<SchemaViolation>) {
    val defined = (spec["glossary"] as? JsonArray).orEmpty().mapNotNull { ((it as? JsonObject)?.get("term") as? JsonPrimitive)?.contentOrNull?.lowercase() }.toSet()
    if (spec["glossary"] == null) return
    (spec["concepts"] as? JsonArray)?.forEachIndexed { i, el ->
      ((el as? JsonObject)?.get("key_terms") as? JsonArray)?.forEach { t ->
        val term = (t as? JsonPrimitive)?.contentOrNull ?: return@forEach
        if (term.lowercase() !in defined) out += SchemaViolation("$.concepts[$i].key_terms", "\"$term\" is not defined in glossary")
      }
    }
  }

  /** Sentences of more than 28 words are too hard for a 6th-7th standard reader. */
  private fun longSentences(spec: JsonObject, out: MutableList<SchemaViolation>) {
    val fields = listOf("concepts" to listOf("simple_explanation", "analogy"), "misconceptions" to listOf("why_wrong"), "real_life" to listOf("how_it_connects"), "practice" to listOf("explanation"))
    for ((section, keys) in fields) {
      (spec[section] as? JsonArray)?.forEachIndexed { i, el ->
        for (k in keys) {
          val t = ((el as? JsonObject)?.get(k) as? JsonPrimitive)?.contentOrNull ?: continue
          t.split(Regex("(?<=[.!?])\\s+")).forEach { s ->
            val words = s.trim().split(Regex("\\s+")).size
            if (words > 28) out += SchemaViolation("$.$section[$i].$k", "a sentence has $words words (max 28): \"${s.take(50)}...\"")
          }
        }
      }
    }
  }

  private fun JsonArray?.orEmpty() = this ?: JsonArray(emptyList())
}

/** A tiny, safe calculator for worked-example checks: numbers, + - * / ^, brackets, sqrt(), pi, and sin()/cos()/tan() that take DEGREES. Returns null if it cannot parse. */
object Arithmetic {
  private val TRIG: List<Pair<String, (Double) -> Double>> = listOf("sin" to Math::sin, "cos" to Math::cos, "tan" to Math::tan)

  fun eval(expr: String): Double? =
    try {
      val p = Parser(expr.replace(" ", ""))
      val v = p.sum()
      if (p.atEnd() && v.isFinite()) v else null
    } catch (e: IllegalArgumentException) {
      null
    }

  private class Parser(val s: String) {
    var i = 0

    fun atEnd() = i == s.length

    fun sum(): Double {
      var v = product()
      while (i < s.length && (s[i] == '+' || s[i] == '-')) v = if (s[i++] == '+') v + product() else v - product()
      return v
    }

    private fun product(): Double {
      var v = power()
      while (i < s.length && (s[i] == '*' || s[i] == '/')) v = if (s[i++] == '*') v * power() else v / power()
      return v
    }

    private fun power(): Double {
      val base = unary()
      return if (i < s.length && s[i] == '^') { i++; Math.pow(base, power()) } else base
    }

    private fun unary(): Double =
      if (i < s.length && s[i] == '-') { i++; -unary() } else if (i < s.length && s[i] == '+') { i++; unary() } else atom()

    private fun atom(): Double {
      require(i < s.length) { "unexpected end" }
      if (s[i] == '(') { i++; val v = sum(); require(i < s.length && s[i] == ')') { "missing )" }; i++; return v }
      if (s.startsWith("pi", i)) { i += 2; return Math.PI }
      for ((name, fn) in TRIG) {
        if (s.startsWith("$name(", i)) { i += name.length + 1; val v = sum(); require(i < s.length && s[i] == ')') { "missing )" }; i++; return fn(Math.toRadians(v)) }
      }
      if (s.startsWith("sqrt(", i)) { i += 5; val v = sum(); require(i < s.length && s[i] == ')') { "missing )" }; i++; return sqrt(v) }
      val start = i
      while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
      require(i > start) { "unexpected '${s[i]}'" }
      return s.substring(start, i).toDouble()
    }
  }
}
