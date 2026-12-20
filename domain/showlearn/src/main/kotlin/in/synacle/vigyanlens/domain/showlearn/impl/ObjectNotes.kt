package `in`.synacle.vigyanlens.domain.showlearn.impl

import `in`.synacle.vigyanlens.domain.showlearn.api.ObjectLesson

/** One short passage of a lesson, for grounding the tutor and as the no-AI answer. */
internal data class LessonNote(val source: String, val text: String)

/**
 * Picks the lesson passages that best match a question by shared words (pure, small: a pack has ~20 sentences, so no index is needed).
 * Ties keep the lesson's own order, so "how does it work?" gets the first steps.
 */
internal object ObjectNotes {
  private val STOP = setOf(
    "a", "an", "the", "and", "or", "of", "to", "in", "on", "at", "for", "with", "by", "is", "are", "was", "it", "its", "this", "that", "do", "does",
    "did", "what", "why", "how", "which", "when", "where", "who", "can", "will", "my", "me", "i", "you", "your", "be", "so", "if", "as", "from", "there",
    "work", "works", "working", "make", "makes", "thing",
  )

  fun all(l: ObjectLesson): List<LessonNote> = buildList {
    l.steps.forEachIndexed { i, s -> add(LessonNote("${l.id}/step${i + 1}", s)) }
    l.parts.forEach { add(LessonNote("${l.id}/part", "${it.name}: ${it.role}")) }
    if (l.summary.isNotBlank()) add(LessonNote("${l.id}/summary", l.summary))
    l.links.forEach { add(LessonNote("${l.id}/link", it)) }
    l.quiz.forEach { add(LessonNote("${l.id}/quiz", it.explain)) }
  }.filter { it.text.isNotBlank() }

  fun best(l: ObjectLesson, question: String, k: Int): List<LessonNote> {
    val q = words(question)
    val notes = all(l)
    if (q.isEmpty()) return notes.take(k)
    val scored = notes.mapIndexed { i, n -> Triple(i, n, words(n.text).count { it in q }) }
    val hits = scored.filter { it.third > 0 }.sortedWith(compareByDescending<Triple<Int, LessonNote, Int>> { it.third }.thenBy { it.first })
    return (if (hits.isEmpty()) notes else hits.map { it.second }).take(k)
  }

  fun words(text: String): Set<String> =
    Regex("[a-z]+").findAll(text.lowercase()).map { stem(it.value) }.filter { it.length > 2 && it !in STOP }.toSet()

  private fun stem(w: String) = when {
    w.length > 5 && w.endsWith("ing") -> w.dropLast(3)
    w.length > 4 && w.endsWith("es") -> w.dropLast(2)
    w.length > 3 && w.endsWith("s") && !w.endsWith("ss") -> w.dropLast(1)
    else -> w
  }
}
