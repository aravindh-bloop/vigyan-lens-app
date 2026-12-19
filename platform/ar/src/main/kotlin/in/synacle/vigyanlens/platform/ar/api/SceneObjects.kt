package `in`.synacle.vigyanlens.platform.ar.api

import kotlinx.coroutines.flow.StateFlow

data class Vector3(val x: Float = 0f, val y: Float = 0f, val z: Float = 0f) {
  fun finite() = x.isFinite() && y.isFinite() && z.isFinite()
}
data class AssetDescriptor(
  val id: String,
  val location: String,
  val category: String,
  val dimensionsMetres: Vector3,
  val scale: Float = 1f,
  val orientation: Vector3 = Vector3(),
  val version: Int = 1,
  val license: String,
  val attribution: String,
) {
  init {
    require(id.isNotBlank() && location.isNotBlank() && category.isNotBlank())
    require(dimensionsMetres.finite() && dimensionsMetres.x > 0 && dimensionsMetres.y > 0 && dimensionsMetres.z > 0)
    require(scale.isFinite() && scale in .1f..10f && orientation.finite() && version > 0)
    require(license.isNotBlank() && attribution.isNotBlank())
  }
}
object LabAssets {
  val testTube=AssetDescriptor("lab-test-tube","models/test-tube.glb","vessel",Vector3(.02f,.15f,.02f),license="CC0-1.0",attribution="VIGYAN LENS original kit")
  val flask=AssetDescriptor("lab-flask","models/flask.glb","vessel",Vector3(.09f,.14f,.09f),license="CC0-1.0",attribution="VIGYAN LENS original kit")
  val gasTube=AssetDescriptor("lab-gas-tube","models/gas-tube.glb","tube",Vector3(.006f,.16f,.006f),license="CC0-1.0",attribution="VIGYAN LENS original kit")
  val beaker = AssetDescriptor(
    "lab-beaker", "models/beaker.glb", "vessel", Vector3(.07f, .09f, .07f),
    license = "CC0-1.0", attribution = "VIGYAN LENS original procedural placeholder",
  )
}
enum class ObjectLifecycle { ACTIVE, TRACKING_LOST }
data class SceneObject(
  val id: String,
  val assetId: String,
  val type: String,
  val position: Vector3,
  val rotation: Vector3 = Vector3(),
  val scale: Float = 1f,
  val anchorId: String? = null,
  val selected: Boolean = true,
  val visible: Boolean = true,
  val lifecycle: ObjectLifecycle = ObjectLifecycle.ACTIVE,
)
enum class PlacementStatus { LOADING, READY, PLACING, PLACED, INVALID_SURFACE, LOAD_FAILED, FAILED }
data class ObjectSceneState(
  val asset: AssetDescriptor = LabAssets.beaker,
  val status: PlacementStatus = PlacementStatus.LOADING,
  val objectState: SceneObject? = null,
)
sealed interface ObjectAction {
  data object Place : ObjectAction
  data object Reposition : ObjectAction
  data object Select : ObjectAction
  data class Rotate(val degrees: Float) : ObjectAction
  data object Remove : ObjectAction
  data object Reset : ObjectAction
}
interface SceneObjects {
  val objects: StateFlow<ObjectSceneState>
  fun dispatch(action: ObjectAction): Boolean
}
