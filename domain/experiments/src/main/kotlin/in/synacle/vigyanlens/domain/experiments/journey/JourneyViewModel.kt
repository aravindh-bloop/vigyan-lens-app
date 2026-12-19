package `in`.synacle.vigyanlens.domain.experiments.journey

import android.content.Context
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentSpec
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyController
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyUiState
import `in`.synacle.vigyanlens.domain.experiments.api.LabError
import `in`.synacle.vigyanlens.domain.experiments.api.LabStatus
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidation
import `in`.synacle.vigyanlens.domain.experiments.api.SpecValidator
import `in`.synacle.vigyanlens.domain.experiments.api.StageKind
import `in`.synacle.vigyanlens.domain.experiments.lab.AssetSpecSource
import `in`.synacle.vigyanlens.domain.experiments.lab.SpecSource
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json

/** Where a chapter's progress is kept between visits (the student's guesses, trials and ticks). */
internal interface JourneyStore {
  fun load(experimentId: String): JourneyProgress?

  fun save(experimentId: String, progress: JourneyProgress)
}

internal class PrefsJourneyStore(context: Context) : JourneyStore {
  private val prefs = context.getSharedPreferences("journey", Context.MODE_PRIVATE)
  private val json = Json { ignoreUnknownKeys = true }

  override fun load(experimentId: String): JourneyProgress? =
    prefs.getString(experimentId, null)?.let { runCatching { json.decodeFromString(JourneyProgress.serializer(), it) }.getOrNull() }

  override fun save(experimentId: String, progress: JourneyProgress) {
    prefs.edit().putString(experimentId, json.encodeToString(JourneyProgress.serializer(), progress)).apply()
  }
}

/** The chapter hub for the UI: [JourneyController] over the pure [JourneyEngine]. Get it with `hiltViewModel()`. */
@HiltViewModel
class JourneyViewModel
internal constructor(
  private val specs: SpecSource,
  private val validator: SpecValidator,
  private val store: JourneyStore,
  private val today: () -> LocalDate,
) : ViewModel(), JourneyController {
  @Inject
  internal constructor(@ApplicationContext context: Context, validator: SpecValidator) : this(AssetSpecSource(context), validator, PrefsJourneyStore(context), { LocalDate.now() })

  private val _state = MutableStateFlow(JourneyUiState())
  override val state: StateFlow<JourneyUiState> = _state
  private var spec: ExperimentSpec? = null
  private var progress = JourneyProgress()

  override fun open(experimentId: String) {
    if (spec?.id == experimentId) return
    val raw = specs.load(experimentId)
    val v = raw?.let { validator.validate(it) }
    val loaded = (v as? SpecValidation.Valid)?.spec
    if (loaded == null) {
      _state.value = JourneyUiState(status = LabStatus.ERROR, experimentId = experimentId, error = LabError(if (raw == null) "This chapter is not on the phone." else "This chapter file is not valid.", retryable = false))
      return
    }
    if (loaded.journey.size != StageKind.entries.size) {
      _state.value = JourneyUiState(status = LabStatus.ERROR, experimentId = experimentId, error = LabError("This chapter has no lesson journey yet.", retryable = false))
      return
    }
    spec = loaded
    progress = store.load(experimentId) ?: JourneyProgress()
    publish()
  }

  override fun openStage(kind: StageKind) = update { JourneyEngine.open(it, progress, kind) }

  override fun completeStage(kind: StageKind) = update { JourneyEngine.complete(it, progress, kind) }

  override fun answerDirection(choice: Int) = update { s -> if (choice in 0 until (s.predictions?.direction?.choices?.size ?: 0)) progress.copy(direction = choice) else progress }

  override fun guessPeriod(seconds: Double) = update { JourneyEngine.withGuess(it, progress, seconds) }

  override fun submitTrial(lengthM: Double, periodS: Double, swings: Int, uncertaintyS: Double) = update { JourneyEngine.withTrial(it, progress, Trial(lengthM, periodS, swings, uncertaintyS)) }

  override fun startAgain() = update { JourneyProgress() }

  private fun update(next: (ExperimentSpec) -> JourneyProgress) {
    val s = spec ?: return
    val n = next(s)
    if (n == progress) return
    progress = n
    store.save(s.id, n)
    publish()
  }

  private fun publish() {
    _state.value = JourneyEngine.state(spec ?: return, progress, today())
  }
}
