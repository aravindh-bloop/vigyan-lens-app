package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.domain.experiments.api.ArScene
import `in`.synacle.vigyanlens.domain.experiments.api.SceneHost
import `in`.synacle.vigyanlens.domain.experiments.api.SceneState

/** Records every call so tests can assert what the runtime asked the scene to show. */
class FakeArScene(override val id: String = "FakeScene") : ArScene {
  var mounted = 0
    private set
  var disposed = 0
    private set
  val updates = mutableListOf<SceneState>()
  val lastState: SceneState?
    get() = updates.lastOrNull()

  override fun mount(host: SceneHost) {
    mounted++
  }

  override fun update(state: SceneState, dtMs: Long) {
    if (updates.lastOrNull() != state) updates += state
  }

  override fun dispose() {
    disposed++
  }
}

object FakeSceneHost : SceneHost
