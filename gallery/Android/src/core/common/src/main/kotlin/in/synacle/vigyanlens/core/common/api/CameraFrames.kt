package `in`.synacle.vigyanlens.core.common.api

/** Affine map from original, unrotated image fractions to full viewport fractions. */
data class ViewportMapping(
  val xx: Float = 1f, val xy: Float = 0f, val tx: Float = 0f,
  val yx: Float = 0f, val yy: Float = 1f, val ty: Float = 0f,
) {
  fun x(x: Float, y: Float) = xx * x + xy * y + tx
  fun y(x: Float, y: Float) = yx * x + yy * y + ty
  companion object {
    fun fromCorners(p: FloatArray) = ViewportMapping(
      p[2] - p[0], p[4] - p[0], p[0], p[3] - p[1], p[5] - p[1], p[1],
    )
  }
}

/** Borrowed packed NV21 storage. Only one producer may write it, until submit/cancel.
 * No Android Image, ARCore Frame or CameraX ImageProxy escapes its owner.
 */
class CopiedCameraFrame(val width: Int, val height: Int) {
  val nv21 = ByteArray(width * height * 3 / 2)
  var timestampMs: Long = 0L
  var rotationDegrees: Int = 0
  var mapping = ViewportMapping()
  var copyMs: Float = 0f
}

/** Provisional single-consumer seam, NOT the shared CameraHub or a camera owner.
 * acquire returns null before any CPU image acquisition when disabled, throttled or busy.
 * submit transfers ownership back to the consumer; cancel returns an unused reservation.
 */
interface CameraFrameConsumer {
  fun acquire(timestampMs: Long): Boolean
  fun buffer(width: Int, height: Int): CopiedCameraFrame
  fun submit(frame: CopiedCameraFrame)
  fun cancel()
  fun sourceStopped()
}