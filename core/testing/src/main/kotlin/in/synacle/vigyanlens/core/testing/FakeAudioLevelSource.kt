package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.platform.sensors.api.AudioLevelSample
import `in`.synacle.vigyanlens.platform.sensors.api.AudioLevelSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Scripted [AudioLevelSource] fake for unit tests and previews. Never opens a real microphone. */
class FakeAudioLevelSource(
  var permission: Boolean = true,
  var script: List<AudioLevelSample> = emptyList(),
  var stepDelayMs: Long = 0L,
) : AudioLevelSource {
  var activeStreams = 0
    private set

  override fun hasPermission(): Boolean = permission

  override fun levels(): Flow<AudioLevelSample> = flow {
    if (!permission) return@flow
    activeStreams++
    try {
      for (s in script) {
        if (stepDelayMs > 0L) delay(stepDelayMs)
        emit(s)
      }
    } finally {
      activeStreams--
    }
  }
}
