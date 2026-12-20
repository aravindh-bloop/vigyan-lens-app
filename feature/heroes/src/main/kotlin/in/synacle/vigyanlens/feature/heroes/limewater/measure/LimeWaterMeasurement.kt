package `in`.synacle.vigyanlens.feature.heroes.limewater.measure

import `in`.synacle.vigyanlens.core.common.api.Outcome
import `in`.synacle.vigyanlens.domain.experiments.api.GateStatus
import `in`.synacle.vigyanlens.domain.experiments.api.Measurement
import `in`.synacle.vigyanlens.domain.experiments.api.MeasurementResult
import `in`.synacle.vigyanlens.domain.experiments.api.Reading
import `in`.synacle.vigyanlens.domain.experiments.api.SceneState
import `in`.synacle.vigyanlens.domain.experiments.chemistry.MilkAnalyzer
import `in`.synacle.vigyanlens.domain.experiments.chemistry.MilkFlag
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * [Measurement] wrapper for the 9-phase runtime when opening `chem-limewater`.
 * The full 3-trial disappearing-cross workflow runs through [JourneyController] and [MilkMeasurePage].
 */
internal class LimeWaterMeasurement : Measurement {
  override val id: String = "LimeWaterMeasurement"
  private val analyzer = MilkAnalyzer()
  private val _gates = MutableStateFlow<List<GateStatus>>(emptyList())
  override val gates: StateFlow<List<GateStatus>> = _gates.asStateFlow()
  private val _readings = MutableStateFlow(Reading(0L, mapOf("clarityPct" to 100.0, "breaths" to 0.0)))
  override val readings: Flow<Reading> = _readings.asStateFlow()
  private val _scene = MutableStateFlow(SceneState.EMPTY)
  override val scene: StateFlow<SceneState> = _scene.asStateFlow()

  override suspend fun start(params: Map<String, Double>): Outcome<Unit> {
    analyzer.reset()
    _gates.value = listOf(
      GateStatus("cross", false, "Place black cross card behind glass", "Cross", "Move box over the cross and tap I see the cross", blocking = false),
      GateStatus("lighting", true, "Steady light", "Light", "Add steady light away from glare", blocking = false),
    )
    return Outcome.Ok(Unit)
  }

  override fun stop() {
    analyzer.reset()
  }

  override fun reset() {
    analyzer.reset()
    _gates.value = emptyList()
    _readings.value = Reading(0L, mapOf("clarityPct" to 100.0, "breaths" to 0.0))
  }

  override fun result(): MeasurementResult {
    val noChange = MilkFlag.NO_CHANGE in analyzer.flags
    return MeasurementResult(
      values = mapOf(
        "breathsCount" to analyzer.breaths.toDouble(),
        "milkyAfter" to analyzer.breaths.toDouble(),
        "clarityPct" to analyzer.clarityPct.toDouble(),
      ),
      units = mapOf("breathsCount" to "breaths", "milkyAfter" to "breaths", "clarityPct" to "%"),
      trusted = analyzer.baselineContrast > 0f,
      notes = if (noChange) listOf("NO_CHANGE") else emptyList(),
    )
  }
}
