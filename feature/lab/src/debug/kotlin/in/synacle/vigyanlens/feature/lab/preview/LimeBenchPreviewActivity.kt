package `in`.synacle.vigyanlens.feature.lab.preview

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import `in`.synacle.vigyanlens.core.designsystem.api.VigyanTheme
import `in`.synacle.vigyanlens.core.designsystem.api.VlPrimaryButton
import `in`.synacle.vigyanlens.feature.lab.impl.LimeBenchState
import `in`.synacle.vigyanlens.feature.lab.impl.LimeWorkbench

/** Debug-only touch harness: no camera, mic, persisted progress or fabricated saved trials. */
class LimeBenchPreviewActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContent {
      VigyanTheme {
        var bench by remember { mutableStateOf(LimeBenchState()) }
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("Touch harness · apparatus only")
          LimeWorkbench(bench, 100f, 0, false, false, {}, { bench = bench.pour(it) }, {}, { bench = bench.prepareNext() }, true)
          Text("Fill: ${(bench.fill * 100).toInt()} · ${bench.step}")
          VlPrimaryButton("Fresh apparatus", { bench = LimeBenchState() })
        }
      }
    }
  }
}