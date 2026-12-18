package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.ai.llm.api.LlmModel
import `in`.synacle.vigyanlens.ai.llm.api.LlmModels
import `in`.synacle.vigyanlens.ai.llm.api.ModelInstallState
import `in`.synacle.vigyanlens.ai.llm.api.ModelManager
import `in`.synacle.vigyanlens.ai.llm.api.ModelStatus
import `in`.synacle.vigyanlens.core.common.api.Outcome
import kotlinx.coroutines.flow.MutableStateFlow

/** Models in [ready] are READY instantly; download() makes a model READY immediately. */
class FakeModelManager(ready: Set<String> = emptySet()) : ModelManager {
  override val catalog: List<LlmModel> = LlmModels.ALL
  override val statuses =
    MutableStateFlow(
      catalog.associate {
        it.id to ModelStatus(it.id, if (it.id in ready) ModelInstallState.READY else ModelInstallState.NOT_DOWNLOADED)
      }
    )

  override suspend fun refresh() {}

  override suspend fun download(modelId: String, allowMobileData: Boolean): Outcome<Unit> {
    statuses.value = statuses.value + (modelId to ModelStatus(modelId, ModelInstallState.READY))
    return Outcome.Unit
  }

  override fun cancel(modelId: String) {}

  override suspend fun delete(modelId: String): Outcome<Unit> {
    statuses.value = statuses.value + (modelId to ModelStatus(modelId, ModelInstallState.NOT_DOWNLOADED))
    return Outcome.Unit
  }

  override fun localPath(modelId: String): String? =
    if (statuses.value[modelId]?.state == ModelInstallState.READY) "/fake/$modelId.litertlm" else null
}
