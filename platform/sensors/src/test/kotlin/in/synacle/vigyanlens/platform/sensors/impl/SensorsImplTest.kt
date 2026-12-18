package `in`.synacle.vigyanlens.platform.sensors.impl

import `in`.synacle.vigyanlens.core.testing.SimulatedSignals
import `in`.synacle.vigyanlens.platform.sensors.api.SensorType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class SensorsImplTest {
  @Test
  fun poolReusesItemsRoundRobinAndNeverHandsOutAQueuedOne() {
    val pool = RecyclingPool(channelCapacity = 3) { Any() }
    assertEquals(5, pool.size)
    val first = List(5) { pool.obtain() }
    assertEquals(5, first.toSet().size)
    assertSame(first[0], pool.obtain())
    // The 3 queued + 1 being processed are never the one being written.
    val recent = first.takeLast(4)
    recent.forEach { assertNotSame(it, first[0]) }
  }

  @Test
  fun ratesAreCappedPerType() {
    assertEquals(50, SensorRates.cap(SensorType.GYROSCOPE, 50))
    assertEquals(100, SensorRates.cap(SensorType.GYROSCOPE, 400))
    assertEquals(50, SensorRates.cap(SensorType.MAGNETOMETER, 200))
    assertEquals(1, SensorRates.cap(SensorType.ROTATION_VECTOR, 0))
  }

  @Test
  fun micLevelOfKnownSignals() {
    assertEquals(-120f, MicLevels.rmsDbfs(ShortArray(512), 512))
    val tone = SimulatedSignals.tonePcm(300.0, -20.0, 16_000)
    assertEquals(-20f, MicLevels.rmsDbfs(tone, tone.size), 0.3f)
  }
}
