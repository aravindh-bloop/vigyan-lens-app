package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.ai.cloud.api.CloudAi
import `in`.synacle.vigyanlens.ai.cloud.api.CloudException
import `in`.synacle.vigyanlens.ai.cloud.api.CloudPartial
import `in`.synacle.vigyanlens.ai.cloud.api.CloudRequest
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.Outcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Replies from [reply] (text or JSON), or fails with [failWith] (e.g. offline). Records requests. */
class FakeCloudAi(
  var reply: (CloudRequest) -> List<CloudPartial> = { r ->
    when (r) {
      is CloudRequest.Tutor -> listOf(CloudPartial.Text("Gravity pulls the bob "), CloudPartial.Text("back to the middle."))
      else -> listOf(CloudPartial.Json("{}"))
    } + CloudPartial.Done("fake", cached = false, latencyMs = 1)
  },
  var failWith: AppError? = null,
  override val configured: Boolean = true,
) : CloudAi {
  val requests = mutableListOf<CloudRequest>()

  override fun stream(request: CloudRequest): Flow<CloudPartial> = flow {
    requests += request
    failWith?.let { throw CloudException(it) }
    reply(request).forEach { emit(it) }
  }

  override suspend fun health(): Outcome<Long> = failWith?.let { Outcome.Err(it) } ?: Outcome.Ok(1L)
}
