package `in`.synacle.vigyanlens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.synacle.vigyanlens.ai.llm.api.LlmModel
import `in`.synacle.vigyanlens.ai.llm.api.LlmModels
import `in`.synacle.vigyanlens.ai.llm.api.ModelInstallState
import `in`.synacle.vigyanlens.ai.llm.api.ModelManager
import `in`.synacle.vigyanlens.ai.llm.api.ModelStatus
import `in`.synacle.vigyanlens.ai.router.api.AiSettings
import `in`.synacle.vigyanlens.core.common.api.DeviceProfileProvider
import `in`.synacle.vigyanlens.core.common.api.Outcome
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch

/** What the "Offline AI tutor" screen shows. */
data class AiTutorUi(
  val modelName: String = "",
  val sizeText: String = "",
  val state: ModelInstallState = ModelInstallState.NOT_DOWNLOADED,
  val percent: Int = 0,
  val receivedText: String = "",
  val speedText: String = "",
  val sideloaded: Boolean = false,
  val allowMobileData: Boolean = false,
  val message: String? = null,
  /** False when the phone's tier picked no on-device model (the tutor then uses the lesson text). */
  val supported: Boolean = true,
  /** Online answers first (default); off = always use the phone's own model. */
  val preferOnline: Boolean = true,
)

/**
 * The one place a student (or a reviewer) gets the offline AI tutor: shows the model this phone's tier uses, downloads it (Wi-Fi only unless
 * they allow mobile data; resumable; size and SHA-256 checked by the model manager), and removes it again. Nothing is downloaded without a tap.
 */
@HiltViewModel
class AiTutorViewModel
@Inject
constructor(private val models: ModelManager, device: DeviceProfileProvider, private val settings: AiSettings) : ViewModel() {
  private val mobile = MutableStateFlow(false)
  private val note = MutableStateFlow<String?>(null)
  private val profile = device.profile
  private val model: LlmModel? get() = LlmModels.ALL.firstOrNull { it.id == profile.value.chosenLlmId }

  val ui: StateFlow<AiTutorUi> =
    combine(models.statuses, mobile, note, profile, settings.useCloudForBetterAnswers) { statuses, m, n, _, online -> build(statuses[model?.id], m, n).copy(preferOnline = online) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), build(null, false, null))

  init { viewModelScope.launch { device.refresh(); models.refresh() } }

  private fun build(s: ModelStatus?, mobileData: Boolean, message: String?): AiTutorUi {
    val m = model ?: return AiTutorUi(supported = false, message = message)
    val total = if (s != null && s.totalBytes > 0) s.totalBytes else m.sizeBytes
    val pct = if (s?.state == ModelInstallState.READY) 100 else if (total > 0 && s != null) (s.receivedBytes * 100 / total).toInt().coerceIn(0, 100) else 0
    return AiTutorUi(
      modelName = m.displayName,
      sizeText = mb(m.sizeBytes),
      state = s?.state ?: ModelInstallState.NOT_DOWNLOADED,
      percent = pct,
      receivedText = s?.let { "${mb(it.receivedBytes)} of ${mb(total)}" }.orEmpty(),
      speedText = s?.takeIf { it.state == ModelInstallState.DOWNLOADING && it.bytesPerSecond > 0 }?.let { "${mb(it.bytesPerSecond)}/s" }.orEmpty(),
      sideloaded = s?.sideloaded == true,
      allowMobileData = mobileData,
      message = message ?: s?.error?.let { "The download stopped: ${it.javaClass.simpleName.lowercase()}. Tap to try again." },
    )
  }

  fun setPreferOnline(on: Boolean) { viewModelScope.launch { settings.setUseCloudForBetterAnswers(on) } }

  fun setAllowMobileData(on: Boolean) { mobile.value = on }

  fun download() {
    val m = model ?: return
    note.value = null
    viewModelScope.launch {
      val r = models.download(m.id, mobile.value)
      if (r is Outcome.Err) note.value = "I could not start the download. Check your storage and your connection, then try again."
    }
  }

  fun cancel() { model?.let { models.cancel(it.id) } }

  fun delete() { model?.let { m -> viewModelScope.launch { models.delete(m.id) } } }

  private fun mb(bytes: Long): String = if (bytes >= 1_000_000_000) "%.2f GB".format(bytes / 1e9) else "%.0f MB".format(bytes / 1e6)
}
