package `in`.synacle.vigyanlens.feature.home.impl

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FakeLookControllerTest {
  @Test
  fun dragNudgeClampsAndRecenterResets() {
    val look = FakeLookController()
    assertFalse(look.motionEnabled)

    look.nudge(4f, -4f)
    assertEquals(1f, look.yaw, 0.0001f)
    assertEquals(-1f, look.pitch, 0.0001f)

    look.recenter()
    assertEquals(0f, look.yaw, 0.0001f)
    assertEquals(0f, look.pitch, 0.0001f)

    look.setLook(-0.5f, 0.25f)
    assertEquals(-0.5f, look.yaw, 0.0001f)
    assertEquals(0.25f, look.pitch, 0.0001f)
  }
}
