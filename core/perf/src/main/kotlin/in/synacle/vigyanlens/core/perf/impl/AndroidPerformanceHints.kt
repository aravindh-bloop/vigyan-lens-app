package `in`.synacle.vigyanlens.core.perf.impl

import android.content.Context
import android.os.Build
import android.os.PerformanceHintManager
import android.util.Log
import androidx.annotation.RequiresApi
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.core.perf.api.HintSession
import `in`.synacle.vigyanlens.core.perf.api.PerformanceHints
import javax.inject.Inject
import javax.inject.Singleton

/** ADPF over `PerformanceHintManager` (API 31+); null sessions below that. */
@Singleton
internal class AndroidPerformanceHints @Inject constructor(@ApplicationContext private val context: Context) : PerformanceHints {
  override fun createSession(name: String, threadIds: IntArray, targetWorkNs: Long): HintSession? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    return create(name, threadIds, targetWorkNs)
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun create(name: String, threadIds: IntArray, targetWorkNs: Long): HintSession? {
    val manager = context.getSystemService(PerformanceHintManager::class.java) ?: return null
    val session = runCatching { manager.createHintSession(threadIds, targetWorkNs) }.getOrNull()
    if (session == null) {
      Log.i(TAG, "$name: ADPF session not available on this device")
      return null
    }
    Log.i(TAG, "$name: ADPF session for ${threadIds.size} thread(s), target ${targetWorkNs / 1_000_000} ms")
    return object : HintSession {
      override fun reportActualWork(durationNs: Long) {
        if (durationNs > 0) session.reportActualWorkDuration(durationNs)
      }

      override fun updateTarget(targetWorkNs: Long) {
        if (targetWorkNs > 0) session.updateTargetWorkDuration(targetWorkNs)
      }

      override fun close() = session.close()
    }
  }

  companion object {
    private const val TAG = "VL_ADPF"
  }
}
