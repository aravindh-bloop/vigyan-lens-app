package `in`.synacle.vigyanlens.core.perf.api

import kotlinx.coroutines.flow.StateFlow

/** Mirrors `PowerManager.THERMAL_STATUS_*`. */
enum class ThermalStatus {
  NONE,
  LIGHT,
  MODERATE,
  SEVERE,
  CRITICAL,
  EMERGENCY,
  SHUTDOWN;

  fun atLeast(other: ThermalStatus): Boolean = ordinal >= other.ordinal
}

/**
 * One thermal reading. [headroom] is `PowerManager.getThermalHeadroom` (1.0 = throttling starts),
 * or null when the platform cannot forecast (API < 30, or not polled).
 */
data class ThermalState(val status: ThermalStatus, val headroom: Float?, val timestampMs: Long) {
  companion object {
    val NOMINAL = ThermalState(ThermalStatus.NONE, headroom = null, timestampMs = 0L)
  }
}

/**
 * Thermal status listener + headroom polling (PERFORMANCE_RULES.md §13). The status listener is
 * always cheap; headroom polling runs only between [startPolling] and [stopPolling], which heavy
 * screens call from their lifecycle. Implemented by BRAIN.
 */
interface ThermalMonitor {
  val state: StateFlow<ThermalState>

  fun startPolling()

  fun stopPolling()
}
