package `in`.synacle.vigyanlens.platform.ar.impl

import `in`.synacle.vigyanlens.platform.ar.api.*
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One object per development scene. IDs survive repositioning within that scene. */
internal class ObjectController(private val asset: AssetDescriptor = LabAssets.beaker) : SceneObjects {
  private val mutable = MutableStateFlow(ObjectSceneState(asset = asset))
  override val objects = mutable.asStateFlow()
  fun ready() { mutable.value = mutable.value.copy(status = PlacementStatus.PLACING) }
  fun error(status: PlacementStatus) { mutable.value = mutable.value.copy(status = status) }
  override fun dispatch(action: ObjectAction): Boolean {
    val old = mutable.value
    val obj = old.objectState
    when (action) {
      ObjectAction.Place -> {
        if (old.status == PlacementStatus.LOADING || old.status == PlacementStatus.LOAD_FAILED) return false
        mutable.value = old.copy(status = PlacementStatus.PLACING)
      }
      ObjectAction.Reposition -> {
        if (obj == null) return false
        mutable.value = old.copy(status = PlacementStatus.PLACING)
      }
      ObjectAction.Select -> {
        if (obj == null) return false
        mutable.value = old.copy(objectState = obj.copy(selected = !obj.selected))
      }
      is ObjectAction.Rotate -> {
        if (obj == null || !obj.selected || !action.degrees.isFinite() || action.degrees !in -360f..360f) return false
        mutable.value = old.copy(objectState = obj.copy(rotation = obj.rotation.copy(y = (obj.rotation.y + action.degrees) % 360f)))
      }
      ObjectAction.Remove, ObjectAction.Reset ->
        mutable.value = old.copy(objectState = null, status = if (old.status == PlacementStatus.LOADING) old.status else PlacementStatus.PLACING)
    }
    return true
  }
  fun placed(position: Vector3, anchor: String?): Boolean {
    if (!position.finite() || mutable.value.status !in setOf(PlacementStatus.PLACING, PlacementStatus.INVALID_SURFACE)) return false
    val old = mutable.value.objectState
    mutable.value = mutable.value.copy(
      status = PlacementStatus.PLACED,
      objectState = SceneObject(
        old?.id ?: UUID.randomUUID().toString(), mutable.value.asset.id, mutable.value.asset.category,
        position, old?.rotation ?: mutable.value.asset.orientation, mutable.value.asset.scale, anchor,
      ),
    )
    return true
  }
  fun tracking(tracked: Boolean) {
    val old = mutable.value
    val obj = old.objectState ?: return
    val lifecycle = if (tracked) ObjectLifecycle.ACTIVE else ObjectLifecycle.TRACKING_LOST
    if (obj.lifecycle != lifecycle) mutable.value = old.copy(objectState = obj.copy(lifecycle = lifecycle))
  }
  fun transform(id: String, position: Vector3, rotation: Vector3): Boolean {
    val old = mutable.value; val obj = old.objectState ?: return false
    if (obj.id != id || !position.finite() || !rotation.finite() || obj.lifecycle != ObjectLifecycle.ACTIVE) return false
    mutable.value=old.copy(objectState=obj.copy(position=position,rotation=rotation,selected=true))
    return true
  }
  fun clear() { mutable.value = ObjectSceneState(asset = asset) }
}
