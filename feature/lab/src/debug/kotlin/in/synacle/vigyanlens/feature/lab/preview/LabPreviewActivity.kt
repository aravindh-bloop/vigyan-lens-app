package `in`.synacle.vigyanlens.feature.lab.preview

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import `in`.synacle.vigyanlens.core.designsystem.api.VigyanTheme
import `in`.synacle.vigyanlens.core.testing.FakeLabViewModel
import `in`.synacle.vigyanlens.core.testing.FakeSwing
import `in`.synacle.vigyanlens.domain.experiments.api.LabController
import `in`.synacle.vigyanlens.domain.experiments.api.PhaseKind
import `in`.synacle.vigyanlens.feature.lab.impl.LabRoute

/**
 * Debug-only harness for opening the lab screen straight at a phase without sensors (UI_CONTRACT
 * "one screenshot per phase"). Launch from adb:
 * `adb shell am start -n in.synacle.vigyanlens.debug/in.synacle.vigyanlens.feature.lab.preview.LabPreviewActivity --ei phase 5`
 * `phase` is the PhaseKind ordinal (0 = HOOK .. 8 = QUIZ_RECORD), `swing` the FakeSwing ordinal
 * (0 = GOOD, 1 = TOO_WIDE, 2 = TWISTING), `aiDelayMs` when the personalised line swaps in.
 */
class LabPreviewActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    val phase = (intent?.getIntExtra(EXTRA_PHASE, 0) ?: 0).coerceIn(0, PhaseKind.entries.size - 1)
    val swing = (intent?.getIntExtra(EXTRA_SWING, 0) ?: 0).coerceIn(0, FakeSwing.entries.size - 1)
    val aiDelayMs = intent?.getLongExtra(EXTRA_AI_DELAY_MS, DEFAULT_AI_DELAY_MS) ?: DEFAULT_AI_DELAY_MS
    setContent {
      VigyanTheme {
        val lab: LabController = viewModel {
          FakeLabViewModel(
            initialPhase = PhaseKind.entries[phase],
            swing = FakeSwing.entries[swing],
            aiDelayMs = aiDelayMs,
          )
        }
        LabRoute(experimentId = "phys-pendulum", lab = lab)
      }
    }
  }

  companion object {
    const val EXTRA_PHASE = "phase"
    const val EXTRA_SWING = "swing"
    const val EXTRA_AI_DELAY_MS = "aiDelayMs"
    private const val DEFAULT_AI_DELAY_MS = 3_000L
  }
}