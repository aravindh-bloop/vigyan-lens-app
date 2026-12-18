package `in`.synacle.vigyanlens.core.common.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceTieringTest {
  @Test
  fun tiersFollowRamOnly() {
    assertEquals(DeviceTier.HIGH, DeviceTiering.tier(11.3f)) // 12 GB flagship
    assertEquals(DeviceTier.HIGH, DeviceTiering.tier(7.5f))
    assertEquals(DeviceTier.MID, DeviceTiering.tier(5.5f)) // Redmi Note 12 (measured 5.5 GB, no ARCore -> still MID)
    assertEquals(DeviceTier.LOW, DeviceTiering.tier(3.6f)) // 4 GB phone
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
