package `in`.synacle.vigyanlens.ai.router.api

import kotlinx.coroutines.flow.StateFlow

/** Where a task runs. */
enum class Target {
  /** On-device model (LLM, classifier, hand landmarker). */
  DEVICE,

  /** Our server (which picks the provider). */
  CLOUD,

  /** Pre-written content from the experiment spec: zero AI calls. */
  PREWRITTEN,
}

/** The AI jobs the app has (MASTER.md "Where AI is used"). */
sealed interface AiTask {
  /** Built-in experiment narration with nothing personal to add: always pre-written. */
  data class BuiltInContent(val experimentId: String, val phase: String) : AiTask

  /** Phase narration / hint personalised with the student's numbers. */
  data class Narration(val experimentId: String, val phase: String) : AiTask

  /** Explain the student's measured result (numbers computed in code). */
  data class ExplainResult(val experimentId: String) : AiTask

  /** A follow-up question typed or spoken by the student. */
  data class FollowUpQuestion(val experimentId: String?, val question: String) : AiTask

  /** Show & Learn first result: the object's name. */
  data object ObjectName : AiTask

  /** Show & Learn parts, X-ray scene, how it works. */
  data object ObjectParts : AiTask

  /** Scan a textbook page or PDF page into concept tags. */
  data object PageScan : AiTask

  /** Plan a 9-phase lesson for a chapter with no built-in experiment. */
  data class LessonPlan(val topic: String) : AiTask
}

/** A routing decision with its ordered fallbacks and a human-readable reason (for the log). */
data class RouteDecision(
  val task: AiTask,
  val target: Target,
  val fallbacks: List<Target>,
  val reason: String,
)

/**
 * Decides per task whether it runs on the phone, in the cloud, or from pre-written content
 * (rules, not a model). On-device first: with a model loaded on a HIGH/MID tier phone every task
 * defaults to DEVICE; the cloud is an optional enhancement. Every decision is logged with latency
 * and cost. Implemented by BRAIN.
 */
interface AiRouter {
  /** The most recent decision, for the debug HUD. */
  val lastDecision: StateFlow<RouteDecision?>

  fun route(task: AiTask): Target = decide(task).target

  fun decide(task: AiTask): RouteDecision

  /** Records how a routed task went, for the routing log and the perf report. */
  fun report(
    decision: RouteDecision,
    usedTarget: Target,
    latencyMs: Long,
    tokens: Int = 0,
    estimatedCostUsd: Double = 0.0,
  )
}

/**
 * User AI preferences. "Use cloud for better answers" defaults to on: answers come from the
 * server when the phone is online and the server is configured, and from the phone otherwise. The Settings toggle (WORLD UI) writes it; the router (BRAIN) reads it.
 */
interface AiSettings {
  val useCloudForBetterAnswers: StateFlow<Boolean>

  suspend fun setUseCloudForBetterAnswers(enabled: Boolean)
}
