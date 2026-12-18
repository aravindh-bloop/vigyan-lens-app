package `in`.synacle.vigyanlens.platform.sensors.api

import java.lang.management.ManagementFactory
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * PERFORMANCE_RULES §4: per-sample and per-window DSP calls allocate nothing. Measures bytes
 * allocated by this thread (HotSpot ThreadMXBean) over many calls, after a warm-up for the JIT.
 */
class DspAllocationTest {
  private val mx = ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean

  private fun allocatedBy(block: () -> Unit): Long {
    block() // warm-up: class init, JIT
    block()
    val id = Thread.currentThread().id
    val before = mx.getThreadAllocatedBytes(id)
    block()
    return mx.getThreadAllocatedBytes(id) - before
  }

  @Test
  fun hotPathsAllocateNothing() {
    val ring = FloatRingBuffer(256)
    val bp = BandPass(50f, 0.7f, 3f)
    val ma = MovingAverage(8)
    val euro = OneEuroFilter()
    val fft = Fft(256)
    val re = FloatArray(256)
    val im = FloatArray(256)
    val mag = FloatArray(129)
    val window = FloatArray(256)
    val peaks = FloatArray(32)

    val bytes = allocatedBy {
      var t = 0.0
      for (i in 0 until 20_000) {
        val x = ((i % 50) - 25) / 25f
        val y = bp.process(x)
        ring.push(ma.process(y))
        euro.filter(y, t)
        t += 0.02
        if (i % 256 == 255) {
          ring.copyTo(window)
          window.copyInto(re)
          im.fill(0f)
          fft.transform(re, im)
          fft.magnitudes(re, im, mag)
          Peaks.findMaxima(window, 256, 0f, 10, peaks)
          Peaks.risingZeroCrossings(window, 256, 10, peaks)
        }
      }
    }
    // A few hundred bytes of measurement noise are tolerated; one boxed float per sample would be > 300 KB.
    assertTrue("allocated $bytes bytes in the hot path", bytes < 2_048)
  }
}
