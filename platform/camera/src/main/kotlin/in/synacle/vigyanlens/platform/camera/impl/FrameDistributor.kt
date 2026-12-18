package `in`.synacle.vigyanlens.platform.camera.impl

import `in`.synacle.vigyanlens.platform.camera.api.Frame
import `in`.synacle.vigyanlens.platform.camera.api.FramePlane
import `in`.synacle.vigyanlens.platform.camera.api.FrameSize
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Fans one camera stream out to many consumers (PERFORMANCE_RULES §5):
 * - each consumer gets frames downscaled to about its requested size (integer-step nearest
 *   neighbour on the YUV planes, into its own preallocated buffers; no Bitmap);
 * - at most its maxHz;
 * - keep-latest: while a consumer is still processing a frame, new frames for it are dropped,
 *   never queued, and its buffers are not touched.
 * Pure Kotlin (tested on the JVM); the hub calls [distribute] from its single analysis thread.
 */
internal class FrameDistributor(private val onConsumersChanged: (count: Int) -> Unit = {}) {
  internal class Consumer(val id: String, val size: FrameSize, maxHz: Int) {
    val minIntervalNs: Long = 1_000_000_000L / maxHz.coerceIn(1, 120)
    var lastDeliveredNs = Long.MIN_VALUE
    val busy = AtomicBoolean(false)
    val slot = Channel<Frame>(capacity = 1) // at most one outstanding frame (busy flag)
    var frame: Frame? = null
    var dropped = 0L
    var delivered = 0L
  }

  private val consumers = CopyOnWriteArrayList<Consumer>()

  val count: Int
    get() = consumers.size

  /** The largest size any consumer asked for; the hub picks its analysis resolution from it. */
  fun largestRequest(): FrameSize? =
    consumers.maxByOrNull { it.size.width * it.size.height }?.size

  fun frames(consumerId: String, size: FrameSize, maxHz: Int): Flow<Frame> = flow {
    val c = Consumer(consumerId, size, maxHz)
    consumers += c
    onConsumersChanged(consumers.size)
    try {
      for (f in c.slot) {
        try {
          emit(f)
        } finally {
          c.busy.set(false)
        }
      }
    } finally {
      consumers -= c
      c.slot.close()
      onConsumersChanged(consumers.size)
    }
  }

  /** Delivers [src] to every consumer that is free and due. Returns how many got it. */
  fun distribute(src: Frame): Int {
    var n = 0
    for (c in consumers) {
      if (c.lastDeliveredNs != Long.MIN_VALUE && src.timestampNs - c.lastDeliveredNs < c.minIntervalNs) continue
      if (!c.busy.compareAndSet(false, true)) {
        c.dropped++
        continue
      }
      val step = FrameScaler.step(src.width, src.height, c.size)
      val dst = frameFor(c, src, step)
      FrameScaler.scaleInto(src, dst, step)
      dst.timestampNs = src.timestampNs
      dst.rotationDegrees = src.rotationDegrees
      if (c.slot.trySend(dst).isSuccess) {
        c.lastDeliveredNs = src.timestampNs
        c.delivered++
        n++
      } else {
        c.busy.set(false) // consumer closed
      }
    }
    return n
  }

  /** Stats for the debug HUD: consumer id -> (delivered, dropped). */
  fun stats(): Map<String, Pair<Long, Long>> = consumers.associate { it.id to (it.delivered to it.dropped) }

  private fun frameFor(c: Consumer, src: Frame, step: Int): Frame {
    val w = src.width / step
    val h = src.height / step
    val existing = c.frame
    if (existing != null && existing.width == w && existing.height == h) return existing
    // First frame, or the camera resolution changed: allocate this consumer's buffers once.
    val cw = (w + 1) / 2
    val ch = (h + 1) / 2
    return Frame(
        w,
        h,
        0,
        0,
        FramePlane(ByteBuffer.allocateDirect(w * h), w, 1),
        FramePlane(ByteBuffer.allocateDirect(cw * ch), cw, 1),
        FramePlane(ByteBuffer.allocateDirect(cw * ch), cw, 1),
      )
      .also { c.frame = it }
  }
}

/** Integer-step nearest-neighbour downscale of YUV_420_888 planes. No allocation. */
internal object FrameScaler {
  /** Largest integer step that keeps the result at least as big as [want] (1 = full size). */
  fun step(srcW: Int, srcH: Int, want: FrameSize): Int =
    maxOf(1, minOf(srcW / maxOf(1, want.width), srcH / maxOf(1, want.height)))

  /** Fills [dst] (sized by [frameFor]) from [src]; dst planes have pixelStride 1. */
  fun scaleInto(src: Frame, dst: Frame, s: Int) {
    plane(src.y, dst.y, dst.width, dst.height, s)
    val cw = (dst.width + 1) / 2
    val ch = (dst.height + 1) / 2
    plane(src.u, dst.u, cw, ch, s)
    plane(src.v, dst.v, cw, ch, s)
  }

  private fun plane(src: FramePlane, dst: FramePlane, w: Int, h: Int, step: Int) {
    val sb = src.buffer
    val db = dst.buffer
    val limit = sb.limit()
    var o = 0
    for (y in 0 until h) {
      val row = y * step * src.rowStride
      for (x in 0 until w) {
        val i = row + x * step * src.pixelStride
        db.put(o++, if (i < limit) sb.get(i) else 0)
      }
    }
  }
}
