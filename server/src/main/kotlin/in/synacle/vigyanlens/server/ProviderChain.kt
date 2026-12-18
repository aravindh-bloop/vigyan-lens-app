package `in`.synacle.vigyanlens.server

import `in`.synacle.vigyanlens.server.providers.AiProvider
import `in`.synacle.vigyanlens.server.providers.Modality
import `in`.synacle.vigyanlens.server.providers.ProviderException
import `in`.synacle.vigyanlens.server.providers.ProviderRequest
import `in`.synacle.vigyanlens.server.providers.ProviderResult
import kotlin.random.Random
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout
import org.slf4j.LoggerFactory

/** No provider could answer within the deadline. */
class AllProvidersFailedException(message: String) : Exception(message)

/**
 * Failover across providers in order, with exponential backoff + jitter on retryable errors
 * (429 / 5xx / network), all inside one overall deadline (8 s text, 12 s vision). Once text has
 * been streamed to the client we never switch provider mid-answer.
 */
class ProviderChain(
  private val providers: List<AiProvider>,
  private val textTimeoutMs: Long,
  private val visionTimeoutMs: Long,
  private val retriesPerProvider: Int = 2,
  private val baseBackoffMs: Long = 400,
  private val maxBackoffMs: Long = 3_000,
  private val random: Random = Random.Default,
  private val spendAllowed: (AiProvider) -> Boolean = { true },
) {
  private val log = LoggerFactory.getLogger("ProviderChain")

  fun order(modality: Modality): List<AiProvider> =
    providers.filter { it.enabled && it.supports(modality) && spendAllowed(it) }

  suspend fun stream(request: ProviderRequest, onDelta: suspend (String) -> Unit): ProviderResult {
    val chain = order(request.modality)
    if (chain.isEmpty()) throw AllProvidersFailedException("no provider configured for ${request.modality}")
    val deadline = if (request.modality == Modality.VISION) visionTimeoutMs else textTimeoutMs
    val errors = ArrayList<String>()
    var streamed = false
    return try {
      withTimeout(deadline) {
        for (provider in chain) {
          var attempt = 0
          while (true) {
            try {
              return@withTimeout provider.stream(request) { d ->
                streamed = true
                onDelta(d)
              }
            } catch (e: ProviderException) {
              errors += "${provider.id}: ${e.message}"
              log.warn("{} failed (attempt {}): {}", provider.id, attempt + 1, e.message)
              if (streamed || e.streamed) throw AllProvidersFailedException("stream broke after partial output: ${e.message}")
              if (!e.retryable || attempt >= retriesPerProvider) break
              delay(backoffMs(attempt, e.retryAfterMs))
              attempt++
            } catch (e: java.io.IOException) {
              errors += "${provider.id}: ${e.message}"
              if (streamed) throw AllProvidersFailedException("network error after partial output")
              if (attempt >= retriesPerProvider) break
              delay(backoffMs(attempt, null))
              attempt++
            }
          }
        }
        throw AllProvidersFailedException(errors.joinToString("; "))
      }
    } catch (e: TimeoutCancellationException) {
      throw AllProvidersFailedException("timed out after $deadline ms (${errors.joinToString("; ")})")
    }
  }

  /** Exponential backoff with full jitter, honouring a short Retry-After. */
  internal fun backoffMs(attempt: Int, retryAfterMs: Long?): Long {
    if (retryAfterMs != null && retryAfterMs in 1..maxBackoffMs) return retryAfterMs
    val cap = (baseBackoffMs shl attempt).coerceAtMost(maxBackoffMs)
    return cap / 2 + random.nextLong(cap / 2 + 1)
  }
}
