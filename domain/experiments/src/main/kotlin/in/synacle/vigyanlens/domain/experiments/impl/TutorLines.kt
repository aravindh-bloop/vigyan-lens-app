package `in`.synacle.vigyanlens.domain.experiments.impl

import android.util.Log
import `in`.synacle.vigyanlens.ai.cloud.api.CloudAi
import `in`.synacle.vigyanlens.ai.cloud.api.CloudPartial
import `in`.synacle.vigyanlens.ai.cloud.api.CloudRequest
import `in`.synacle.vigyanlens.ai.llm.api.LlmLoadState
import `in`.synacle.vigyanlens.ai.llm.api.PromptBuilder
import `in`.synacle.vigyanlens.ai.llm.api.TutorEngine
import `in`.synacle.vigyanlens.ai.llm.api.TutorRequest
import `in`.synacle.vigyanlens.ai.router.api.AiRouter
import `in`.synacle.vigyanlens.ai.router.api.AiTask
import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.timeout
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One personalised tutor line through the router: DEVICE (on-device LLM) -> CLOUD -> nothing
 * (the caller keeps the pre-written line). [onPartial] streams text for live display; the
 * returned final text has passed [NumberGuard] or is null. Every attempt is reported to the
 * router (target, latency, tokens).
 */
@OptIn(FlowPreview::class)
internal class TutorLines(
  private val router: AiRouter,
  private val engine: TutorEngine,
  private val cloud: CloudAi,
  private val prompts: PromptBuilder,
  private val clock: MonotonicClock,
  /** Loads the on-device model when it is not in memory yet (null: the caller preloads it elsewhere). */
  private val loadModel: (suspend () -> Unit)? = null,
) {
  suspend fun generate(
    task: AiTask,
    request: TutorRequest,
    maxTokens: Int,
    guard: NumberGuard,
    onPartial: (text: String, source: Target) -> Unit = { _, _ -> },
  ): Pair<String, Target>? {
    val decision = router.decide(task)
    val prompt = prompts.build(request)
    Log.d(TAG, "prompt (${prompt.estimatedTotalTokens} tok): ${prompt.user.replace("\n", " / ")}")
    for (target in listOf(decision.target) + decision.fallbacks) {
      if (target == Target.PREWRITTEN) return null
      val t0 = clock.nowMillis()
      var tokens = 0
      val sb = StringBuilder()
      val ok =
        try {
          withTimeoutOrNull(if (target == Target.DEVICE) DEVICE_TIMEOUT_MS else CLOUD_TIMEOUT_MS) {
            when (target) {
              Target.DEVICE -> {
                // The model may still be loading (preload starts with the lab); wait for it inside the
                // timeout instead of skipping the device for good. A failed or unloaded model skips at once.
                if (!engine.isLoaded && engine.state.value is LlmLoadState.Unloaded) loadModel?.invoke()
                if (!engine.isLoaded) {
                  val st = engine.state.first { it !is LlmLoadState.Loading }
                  if (st !is LlmLoadState.Loaded) return@withTimeoutOrNull false
                }
                // A native generation can stall after a cancelled one (seen once on the Redmi: 1 token, then
                // silence for 30 s). If no token arrives for STALL_MS, cancel, reset and try once more.
                suspend fun collectDevice(): Boolean =
                  try {
                    engine.generate(prompt.user, maxTokens).timeout(STALL_MS.milliseconds).collect {
                      sb.append(it)
                      tokens++
                      onPartial(sb.toString(), target)
                    }
                    true
                  } catch (e: TimeoutCancellationException) {
                    Log.w(TAG, "device generation stalled after $tokens tokens")
                    engine.cancel()
                    false
                  }
                if (!collectDevice()) {
                  sb.clear()
                  tokens = 0
                  if (!collectDevice()) return@withTimeoutOrNull false
                }
              }
              Target.CLOUD ->
                cloud.stream(CloudRequest.Tutor(prompt.system, prompt.user, maxTokens)).collect { p ->
                  if (p is CloudPartial.Text) {
                    sb.append(p.delta)
                    tokens++
                    onPartial(sb.toString(), target)
                  }
                }
              Target.PREWRITTEN -> Unit
            }
            true
          } ?: false
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.w(TAG, "$target failed: ${e.message}")
          false
        }
      // A reply cut by the token cap ends mid-sentence: keep only complete sentences.
      val text = completeSentences(sb.toString())
      router.report(decision, target, clock.nowMillis() - t0, tokens)
      if (!ok || text.isEmpty()) continue
      val bad = guard.violations(text)
      if (bad.isNotEmpty()) {
        Log.w(TAG, "rejected $target line with numbers the app did not measure: $bad")
        continue
      }
      return text to target
    }
    return null
  }

  companion object {
    private const val TAG = "VL_Tutor"

    /** Text up to its last sentence end (. ! ?), or "" if there is none. */
    fun completeSentences(raw: String): String {
      val t = raw.trim()
      val end = t.indexOfLast { it == '.' || it == '!' || it == '?' }
      return if (end < 0) "" else t.substring(0, end + 1)
    }
    /** On-device: a MID phone needs ~5.5 s to the first token + 40 tokens at ~5 tok/s (PERF.md). */
    const val DEVICE_TIMEOUT_MS = 60_000L
    const val CLOUD_TIMEOUT_MS = 10_000L

    /** No token for this long = a stalled native generation (first token takes up to ~11 s on a MID phone). */
    const val STALL_MS = 15_000L
  }
}
