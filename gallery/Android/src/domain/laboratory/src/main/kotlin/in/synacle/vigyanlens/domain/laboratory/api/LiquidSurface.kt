package `in`.synacle.vigyanlens.domain.laboratory.api
import kotlin.math.*
/** Deterministic polar column quadrature; flat free surface clipped to an inner vessel envelope. */
class LiquidSurface(val spec: VesselSpec) {
 val segments=24
 val rings=6
 val count=1+segments*rings
 val x=DoubleArray(count)
 val z=DoubleArray(count)
 val y=DoubleArray(count)
 val ceiling=DoubleArray(count) { spec.heightM }
 val triangles=ArrayList<Int>()
 init {
  for(r in 1..rings) for(a in 0 until segments) {
   val index=1+(r-1)*segments+a
   val radius=spec.radiusM*r/rings
   x[index]=radius*cos(a*2*PI/segments);z[index]=radius*sin(a*2*PI/segments)
   if(spec.openingRadiusM<spec.radiusM && radius>spec.openingRadiusM)
    ceiling[index]=(spec.heightM*(spec.radiusM-radius)/(spec.radiusM-spec.openingRadiusM)).coerceAtLeast(spec.floorM)
  }
  for(a in 0 until segments) { triangles.addAll(listOf(0,1+a,1+(a+1)%segments)) }
  for(r in 1 until rings) for(a in 0 until segments) {
   val b=1+(r-1)*segments+a;val c=1+(r-1)*segments+(a+1)%segments
   val d=1+r*segments+a;val e=1+r*segments+(a+1)%segments
   triangles.addAll(listOf(b,d,e,b,e,c))
  }
 }
 private fun volume(): Double {
  var total=0.0
  var k=0
  while(k<triangles.size) {
   val a=triangles[k++];val b=triangles[k++];val c=triangles[k++]
   val area=abs((x[b]-x[a])*(z[c]-z[a])-(x[c]-x[a])*(z[b]-z[a]))*.5
   total+=area*((y[a]+y[b]+y[c])/3-spec.floorM)
  }
  return total
 }
 fun update(fraction: Double,tiltDegrees: Double): Double {
  require(fraction.isFinite() && fraction in 0.0..1.0 && tiltDegrees.isFinite() && abs(tiltDegrees)<=85)
  for(i in y.indices) y[i]=ceiling[i]
  val target=volume()*fraction
  val angle=tiltDegrees*PI/180;val cs=cos(angle);val sn=sin(angle)
  var lo=-spec.radiusM;var hi=spec.heightM+spec.radiusM
  repeat(28) {
   val level=(lo+hi)*.5
   for(i in y.indices) y[i]=((level+z[i]*sn)/cs).coerceIn(spec.floorM,ceiling[i])
   if(volume()<target) lo=level else hi=level
  }
  return volume()
 }
}
