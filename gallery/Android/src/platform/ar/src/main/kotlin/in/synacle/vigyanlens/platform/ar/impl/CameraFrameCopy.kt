package `in`.synacle.vigyanlens.platform.ar.impl

import android.media.Image
import android.os.SystemClock
import `in`.synacle.vigyanlens.core.common.api.CopiedCameraFrame

/** Nearest-neighbour downsample straight from plane buffers; respects independent plane strides.
 * Fixed maximum width bounds copy work on the AR callback. No RGB conversion on render thread.
 */
internal class CameraImageCopier {
  private val storage = arrayOf(ByteArray(0), ByteArray(0), ByteArray(0))
  fun copy(image: Image, output: CopiedCameraFrame) {
  val start = SystemClock.elapsedRealtimeNanos()
  val planes = image.planes
  val crop = image.cropRect
  val w = output.width; val h = output.height
  val yPlane = planes[0]; val uPlane = planes[1]; val vPlane = planes[2]
  for (i in 0..2) {
    val buffer = planes[i].buffer
    val size = buffer.remaining()
    if (storage[i].size < size) storage[i] = ByteArray(size)
    val position = buffer.position()
    buffer.get(storage[i], 0, size)
    buffer.position(position)
  }
  for (y in 0 until h) {
    val sy = crop.top + y * crop.height() / h
    for (x in 0 until w) {
      val sx = crop.left + x * crop.width() / w
      output.nv21[y * w + x] = storage[0][sy * yPlane.rowStride + sx * yPlane.pixelStride]
    }
  }
  for (y in 0 until h / 2) for (x in 0 until w / 2) {
    val sy = (crop.top + y * 2 * crop.height() / h) / 2
    val sx = (crop.left + x * 2 * crop.width() / w) / 2
    val dest = w * h + y * w + x * 2
    output.nv21[dest] = storage[2][sy * vPlane.rowStride + sx * vPlane.pixelStride]
    output.nv21[dest + 1] = storage[1][sy * uPlane.rowStride + sx * uPlane.pixelStride]
  }
  output.copyMs = (SystemClock.elapsedRealtimeNanos() - start) / 1_000_000f
}
}

internal fun copiedSize(width: Int, height: Int): Pair<Int, Int> {
  val w = minOf(320, width) / 2 * 2
  return w to maxOf(2, (height.toLong() * w / width).toInt() / 2 * 2)
}