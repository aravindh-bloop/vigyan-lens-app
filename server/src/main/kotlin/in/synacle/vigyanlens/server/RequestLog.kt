package `in`.synacle.vigyanlens.server

import java.io.File
import java.time.Instant
import kotlinx.serialization.Serializable

@Serializable
data class RequestRecord(
  val time: String,
  val task: String,
  val provider: String,
  val model: String,
  val tokensIn: Int,
  val tokensOut: Int,
  val latencyMs: Long,
  val cached: Boolean,
  val estCostUsd: Double,
  val status: String,
)

@Serializable
data class Stats(
  val requests: Int,
  val cached: Int,
  val errors: Int,
  val tokensIn: Long,
  val tokensOut: Long,
  val estCostUsd: Double,
  val byProvider: Map<String, Int>,
  val byTask: Map<String, Int>,
  val p50LatencyMs: Long,
  val p95LatencyMs: Long,
)

/**
 * Per-request log (no student data: no prompts, no images, no session ids) appended to
 * `server/data/requests.csv` and summarised by `/stats`.
 */
class RequestLog(private val csv: File?) {
  private val records = ArrayList<RequestRecord>()

  @Synchronized
  fun add(r: RequestRecord) {
    records += r
    csv?.let { f ->
      f.parentFile?.mkdirs()
      if (!f.exists()) f.writeText("time,task,provider,model,tokens_in,tokens_out,latency_ms,cached,est_cost_usd,status\n")
      f.appendText("${r.time},${r.task},${r.provider},${r.model},${r.tokensIn},${r.tokensOut},${r.latencyMs},${r.cached},${"%.6f".format(r.estCostUsd)},${r.status}\n")
    }
  }

  @Synchronized
  fun totalCostUsd(): Double = records.sumOf { it.estCostUsd }

  @Synchronized
  fun stats(): Stats {
    val lat = records.filter { !it.cached && it.status == "ok" }.map { it.latencyMs }.sorted()
    fun pct(p: Double) = if (lat.isEmpty()) 0 else lat[((lat.size - 1) * p).toInt()]
    return Stats(
      requests = records.size,
      cached = records.count { it.cached },
      errors = records.count { it.status != "ok" },
      tokensIn = records.sumOf { it.tokensIn.toLong() },
      tokensOut = records.sumOf { it.tokensOut.toLong() },
      estCostUsd = totalCostUsd(),
      byProvider = records.groupingBy { it.provider }.eachCount(),
      byTask = records.groupingBy { it.task }.eachCount(),
      p50LatencyMs = pct(0.5),
      p95LatencyMs = pct(0.95),
    )
  }

  companion object {
    fun now(): String = Instant.now().toString()
  }
}
