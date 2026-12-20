package `in`.synacle.vigyanlens

import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A free server host sleeps when idle and takes up to a minute to wake. One quiet `GET /health` when Home first opens wakes it, so the
 * student's first question is answered online instead of falling back to the phone. Once per process; failures are ignored (offline is normal).
 */
object ServerWarmUp {
  private val done = AtomicBoolean(false)

  suspend fun ping(baseUrl: String = BuildConfig.SERVER_BASE_URL) {
    if (baseUrl.isBlank() || !done.compareAndSet(false, true)) return
    withContext(Dispatchers.IO) {
      runCatching {
        (URL(baseUrl.trimEnd('/') + "/health").openConnection() as HttpURLConnection).apply {
          connectTimeout = 10_000
          readTimeout = 70_000
          try { responseCode } finally { disconnect() }
        }
      }
    }
  }
}
