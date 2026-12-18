package `in`.synacle.vigyanlens.server.providers

import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readUTF8Line

/** Reads `data:` payloads from a server-sent-events body, one at a time. */
internal suspend fun ByteReadChannel.forEachSseData(block: suspend (String) -> Unit) {
  while (true) {
    val line = readUTF8Line() ?: break
    if (!line.startsWith("data:")) continue
    val data = line.removePrefix("data:").trim()
    if (data.isEmpty()) continue
    if (data == "[DONE]") break
    block(data)
  }
}

internal fun retryAfterMs(header: String?): Long? = header?.trim()?.toDoubleOrNull()?.let { (it * 1000).toLong() }

internal fun isRetryable(status: Int) = status == 429 || status == 408 || status >= 500
