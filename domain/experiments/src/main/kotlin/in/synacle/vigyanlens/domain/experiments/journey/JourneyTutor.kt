package `in`.synacle.vigyanlens.domain.experiments.journey

import `in`.synacle.vigyanlens.ai.cloud.api.CloudAi
import `in`.synacle.vigyanlens.ai.llm.api.LessonSnippet
import `in`.synacle.vigyanlens.ai.llm.api.LlmModels
import `in`.synacle.vigyanlens.ai.llm.api.ModelManager
import `in`.synacle.vigyanlens.core.common.api.DeviceProfileProvider
import `in`.synacle.vigyanlens.ai.llm.api.MeasuredValue
import `in`.synacle.vigyanlens.ai.llm.api.PromptBuilder
import `in`.synacle.vigyanlens.ai.llm.api.TutorEngine
import `in`.synacle.vigyanlens.ai.llm.api.TutorRequest
import `in`.synacle.vigyanlens.ai.rag.api.LessonIndex
import `in`.synacle.vigyanlens.ai.router.api.AiRouter
import `in`.synacle.vigyanlens.ai.router.api.AiTask
import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentKind
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.impl.NumberGuard
import `in`.synacle.vigyanlens.domain.experiments.impl.TutorLines
import java.util.Locale
import javax.inject.Inject

/**
 * The chapter's AI tutor: the same on-device-first path as the old lab (router: device model, then cloud, then nothing), grounded in the
 * lesson text by BM25 retrieval, and checked by [NumberGuard] so it can only quote numbers the app measured or the lesson contains.
 * It never does maths and never decides right or wrong (code does); it explains, in 2 short sentences.
 */
