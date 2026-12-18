package `in`.synacle.vigyanlens.platform.ar.impl
import `in`.synacle.vigyanlens.platform.ar.api.Vector3
import kotlin.math.*
/** Bottom-centred asset bounding box, Euler X tilt then Z roll. Yaw leaves height unchanged. */
internal fun supportClearance(size: Vector3, scale: Float, rotation: Vector3): Float {
  val x=rotation.x*PI.toFloat()/180; val z=rotation.z*PI.toFloat()/180
  var minimum=0f
  for (sx in intArrayOf(-1,1)) for (sy in intArrayOf(0,1)) for (sz in intArrayOf(-1,1)) {
    val y=(sy*size.y*cos(x)-sz*size.z*.5f*sin(x))*cos(z)+sx*size.x*.5f*sin(z)
    minimum=min(minimum,y*scale)
  }
  return -minimum
}
