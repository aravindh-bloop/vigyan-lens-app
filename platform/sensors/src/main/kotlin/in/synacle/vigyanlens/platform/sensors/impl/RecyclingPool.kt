package `in`.synacle.vigyanlens.platform.sensors.impl

/**
 * Round-robin pool of preallocated objects handed through a channel of capacity [channelCapacity]
 * with DROP_OLDEST. With `channelCapacity + 2` slots, the slot being written is never one still
 * queued (at most [channelCapacity]) or the one the collector is processing, as long as the
 * collector finishes each item before [channelCapacity] newer ones arrive (> 1 s at 50 Hz with
 * the default 64). Zero allocation after construction.
 */
internal class RecyclingPool<T>(channelCapacity: Int, factory: () -> T) {
  private val items: List<T> = List(channelCapacity + 2) { factory() }
  private var next = 0

  val size: Int
    get() = items.size

  /** The next free item; called only from the single producer thread. */
  fun obtain(): T {
    val item = items[next]
    next = if (next + 1 == items.size) 0 else next + 1
    return item
  }
}
