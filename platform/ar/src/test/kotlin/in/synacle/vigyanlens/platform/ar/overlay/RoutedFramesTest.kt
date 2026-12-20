package `in`.synacle.vigyanlens.platform.ar.overlay

import `in`.synacle.vigyanlens.core.common.api.CameraFrameConsumer
import `in`.synacle.vigyanlens.core.common.api.CopiedCameraFrame
import `in`.synacle.vigyanlens.platform.ar.impl.RoutedFrames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutedFramesTest {
  private class Counting(val accept: Boolean = true) : CameraFrameConsumer {
    var acquired = 0; var submitted = 0; var cancelled = 0
    override fun acquire(timestampMs: Long) = accept.also { if (it) acquired++ }
    override fun buffer(width: Int, height: Int) = CopiedCameraFrame(width, height)
    override fun submit(frame: CopiedCameraFrame) { submitted++ }
    override fun cancel() { cancelled++ }
    override fun sourceStopped() = Unit
  }

  @Test
  fun noTargetTakesNoFrames() {
    assertFalse(RoutedFrames().acquire(0))
  }

  @Test
  fun aLeaseFinishesWithTheConsumerThatGaveItEvenAfterASwitch() {
    val spot = Counting(); val hands = Counting()
    val r = RoutedFrames().apply { target = spot }
    assertTrue(r.acquire(1))
    val f = r.buffer(4, 4)
    r.target = hands
    r.submit(f)
    assertEquals(1, spot.submitted)
    assertEquals(0, hands.submitted)
    assertTrue(r.acquire(2)); r.cancel()
    assertEquals(1, hands.cancelled)
  }

  @Test
  fun aBusyConsumerDropsTheFrame() {
    val r = RoutedFrames().apply { target = Counting(accept = false) }
    assertFalse(r.acquire(1))
  }
}
