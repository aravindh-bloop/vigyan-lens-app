package `in`.synacle.vigyanlens.feature.home.impl

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import `in`.synacle.vigyanlens.core.designsystem.api.VigyanTheme
import `in`.synacle.vigyanlens.core.perf.api.QualityTier
import `in`.synacle.vigyanlens.feature.home.api.HomeSubject

@Composable
private fun HomeLookPreview(yaw: Float, focus: HomeSubject) {
  VigyanTheme {
    HomeScreenContent(
      tier = QualityTier.HIGH,
      ui = HomeUiState(focused = focus),
      look = FakeLookController(initialYaw = yaw),
      onSubjectSelected = {},
      onToggleMotion = {},
      onOpenPicker = {},
      onClosePicker = {},
      onFocused = {},
      onNavigate = {},
    )
  }
}

@Preview(name = "Physics", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun HomePreviewPhysics() = HomeLookPreview(0.54f, HomeSubject.PHYSICS)

@Preview(name = "Chemistry", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun HomePreviewChemistry() = HomeLookPreview(0.27f, HomeSubject.CHEMISTRY)

@Preview(name = "Biology", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun HomePreviewBiology() = HomeLookPreview(0f, HomeSubject.BIOLOGY)

@Preview(name = "Maths", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun HomePreviewMaths() = HomeLookPreview(-0.27f, HomeSubject.MATHS)

@Preview(name = "Show and Learn", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun HomePreviewShowLearn() = HomeLookPreview(-0.54f, HomeSubject.SHOW_LEARN)
