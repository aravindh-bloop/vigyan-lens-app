package `in`.synacle.vigyanlens.ar

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.synacle.vigyanlens.domain.experiments.chemistry.BreathCounter
import `in`.synacle.vigyanlens.platform.sensors.api.AudioLevelSource
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Bridges the app's Hilt-provided [AudioLevelSource] and pure [BreathCounter] into a simple
 * `Flow<Int>` of breath counts for [in.synacle.vigyanlens.platform.ar.ui.LimeArScreen].
 * Keeps `platform/ar` decoupled from `platform/sensors`. No raw audio is saved or sent.
 */
@HiltViewModel
class LimeBreathBridge @Inject constructor(private val audioLevels: AudioLevelSource) : ViewModel() {
  fun breathEvents(): Flow<Int> = flow {
    if (!audioLevels.hasPermission()) return@flow
    val counter = BreathCounter()
    audioLevels.levels()
      .filter { counter.process(it) }
      .map { counter.count }
      .collect { emit(it) }
  }
}
