package `in`.synacle.vigyanlens.ai.llm.impl

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** `onTrimMemory` levels as a flow, so the engine can unload under memory pressure. */
internal interface MemoryPressure {
  val trimLevels: SharedFlow<Int>
}

@Singleton
internal class AndroidMemoryPressure @Inject constructor(@ApplicationContext context: Context) : MemoryPressure {
  private val flow = MutableSharedFlow<Int>(extraBufferCapacity = 4)
  override val trimLevels: SharedFlow<Int> = flow

  init {
    context.registerComponentCallbacks(
      object : ComponentCallbacks2 {
        override fun onTrimMemory(level: Int) {
          flow.tryEmit(level)
        }

        override fun onConfigurationChanged(newConfig: Configuration) {}

        @Deprecated("Deprecated in Java")
        override fun onLowMemory() {
          flow.tryEmit(ComponentCallbacks2.TRIM_MEMORY_COMPLETE)
        }
      }
    )
  }
}
