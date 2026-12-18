package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.ai.router.api.AiRouter
import `in`.synacle.vigyanlens.ai.router.api.AiSettings
import `in`.synacle.vigyanlens.ai.router.api.AiTask
import `in`.synacle.vigyanlens.ai.router.api.RouteDecision
import `in`.synacle.vigyanlens.ai.router.api.Target
import kotlinx.coroutines.flow.MutableStateFlow

/** Returns [targetFor] for each task (default: PREWRITTEN, i.e. zero AI calls) and records reports. */
class FakeAiRouter(var targetFor: (AiTask) -> Target = { Target.PREWRITTEN }) : AiRouter {
  val decisions = mutableListOf<RouteDecision>()
  override val lastDecision = MutableStateFlow<RouteDecision?>(null)
  val reports = mutableListOf<Pair<RouteDecision, Target>>()

  override fun decide(task: AiTask): RouteDecision {
    val target = targetFor(task)
    val fallbacks =
      when (target) {
        Target.DEVICE -> listOf(Target.CLOUD, Target.PREWRITTEN)
        Target.CLOUD -> listOf(Target.PREWRITTEN)
        Target.PREWRITTEN -> emptyList()
      }
    return RouteDecision(task, target, fallbacks, "fake").also {
      decisions += it
      lastDecision.value = it
    }
  }

  override fun report(decision: RouteDecision, usedTarget: Target, latencyMs: Long, tokens: Int, estimatedCostUsd: Double) {
    reports += decision to usedTarget
  }
}

class FakeAiSettings(initial: Boolean = false) : AiSettings {
  override val useCloudForBetterAnswers = MutableStateFlow(initial)

  override suspend fun setUseCloudForBetterAnswers(enabled: Boolean) {
    useCloudForBetterAnswers.value = enabled
  }
}
