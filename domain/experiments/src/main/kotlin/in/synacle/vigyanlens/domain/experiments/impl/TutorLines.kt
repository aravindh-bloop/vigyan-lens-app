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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * One personalised tutor line through the router: DEVICE (on-device LLM) -> CLOUD -> nothing
 * (the caller keeps the pre-written line). [onPartial] streams text for live display; the
 * returned final text has passed [NumberGuard] or is null. Every attempt is reported to the
 * router (target, latency, tokens).
 */
internal class TutorLines(
  private val router: AiRouter,
  private val engine: TutorEngine,
  private val cloud: CloudAi,
  private val prompts: PromptBuilder,
  private val clock: MonotonicClock,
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
                if (!engine.isLoaded) {
                  val st = engine.state.first { it !is LlmLoadState.Loading }
                  if (st !is LlmLoadState.Loaded) return@withTimeoutOrNull false
                }
                engine.generate(prompt.user, maxTokens).collect {
                  sb.append(it)
                  tokens++
                  onPartial(sb.toString(), target)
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
    const val DEVICE_TIMEOUT_MS = 30_000L
    const val CLOUD_TIMEOUT_MS = 10_000L
  }
}
