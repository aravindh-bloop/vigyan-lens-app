package `in`.synacle.vigyanlens.core.perf.impl

import `in`.synacle.vigyanlens.core.perf.api.QualityTier
import `in`.synacle.vigyanlens.core.perf.api.ThermalState
import `in`.synacle.vigyanlens.core.perf.api.ThermalStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class QualityTierPolicyTest {
  private fun s(status: ThermalStatus, headroom: Float? = null) = ThermalState(status, headroom, 0)

  @Test
  fun mapsStatusAndHeadroomToTiersPerTheRules() {
    fun t(state: ThermalState) = QualityTierPolicy.target(state, QualityTier.HIGH)
    assertEquals(QualityTier.HIGH, t(s(ThermalStatus.NONE)))
    assertEquals(QualityTier.HIGH, t(s(ThermalStatus.LIGHT, 0.5f)))
    assertEquals(QualityTier.MEDIUM, t(s(ThermalStatus.NONE, 0.75f)))
    assertEquals(QualityTier.MEDIUM, t(s(ThermalStatus.MODERATE)))
    assertEquals(QualityTier.LOW, t(s(ThermalStatus.SEVERE)))
    assertEquals(QualityTier.CRITICAL, t(s(ThermalStatus.CRITICAL)))
    assertEquals(QualityTier.CRITICAL, t(s(ThermalStatus.SHUTDOWN)))
  }

  @Test
  fun worseAppliesAtOnceBetterWaitsAndStepsOneAtATime() {
    val p = QualityTierPolicy(upgradeAfterMs = 10_000)
    assertEquals(QualityTier.LOW, p.update(s(ThermalStatus.SEVERE), 0))
    assertEquals(QualityTier.LOW, p.update(s(ThermalStatus.NONE, 0.3f), 1_000))
    assertEquals(QualityTier.LOW, p.update(s(ThermalStatus.NONE, 0.3f), 10_999))
    assertEquals(QualityTier.MEDIUM, p.update(s(ThermalStatus.NONE, 0.3f), 11_000))
    assertEquals(QualityTier.MEDIUM, p.update(s(ThermalStatus.NONE, 0.3f), 20_999))
    assertEquals(QualityTier.HIGH, p.update(s(ThermalStatus.NONE, 0.3f), 21_000))
  }

  @Test
  fun aWorseReadingResetsAPendingUpgrade() {
    val p = QualityTierPolicy(upgradeAfterMs = 10_000)
    p.update(s(ThermalStatus.MODERATE), 0)
    p.update(s(ThermalStatus.NONE, 0.3f), 1_000)
    p.update(s(ThermalStatus.MODERATE), 9_000)
    assertEquals(QualityTier.MEDIUM, p.update(s(ThermalStatus.NONE, 0.3f), 12_000))
    assertEquals(QualityTier.HIGH, p.update(s(ThermalStatus.NONE, 0.3f), 22_000))
  }

  @Test
  fun headroomHysteresisPreventsFlapping() {
    val p = QualityTierPolicy(upgradeAfterMs = 0)
    assertEquals(QualityTier.MEDIUM, p.update(s(ThermalStatus.NONE, 0.72f), 0))
    // 0.65 is below the 0.7 entry threshold but above the 0.6 exit threshold: stay MEDIUM.
    assertEquals(QualityTier.MEDIUM, p.update(s(ThermalStatus.NONE, 0.65f), 1_000))
    assertEquals(QualityTier.HIGH, p.update(s(ThermalStatus.NONE, 0.55f), 2_000))
  }
}
