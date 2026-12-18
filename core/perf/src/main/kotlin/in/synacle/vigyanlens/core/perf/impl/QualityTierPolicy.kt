package `in`.synacle.vigyanlens.core.perf.impl

import `in`.synacle.vigyanlens.core.perf.api.QualityTier
import `in`.synacle.vigyanlens.core.perf.api.ThermalState
import `in`.synacle.vigyanlens.core.perf.api.ThermalStatus

/**
 * Thermal state -> [QualityTier] (PERFORMANCE_RULES §13), switched "automatically and smoothly":
 * - CRITICAL+ -> CRITICAL; SEVERE -> LOW; MODERATE or headroom > 0.7 -> MEDIUM; else HIGH;
 * - a worse tier applies at once; a better one only after the readings have supported it for
 *   [upgradeAfterMs], and headroom must fall below [UPGRADE_HEADROOM] (hysteresis) to leave MEDIUM,
 *   so the tier does not flap around a threshold.
 * Pure and clock-driven, for tests.
 */
internal class QualityTierPolicy(private val upgradeAfterMs: Long = 10_000) {
  var tier: QualityTier = QualityTier.HIGH
    private set

  private var betterSinceMs = -1L

  fun update(state: ThermalState, nowMs: Long): QualityTier {
    val target = target(state, current = tier)
    when {
      target.ordinal > tier.ordinal -> { // worse: apply now
        tier = target
        betterSinceMs = -1
      }
      target.ordinal < tier.ordinal -> { // better: wait until it holds
        if (betterSinceMs < 0) betterSinceMs = nowMs
        if (nowMs - betterSinceMs >= upgradeAfterMs) {
          tier = QualityTier.entries[tier.ordinal - 1] // one step at a time
          betterSinceMs = if (target.ordinal < tier.ordinal) nowMs else -1
        }
      }
      else -> betterSinceMs = -1
    }
    return tier
  }

  companion object {
    const val MEDIUM_HEADROOM = 0.7f
    const val UPGRADE_HEADROOM = 0.6f

    fun target(state: ThermalState, current: QualityTier): QualityTier {
      val s = state.status
      val h = state.headroom
      return when {
        s.atLeast(ThermalStatus.CRITICAL) -> QualityTier.CRITICAL
        s.atLeast(ThermalStatus.SEVERE) -> QualityTier.LOW
        s.atLeast(ThermalStatus.MODERATE) -> QualityTier.MEDIUM
        h != null && h > MEDIUM_HEADROOM -> QualityTier.MEDIUM
        // Hysteresis: once at MEDIUM or worse, headroom must drop clearly before HIGH is allowed.
        h != null && current.ordinal >= QualityTier.MEDIUM.ordinal && h > UPGRADE_HEADROOM -> QualityTier.MEDIUM
        else -> QualityTier.HIGH
      }
    }
  }
}
