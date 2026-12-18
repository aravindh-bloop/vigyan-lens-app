package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.ai.router.api.AiRouter
import `in`.synacle.vigyanlens.ai.router.api.AiTask
import `in`.synacle.vigyanlens.ai.router.api.RouteDecision
import `in`.synacle.vigyanlens.ai.router.api.Target

/** Returns [targetFor] for each task (default: PREWRITTEN, i.e. zero AI calls) and records reports. */
class FakeAiRouter(var targetFor: (AiTask) -> Target = { Target.PREWRITTEN }) : AiRouter {
  val decisions = mutableListOf<RouteDecision>()
  val reports = mutableListOf<Pair<RouteDecision, Target>>()

  override fun decide(task: AiTask): RouteDecision {
    val target = targetFor(task)
    val fallbacks =
      when (target) {
        Target.DEVICE -> listOf(Target.CLOUD, Target.PREWRITTEN)
        Target.CLOUD -> listOf(Target.PREWRITTEN)
        Target.PREWRITTEN -> emptyList()
      }
    return RouteDecision(task, target, fallbacks, "fake").also { decisions += it }
  }

  override fun report(decision: RouteDecision, usedTarget: Target, latencyMs: Long, tokens: Int, estimatedCostUsd: Double) {
    reports += decision to usedTarget
  }
}
