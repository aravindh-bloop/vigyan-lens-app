package `in`.synacle.vigyanlens.debugtools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.synacle.vigyanlens.ai.llm.api.BenchEvent
import `in`.synacle.vigyanlens.ai.llm.api.BenchModelResult
import `in`.synacle.vigyanlens.ai.llm.api.BenchPromptKind
import `in`.synacle.vigyanlens.ai.llm.api.LlmBench
import `in`.synacle.vigyanlens.ai.llm.api.LlmModel
import `in`.synacle.vigyanlens.ai.llm.api.ModelManager
import `in`.synacle.vigyanlens.ai.llm.api.ModelStatus
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LlmBenchUiState(
  val models: List<LlmModel> = emptyList(),
  val statuses: Map<String, ModelStatus> = emptyMap(),
  val selected: Set<String> = emptySet(),
  val running: Boolean = false,
  val progress: String = "",
  val results: List<BenchModelResult> = emptyList(),
  val csvPath: String? = null,
  val message: String? = null,
)

sealed interface LlmBenchEvent {
  data class Toggle(val modelId: String) : LlmBenchEvent

  data class Download(val modelId: String, val allowMobileData: Boolean) : LlmBenchEvent

  data class Delete(val modelId: String) : LlmBenchEvent

  data object Refresh : LlmBenchEvent

  data object Run : LlmBenchEvent

  data object Stop : LlmBenchEvent

  /** Select [modelIds] and run once they are READY (debug launch extra). */
  data class AutoRun(val modelIds: List<String>, val kinds: Set<BenchPromptKind>? = null) : LlmBenchEvent
}

/** Debug-only LLM bench (Phase 1.1). Not reachable in release builds. */
@HiltViewModel
class LlmBenchViewModel @Inject constructor(private val models: ModelManager, private val bench: LlmBench) : ViewModel() {
  private val local = MutableStateFlow(LlmBenchUiState(models = models.catalog))
  private var job: Job? = null

  val state: StateFlow<LlmBenchUiState> =
    combine(local, models.statuses) { l, s -> l.copy(statuses = s) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

  fun onEvent(e: LlmBenchEvent) {
    when (e) {
      is LlmBenchEvent.Toggle ->
        local.update { it.copy(selected = if (e.modelId in it.selected) it.selected - e.modelId else it.selected + e.modelId) }
      is LlmBenchEvent.Download ->
        viewModelScope.launch {
          val r = models.download(e.modelId, e.allowMobileData)
          local.update { it.copy(message = r.errorOrNull()?.message) }
        }
      is LlmBenchEvent.Delete -> viewModelScope.launch { models.delete(e.modelId) }
      LlmBenchEvent.Refresh -> viewModelScope.launch { models.refresh() }
      LlmBenchEvent.Run -> run()
      is LlmBenchEvent.AutoRun ->
        viewModelScope.launch {
          models.refresh()
          local.update { it.copy(selected = e.modelIds.toSet()) }
          run(e.kinds ?: BenchPromptKind.entries.toSet())
        }
      LlmBenchEvent.Stop -> {
        job?.cancel()
        local.update { it.copy(running = false, progress = "stopped") }
      }
    }
  }

  private fun run(kinds: Set<BenchPromptKind> = BenchPromptKind.entries.toSet()) {
    if (job?.isActive == true) return
    val ids = models.catalog.map { it.id }.filter { it in local.value.selected }
    local.update { it.copy(running = true, results = emptyList(), csvPath = null, progress = "starting") }
    job =
      viewModelScope.launch {
        bench.run(ids, emptyList(), kinds).collect { ev ->
          when (ev) {
            is BenchEvent.Progress -> local.update { it.copy(progress = "${ev.modelId}: ${ev.message}") }
            is BenchEvent.ModelDone -> local.update { it.copy(results = it.results + ev.result) }
            is BenchEvent.Finished -> local.update { it.copy(running = false, progress = "done", csvPath = ev.csvPath) }
          }
        }
      }
  }
}
