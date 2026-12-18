package `in`.synacle.vigyanlens.server

import java.io.File
import java.security.MessageDigest

/**
 * Cache by content hash: in-memory LRU plus files on disk, so repeat questions and repeat scans
 * of the same image cost no provider quota (free tiers have low limits).
 */
class ResponseCache(private val dir: File?, private val capacity: Int = 500) {
  private val lru =
    object : LinkedHashMap<String, String>(64, 0.75f, true) {
      override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > capacity
    }

  @Synchronized
  fun get(key: String): String? {
    lru[key]?.let { return it }
    val f = dir?.let { File(it, "$key.txt") }?.takeIf { it.exists() } ?: return null
    return f.readText().also { lru[key] = it }
  }

  @Synchronized
  fun put(key: String, value: String) {
    lru[key] = value
    dir?.let {
      it.mkdirs()
      File(it, "$key.txt").writeText(value)
    }
  }

  companion object {
    fun key(vararg parts: Any?): String {
      val md = MessageDigest.getInstance("SHA-256")
      for (p in parts) {
        when (p) {
          null -> md.update(0)
          is ByteArray -> md.update(p)
          else -> md.update(p.toString().toByteArray())
        }
        md.update(0x1f)
      }
      return md.digest().joinToString("") { "%02x".format(it) }
    }
  }
}
