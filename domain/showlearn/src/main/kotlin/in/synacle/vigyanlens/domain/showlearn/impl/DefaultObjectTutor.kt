package `in`.synacle.vigyanlens.domain.showlearn.impl

import android.util.Log
import `in`.synacle.vigyanlens.ai.cloud.api.CloudAi
import `in`.synacle.vigyanlens.ai.cloud.api.CloudPartial
import `in`.synacle.vigyanlens.ai.cloud.api.CloudRequest
import `in`.synacle.vigyanlens.ai.llm.api.LessonSnippet
import `in`.synacle.vigyanlens.ai.llm.api.LlmLoadState
import `in`.synacle.vigyanlens.ai.llm.api.LlmModels
import `in`.synacle.vigyanlens.ai.llm.api.ModelManager
import `in`.synacle.vigyanlens.ai.llm.api.PromptBuilder
import `in`.synacle.vigyanlens.ai.llm.api.TutorEngine
import `in`.synacle.vigyanlens.ai.llm.api.TutorRequest
import `in`.synacle.vigyanlens.ai.router.api.AiRouter
import `in`.synacle.vigyanlens.ai.router.api.AiTask
import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.core.common.api.DeviceProfileProvider
import `in`.synacle.vigyanlens.domain.showlearn.api.AnswerSource
import `in`.synacle.vigyanlens.domain.showlearn.api.ObjectAnswer
import `in`.synacle.vigyanlens.domain.showlearn.api.ObjectLesson
import `in`.synacle.vigyanlens.domain.showlearn.api.ObjectTutor
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.timeout
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The same on-device-first path as the chapter tutor (router -> device model, which loads itself if needed -> cloud), grounded in the
 * object's lesson. A reply with a number that is not in the lesson is rejected. When no AI answers, the best-matching lesson passage is
 * returned with [AnswerSource.LESSON], so the student always gets an answer.
 */
@OptIn(FlowPreview::class)
internal class DefaultObjectTutor
@Inject
constructor(
  private val router: AiRouter,
  private val engine: TutorEngine,
  private val cloud: CloudAi,
  private val prompts: PromptBuilder,
  private val models: ModelManager,
  private val device: DeviceProfileProvider,
  private val dispatchers: `in`.synacle.vigyanlens.core.common.api.AppDispatchers,
) : ObjectTutor {
  private val warmScope by lazy { kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + dispatchers.default) }

  override fun warmUp() {
    if (engine.isLoaded || engine.state.value !is LlmLoadState.Unloaded) return
    warmScope.launch { runCatching { loadModel() } }
  }

  override suspend fun ask(lesson: ObjectLesson, question: String, onPartial: (String, AnswerSource) -> Unit): ObjectAnswer =
    kotlinx.coroutines.withContext(dispatchers.default) { askInternal(lesson, question, onPartial) }

  private suspend fun askInternal(lesson: ObjectLesson, question: String, onPartial: (String, AnswerSource) -> Unit): ObjectAnswer {
    val q = question.trim().ifEmpty { "How does it work?" }
    val notes = ObjectNotes.best(lesson, q, 3)
    val prompt = prompts.build(TutorRequest(lesson.objectName, "science", "explain", emptyList(), notes.map { LessonSnippet(it.source, it.text) }, q))
    val allowed = NUMBER.findAll(ObjectNotes.all(lesson).joinToString(" ") { it.text }).map { it.value }.toSet()
    val decision = router.decide(AiTask.FollowUpQuestion("showlearn-${lesson.id}", q))
    for (target in listOf(decision.target) + decision.fallbacks) {
      if (target == Target.PREWRITTEN) break
      val t0 = System.nanoTime()
      var tokens = 0
      val sb = StringBuilder()
      val source = if (target == Target.CLOUD) AnswerSource.CLOUD else AnswerSource.DEVICE
      val ok =
        try {
          withTimeoutOrNull(if (target == Target.DEVICE) DEVICE_TIMEOUT_MS else CLOUD_TIMEOUT_MS) {
            when (target) {
              Target.DEVICE -> {
                if (!engine.isLoaded && engine.state.value is LlmLoadState.Unloaded) loadModel()
                if (!engine.isLoaded) {
                  val st = engine.state.first { it !is LlmLoadState.Loading }
                  if (st !is LlmLoadState.Loaded) return@withTimeoutOrNull false
                }
                engine.generate(prompt.user, MAX_TOKENS).timeout(STALL_MS.milliseconds).collect { sb.append(it); tokens++; onPartial(sb.toString(), source) }
              }
              Target.CLOUD -> cloud.stream(CloudRequest.Tutor(prompt.system, prompt.user, MAX_TOKENS)).collect { p ->
                if (p is CloudPartial.Text) { sb.append(p.delta); tokens++; onPartial(sb.toString(), source) }
              }
              Target.PREWRITTEN -> Unit
            }
            true
          } ?: false
        } catch (e: CancellationException) {
          if (e is kotlinx.coroutines.TimeoutCancellationException) false else throw e
        } catch (e: Exception) {
          Log.w(TAG, "$target failed: ${e.message}")
          false
        }
      router.report(decision, target, (System.nanoTime() - t0) / 1_000_000, tokens)
      val text = completeSentences(sb.toString())
      if (!ok || text.isEmpty()) continue
      val bad = NUMBER.findAll(text).map { it.value }.filter { it !in allowed }.toList()
      if (bad.isNotEmpty()) { Log.w(TAG, "rejected $target answer with numbers not in the lesson: $bad"); continue }
      return ObjectAnswer(text, source)
    }
    return ObjectAnswer(notes.firstOrNull()?.text ?: lesson.summary, AnswerSource.LESSON)
  }

  private suspend fun loadModel() {
    val id = device.profile.value.chosenLlmId ?: return
    val model = LlmModels.ALL.firstOrNull { it.id == id } ?: return
    if (models.localPath(model.id) != null) engine.load(model)
  }

  internal companion object {
    const val TAG = "VL_ShowTutor"
    const val MAX_TOKENS = 80
    const val DEVICE_TIMEOUT_MS = 60_000L
    const val CLOUD_TIMEOUT_MS = 10_000L
    const val STALL_MS = 20_000L
    val NUMBER = Regex("\\d+(?:\\.\\d+)?")

    fun completeSentences(raw: String): String {
      val t = raw.trim()
      val end = t.indexOfLast { it == '.' || it == '!' || it == '?' }
      return if (end < 0) "" else t.substring(0, end + 1)
    }
  }
}