internal class JourneyTutor
@Inject
constructor(
  router: AiRouter,
  engine: TutorEngine,
  cloud: CloudAi,
  prompts: PromptBuilder,
  clock: MonotonicClock,
  private val lessons: LessonIndex,
  models: ModelManager,
  device: DeviceProfileProvider,
) {
  /** The chapter has no lab-style preload, so the first on-device answer loads the tier's model itself (D-033). */
  private val lines = TutorLines(router, engine, cloud, prompts, clock) {
    val id = device.profile.value.chosenLlmId
    val model = LlmModels.ALL.firstOrNull { it.id == id }
    if (model != null && models.localPath(model.id) != null) engine.load(model)
  }

  /** A student's own question. [onPartial] gets the growing text. Null when no AI could answer (the caller keeps its pre-written text). */
  suspend fun ask(spec: ExperimentSpec, progress: JourneyProgress, question: String, onPartial: (String, Target) -> Unit): Pair<String, Target>? =
    run(spec, progress, AiTask.FollowUpQuestion(spec.id, question), question, TutorEngine.DEFAULT_MAX_TOKENS, onPartial)

  /**
   * The best-matching passage of the student's own lesson, for when no AI could answer (phone too warm, no network): a misconception note first,
   * cut at a sentence end. Plain lesson text, no AI, no numbers of our own. Null when nothing in the lesson matches.
   */
  suspend fun lessonAnswer(title: String, question: String): String? {
    val hit = runCatching { lessons.search(question, 10) }.getOrDefault(emptyList()).sortedByDescending { it.chunk.source.contains("misconception") }.firstOrNull() ?: return null
    val text = hit.chunk.text.removePrefix("$title: ").trim()
    if (text.length <= MAX_LESSON_CHARS) return text.ifEmpty { null }
    val cut = text.take(MAX_LESSON_CHARS)
    val end = cut.lastIndexOf(". ")
    return (if (end > 80) cut.take(end + 1) else cut.trimEnd() + "…")
  }

  /** Personal feedback on the student's own three trials, shown on the Why? page. */
  suspend fun feedback(spec: ExperimentSpec, progress: JourneyProgress): Pair<String, Target>? {
    val prompt =
      if (JourneyEngine.kind(spec) == ExperimentKind.LIME_WATER)
        "In 2 short sentences, tell the student what their own three gas trials show about carbon dioxide turning lime water milky. Be kind and clear."
      else
        "In 2 short sentences, tell the student what their own measurements show about how the swing time depends on the string length. Be kind and clear."
    return run(spec, progress, AiTask.ExplainResult(spec.id), prompt, TutorEngine.IN_EXPERIMENT_MAX_TOKENS) { _, _ -> }
  }

  private suspend fun run(spec: ExperimentSpec, p: JourneyProgress, task: AiTask, question: String, maxTokens: Int, onPartial: (String, Target) -> Unit): Pair<String, Target>? {
    val kind = JourneyEngine.kind(spec)
    val measured =
      if (kind == ExperimentKind.LIME_WATER) {
        buildList {
          p.trials.forEachIndexed { i, t ->
            val v = if (t.noChange) "0" else "${t.breaths}"
            val unit = if (t.noChange) "breaths (stayed clear)" else "breaths to milky"
            add(MeasuredValue("Trial ${i + 1} (${t.inputLabel})", v, unit))
          }
        }
      } else {
        val fit = LengthSweep.fit(p.trials)
        buildList {
          p.trials.forEachIndexed { i, t -> add(MeasuredValue("Trial ${i + 1}: string length", f(t.lengthM * 100, 0), "cm")); add(MeasuredValue("Trial ${i + 1}: swing time", f(t.periodS, 2), "s")) }
          if (fit != null) { add(MeasuredValue("g from the student's graph", f(fit.g, 2), "m/s^2")); add(MeasuredValue("error compared with 9.8", f(fit.errorPercent, 1), "%")) }
        }
      }
    val allowed = measured.map { it.value } + lessonNumbers(spec)
    // The student's own words decide what is looked up: adding the title only pulled in the lesson's main topic, so a
    // question about weight got three notes about string length. A matching misconception note goes first: it is the best answer to "isn't it..." questions.
    val snippets = runCatching { lessons.search(question, 10) }.getOrDefault(emptyList())
      .sortedByDescending { it.chunk.source.contains("misconception") }.take(3).map { LessonSnippet(it.chunk.source, it.chunk.text) }
    // Their measurements go in only when the question is about them (or for the automatic feedback); otherwise a 2B model answers about the data.
    val aboutData = task is AiTask.ExplainResult || ABOUT_DATA.containsMatchIn(question)
    val request = TutorRequest(spec.title, spec.subject.name.lowercase(), "analyze", if (aboutData) measured else emptyList(), snippets, question)
    return lines.generate(task, request, maxTokens, NumberGuard(spec, allowed), onPartial)
  }

  /** Numbers the lesson itself contains (so the tutor may repeat "9.8" or "1.10 s"). */
  private fun lessonNumbers(spec: ExperimentSpec): List<String> {
    val text = buildString {
      spec.concepts.forEach { append(it.simpleExplanation).append(' ').append(it.analogy).append(' ') }
      spec.formulas.forEach { append(it.display).append(' ').append(it.whenItApplies).append(' ') }
      spec.workedExamples.forEach { append(it.problem).append(' ').append(it.answer).append(' '); it.steps.forEach { s -> append(s).append(' ') } }
      spec.explore.forEach { append(it.idea).append(' ').append(it.more).append(' ').append(it.fact).append(' ') }
      spec.why?.let { append(it.bigIdea).append(' ').append(it.periodClose).append(' ').append(it.periodHigh).append(' ').append(it.periodLow) }
      spec.textbook?.paragraphs?.forEach { append(it).append(' ') }
      spec.predictions?.period?.let { append(it.explain).append(' ').append(f(it.expect.expect, 2)) }
      spec.predictions?.value?.let { append(it.explain).append(' ') }
    }
    return Regex("\\d+(?:\\.\\d+)?").findAll(text).map { it.value }.toList()
  }

  private companion object {
    const val MAX_LESSON_CHARS = 420
    val ABOUT_DATA = Regex("(?i)\\b(my|mine|our|measure\\w*|result\\w*|trial\\w*|graph\\w*|data|error|accura\\w*|g|breath\\w*|curve\\w*)\\b")
  }

  private fun f(v: Double, d: Int) = String.format(Locale.US, "%.${d}f", v)
}
