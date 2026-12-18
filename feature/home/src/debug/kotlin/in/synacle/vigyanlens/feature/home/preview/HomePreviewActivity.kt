package `in`.synacle.vigyanlens.feature.home.preview

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import `in`.synacle.vigyanlens.core.designsystem.api.VigyanTheme
import `in`.synacle.vigyanlens.core.perf.api.QualityTier
import `in`.synacle.vigyanlens.feature.home.api.HomeSubject
import `in`.synacle.vigyanlens.feature.home.impl.FakeLookController
import `in`.synacle.vigyanlens.feature.home.impl.HomeScreenContent
import `in`.synacle.vigyanlens.feature.home.impl.HomeUiState

/**
 * Debug-only harness for looking around without a sensor. Launch from adb:
 * `adb shell am start -n in.synacle.vigyanlens.debug/in.synacle.vigyanlens.feature.home.preview.HomePreviewActivity --ef yaw -1`
 * yaw is -1 (Physics) .. 1 (Show and Learn); drag gestures also pan the workshop.
 */
class HomePreviewActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val yaw = (intent?.getFloatExtra(EXTRA_YAW, 0f) ?: 0f).coerceIn(-1f, 1f)
    setContent {
      VigyanTheme {
        var ui by remember { mutableStateOf(HomeUiState()) }
        val look = remember(yaw) { FakeLookController(initialYaw = yaw) }
        HomeScreenContent(
          tier = QualityTier.HIGH,
          ui = ui,
          look = look,
          onSubjectSelected = { subject -> ui = ui.copy(focused = subject) },
          onToggleMotion = {},
          onOpenPicker = { ui = ui.copy(showSubjectPicker = true) },
          onClosePicker = { ui = ui.copy(showSubjectPicker = false) },
          onFocused = { subject -> if (ui.focused != subject) ui = ui.copy(focused = subject) },
          onNavigate = { delta ->
            val subjects = HomeSubject.entries
            val current = ui.focused ?: HomeSubject.BIOLOGY
            val next = subjects[(subjects.indexOf(current) + delta + subjects.size) % subjects.size]
            ui = ui.copy(focused = next)
            look.setLook(next.yawDeg / 70f)
          },
        )
      }
    }
  }

  companion object {
    const val EXTRA_YAW = "yaw"
  }
}
