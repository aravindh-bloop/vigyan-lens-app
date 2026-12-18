package `in`.synacle.vigyanlens.ai.rag.impl

import android.content.Context
import android.os.SystemClock
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.ai.rag.api.LessonHit
import `in`.synacle.vigyanlens.ai.rag.api.LessonIndex
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * BM25 over the content shipped as assets (`experiments/`, `showlearn/`). Built lazily on the
 * first search (on Default; the content is small) and kept in memory.
 */
@Singleton
internal class Bm25LessonIndex internal constructor(private val dispatchers: AppDispatchers, private val loadFiles: () -> List<Pair<String, String>>) : LessonIndex {
  @Inject
  constructor(@ApplicationContext context: Context, dispatchers: AppDispatchers) : this(dispatchers, {
    listOf("experiments", "showlearn").flatMap { dir ->
      context.assets.list(dir).orEmpty().filter { it.endsWith(".json") }.map { f -> dir to context.assets.open("$dir/$f").bufferedReader().use { it.readText() } }
    }
  })

  private val lock = Mutex()
  private var bm25: Bm25? = null

  override suspend fun search(query: String, k: Int): List<LessonHit> = withContext(dispatchers.default) { index().search(query, k) }

  private suspend fun index(): Bm25 =
    lock.withLock {
      bm25
        ?: run {
          val t0 = SystemClock.elapsedRealtime()
          val chunks = loadFiles().flatMap { (dir, text) -> runCatching { if (dir == "showlearn") ContentChunker.pack(text) else ContentChunker.experiment(text) }.getOrDefault(emptyList()) }
          Bm25(chunks).also {
            bm25 = it
            Log.i(TAG, "built index: ${it.size} chunks in ${SystemClock.elapsedRealtime() - t0} ms")
          }
        }
    }

  companion object {
    private const val TAG = "VL_RAG"
  }
}
