package `in`.synacle.vigyanlens.domain.showlearn.impl

import `in`.synacle.vigyanlens.domain.showlearn.api.LessonPart
import `in`.synacle.vigyanlens.domain.showlearn.api.ObjectLesson
import `in`.synacle.vigyanlens.domain.showlearn.api.QuizItemModel
import `in`.synacle.vigyanlens.domain.showlearn.api.XrayMotion
import `in`.synacle.vigyanlens.domain.showlearn.api.XrayPart
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/** A whole offline pack to an [ObjectLesson]. Bad parts are dropped; a pack with no usable part fails. Pure code. */
internal object ObjectLessonParsing {
  private val SHAPES = setOf("cylinder", "torus", "box", "cone", "sphere")

  fun lesson(json: String): ObjectLesson {
    val o = Json.parseToJsonElement(json).jsonObject
    val parts = (o["parts"] as? JsonArray).orEmpty().mapNotNull { e ->
      val p = e.jsonObject
      val b = floats(p["box"]) ?: return@mapNotNull null
      if (b.size != 4 || b.any { it !in 0f..1f } || b[0] >= b[2] || b[1] >= b[3]) return@mapNotNull null
      LessonPart(p.str("name") ?: return@mapNotNull null, p.str("role") ?: return@mapNotNull null, b[0], b[1], b[2], b[3])
    }
    require(parts.isNotEmpty()) { "pack has no usable part" }
    val xray = (o["xray"] as? JsonArray).orEmpty().mapNotNull { e ->
      val p = e.jsonObject
      val pos = floats(p["pos"])?.takeIf { it.size == 3 } ?: return@mapNotNull null
      val size = floats(p["size"])?.takeIf { it.size == 3 && it.all { v -> v > 0f } } ?: return@mapNotNull null
      val shape = p.str("shape")?.takeIf { it in SHAPES } ?: return@mapNotNull null
      val motion = when (p.str("motion")) { "spin" -> XrayMotion.SPIN; "pulse" -> XrayMotion.PULSE; else -> XrayMotion.NONE }
      XrayPart(p.str("id") ?: return@mapNotNull null, p.str("label") ?: return@mapNotNull null, shape, pos[0], pos[1], size[0], size[1], colour(p.str("color")), motion)
    }
    val quiz = (o["quiz"] as? JsonArray).orEmpty().mapNotNull { e ->
      val q = e.jsonObject
      val opts = (q["options"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: return@mapNotNull null
      val ans = (q["answer"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
      if (ans !in opts.indices) return@mapNotNull null
      QuizItemModel(q.str("q") ?: return@mapNotNull null, opts, ans, q.str("explain").orEmpty())
    }
    return ObjectLesson(
      id = o.str("id") ?: error("pack has no id"),
      objectName = o.str("object") ?: error("pack has no object name"),
      summary = o.str("summary").orEmpty(),
      aliases = strings(o["aliases"]).map { it.lowercase() },
      parts = parts,
      xray = xray,
      steps = strings(o["steps"]),
      links = (o["links"] as? JsonArray).orEmpty().mapNotNull { e -> e.jsonObject.let { l -> l.str("idea")?.let { idea -> l.str("subject")?.let { "$it: $idea" } ?: idea } } },
      quiz = quiz,
    )
  }

  /** "#C77D2B" -> opaque ARGB; anything else -> a neutral grey. */
  fun colour(hex: String?): Long {
    val h = hex?.removePrefix("#") ?: return 0xFF9AA5B1
    return if (h.length == 6) h.toLongOrNull(16)?.let { 0xFF000000 or it } ?: 0xFF9AA5B1 else 0xFF9AA5B1
  }

  private fun floats(e: Any?) = (e as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.floatOrNull }

  private fun strings(e: Any?) = (e as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull } ?: emptyList()

  private fun JsonArray?.orEmpty(): List<kotlinx.serialization.json.JsonElement> = this ?: emptyList()

  private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
}

/** Alias matching for a classifier label (pure): exact, contained ("ceiling fan, electric fan" contains "fan"), or a whole word. */
internal object AliasMatch {
  fun matches(label: String, aliases: List<String>): Boolean {
    val h = label.trim().lowercase()
    if (h.isEmpty()) return false
    val words = h.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.toSet()
    return aliases.any { a -> a == h || h.contains(a) || a in words }
  }
}
