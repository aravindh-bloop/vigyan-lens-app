package `in`.synacle.vigyanlens.feature.home.impl

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import `in`.synacle.vigyanlens.core.perf.api.QualityTier
import `in`.synacle.vigyanlens.core.perf.api.QualityTierSource
import `in`.synacle.vigyanlens.feature.home.api.HomeSubject
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class HomeUiState(
  val focused: HomeSubject? = HomeSubject.PHYSICS,
  val showSubjectPicker: Boolean = false,
  val motionEnabled: Boolean = true,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
  qualityTierSource: QualityTierSource,
) : ViewModel() {
  val qualityTier: StateFlow<QualityTier> = qualityTierSource.tier

  private val _ui = MutableStateFlow(HomeUiState())
  val ui: StateFlow<HomeUiState> = _ui.asStateFlow()

  fun onFocused(subject: HomeSubject?) {
    _ui.update { if (it.focused == subject) it else it.copy(focused = subject) }
  }

  fun openPicker() {
    _ui.update { it.copy(showSubjectPicker = true) }
  }

  fun closePicker() {
    _ui.update { it.copy(showSubjectPicker = false) }
  }

  fun setMotionEnabled(enabled: Boolean) {
    _ui.update { it.copy(motionEnabled = enabled) }
  }
}
