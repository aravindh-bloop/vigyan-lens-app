package `in`.synacle.vigyanlens.platform.ar.overlay

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Gyroscope anchoring for a 2D overlay on the camera picture. [r] is the 3x3 rotation matrix (row-major, device to world) from
 * SensorManager.getRotationMatrixFromVector. A point fixed in the room is stored as a world direction; each frame it is projected through
 * the current phone rotation with a pinhole camera of focal length f pixels, so the drawing stays put in the room as the phone turns.
 * Only rotation is tracked, not walking: the overlay is anchored in direction, not in distance.
 */
internal object GyroAnchor {
  /** The world direction the camera is looking along (device -z). */
  fun forward(r: FloatArray) = floatArrayOf(-r[2], -r[5], -r[8])

  /** World direction of the screen point whose normalised camera coordinates are ([nx], [ny]); nx = (x-cx)/f, ny = -(y-cy)/f. */
  fun unproject(r: FloatArray, nx: Float, ny: Float): FloatArray {
    val n = sqrt(nx * nx + ny * ny + 1f)
    val dx = nx / n; val dy = ny / n; val dz = -1f / n
    return floatArrayOf(r[0] * dx + r[1] * dy + r[2] * dz, r[3] * dx + r[4] * dy + r[5] * dz, r[6] * dx + r[7] * dy + r[8] * dz)
  }

  /** Normalised camera coordinates (nx, ny) of world direction [w], or null when it is behind the camera. */
  fun project(r: FloatArray, w: FloatArray): FloatArray? {
    val dx = r[0] * w[0] + r[3] * w[1] + r[6] * w[2]
    val dy = r[1] * w[0] + r[4] * w[1] + r[7] * w[2]
    val dz = r[2] * w[0] + r[5] * w[1] + r[8] * w[2]
    if (dz > -0.05f) return null
    return floatArrayOf(dx / -dz, dy / -dz)
  }

  /** Degrees to rotate a drawing (clockwise, on the screen) so that its "down" points at the real down. 0 when the phone is upright. */
  fun rollDeg(r: FloatArray): Float = Math.toDegrees(atan2(r[6].toDouble(), r[7].toDouble())).toFloat()

  /** Field of view along the sensor's long edge in degrees, from the back camera's lens data; [fallback] when it is not reported. */
  fun fovLongDeg(context: Context, fallback: Float = 67f): Float = runCatching {
    val m = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    val id = m.cameraIdList.first { m.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
    val c = m.getCameraCharacteristics(id)
    val focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)!!.first()
    val size = c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE)!!
    val longEdge = maxOf(size.width, size.height)
    val deg = Math.toDegrees(2 * kotlin.math.atan(longEdge / (2f * focal)).toDouble()).toFloat()
    if (deg in 40f..110f) deg else fallback
  }.getOrDefault(fallback)

  /** Focal length in pixels for a view whose long side is [longPx], seen through a lens with [fovLongDeg] along that side. */
  fun focalPx(longPx: Float, fovLongDeg: Float): Float = (longPx / 2f) / tan(Math.toRadians(fovLongDeg / 2.0)).toFloat()

  fun approx(a: Float, b: Float, eps: Float = 1e-4f) = abs(a - b) < eps
}
