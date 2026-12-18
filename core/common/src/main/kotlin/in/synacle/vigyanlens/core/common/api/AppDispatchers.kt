package `in`.synacle.vigyanlens.core.common.api

import kotlinx.coroutines.CoroutineDispatcher

/**
 * The dispatchers every module uses (PERFORMANCE_RULES.md §4). Injected so tests can swap in a
 * test dispatcher. Never use `Dispatchers.*` directly in impl code.
 */
interface AppDispatchers {
  /** UI only. */
  val main: CoroutineDispatcher

  /** CPU work: signal processing, JSON parsing, maths. */
  val default: CoroutineDispatcher

  /** Disk and network. */
  val io: CoroutineDispatcher

  /**
   * A dedicated single-thread dispatcher, one per ML model (models are not thread-safe). The
   * caller owns it and must [DedicatedDispatcher.close] it when the model is unloaded.
   */
  fun dedicated(name: String): DedicatedDispatcher
}

/** A single-thread dispatcher plus the means to shut its thread down. */
class DedicatedDispatcher(val name: String, val dispatcher: CoroutineDispatcher, private val onClose: () -> Unit) :
  AutoCloseable {
  override fun close() = onClose()
}

/** Monotonic time source, injectable so timing code is testable with virtual time. */
interface MonotonicClock {
  fun nowNanos(): Long

  fun nowMillis(): Long = nowNanos() / 1_000_000
}
