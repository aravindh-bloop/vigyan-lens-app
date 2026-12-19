package `in`.synacle.vigyanlens.platform.ar.ball

import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy

/**
 * Turns each camera frame into a small upright picture (240x320 portrait or 320x240 landscape), the way the student sees it, so the
 * tracker works in the same coordinates the screen uses. One [RgbFrame] is reused for every frame.
 */
internal class UprightConverter {
  private var frame: RgbFrame? = null

  fun convert(image: ImageProxy): RgbFrame {
    val rot = image.imageInfo.rotationDegrees
    val portrait = rot == 90 || rot == 270
    val dw = if (portrait) 240 else 320
    val dh = if (portrait) 320 else 240
    val out = frame?.takeIf { it.width == dw && it.height == dh } ?: RgbFrame(dw, dh).also { frame = it }
    out.timestampNs = image.imageInfo.timestamp
    val sw = image.width
    val sh = image.height
    val yP = image.planes[0]; val uP = image.planes[1]; val vP = image.planes[2]
    val yb = yP.buffer; val ub = uP.buffer; val vb = vP.buffer
    val px = out.argb
    for (v in 0 until dh) {
      val nv = (v + 0.5f) / dh
      for (u in 0 until dw) {
        val nu = (u + 0.5f) / dw
        val sxn: Float; val syn: Float
        when (rot) {
          0 -> { sxn = nu; syn = nv }
          90 -> { sxn = nv; syn = 1f - nu }
          180 -> { sxn = 1f - nu; syn = 1f - nv }
          else -> { sxn = 1f - nv; syn = nu }
        }
        val sx = (sxn * sw).toInt().coerceIn(0, sw - 1)
        val sy = (syn * sh).toInt().coerceIn(0, sh - 1)
        val y = yb.get(sy * yP.rowStride + sx * yP.pixelStride).toInt() and 0xFF
        val cu = (ub.get((sy shr 1) * uP.rowStride + (sx shr 1) * uP.pixelStride).toInt() and 0xFF) - 128
        val cv = (vb.get((sy shr 1) * vP.rowStride + (sx shr 1) * vP.pixelStride).toInt() and 0xFF) - 128
        val r = (y + 1.402f * cv).toInt().coerceIn(0, 255)
        val g = (y - 0.344f * cu - 0.714f * cv).toInt().coerceIn(0, 255)
        val b = (y + 1.772f * cu).toInt().coerceIn(0, 255)
        px[v * dw + u] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
      }
    }
    return out
  }
}

/** CameraX analyzer: converts each frame and hands it over; the image is always closed. */
internal class BallAnalyzer(private val onFrame: (RgbFrame) -> Unit) : ImageAnalysis.Analyzer {
  private val converter = UprightConverter()

  override fun analyze(image: ImageProxy) {
    try {
      onFrame(converter.convert(image))
    } finally {
      image.close()
    }
  }
}
