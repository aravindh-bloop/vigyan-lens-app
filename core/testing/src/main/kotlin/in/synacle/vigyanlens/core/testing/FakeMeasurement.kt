package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.domain.experiments.api.GateStatus
import `in`.synacle.vigyanlens.domain.experiments.api.GraphSpec
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementInput
import `in`.synacle.vigyanlens.domain.experiments.api.Measurement
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementResult
import `in`.synacle.vigyanlens.domain.experiments.api.PhaseKind
import `in`.synacle.vigyanlens.domain.experiments.api.Reading
import `in`.synacle.vigyanlens.domain.experiments.api.SceneState
import `in`.synacle.vigyanlens.domain.experiments.api.StudentAction
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * A [Measurement] with scripted results, for runtime tests and UI work without sensors. Each
 * [start] begins a trial; [resultAfterTrial] gives the result after n trials (null = not enough data).
 */
class FakeMeasurement(
  override val id: String = "FakeMeasurement",
  var resultAfterTrial: (trials: Int) -> MeasurementResult? = { null },
  var correctChoices: Map<String, Int> = emptyMap(),
  var outcomes: Map<PhaseKind, String> = emptyMap(),
  override val inputs: List<MeasurementInput> = emptyList(),
  override val graph: GraphSpec? = null,
) : Measurement {
  override val readings = MutableSharedFlow<Reading>(extraBufferCapacity = 64)
  override val gates = MutableStateFlow<List<GateStatus>>(emptyList())
  override val scene = MutableStateFlow(SceneState.EMPTY)

  var trials = 0
    private set
  var running = false
    private set
  val actions = mutableListOf<StudentAction>()
  val startParams = mutableListOf<Map<String, Double>>()

  override suspend fun start(params: Map<String, Double>): Outcome<Unit> {
    trials++
    running = true
    startParams += params
    return Outcome.Unit
  }

  override fun stop() {
    running = false
  }

  override fun onAction(action: StudentAction) {
    actions += action
  }

  override fun result(): MeasurementResult? = resultAfterTrial(trials)

  override fun correctChoice(predictionId: String): Int? = correctChoices[predictionId]

  override fun outcome(phase: PhaseKind): String? = outcomes[phase]

  override fun reset() {
    trials = 0
  }
}
