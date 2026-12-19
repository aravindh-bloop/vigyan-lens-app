package `in`.synacle.vigyanlens.platform.ar.ball

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** A small display-oriented picture (upright, as the student sees it): ARGB pixels, row by row. */
internal class RgbFrame(val width: Int, val height: Int, val argb: IntArray = IntArray(width * height)) {
  var timestampNs: Long = 0L
}

/** The colour of the student's ball: a hue with a tolerance, and the least saturation and brightness that still count as the ball. */
internal data class ColourTarget(val hue: Float, val hueTol: Float, val satMin: Float, val valMin: Float)

/** Where the ball is in the picture (pixels of the [RgbFrame]), its radius and how many pixels matched. */
internal data class Blob(val x: Float, val y: Float, val radius: Float, val area: Int)

internal object Hsv {
  /** Writes hue 0..360, saturation 0..1, value 0..1 of [argb] into [out]. */
  fun of(argb: Int, out: FloatArray) {
    val r = (argb shr 16 and 0xFF) / 255f
    val g = (argb shr 8 and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val mx = max(r, max(g, b))
    val mn = min(r, min(g, b))
    val d = mx - mn
    val h = when {
      d < 1e-6f -> 0f
      mx == r -> 60f * (((g - b) / d) % 6f)
      mx == g -> 60f * ((b - r) / d + 2f)
      else -> 60f * ((r - g) / d + 4f)
    }
    out[0] = if (h < 0f) h + 360f else h
    out[1] = if (mx < 1e-6f) 0f else d / mx
    out[2] = mx
  }

  fun hueDistance(a: Float, b: Float): Float {
    val d = abs(a - b) % 360f
    return if (d > 180f) 360f - d else d
  }
}

internal object ColourLearner {
  /** Learns the colour at ([cx], [cy]) from a (2r+1) square. Null when that spot is grey, white or dark: it cannot be told apart from the room. */
  fun learn(f: RgbFrame, cx: Int, cy: Int, r: Int = 3): ColourTarget? {
    val hsv = FloatArray(3)
    var sx = 0.0; var sy = 0.0; var s = 0.0; var v = 0.0; var n = 0
    for (y in (cy - r).coerceAtLeast(0)..(cy + r).coerceAtMost(f.height - 1)) for (x in (cx - r).coerceAtLeast(0)..(cx + r).coerceAtMost(f.width - 1)) {
      Hsv.of(f.argb[y * f.width + x], hsv)
      val a = Math.toRadians(hsv[0].toDouble())
      sx += cos(a); sy += sin(a); s += hsv[1]; v += hsv[2]; n++
    }
    if (n == 0) return null
    val hue = ((Math.toDegrees(atan2(sy, sx)) + 360.0) % 360.0).toFloat()
    val sat = (s / n).toFloat()
    val value = (v / n).toFloat()
    if (sat < 0.25f || value < 0.2f) return null
    return ColourTarget(hue, 15f, max(0.28f, sat * 0.55f), max(0.18f, value * 0.45f))
  }
}

/**
 * Finds the biggest blob of the target colour in each frame. All buffers are made once for one frame size, so a frame costs no allocation.
 * A blob is a 4-connected group of matching pixels; the biggest one wins, so a few stray pixels of the same colour do not matter.
 */
internal class BallFinder(private val width: Int, private val height: Int) {
  private val mask = BooleanArray(width * height)
  private val seen = BooleanArray(width * height)
  private val stack = IntArray(width * height)
  private val hsv = FloatArray(3)

  fun find(f: RgbFrame, t: ColourTarget, minArea: Int = 10): Blob? {
    require(f.width == width && f.height == height) { "frame size changed" }
    val px = f.argb
    for (i in px.indices) {
      Hsv.of(px[i], hsv)
      mask[i] = hsv[1] >= t.satMin && hsv[2] >= t.valMin && Hsv.hueDistance(hsv[0], t.hue) <= t.hueTol
      seen[i] = false
    }
    var best = 0; var bx = 0.0; var by = 0.0
    for (start in mask.indices) {
      if (!mask[start] || seen[start]) continue
      var sp = 0; stack[sp++] = start; seen[start] = true
      var area = 0; var sx = 0.0; var sy = 0.0
      while (sp > 0) {
        val p = stack[--sp]
        val x = p % width; val y = p / width
        area++; sx += x; sy += y
        if (x > 0 && mask[p - 1] && !seen[p - 1]) { seen[p - 1] = true; stack[sp++] = p - 1 }
        if (x < width - 1 && mask[p + 1] && !seen[p + 1]) { seen[p + 1] = true; stack[sp++] = p + 1 }
        if (y > 0 && mask[p - width] && !seen[p - width]) { seen[p - width] = true; stack[sp++] = p - width }
        if (y < height - 1 && mask[p + width] && !seen[p + width]) { seen[p + width] = true; stack[sp++] = p + width }
      }
      if (area > best) { best = area; bx = sx / area; by = sy / area }
    }
    return if (best >= minArea) Blob(bx.toFloat(), by.toFloat(), sqrt(best / Math.PI).toFloat(), best) else null
  }
}
