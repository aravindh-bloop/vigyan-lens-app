package `in`.synacle.vigyanlens.core.perf.api

/**
 * ADPF performance hint sessions (PERFORMANCE_RULES §13): a thread group tells the system how
 * long each unit of work took against a target, so the CPU governor can boost or save power.
 * Implemented by BRAIN; used for inference threads (BRAIN) and render threads (WORLD).
 */
interface PerformanceHints {
  /**
   * Starts a session for [threadIds] (Linux tids, e.g. `android.os.Process.myTid()` called on the
   * thread) aiming at [targetWorkNs] per unit of work. Null when the platform has no ADPF
   * (API < 31) or refuses the session; callers then just skip reporting.
   */
  fun createSession(name: String, threadIds: IntArray, targetWorkNs: Long): HintSession?
}

/** One ADPF session. Every call is cheap and allocation-free; close it when the work stops. */
interface HintSession : AutoCloseable {
  /** Reports how long the last unit of work actually took. */
  fun reportActualWork(durationNs: Long)

  fun updateTarget(targetWorkNs: Long)
}
