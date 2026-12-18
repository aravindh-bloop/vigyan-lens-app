package `in`.synacle.vigyanlens.core.testing

import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.DedicatedDispatcher
import `in`.synacle.vigyanlens.core.common.api.MonotonicClock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestDispatcher

/** Every dispatcher is the same test dispatcher, so tests control time with the scheduler. */
class TestAppDispatchers(private val dispatcher: TestDispatcher) : AppDispatchers {
  override val main: CoroutineDispatcher = dispatcher
  override val default: CoroutineDispatcher = dispatcher
  override val io: CoroutineDispatcher = dispatcher
  val dedicatedCreated = mutableListOf<String>()
  val dedicatedClosed = mutableListOf<String>()

  override fun dedicated(name: String): DedicatedDispatcher {
    dedicatedCreated += name
    return DedicatedDispatcher(name, dispatcher) { dedicatedClosed += name }
  }
}

/** Clock driven by the test scheduler's virtual time. */
class TestClock(private val scheduler: TestCoroutineScheduler) : MonotonicClock {
  override fun nowNanos(): Long = scheduler.currentTime * 1_000_000
}

/** Manually advanced clock for pure (non-coroutine) tests. */
class ManualClock(var nanos: Long = 0L) : MonotonicClock {
  override fun nowNanos(): Long = nanos

  fun advanceMs(ms: Long) {
    nanos += ms * 1_000_000
  }
}
