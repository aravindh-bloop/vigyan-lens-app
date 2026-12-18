package `in`.synacle.vigyanlens.domain.showlearn.impl

import `in`.synacle.vigyanlens.core.common.api.JsonSchemaLite
import `in`.synacle.vigyanlens.domain.showlearn.api.LessonModel
import `in`.synacle.vigyanlens.domain.showlearn.api.LessonSource
import `in`.synacle.vigyanlens.domain.showlearn.api.PartModel
import `in`.synacle.vigyanlens.domain.showlearn.api.QuizItemModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/** Validation and mapping of Show & Learn JSON (cloud replies and the offline pack) to [LessonModel]. Pure code. */
internal object ShowLearnParsing {
  /** Null (and a reason) when the JSON fails the shared schema or the box rules; never a half-valid lesson. */
  fun parts(json: String, schema: JsonSchemaLite): Result<List<Pair<String, List<PartModel>>>> = runCatching {
    val bad = schema.validate(json)
    require(bad.isEmpty()) { "parts reply invalid: ${bad.first()}" }
    val o = Json.parseToJsonElement(json).jsonObject
    listOf(o.str("object")!! to partsOf(o["parts"] as JsonArray))
  }

  fun details(json: String, schema: JsonSchemaLite): Result<List<QuizItemModel>> = runCatching {
    val bad = schema.validate(json)
    require(bad.isEmpty()) { "details reply invalid: ${bad.first()}" }
    quizOf(Json.parseToJsonElement(json).jsonObject["quiz"] as? JsonArray)
  }

  fun pack(json: String): LessonModel {
    val o = Json.parseToJsonElement(json).jsonObject
    return LessonModel(o.str("object")!!, partsOf(o["parts"] as JsonArray), quizOf(o["quiz"] as? JsonArray), LessonSource.PACK, complete = true)
  }

  fun aliases(json: String): List<String> =
    ((Json.parseToJsonElement(json).jsonObject["aliases"] as? JsonArray) ?: JsonArray(emptyList())).mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.lowercase() }

  /** Boxes must be inside the photo and not inverted; a part with a bad box is dropped (the rest stay). */
  private fun partsOf(a: JsonArray): List<PartModel> =
    a.mapNotNull { e ->
      val p = e.jsonObject
      val b = (p["box"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.floatOrNull } ?: return@mapNotNull null
      if (b.size != 4 || b.any { it !in 0f..1f } || b[0] >= b[2] || b[1] >= b[3]) return@mapNotNull null
      PartModel(p.str("name") ?: return@mapNotNull null, p.str("role") ?: return@mapNotNull null, b[0], b[1], b[2], b[3])
    }.also { require(it.isNotEmpty()) { "no part with a usable box" } }

  private fun quizOf(a: JsonArray?): List<QuizItemModel> =
    a?.mapNotNull { e ->
      val q = e.jsonObject
      val opts = (q["options"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: return@mapNotNull null
      val ans = (q["answer"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
      if (ans !in opts.indices) return@mapNotNull null
      QuizItemModel(q.str("q") ?: return@mapNotNull null, opts, ans, q.str("explain").orEmpty())
    }.orEmpty()

  private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
}
