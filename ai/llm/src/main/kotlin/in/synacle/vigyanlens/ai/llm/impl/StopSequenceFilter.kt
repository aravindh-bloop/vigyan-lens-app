package `in`.synacle.vigyanlens.ai.llm.impl

/**
 * Applies stop sequences to a token stream, including sequences split across chunks: it holds
 * back the last (longest stop - 1) characters until it knows they are not the start of a stop.
 * Allocates only when text is emitted (per token, not per sample: fine for ~20 tokens/s).
 */
internal class StopSequenceFilter(private val stops: List<String>) {
  private val hold = StringBuilder()
  private val maxStop = stops.maxOfOrNull { it.length } ?: 0
  var stopped = false
    private set

  /** Feeds a chunk; returns the text that is safe to show now (may be empty). */
  fun accept(chunk: String): String {
    if (stopped) return ""
    hold.append(chunk)
    var cut = -1
    for (s in stops) {
      val i = hold.indexOf(s)
      if (i >= 0 && (cut < 0 || i < cut)) cut = i
    }
    if (cut >= 0) {
      stopped = true
      val out = hold.substring(0, cut)
      hold.setLength(0)
      return out
    }
    val keep = (maxStop - 1).coerceAtLeast(0)
    if (hold.length <= keep) return ""
    val out = hold.substring(0, hold.length - keep)
    hold.delete(0, hold.length - keep)
    return out
  }

  /** End of stream: whatever is held back is real text. */
  fun flush(): String {
    if (stopped) return ""
    val out = hold.toString()
    hold.setLength(0)
    return out
  }

  companion object {
    /** Chat-template end markers that some builds leak, plus role turns a small model may start. */
    val TUTOR = listOf("<end_of_turn>", "<|im_end|>", "<|endoftext|>", "<eos>", "\nStudent:", "\nUser:", "\nQuestion:", "\n\n\n")
    val STRUCTURED = listOf("<end_of_turn>", "<|im_end|>", "<|endoftext|>", "<eos>")
  }
}
