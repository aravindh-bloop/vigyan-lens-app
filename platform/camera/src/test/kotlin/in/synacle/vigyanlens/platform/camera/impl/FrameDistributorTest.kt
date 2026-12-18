package `in`.synacle.vigyanlens.platform.camera.impl

import `in`.synacle.vigyanlens.platform.camera.api.Frame
import `in`.synacle.vigyanlens.platform.camera.api.FramePlane
import `in`.synacle.vigyanlens.platform.camera.api.FrameSize
import java.nio.ByteBuffer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class FrameDistributorTest {
  /** A w x h YUV frame with rowStride padding and chroma pixelStride 2 (like real devices). Y = x + y. */
  private fun source(w: Int, h: Int, ts: Long = 0): Frame {
    val pad = 16
    val y = ByteBuffer.allocate((w + pad) * h)
    for (r in 0 until h) for (c in 0 until w) y.put(r * (w + pad) + c, (c + r).toByte())
    val cw = w / 2
    val ch = h / 2
    val u = ByteBuffer.allocate((w + pad) * ch)
    val v = ByteBuffer.allocate((w + pad) * ch)
    for (r in 0 until ch) for (c in 0 until cw) {
      u.put(r * (w + pad) + c * 2, 100)
      v.put(r * (w + pad) + c * 2, 50)
    }
    return Frame(w, h, ts, 90, FramePlane(y, w + pad, 1), FramePlane(u, w + pad, 2), FramePlane(v, w + pad, 2))
  }

  @Test
  fun downscalesByAnIntegerStepKeepingAtLeastTheRequestedSize() = runTest {
    val d = FrameDistributor()
    val got = CompletableDeferred<Triple<Int, Int, Int>>()
    backgroundScope.launch {
      d.frames("pulse", FrameSize(64, 48), 30).collect { f ->
        // Y at (3, 2) of the 64x48 result = source (30, 20) with step 10 -> 50.
        got.complete(Triple(f.width * 1000 + f.height, f.y.buffer.get(2 * f.y.rowStride + 3).toInt(), f.u.buffer.get(0).toInt()))
      }
    }
    runCurrent()
    assertEquals(1, d.distribute(source(640, 480, ts = 1)))
    runCurrent()
    val (dims, y, u) = got.await()
    assertEquals(64_048, dims)
    assertEquals(50, y)
    assertEquals(100, u)
  }

  @Test
  fun rateIsCappedPerConsumer() = runTest {
    val d = FrameDistributor()
    var n = 0
    backgroundScope.launch { d.frames("hands", FrameSize(320, 240), 10).collect { n++ } }
    runCurrent()
    // 30 fps source for one second -> 10 frames at maxHz 10.
    for (i in 0 until 30) {
      d.distribute(source(640, 480, ts = i * 33_333_334L))
      runCurrent()
    }
    assertEquals(10, n)
  }

  @Test
  fun busyConsumerDropsFramesInsteadOfQueueingAndOthersStillGetThem() = runTest {
    val d = FrameDistributor()
    val release = CompletableDeferred<Unit>()
    var slowCount = 0
    var fastCount = 0
    backgroundScope.launch { d.frames("slow", FrameSize(64, 48), 60).collect { slowCount++; release.await() } }
    backgroundScope.launch { d.frames("fast", FrameSize(64, 48), 60).collect { fastCount++ } }
    runCurrent()
    for (i in 0 until 5) {
      d.distribute(source(640, 480, ts = i * 20_000_000L))
      runCurrent()
    }
    assertEquals(1, slowCount) // still processing frame 1: frames 2..5 dropped, not queued
    assertEquals(5, fastCount)
    assertEquals(4L, d.stats()["slow"]!!.second)
    release.complete(Unit)
    runCurrent()
    d.distribute(source(640, 480, ts = 200_000_000L))
    runCurrent()
    assertEquals(2, slowCount)
  }

  @Test
  fun consumersComeAndGoAndTheLargestRequestDrivesResolution() = runTest {
    val counts = mutableListOf<Int>()
    val d = FrameDistributor { counts += it }
    val a = backgroundScope.launch { d.frames("a", FrameSize(64, 48), 30).collect {} }
    val b = backgroundScope.launch { d.frames("b", FrameSize(320, 240), 15).collect {} }
    runCurrent()
    assertEquals(FrameSize(320, 240), d.largestRequest())
    b.cancel()
    runCurrent()
    assertEquals(FrameSize(64, 48), d.largestRequest())
    a.cancel()
    runCurrent()
    assertEquals(listOf(1, 2, 1, 0), counts)
    assertEquals(0, d.distribute(source(640, 480)))
  }

  @Test
  fun consumerFrameIsReusedAcrossFrames() = runTest {
    val d = FrameDistributor()
    val seen = mutableListOf<Frame>()
    backgroundScope.launch { d.frames("x", FrameSize(64, 48), 60).collect { seen += it } }
    runCurrent()
    d.distribute(source(640, 480, ts = 0)); runCurrent()
    d.distribute(source(640, 480, ts = 50_000_000)); runCurrent()
    assertEquals(2, seen.size)
    assertSame(seen[0], seen[1])
    assertEquals(50_000_000L, seen[1].timestampNs)
    assertEquals(90, seen[1].rotationDegrees)
  }
}
