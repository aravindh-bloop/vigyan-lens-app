package `in`.synacle.vigyanlens.domain.showlearn.impl

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.ai.cloud.api.CloudAi
import `in`.synacle.vigyanlens.ai.cloud.api.CloudException
import `in`.synacle.vigyanlens.ai.cloud.api.CloudPartial
import `in`.synacle.vigyanlens.ai.cloud.api.CloudRequest
import `in`.synacle.vigyanlens.ai.cloud.api.ShowLearnStage
import `in`.synacle.vigyanlens.ai.router.api.AiRouter
import `in`.synacle.vigyanlens.ai.router.api.AiTask
import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.core.common.api.AppDispatchers
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.common.api.JsonSchemaLite
import `in`.synacle.vigyanlens.domain.showlearn.api.LessonModel
import `in`.synacle.vigyanlens.domain.showlearn.api.LessonSource
import `in`.synacle.vigyanlens.domain.showlearn.api.ShowLearnService
import `in`.synacle.vigyanlens.domain.showlearn.api.ShowLearnState
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch

/** Where packs and schemas come from (assets in the app, files in tests). */
internal interface ShowLearnContent {
  /** Pack JSON texts (the content/showlearn folder). */
  fun packs(): List<String>

  fun schema(name: String): String
}

internal class AssetShowLearnContent @Inject constructor(@ApplicationContext private val context: Context) : ShowLearnContent {
  override fun packs(): List<String> =
    (context.assets.list("showlearn") ?: emptyArray()).filter { it.endsWith(".json") }.mapNotNull { f ->
      runCatching { context.assets.open("showlearn/$f").bufferedReader().use { it.readText() } }.getOrNull()
    }

  override fun schema(name: String): String = context.assets.open("schemas/$name.schema.json").bufferedReader().use { it.readText() }
}

/**
 * Order of attempts: (1) pack by alias match with the classifier hint (offline, instant); (2) the router's
 * decision for [AiTask.ObjectParts]: CLOUD = the `/vision/showlearn` endpoint, `parts` first (shown at once),
 * then `details` for the quiz; DEVICE is skipped here (the on-device vision model belongs to ai/vision);
 * (3) otherwise [ShowLearnState.NeedsInternet]. Every reply is checked against the shared schemas.
 */
@Singleton
internal class DefaultShowLearnService
@Inject
constructor(
  private val router: AiRouter,
  private val cloud: CloudAi,
  private val content: ShowLearnContent,
  dispatchers: AppDispatchers,
) : ShowLearnService {
  private val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
  private val _state = MutableStateFlow<ShowLearnState>(ShowLearnState.Idle)
  override val state: StateFlow<ShowLearnState> = _state
  private var job: Job? = null

  private val partsSchema by lazy { JsonSchemaLite(content.schema("showlearn-parts")) }
  private val detailsSchema by lazy { JsonSchemaLite(content.schema("showlearn-details")) }

  override fun identify(photo: Bitmap, objectHint: String?) {
    job?.cancel()
    _state.value = ShowLearnState.Working("Looking at your photo...")
    job = scope.launch { _state.value = run(photo, objectHint) }
  }

  override fun reset() {
    job?.cancel()
    _state.value = ShowLearnState.Idle
  }

  private suspend fun run(photo: Bitmap, hint: String?): ShowLearnState {
    packFor(hint)?.let { Log.i(TAG, "pack match for hint"); return ShowLearnState.Ready(it) }
    val decision = router.decide(AiTask.ObjectParts)
    if (Target.CLOUD !in listOf(decision.target) + decision.fallbacks) return ShowLearnState.NeedsInternet
    return try {
      val partsJson = fetch(CloudRequest.ShowLearn(photo, ShowLearnStage.PARTS, hint)) ?: return ShowLearnState.Failed("I could not read the answer. Please try again.")
      val (name, parts) = ShowLearnParsing.parts(partsJson, partsSchema).getOrElse {
        Log.w(TAG, it.message ?: "invalid parts")
        return ShowLearnState.Failed("I could not understand this photo. Try a clearer photo of one object.")
      }.first()
      val first = LessonModel(name, parts, emptyList(), LessonSource.CLOUD, complete = false)
      _state.value = ShowLearnState.Ready(first)
      // Second request fills the quiz; if it fails the parts stay usable.
      val quiz = fetch(CloudRequest.ShowLearn(photo, ShowLearnStage.DETAILS, name))?.let { ShowLearnParsing.details(it, detailsSchema).getOrNull() }.orEmpty()
      ShowLearnState.Ready(first.copy(quiz = quiz, complete = true))
    } catch (e: CancellationException) {
      throw e
    } catch (e: CloudException) {
      Log.w(TAG, "cloud failed: ${e.error}")
      if (e.error is AppError.Offline || e.error is AppError.Unavailable || e.error is AppError.Timeout) ShowLearnState.NeedsInternet
      else ShowLearnState.Failed("Something went wrong. Please try again.")
    }
  }

  /** The final JSON object of a request, or null if the stream ended without one. */
  private suspend fun fetch(req: CloudRequest): String? = cloud.stream(req).toList().filterIsInstance<CloudPartial.Json>().lastOrNull()?.json

  private val packs by lazy { content.packs().map { ShowLearnParsing.aliases(it) to it } }

  /** Pack whose alias equals the hint, or is contained in it (e.g. "ceiling fan, electric fan" -> "fan"). */
  private fun packFor(hint: String?): LessonModel? {
    val h = hint?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    val words = h.split(Regex("[^a-z]+")).toSet()
    return packs.firstOrNull { (aliases, _) -> aliases.any { a -> a == h || h.contains(a) || a in words } }?.let { runCatching { ShowLearnParsing.pack(it.second) }.getOrNull() }
  }

  private companion object {
    const val TAG = "VL_ShowLearn"
  }
}
