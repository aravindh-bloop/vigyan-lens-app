package `in`.synacle.vigyanlens.domain.experiments.api

/**
 * Marker for whatever hosts AR content (the WORLD side's ArStage: ARCore or overlay mode). The
 * domain never looks inside it; it only hands it to [ArScene.mount].
 */
interface SceneHost

/**
 * One experiment's AR scene, e.g. PendulumScene (MASTER.md domain/experiments). Implemented by
 * WORLD. The runtime calls [update] with the latest [SceneState] and the frame delta; the scene
 * must not allocate per frame and must render on demand.
 */
interface ArScene {
  /** Matches the spec's `arScene` field. */
  val id: String

  fun mount(host: SceneHost)

  fun update(state: SceneState, dtMs: Long)

  /** Releases every entity, material, texture and anchor. */
  fun dispose()
}
