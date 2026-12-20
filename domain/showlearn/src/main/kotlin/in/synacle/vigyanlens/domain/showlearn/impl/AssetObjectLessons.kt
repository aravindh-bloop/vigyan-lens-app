package `in`.synacle.vigyanlens.domain.showlearn.impl

import android.util.Log
import `in`.synacle.vigyanlens.domain.showlearn.api.ObjectLesson
import `in`.synacle.vigyanlens.domain.showlearn.api.ObjectLessons
import javax.inject.Inject
import javax.inject.Singleton

/** The packs in content/showlearn, parsed once. A pack that fails to parse is skipped and logged, never half-loaded. */
@Singleton
internal class AssetObjectLessons @Inject constructor(private val content: ShowLearnContent) : ObjectLessons {
  private val lessons by lazy {
    content.packs().mapNotNull { json -> runCatching { ObjectLessonParsing.lesson(json) }.onFailure { Log.w("VL_ShowLearn", "pack skipped: ${it.message}") }.getOrNull() }
  }

  override fun all(): List<ObjectLesson> = lessons

  override fun find(label: String?): ObjectLesson? = label?.let { l -> lessons.firstOrNull { AliasMatch.matches(l, it.aliases) } }
}
