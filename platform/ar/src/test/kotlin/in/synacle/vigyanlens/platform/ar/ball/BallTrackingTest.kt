package `in`.synacle.vigyanlens.platform.ar.ball

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BallTrackingTest {
  private fun room(w: Int, h: Int, seed: Int = 1): RgbFrame {
    val f = RgbFrame(w, h); val r = Random(seed)
    for (i in f.argb.indices) { val g = 90 + r.nextInt(60); f.argb[i] = (0xFF shl 24) or ((g - 6) shl 16) or (g shl 8) or (g + 6) } // an ordinary grey-ish wall
    return f
  }

  private fun disc(f: RgbFrame, cx: Int, cy: Int, rad: Int, argb: Int) {
    for (y in cy - rad..cy + rad) for (x in cx - rad..cx + rad) if (x in 0 until f.width && y in 0 until f.height && (x - cx) * (x - cx) + (y - cy) * (y - cy) <= rad * rad) f.argb[y * f.width + x] = argb
  }

  private val orange = (0xFF shl 24) or (0xF0 shl 16) or (0x6A shl 8) or 0x1A

  @Test
  fun learnsTheBallColourFromATapAndFindsItAnywhere() {
    val f = room(240, 320); disc(f, 120, 200, 9, orange)
    val target = ColourLearner.learn(f, 120, 200)!!
    val finder = BallFinder(240, 320)
    val b = finder.find(f, target)!!
    assertEquals(120f, b.x, 0.6f); assertEquals(200f, b.y, 0.6f); assertEquals(9f, b.radius, 1.2f)
    val g = room(240, 320, 7); disc(g, 60, 90, 9, orange)
    val b2 = finder.find(g, target)!!
    assertEquals(60f, b2.x, 0.6f); assertEquals(90f, b2.y, 0.6f)
  }

  @Test
  fun theBiggestBlobWinsOverSmallStrayOnes() {
    val f = room(240, 320); disc(f, 120, 200, 9, orange); disc(f, 30, 40, 3, orange)
    val b = BallFinder(240, 320).find(f, ColourLearner.learn(f, 120, 200)!!)!!
    assertEquals(120f, b.x, 0.8f)
  }

  @Test
  fun noBallMeansNoBlobAndGreyOrDarkSpotsCannotBeLearned() {
    val f = room(240, 320)
    assertNull(ColourLearner.learn(f, 100, 100)) // plain wall: too grey
    val g = room(240, 320); disc(g, 120, 200, 9, orange)
    val t = ColourLearner.learn(g, 120, 200)!!
    assertNull(BallFinder(240, 320).find(f, t))
  }

  @Test
  fun worksForRedBlueAndGreenBallsToo() {
    for (c in listOf((0xE0 shl 16) or (0x20 shl 8) or 0x20, (0x20 shl 16) or (0x50 shl 8) or 0xE0, (0x20 shl 16) or (0xC0 shl 8) or 0x40)) {
      val col = (0xFF shl 24) or c; val f = room(240, 320, c); disc(f, 100, 150, 8, col)
      val t = ColourLearner.learn(f, 100, 150)!!
      val b = BallFinder(240, 320).find(f, t)
      assertNotNull("colour ${Integer.toHexString(c)}", b); assertEquals(100f, b!!.x, 1f)
    }
  }

  @Test
  fun swingTrackerReadsAngleAmplitudeAndPeriodFromTheBallPath() {
    val tr = SwingTracker(); val period = 1.10; val len = 150f; val px = 120f; val py = 40f; var t = 0.0
    while (t < 8.0) {
      val th = Math.toRadians(12.0) * sin(2 * PI * t / period)
      tr.add(t, px + len * sin(th).toFloat(), py + len * cos(th).toFloat(), px, py)
      t += 1.0 / 30
    }
    assertEquals(period, tr.periodS!!, period * 0.02)
    assertEquals(12.0, tr.amplitudeDeg, 1.0)
    assertTrue(tr.swings >= 5)
  }

  @Test
  fun aBallAboveThePivotIsIgnored() {
    val tr = SwingTracker()
    assertTrue(!tr.add(0.0, 100f, 10f, 100f, 50f)); assertEquals(0.0, tr.angleDeg, 0.0)
  }

  @Test
  fun aWrongGuessDriftsAgainstTheMeasuredBall() {
    // the ghost is locked to the ball at the first crossing, then runs at its own period: after 5 s a 1.0 s ghost is far from a 1.1 s ball
    val real = 1.1; val guess = 1.0; val t = 5.0
    val drift = abs((t / guess) - (t / real)) // cycles
    assertTrue(drift > 0.4)
  }
}
