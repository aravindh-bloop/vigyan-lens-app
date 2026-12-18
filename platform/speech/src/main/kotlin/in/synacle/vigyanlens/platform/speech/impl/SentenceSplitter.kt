package `in`.synacle.vigyanlens.platform.speech.impl

/**
 * Cuts streamed text into sentences as soon as each one is complete, so speech can start before
 * the reply ends. A sentence ends at . ! or ? followed by whitespace (or the end of the stream),
 * except decimals ("1.42"), capital initials ("J. Bose") and common abbreviations ("e.g.", "Mr.").
 */
internal class SentenceSplitter {
  private val buf = StringBuilder()

  /** Feeds a chunk; returns the sentences it completed (possibly none). */
  fun feed(chunk: String): List<String> {
    buf.append(chunk)
    val out = ArrayList<String>()
    var start = 0
    var i = 0
    while (i < buf.length) {
      val c = buf[i]
      if ((c == '.' || c == '!' || c == '?') && i + 1 < buf.length && buf[i + 1].isWhitespace() && !isAbbreviation(start, i)) {
        val s = buf.substring(start, i + 1).trim()
        if (s.isNotEmpty()) out += s
        start = i + 1
      }
      i++
    }
    buf.delete(0, start)
    return out
  }

  /** The rest at the end of the stream. */
  fun flush(): String? {
    val s = buf.toString().trim()
    buf.setLength(0)
    return s.ifEmpty { null }
  }

  private fun isAbbreviation(start: Int, dot: Int): Boolean {
    if (buf[dot] != '.') return false
    var j = dot - 1
    while (j >= start && !buf[j].isWhitespace()) j--
    val raw = buf.substring(j + 1, dot + 1)
    // Initials are capitals ("J. Bose"); lower-case "s." / "m." are units ending a sentence.
    return raw.lowercase() in ABBREVIATIONS || (raw.length == 2 && raw[0].isUpperCase())
  }

  companion object {
    private val ABBREVIATIONS = setOf("e.g.", "i.e.", "etc.", "mr.", "mrs.", "ms.", "dr.", "vs.", "approx.", "no.")
  }
}
