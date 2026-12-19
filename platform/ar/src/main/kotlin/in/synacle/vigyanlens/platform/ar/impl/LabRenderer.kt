package `in`.synacle.vigyanlens.platform.ar.impl

import android.os.SystemClock
import android.os.PowerManager
import `in`.synacle.vigyanlens.domain.laboratory.api.*
import `in`.synacle.vigyanlens.platform.ar.api.*
import io.github.sceneview.SceneView
import io.github.sceneview.node.GeometryNode
import io.github.sceneview.geometries.Geometry
import io.github.sceneview.node.ModelNode
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import io.github.sceneview.math.Scale
import io.github.sceneview.math.Direction
import io.github.sceneview.material.setColor
import kotlinx.coroutines.*
import kotlin.math.*

/** Bounded engineering preview. Simulation is independent of these visual proxies. */
internal class LabRenderer(private val view: SceneView,private val lab: LabScene,
 private val renderers: List<ObjectRenderer>) {
 private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
 private val liquids=arrayOfNulls<ModelNode>(3)
 private val surfaces=Array(3) { LiquidSurface(LaboratoryKit.vessels[it]) }
 private val meshes=arrayOfNulls<GeometryNode>(3)
 private val liquidMaterials=arrayOfNulls<com.google.android.filament.MaterialInstance>(3)
 private val streams=arrayOfNulls<ModelNode>(3)
 private val particles=Array(3) { arrayOfNulls<ModelNode>(8) }
 private var closed=false
 private var previous=SystemClock.uptimeMillis()
 private val visualTurbidity=FloatArray(3)
 private val lastFill=DoubleArray(3) { -1.0 }
 private val lastAngle=DoubleArray(3) { Double.NaN }
 private var gasUntil=0L
 private var gas=0.0
 private val power=view.context.getSystemService(PowerManager::class.java)
 private val tick=object: Runnable {
  override fun run() { if(!closed) { update();view.postDelayed(this,50) } }
 }
 init {
  scope.launch {
   try {
    for(i in 0..2) {
     suspend fun load(path: String): ModelNode?=view.modelLoader.loadModelInstance(path)?.let { ModelNode(it,autoAnimate=false).apply { isEditable=false;isVisible=false } }
     liquids[i]=load("models/liquid.glb")
     liquids[i]?.let { donor ->
      val surface=surfaces[i]
      surface.update(.5,0.0)
      val vertices=List(surface.count*2) { j ->
        val k=j%surface.count
        Geometry.Vertex(Position(surface.x[k].toFloat(),(if(j<surface.count) surface.y[k] else surface.spec.floorM).toFloat(),surface.z[k].toFloat()),normal=Direction(0f,1f,0f))
      }
      val indices=mutableListOf<Int>()
      for(k in surface.triangles.indices.step(3)) indices.addAll(listOf(surface.triangles[k+2],surface.triangles[k+1],surface.triangles[k]))
      for(k in surface.triangles.indices.step(3)) indices.addAll(listOf(surface.triangles[k]+surface.count,surface.triangles[k+1]+surface.count,surface.triangles[k+2]+surface.count))
      val start=1+(surface.rings-1)*surface.segments
      for(a in 0 until surface.segments) {
       val b=start+a;val c=start+(a+1)%surface.segments
       indices.addAll(listOf(b,c,c+surface.count,b,c+surface.count,b+surface.count))
      }
      val geometry=Geometry.Builder().vertices(vertices).indices(indices).build(view.engine)
      liquidMaterials[i]=view.materialLoader.createColorInstance(androidx.compose.ui.graphics.Color(.45f,.85f,.95f,.22f),metallic=0f,roughness=.8f,reflectance=0f).apply { setDoubleSided(true) }
      meshes[i]=GeometryNode(view.engine,geometry,liquidMaterials[i]) {
        culling(false);castShadows(false);receiveShadows(false)
      }
     }
     streams[i]=load("models/liquid.glb")?.also { view.addChildNode(it) }
     for(j in 0..7) particles[i][j]=load("models/particle.glb")
    }
   } catch(e: CancellationException) { throw e }
     catch(e: Exception) { android.util.Log.e("VigyanLab","Laboratory visual load failed",e) }
  }
  view.post(tick)
 }
 private fun update() {
  val now=SystemClock.uptimeMillis();val dt=((now-previous)/1000.0).coerceIn(0.0,.1);previous=now
  lab.sync()
  renderers.forEach { it.refresh() }
  var state=lab.simulation.state.value
  if(state.gasMmol!=gas) { gas=state.gasMmol;gasUntil=now+1800 }
  for(i in 0..2) {
   val id=i.toString();val v=state.vessels[id]
   val model=renderers[i].modelNode
   val visible=v!=null && model!=null && lab.controllers[i].objects.value.objectState!=null
   meshes[i]?.isVisible=visible && v!!.liquid.volumeMl>0
   streams[i]?.isVisible=false
   particles[i].forEach { it?.isVisible=false }
   if(!visible || v==null || model==null) continue
   val liquid=v.liquid
   val fraction=(liquid.volumeMl/v.spec.capacityMl).coerceIn(0.0,1.0).toFloat()
   val angle=v.tiltDegrees*PI/180
   val radius=v.spec.radiusM.toFloat()
   val height=((v.spec.heightM-v.spec.floorM)*fraction).toFloat()
   meshes[i]?.let { n ->
    n.parent=model
    val surface=surfaces[i]
    if(lastFill[i]!=fraction.toDouble() || lastAngle[i]!=v.tiltDegrees) {
    surface.update(fraction.toDouble(),v.tiltDegrees.coerceIn(-85.0,85.0))
    n.updateGeometry(vertices=List(surface.count*2) { j ->
      val k=j%surface.count
      Geometry.Vertex(Position(surface.x[k].toFloat(),(if(j<surface.count) surface.y[k] else v.spec.floorM).toFloat(),surface.z[k].toFloat()),normal=Direction(0f,1f,0f))
    })
    lastFill[i]=fraction.toDouble();lastAngle[i]=v.tiltDegrees
    }
    liquidMaterials[i]?.let { m ->
      visualTurbidity[i]+=(liquid.turbidity.toFloat()-visualTurbidity[i])*(1-exp(-dt/.4)).toFloat()
      val t=visualTurbidity[i];m.setColor(androidx.compose.ui.graphics.Color(.12f+.83f*t,.55f+.4f*t,.9f+.05f*t,.65f+.3f*t))
    }
   }
   val flow=lab.simulation.pourRate(v)
   if(flow>0 && v.tracked) {
    val sign=if(angle>=0) 1 else -1
    val yaw=(lab.controllers[i].objects.value.objectState?.rotation?.y ?: 0f)*PI/180
    val outletZ=v.spec.heightM*sin(angle)+sign*v.spec.openingRadiusM*cos(angle)
    val outlet=LabPoint(v.position.x+outletZ*sin(yaw),
      v.position.y+v.spec.heightM*cos(angle)-v.spec.openingRadiusM*abs(sin(angle)),
      v.position.z+outletZ*cos(yaw))
    val destination=state.vessels.values.filter { d -> d.id!=id && d.tracked && abs(d.tiltDegrees)<20 &&
     d.position.y+d.spec.heightM<outlet.y && hypot(d.position.x-outlet.x,d.position.z-outlet.z)<d.spec.openingRadiusM }
      .maxByOrNull { it.position.y+it.spec.heightM }
    val bottom=destination?.let { it.position.y+it.spec.heightM } ?: v.position.y
    val length=(outlet.y-bottom).coerceAtLeast(.005)
    streams[i]?.let { n -> n.isVisible=true;n.position=Position(outlet.x.toFloat(),(bottom+length*.5).toFloat(),outlet.z.toFloat());n.scale=Scale(.0015f,length.toFloat(),.0015f) }
    lab.simulation.dispatch(LabCommand.Transfer(id,destination?.id,flow*dt))
   }
   val budget=if(android.os.Build.VERSION.SDK_INT>=android.os.Build.VERSION_CODES.Q && power.currentThermalStatus>=PowerManager.THERMAL_STATUS_MODERATE) 2 else 8
   for(j in 0 until budget) particles[i][j]?.let { n ->
    val bubble=now<gasUntil && state.gasTarget==id
    n.isVisible=height>0 && (bubble || liquid.turbidity>.05)
    n.parent=model
    val phase=((now%2000)/2000f+j/8f)%1
    val a=j*2.4f
    n.position=Position(cos(a)*radius*.55f,(v.spec.floorM+height*(if(bubble) phase else (j+.5f)/8)).toFloat(),sin(a)*radius*.55f)
    val r=if(bubble) .0015f else .0007f
    n.scale=Scale(r,r,r)
   }
  }
 }
 fun close() {
  closed=true;view.removeCallbacks(tick);scope.cancel()
  meshes.filterNotNull().forEach { it.parent=null;it.destroy() }
  liquidMaterials.filterNotNull().forEach { view.materialLoader.destroyMaterialInstance(it) }
  (liquids.toList()+streams.toList()+particles.flatMap { it.toList() }).filterNotNull().forEach { n -> n.parent=null;view.removeChildNode(n);n.destroy() }
 }
}
