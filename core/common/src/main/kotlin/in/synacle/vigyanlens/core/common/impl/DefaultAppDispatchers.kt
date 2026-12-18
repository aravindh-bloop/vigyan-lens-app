package `in`.synacle.vigyanlens.core.common.impl

import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.DedicatedDispatcher
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher

@Singleton
internal class DefaultAppDispatchers @Inject constructor() : AppDispatchers {
  override val main: CoroutineDispatcher = Dispatchers.Main
  override val default: CoroutineDispatcher = Dispatchers.Default
  override val io: CoroutineDispatcher = Dispatchers.IO

  override fun dedicated(name: String): DedicatedDispatcher {
    val executor = Executors.newSingleThreadExecutor { r -> Thread(r, "vl-$name").apply { isDaemon = true } }
    return DedicatedDispatcher(name, executor.asCoroutineDispatcher()) { executor.shutdown() }
  }
}

internal class SystemMonotonicClock @Inject constructor() : MonotonicClock {
  override fun nowNanos(): Long = System.nanoTime()
}
