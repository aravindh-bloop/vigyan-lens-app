package `in`.synacle.vigyanlens.core.common.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceTieringTest {
  @Test
  fun tiersFollowRamAndArcore() {
    assertEquals(DeviceTier.HIGH, DeviceTiering.tier(11.3f, arcoreSupported = true)) // 12 GB flagship
    assertEquals(DeviceTier.HIGH, DeviceTiering.tier(7.5f, arcoreSupported = true))
    assertEquals(DeviceTier.MID, DeviceTiering.tier(5.5f, arcoreSupported = true)) // Redmi Note 12 (measured 5.5)
    assertEquals(DeviceTier.LOW, DeviceTiering.tier(3.6f, arcoreSupported = true)) // 4 GB phone
    assertEquals(DeviceTier.LOW, DeviceTiering.tier(11.3f, arcoreSupported = false)) // no ARCore -> overlay, LOW
  }

  @Test
  fun modelAndGpuFlagPerTier() {
    assertEquals(DeviceTiering.HIGH_LLM, DeviceTiering.llmFor(DeviceTier.HIGH))
    assertEquals(DeviceTiering.MID_LLM, DeviceTiering.llmFor(DeviceTier.MID))
    assertNull(DeviceTiering.llmFor(DeviceTier.LOW))
    assertTrue(DeviceTiering.gpuSafe(11.3f))
    assertFalse(DeviceTiering.gpuSafe(5.5f))
  }
}
