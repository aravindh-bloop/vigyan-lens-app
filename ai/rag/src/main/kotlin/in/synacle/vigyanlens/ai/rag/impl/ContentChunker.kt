package `in`.synacle.vigyanlens.ai.rag.impl

import `in`.synacle.vigyanlens.ai.rag.api.LessonChunk
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * Splits our content files into short chunks for retrieval. Only student-facing text is used;
 * `{placeholders}` (numbers that only exist after a measurement) are removed, so retrieved text
 * never carries a slot the tutor might fill with a guess.
 */
internal object ContentChunker {
  private val json = Json { ignoreUnknownKeys = true }
  private val PLACEHOLDER_SENTENCE = Regex("[^.!?]*\\{[A-Za-z0-9_]+\\}[^.!?]*[.!?]?")
  private const val MAX_WORDS = 60

  fun experiment(text: String): List<LessonChunk> {
    val o = json.parseToJsonElement(text) as? JsonObject ?: return emptyList()
    val id = o.str("id") ?: return emptyList()
    val title = o.str("title") ?: id
    val out = ArrayList<LessonChunk>()
    fun add(source: String, parts: List<String?>) {
      val t = parts.filterNotNull().joinToString(" ") { clean(it) }.trim()
      if (t.isNotEmpty()) split(t).forEachIndexed { i, s -> out += LessonChunk("$id/$source/$i", "$id/$source", "$title: $s") }
    }
    add("summary", listOf(o.str("summary"), (o["conceptTags"] as? JsonArray)?.mapNotNull { it.str() }?.joinToString(", ")))
    (o["phases"] as? JsonArray)?.forEach { p ->
      val ph = p as? JsonObject ?: return@forEach
      add(
        ph.str("kind") ?: "phase",
        listOf(ph.str("tutor")) + ph.strings("steps") + ((ph["explanations"] as? JsonObject)?.values?.map { it.str() } ?: emptyList()),
      )
    }
    (o["quiz"] as? JsonArray)?.forEachIndexed { i, q ->
      val qo = q as? JsonObject ?: return@forEachIndexed
      add("quiz$i", listOf(qo.str("q"), qo.str("explain")))
    }
    return out
  }

  fun pack(text: String): List<LessonChunk> {
    val o = json.parseToJsonElement(text) as? JsonObject ?: return emptyList()
    val id = o.str("id") ?: return emptyList()
    val name = o.str("object") ?: id
    val out = ArrayList<LessonChunk>()
    fun add(source: String, t: String) {
      if (t.isNotBlank()) split(clean(t)).forEachIndexed { i, s -> out += LessonChunk("$id/$source/$i", "$id/$source", "$name: $s") }
    }
    add("summary", o.str("summary") ?: "")
    add("parts", (o["parts"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let { p -> "${p.str("name")}: ${p.str("role")}." } }?.joinToString(" ") ?: "")
    add("steps", o.strings("steps").joinToString(" "))
    add("links", (o["links"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.str("idea") }?.joinToString(" ") ?: "")
    (o["quiz"] as? JsonArray)?.forEachIndexed { i, q -> (q as? JsonObject)?.let { add("quiz$i", "${it.str("q")} ${it.str("explain")}") } }
    return out
  }

  private fun clean(s: String) = PLACEHOLDER_SENTENCE.replace(s, "").replace(Regex("\\s+"), " ").trim()

  /** Chunks of at most [MAX_WORDS] words, split on sentence ends. */
  private fun split(text: String): List<String> {
    val sentences = text.split(Regex("(?<=[.!?])\\s+"))
    val out = ArrayList<String>()
    val cur = StringBuilder()
    var words = 0
    for (s in sentences) {
      val w = s.split(' ').size
      if (words > 0 && words + w > MAX_WORDS) {
        out += cur.toString().trim()
        cur.setLength(0)
        words = 0
      }
      cur.append(s).append(' ')
      words += w
    }
    if (cur.isNotBlank()) out += cur.toString().trim()
    return out
  }

  private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull

  private fun JsonObject.strings(k: String) = (this[k] as? JsonArray)?.mapNotNull { it.str() } ?: emptyList()

  private fun kotlinx.serialization.json.JsonElement.str() = (this as? JsonPrimitive)?.contentOrNull
}
