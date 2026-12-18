package `in`.synacle.vigyanlens.ai.cloud.impl

/** Accumulates SSE lines into (event, data) pairs. Pure, for tests. */
internal class SseParser {
  private var event: String? = null
  private val data = StringBuilder()

  /** Feeds one line (without the newline); returns a complete event on a blank line. */
  fun line(line: String): Pair<String, String>? {
    if (line.isEmpty()) {
      if (event == null && data.isEmpty()) return null
      val out = (event ?: "message") to data.toString()
      event = null
      data.setLength(0)
      return out
    }
    when {
      line.startsWith("event:") -> event = line.removePrefix("event:").trim()
      line.startsWith("data:") -> {
        if (data.isNotEmpty()) data.append('\n')
        data.append(line.removePrefix("data:").removePrefix(" "))
      }
    }
    return null
  }
}

/** Long side <= [max] px, aspect kept. */
internal fun downscaledSize(width: Int, height: Int, max: Int): Pair<Int, Int> {
  val long = maxOf(width, height)
  if (long <= max) return width to height
  val s = max.toDouble() / long
  return maxOf(1, Math.round(width * s).toInt()) to maxOf(1, Math.round(height * s).toInt())
}
