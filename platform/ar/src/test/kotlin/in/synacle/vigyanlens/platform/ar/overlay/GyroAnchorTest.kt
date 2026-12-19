package `in`.synacle.vigyanlens.platform.ar.overlay

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GyroAnchorTest {
  private val identity = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

  /** Phone held upright in portrait, camera looking at the horizon: device y is world up. */
  private val upright = floatArrayOf(1f, 0f, 0f, 0f, 0f, -1f, 0f, 1f, 0f)

  private fun rotY(a: Double) = floatArrayOf(cos(a).toFloat(), 0f, sin(a).toFloat(), 0f, 1f, 0f, -sin(a).toFloat(), 0f, cos(a).toFloat())

  private fun mul(a: FloatArray, b: FloatArray): FloatArray {
    val o = FloatArray(9)
    for (i in 0..2) for (j in 0..2) o[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j]
    return o
  }

  private fun rotZ(a: Double) = floatArrayOf(cos(a).toFloat(), -sin(a).toFloat(), 0f, sin(a).toFloat(), cos(a).toFloat(), 0f, 0f, 0f, 1f)

  @Test
  fun aPointStraightAheadProjectsToTheCentre() {
    val w = GyroAnchor.forward(upright)
    val p = GyroAnchor.project(upright, w)!!
    assertEquals(0f, p[0], 1e-5f); assertEquals(0f, p[1], 1e-5f)
  }

  @Test
  fun turningThePhoneMovesAFixedPointTheOtherWayByTanOfTheAngle() {
    val w = GyroAnchor.forward(identity)
    val turned = rotY(Math.toRadians(10.0))
    val p = GyroAnchor.project(turned, w)!!
    assertEquals(tan(Math.toRadians(10.0)).toFloat(), p[0], 1e-4f)
    assertEquals(0f, p[1], 1e-5f)
  }

  @Test
  fun unprojectThenProjectGivesTheSameScreenPointAfterTheSameRotation() {
    val r = mul(upright, rotY(Math.toRadians(25.0)))
    val w = GyroAnchor.unproject(r, 0.3f, -0.2f)
    val p = GyroAnchor.project(r, w)!!
    assertEquals(0.3f, p[0], 1e-4f); assertEquals(-0.2f, p[1], 1e-4f)
  }

  @Test
  fun aPointBehindTheCameraIsHidden() {
    assertNull(GyroAnchor.project(identity, floatArrayOf(0f, 0f, 1f)))
    assertNotNull(GyroAnchor.project(identity, floatArrayOf(0f, 0f, -1f)))
  }

  @Test
  fun rollIsZeroWhenUprightAndFollowsTheTiltOfThePhone() {
    assertEquals(0f, GyroAnchor.rollDeg(upright), 1e-3f)
    val tilted = mul(upright, rotZ(Math.toRadians(20.0))) // phone turned 20 degrees in its own plane
    assertEquals(20f, GyroAnchor.rollDeg(tilted), 0.01f)
  }

  @Test
  fun focalLengthMatchesTheFieldOfView() {
    val f = GyroAnchor.focalPx(2400f, 67f)
    assertEquals(67.0, Math.toDegrees(2 * kotlin.math.atan(1200.0 / f)), 0.01)
  }
}
