package `in`.synacle.vigyanlens.feature.lab.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import `in`.synacle.vigyanlens.core.designsystem.api.VigyanTheme
import `in`.synacle.vigyanlens.core.testing.FakeLabViewModel
import `in`.synacle.vigyanlens.core.testing.FakeSwing
import `in`.synacle.vigyanlens.domain.experiments.api.PhaseKind
import `in`.synacle.vigyanlens.feature.lab.impl.LabRoute

@Composable
private fun LabPhasePreview(phase: PhaseKind, swing: FakeSwing = FakeSwing.GOOD) {
  val fake = remember(phase, swing) { FakeLabViewModel(initialPhase = phase, swing = swing, aiDelayMs = 0L) }
  VigyanTheme {
    LabRoute(experimentId = "phys-pendulum", lab = fake)
  }
}

@Preview(name = "1 Hook", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PreviewHook() = LabPhasePreview(PhaseKind.HOOK)

@Preview(name = "2 Predict", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PreviewPredict() = LabPhasePreview(PhaseKind.PREDICT)

@Preview(name = "3 Setup", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PreviewSetup() = LabPhasePreview(PhaseKind.SETUP)

@Preview(name = "4 Measure (good)", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PreviewMeasureGood() = LabPhasePreview(PhaseKind.MEASURE, FakeSwing.GOOD)

@Preview(name = "4 Measure (too wide)", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PreviewMeasureTooWide() = LabPhasePreview(PhaseKind.MEASURE, FakeSwing.TOO_WIDE)

@Preview(name = "4 Measure (twisting)", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PreviewMeasureTwisting() = LabPhasePreview(PhaseKind.MEASURE, FakeSwing.TWISTING)

@Preview(name = "5 Visualize", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PreviewVisualize() = LabPhasePreview(PhaseKind.VISUALIZE)

@Preview(name = "6 Analyze", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PreviewAnalyze() = LabPhasePreview(PhaseKind.ANALYZE)

@Preview(name = "7 Compare", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PreviewCompare() = LabPhasePreview(PhaseKind.COMPARE)

@Preview(name = "8 Apply", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PreviewApply() = LabPhasePreview(PhaseKind.APPLY)

@Preview(name = "9 Quiz & Record", showBackground = true, widthDp = 412, heightDp = 915)
@Composable
private fun PreviewQuiz() = LabPhasePreview(PhaseKind.QUIZ_RECORD)
