package `in`.synacle.vigyanlens.core.perf.api

import kotlinx.coroutines.flow.Flow

/** One reading for the debug HUD and the perf report. All values are read from the OS, nothing is estimated. */
data class HudSnapshot(
  val timestampMs: Long,
  /** This app's proportional set size in MB (what PERF.md reports as memory). */
  val pssMb: Int,
  /** Free RAM on the phone in MB. */
  val availMemMb: Int,
  /** Battery temperature in °C (the closest the OS gives to a skin temperature), or null if unavailable. */
  val batteryTempC: Float?,
  val thermalStatus: ThermalStatus,
  /** `PowerManager.getThermalHeadroom` (1.0 = throttling starts), or null when the phone cannot forecast. */
  val thermalHeadroom: Float?,
  val tier: QualityTier,
)

/**
 * Live performance numbers for a debug HUD (PERFORMANCE_RULES §16). Nothing runs unless [snapshots]
 * is collected: no polling in the background. Each snapshot is also logged to logcat `VL_HUD`, so a
 * long run can be read back with `adb logcat -s VL_HUD`. Implemented by BRAIN; the WORLD side may
 * draw it.
 */
interface PerfHud {
  fun snapshots(intervalMs: Long = 2_000): Flow<HudSnapshot>
}
