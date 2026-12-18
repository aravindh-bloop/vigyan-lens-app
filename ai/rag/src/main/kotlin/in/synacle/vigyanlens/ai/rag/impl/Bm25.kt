package `in`.synacle.vigyanlens.ai.rag.impl

import `in`.synacle.vigyanlens.ai.rag.api.LessonChunk
import `in`.synacle.vigyanlens.ai.rag.api.LessonHit
import kotlin.math.ln

/** Lower-case word tokens with stop words removed and a light English suffix stemmer. */
internal object Tokenizer {
  private val WORD = Regex("[a-z0-9]+")
  private val STOP =
    setOf(
      "a", "an", "the", "and", "or", "but", "of", "to", "in", "on", "at", "for", "with", "by", "from", "is", "are", "was", "were",
      "be", "been", "it", "its", "this", "that", "these", "those", "as", "so", "if", "then", "than", "your", "you", "we", "our",
      "they", "their", "he", "she", "do", "does", "did", "what", "why", "how", "which", "when", "where", "who", "can", "will",
      "not", "no", "yes", "into", "out", "up", "down", "about", "there", "here", "my", "me", "i", "has", "have", "had",
    )

  fun tokens(text: String): List<String> =
    WORD.findAll(text.lowercase()).map { it.value }.filter { it !in STOP && it.length > 1 }.map(::stem).toList()

  /** Plural and verb endings only: "swings" / "swinging" / "swinged" -> "swing". */
  fun stem(w: String): String =
    when {
      w.length > 5 && w.endsWith("ing") -> w.dropLast(3)
      w.length > 4 && w.endsWith("ies") -> w.dropLast(3) + "y"
      w.length > 4 && w.endsWith("es") && (w.endsWith("ches") || w.endsWith("shes") || w.endsWith("xes") || w.endsWith("sses")) -> w.dropLast(2)
      w.length > 4 && w.endsWith("ed") -> w.dropLast(2)
      w.length > 3 && w.endsWith("s") && !w.endsWith("ss") && !w.endsWith("us") -> w.dropLast(1)
      else -> w
    }
}

/** Okapi BM25 (k1 = 1.2, b = 0.75) over a fixed set of chunks. Built once; search is read-only. */
internal class Bm25(private val chunks: List<LessonChunk>, private val k1: Double = 1.2, private val b: Double = 0.75) {
  private val docTerms: List<Map<String, Int>> = chunks.map { c -> Tokenizer.tokens(c.text).groupingBy { it }.eachCount() }
  private val docLen = docTerms.map { it.values.sum() }
  private val avgLen = if (docLen.isEmpty()) 0.0 else docLen.average()
  private val idf: Map<String, Double> = run {
    val n = chunks.size.toDouble()
    val df = HashMap<String, Int>()
    docTerms.forEach { d -> d.keys.forEach { df[it] = (df[it] ?: 0) + 1 } }
    df.mapValues { (_, f) -> ln(1 + (n - f + 0.5) / (f + 0.5)) }
  }

  val size: Int
    get() = chunks.size

  fun search(query: String, k: Int): List<LessonHit> {
    val q = Tokenizer.tokens(query).distinct()
    if (q.isEmpty() || chunks.isEmpty()) return emptyList()
    val scores = DoubleArray(chunks.size)
    for (term in q) {
      val w = idf[term] ?: continue
      for (i in chunks.indices) {
        val tf = docTerms[i][term] ?: continue
        scores[i] += w * tf * (k1 + 1) / (tf + k1 * (1 - b + b * docLen[i] / avgLen))
      }
    }
    return scores.indices.filter { scores[it] > 0 }.sortedByDescending { scores[it] }.take(k).map { LessonHit(chunks[it], scores[it]) }
  }
}
