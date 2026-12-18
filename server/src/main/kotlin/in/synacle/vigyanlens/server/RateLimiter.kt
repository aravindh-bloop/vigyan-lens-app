package `in`.synacle.vigyanlens.server

import java.util.concurrent.ConcurrentHashMap

/** Per-session sliding window: at most [perMinute] requests in any 60 s. */
class RateLimiter(private val perMinute: Int, private val nowMs: () -> Long = System::currentTimeMillis) {
  private val windows = ConcurrentHashMap<String, ArrayDeque<Long>>()

  fun tryAcquire(session: String): Boolean {
    val q = windows.getOrPut(session) { ArrayDeque() }
    synchronized(q) {
      val now = nowMs()
      while (q.isNotEmpty() && now - q.first() >= 60_000) q.removeFirst()
      if (q.size >= perMinute) return false
      q.addLast(now)
      return true
    }
  }
}
