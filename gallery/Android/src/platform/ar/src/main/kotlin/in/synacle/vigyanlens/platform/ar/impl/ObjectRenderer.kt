package `in`.synacle.vigyanlens.platform.ar.impl

import android.view.MotionEvent
import android.util.Log
import com.google.ar.core.Plane
import com.google.ar.core.TrackingState
import `in`.synacle.vigyanlens.platform.ar.api.*
import io.github.sceneview.SceneView
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.ar.node.AnchorNode
import io.github.sceneview.node.ModelNode
import io.github.sceneview.math.Position
import io.github.sceneview.math.Rotation
import kotlinx.coroutines.*

internal class ObjectRenderer(
  private val view: SceneView,
  private val controller: ObjectController,
  private val mode: ArMode,
  private val interaction: HandInteraction? = null,
  private val active: () -> Boolean = { true },
  private val ownTouch: Boolean = true,
  private val beforeInput: () -> Unit = {},
  private val targetHit: ((Float,Float) -> Boolean)? = null,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private var node: ModelNode? = null
  private var anchorNode: AnchorNode? = null
  private var closed = false
  private var lastApplied: SceneObject? = null
  private var detecting: Boolean? = null
  private var wasActive=false

  private val machine = InteractionMachine()
  private var hovered = false
  private var consumed: ManipulationCommand? = null
  private var grabbed: String? = null
  private var startPoint = Vector3()
  private var startPosition = Vector3()
  private var startRotation = Vector3()
  private var startRoll = 0f
  private var startTilt = 0f
  private var supportY = 0f
  private var target: Vector3? = null
  private var rotationTarget = Vector3()
  private var updatedAt = 0L
  private var tickAt = 0L
  private val projection = FloatArray(16)
  private val cameraView = FloatArray(16)
  private val vp = FloatArray(16)
  private val inverse = FloatArray(16)
  private val near = FloatArray(4)
  private val far = FloatArray(4)
  private val outNear = FloatArray(4)
  private val outFar = FloatArray(4)
  private val ticker = object : Runnable {
    override fun run() {
      if (closed) return
      interact()
      view.postOnAnimation(this)
    }
  }

  init {
    view.postOnAnimation(ticker)
    scope.launch {
      try {
        val asset = controller.objects.value.asset
        val instance = view.modelLoader.loadModelInstance(asset.location) ?: error("GLB could not load")
        if (closed) return@launch
        node = ModelNode(instance, autoAnimate = false).apply {
          isEditable = false
          isVisible = false
        }
        controller.ready()
        Log.i("VigyanArObjects", "Asset loaded: ${asset.id}")
        controller.objects.collect { sync(it) }
      } catch (error: CancellationException) {
        throw error
      } catch (error: Exception) {
        Log.e("VigyanArObjects", "Asset load failed", error)
        controller.error(PlacementStatus.LOAD_FAILED)
      }
    }
    if(ownTouch) view.setOnTouchListener { _, event ->
      if (event.action == MotionEvent.ACTION_UP) tap(event)
      true
    }
  }

  fun refresh() { sync(controller.objects.value) }
  val modelNode get()=node
  fun tracking() {
    val anchor = anchorNode
    if (anchor != null) controller.tracking(anchor.anchor.trackingState == TrackingState.TRACKING)
  }

  fun owns(candidate: io.github.sceneview.node.Node): Boolean {
    val model=node ?: return false
    var n: io.github.sceneview.node.Node?=candidate
    while(n!=null) { if(n==model || n in model.nodes) return true;n=n.parent }
    return false
  }

  private fun hit(x: Float, y: Float): Boolean {
    targetHit?.let { return it(x,y) }
    val model = node ?: return false
    val event = MotionEvent.obtain(0,0,MotionEvent.ACTION_UP,x*view.width,y*view.height,0)
    return try {
      view.collisionSystem.hitTest(event).any { hit ->
        var n: io.github.sceneview.node.Node? = hit.node
        var found=false
        while(n!=null) { if(n==model || n in model.nodes) found=true; n=n.parent }
        found
      }
    } finally { event.recycle() }
  }

  /** Intersect viewport ray with a fixed horizontal support plane, never landmark z. */
  private fun point(x: Float,y: Float): Vector3? {
    if (mode==ArMode.OVERLAY) return Vector3((x-.5f)*.7f,(.5f-y)*.7f,0f)
    val camera=(view as ARSceneView).frame?.camera ?: return null
    if(camera.trackingState!=TrackingState.TRACKING) return null
    camera.getProjectionMatrix(projection,0,.01f,20f); camera.getViewMatrix(cameraView,0)
    android.opengl.Matrix.multiplyMM(vp,0,projection,0,cameraView,0)
    if(!android.opengl.Matrix.invertM(inverse,0,vp,0)) return null
    near[0]=x*2-1; near[1]=1-y*2; near[2]=-1f; near[3]=1f
    far[0]=near[0]; far[1]=near[1]; far[2]=1f; far[3]=1f
    android.opengl.Matrix.multiplyMV(outNear,0,inverse,0,near,0)
    android.opengl.Matrix.multiplyMV(outFar,0,inverse,0,far,0)
    val nx=outNear[0]/outNear[3]; val ny=outNear[1]/outNear[3]; val nz=outNear[2]/outNear[3]
    val dx=outFar[0]/outFar[3]-nx; val dy=outFar[1]/outFar[3]-ny; val dz=outFar[2]/outFar[3]-nz
    if(kotlin.math.abs(dy)<.02f) return null
    val t=(supportY-ny)/dy
    val result=Vector3(nx+t*dx,supportY,nz+t*dz)
    return result.takeIf { t>0 && it.finite() && kotlin.math.sqrt((it.x-nx)*(it.x-nx)+(it.z-nz)*(it.z-nz))<2f }
  }

  private fun interact() {
    beforeInput()
    if(!active()) { finishGrab(); machine.update(PinchPhase.CANCEL,false); hovered=false; tint(); return }
    val port=interaction ?: return
    val now=android.os.SystemClock.uptimeMillis()
    val obj=controller.objects.value.objectState
    val cmd=port.command
    if(cmd !== consumed && cmd!=null) {
      consumed=cmd; updatedAt=now
      val valid=obj!=null && obj.lifecycle==ObjectLifecycle.ACTIVE && controller.objects.value.status==PlacementStatus.PLACED
      val input=if(valid) cmd.phase else PinchPhase.CANCEL
      val isHit=valid && input in listOf(PinchPhase.OPEN,PinchPhase.START) && hit(cmd.x,cmd.y)
      hovered=isHit
      val phase=machine.update(input,isHit)
      if(phase==InteractionPhase.GRABBED && obj!=null) {
        supportY=obj.position.y - if(mode==ArMode.ARCORE) supportClearance(controller.objects.value.asset.dimensionsMetres,obj.scale,obj.rotation) else 0f
        val p=point(cmd.x,cmd.y)
        if(p==null) { cancelInteraction(); return }
        grabbed=obj.id; startPoint=p; startPosition=obj.position; startRotation=obj.rotation
        startRoll=cmd.roll; startTilt=cmd.tilt; rotationTarget=obj.rotation
      }
      if(phase==InteractionPhase.MANIPULATING && obj!=null && grabbed==obj.id) {
        val p=point(cmd.x,cmd.y)
        if(p!=null) {
          if(port.mode==InteractionMode.MOVE) {
            val next=Vector3(startPosition.x+p.x-startPoint.x,
              if(mode==ArMode.OVERLAY) startPosition.y+p.y-startPoint.y else startPosition.y,
              startPosition.z+p.z-startPoint.z)
            // Reject discontinuous ray jumps; require a fresh open hand before grabbing again.
            if(kotlin.math.abs(next.x-obj.position.x)>.35f || kotlin.math.abs(next.z-obj.position.z)>.35f) { cancelInteraction(); return }
            target=next
          } else {
            val roll=((cmd.roll-startRoll+540f)%360f)-180f
            rotationTarget=Vector3((startRotation.x+cmd.tilt-startTilt).coerceIn(-85f,85f),
              startRotation.y+roll, startRotation.z)
            target=startPosition
          }
        }
      }
      if(phase==InteractionPhase.RELEASED || phase==InteractionPhase.CANCELLED) finishGrab()
      port.report(ManipulationEvent(phase,if(isHit || grabbed!=null) obj?.id else null,input))
      tint()
    }
    if(grabbed!=null && (now-updatedAt>350 || obj?.id!=grabbed || obj?.lifecycle!=ObjectLifecycle.ACTIVE)) cancelInteraction()
    val destination=target
    if(grabbed!=null && obj!=null && destination!=null) {
      val alpha=(1-kotlin.math.exp(-(now-tickAt).coerceIn(0,50)/65f))
      fun mix(a: Float,b: Float)=a+(b-a)*alpha
      val r=Vector3(mix(obj.rotation.x,rotationTarget.x),mix(obj.rotation.y,rotationTarget.y),mix(obj.rotation.z,rotationTarget.z))
      val clearance=if(mode==ArMode.ARCORE) supportClearance(controller.objects.value.asset.dimensionsMetres,obj.scale,r) else 0f
      controller.transform(obj.id,Vector3(mix(obj.position.x,destination.x),
        if(mode==ArMode.ARCORE) supportY+clearance else mix(obj.position.y,destination.y),mix(obj.position.z,destination.z)),r)
    }
    tickAt=now
  }
  private fun finishGrab() {
    // Keep the existing anchor and store a local offset. No per-inference anchor churn.
    grabbed=null; target=null
  }
  private fun cancelInteraction() {
    finishGrab(); machine.update(PinchPhase.CANCEL,false)
    hovered=false
    tint()
    interaction?.report(ManipulationEvent(InteractionPhase.CANCELLED))
  }

  fun tap(event: MotionEvent) {
    cancelInteraction()
    if (node == null) return
    val state = controller.objects.value
    if (state.status != PlacementStatus.PLACING && state.status != PlacementStatus.INVALID_SURFACE) {
      val model = node ?: return
      for (hit in view.collisionSystem.hitTest(event)) {
        var candidate: io.github.sceneview.node.Node? = hit.node
        while (candidate != null) {
          if (candidate == model || candidate in model.nodes) {
            controller.dispatch(ObjectAction.Select)
            return
          }
          candidate = candidate.parent
        }
      }
      return
    }
    if (mode == ArMode.OVERLAY) {
      controller.placed(Vector3(
        (event.x / view.width - .5f) * .7f,
        (.5f - event.y / view.height) * .7f,
        0f,
      ), null)
      return
    }
    val ar = view as ARSceneView
    val frame = ar.frame
    if (frame == null || frame.camera.trackingState != TrackingState.TRACKING) {
      controller.error(PlacementStatus.INVALID_SURFACE)
      return
    }
    try {
      val hit = frame.hitTest(event.x, event.y).firstOrNull {
        val plane = it.trackable as? Plane
        plane != null && isUsablePlane(
          plane.type == Plane.Type.HORIZONTAL_UPWARD_FACING,
          plane.trackingState == TrackingState.TRACKING,
          plane.subsumedBy != null,
        ) && plane.isPoseInPolygon(it.hitPose)
      }
      if (hit == null) { controller.error(PlacementStatus.INVALID_SURFACE); return }
      val anchor = hit.createAnchor()
      val replacement = try { AnchorNode(view.engine, anchor).apply { isEditable = false } }
        catch (error: Exception) { anchor.detach(); throw error }
      val previous = anchorNode
      node?.parent = null
      previous?.let { view.removeChildNode(it); it.destroy() }
      anchorNode = replacement
      view.addChildNode(replacement)
      node?.parent = replacement
      val p = anchor.pose
      controller.placed(Vector3(p.tx(), p.ty(), p.tz()), java.util.UUID.randomUUID().toString())
      Log.i("VigyanArObjects", "World anchor placed")
    } catch (error: Exception) {
      Log.w("VigyanArObjects", "Placement failed", error)
      controller.error(PlacementStatus.FAILED)
    }
  }

  private fun sync(state: ObjectSceneState) {
    val model = node ?: return
    val isActive=active();if(isActive && !wasActive) detecting=null;wasActive=isActive
    val obj = state.objectState
    val detect = obj == null || state.status == PlacementStatus.PLACING || state.status == PlacementStatus.INVALID_SURFACE
    if (active() && mode == ArMode.ARCORE && detecting != detect) {
      val ar = view as ARSceneView
      ar.session?.let { session ->
        val config = session.config
        config.planeFindingMode = if (detect) com.google.ar.core.Config.PlaneFindingMode.HORIZONTAL else com.google.ar.core.Config.PlaneFindingMode.DISABLED
        session.configure(config)
      }
      ar.planeRenderer.isVisible = detect
      detecting = detect
    }
    if (obj == null) {
      model.isVisible = false
      model.parent = null
      anchorNode?.let { view.removeChildNode(it); it.destroy() }
      anchorNode = null
      view.removeChildNode(model)
      lastApplied = null
      return
    }
    if (mode == ArMode.OVERLAY && model.parent == null && lastApplied == null) view.addChildNode(model)
    if (obj != lastApplied) {
      model.isVisible = obj.visible
      model.rotation = Rotation(obj.rotation.x, obj.rotation.y, obj.rotation.z)
      model.setScale(obj.scale)
      if (mode == ArMode.ARCORE) anchorNode?.let { anchor ->
        val local=anchor.anchor.pose.inverse().transformPoint(floatArrayOf(obj.position.x,obj.position.y,obj.position.z))
        model.position=Position(local[0],local[1],local[2])
      }
      if (mode == ArMode.OVERLAY) model.position = Position(obj.position.x, obj.position.y, obj.position.z)
      tint()
      lastApplied = obj
    }
  }

  /** Held is visually distinct from hover and touch selection; never changes physical scale. */
  private var tintKey: Int? = null
  private fun tint() {
    val model=node ?: return
    val selected=controller.objects.value.objectState?.selected==true
    val key=when { grabbed!=null -> 3; hovered -> 2; selected -> 1; else -> 0 }
    if(key==tintKey) return
    for(materials in model.materialInstances) for(material in materials.take(1)) {
      when(key) {
        3 -> material.setParameter("baseColorFactor",1f,.75f,.15f,.3f)
        2 -> material.setParameter("baseColorFactor",.7f,1f,.95f,.2f)
        1 -> material.setParameter("baseColorFactor",.2f,1f,.95f,.18f)
        else -> material.setParameter("baseColorFactor",.35f,.85f,.95f,.12f)
      }
    }
    tintKey=key
  }

  fun close() {
    if (closed) return
    closed = true
    view.removeCallbacks(ticker)
    cancelInteraction()
    scope.cancel()
    if(ownTouch) view.setOnTouchListener(null)
    node?.parent = null
    anchorNode?.let { view.removeChildNode(it); it.destroy() }
    anchorNode = null
    node?.let { view.removeChildNode(it); it.destroy() }
    node = null
    controller.clear()
  }
}
