package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.ai.llm.api.GenerationStats
import `in`.synacle.vigyanlens.ai.llm.api.LlmBackend
import `in`.synacle.vigyanlens.ai.llm.api.LlmLoadState
import `in`.synacle.vigyanlens.ai.llm.api.LlmModel
import `in`.synacle.vigyanlens.ai.llm.api.TutorEngine
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.Outcome
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow

/**
 * Streams canned text word by word ([chunkDelayMs] apart, virtual time in tests). Honors the
 * single-flight rule: a new [generate] or [cancel] stops the running one. Records every prompt.
 */
class FakeTutorEngine(
  var reply: String = "The pendulum swings back and forth because gravity pulls it down.",
  var chunkDelayMs: Long = 20,
  var failLoad: Boolean = false,
) : TutorEngine {
  private val _state = MutableStateFlow<LlmLoadState>(LlmLoadState.Unloaded)
  override val state: StateFlow<LlmLoadState> = _state
  override val isLoaded: Boolean
    get() = _state.value is LlmLoadState.Loaded

  private val _lastStats = MutableStateFlow<GenerationStats?>(null)
  override val lastStats: StateFlow<GenerationStats?> = _lastStats

  val prompts = mutableListOf<String>()
  val maxTokensSeen = mutableListOf<Int>()
  var loadCount = 0
  var unloadCount = 0
  private var generation = 0

  override suspend fun load(model: LlmModel): Outcome<Unit> {
    if (failLoad) {
      _state.value = LlmLoadState.Failed(model, AppError.Unavailable("fake load failure"))
      return Outcome.Err(AppError.Unavailable("fake load failure"))
    }
    loadCount++
    _state.value = LlmLoadState.Loaded(model, LlmBackend.CPU, loadMs = 0)
    return Outcome.Unit
  }

  override suspend fun unload() {
    unloadCount++
    _state.value = LlmLoadState.Unloaded
  }

  override fun generate(prompt: String, maxTokens: Int): Flow<String> = flow {
    val myGeneration = ++generation
    val cap = maxTokens.coerceIn(1, TutorEngine.MAX_TOKENS_CAP)
    prompts += prompt
    maxTokensSeen += cap
    val words = reply.split(" ").take(cap)
    var sent = 0
    for ((i, word) in words.withIndex()) {
      delay(chunkDelayMs)
      if (myGeneration != generation) break
      emit(if (i == 0) word else " $word")
      sent++
    }
    _lastStats.value =
      GenerationStats(prompt.length, sent, chunkDelayMs, chunkDelayMs * sent, 1000.0 / chunkDelayMs, sent < words.size)
  }

  override fun cancel() {
    generation++
  }
}
