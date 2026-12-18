package `in`.synacle.vigyanlens.debugtools

import `in`.synacle.vigyanlens.ai.llm.api.BenchPromptKind
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.synacle.vigyanlens.ai.llm.api.BenchModelResult
import `in`.synacle.vigyanlens.ai.llm.api.ModelInstallState
import java.util.Locale

/**
 * Debug-only LLM bench (developer tool, English only; not student-facing). Keeps the screen on
 * while it runs so the phone does not sleep in the middle of a measurement.
 */
@Composable
fun LlmBenchScreen(autoRunModels: List<String>? = null, autoRunKinds: Set<BenchPromptKind>? = null, vm: LlmBenchViewModel = hiltViewModel()) {
  val s by vm.state.collectAsStateWithLifecycle()
  val activity = LocalActivity.current
  DisposableEffect(s.running) {
    if (s.running) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
  }
  LaunchedEffect(Unit) {
    vm.onEvent(LlmBenchEvent.Refresh)
    if (!autoRunModels.isNullOrEmpty()) vm.onEvent(LlmBenchEvent.AutoRun(autoRunModels, autoRunKinds))
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item { Text("LLM Bench", style = MaterialTheme.typography.headlineSmall) }
    item {
      Text(
        "Download over Wi-Fi, or sideload: tools/models/sideload.sh <file>. Select models, then Run. " +
          "CSV goes to Android/data/<app>/files/bench/ and logcat tag VL_BENCH.",
        style = MaterialTheme.typography.bodySmall,
      )
    }
    items(s.models, key = { it.id }) { m ->
      val st = s.statuses[m.id]
      Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = m.id in s.selected, onCheckedChange = { vm.onEvent(LlmBenchEvent.Toggle(m.id)) }, enabled = !s.running)
            Column(Modifier.weight(1f)) {
              Text(m.displayName, style = MaterialTheme.typography.titleSmall)
              Text(
                "${mb(m.sizeBytes)} MB · ${if (m.supportsImage) "vision · " else ""}${statusText(st?.state, st?.receivedBytes ?: 0, m.sizeBytes, st?.sideloaded == true)}",
                style = MaterialTheme.typography.bodySmall,
              )
              st?.error?.let { Text(it.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
          }
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            when (st?.state) {
              ModelInstallState.READY -> TextButton(onClick = { vm.onEvent(LlmBenchEvent.Delete(m.id)) }) { Text("Delete") }
              ModelInstallState.DOWNLOADING, ModelInstallState.QUEUED, ModelInstallState.VERIFYING -> Unit
              else -> {
                TextButton(onClick = { vm.onEvent(LlmBenchEvent.Download(m.id, allowMobileData = false)) }) { Text("Download (Wi-Fi)") }
                TextButton(onClick = { vm.onEvent(LlmBenchEvent.Download(m.id, allowMobileData = true)) }) { Text("Any network") }
              }
            }
          }
        }
      }
    }
    item {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(
          onClick = { vm.onEvent(LlmBenchEvent.Run) },
          enabled = !s.running && s.selected.any { s.statuses[it]?.state == ModelInstallState.READY },
        ) { Text("Run bench") }
        OutlinedButton(onClick = { vm.onEvent(LlmBenchEvent.Stop) }, enabled = s.running) { Text("Stop") }
        OutlinedButton(onClick = { vm.onEvent(LlmBenchEvent.Refresh) }) { Text("Refresh") }
      }
    }
    if (s.progress.isNotEmpty()) item { Text(s.progress, style = MaterialTheme.typography.bodyMedium) }
    s.message?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
    s.csvPath?.let { item { Text("CSV: $it", style = MaterialTheme.typography.bodySmall) } }
    items(s.results, key = { "r-" + it.modelId }) { ResultCard(it) }
  }
}

@Composable
private fun ResultCard(r: BenchModelResult) {
  var open by remember { mutableStateOf(false) }
  Card(Modifier.fillMaxWidth()) {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(r.modelId, style = MaterialTheme.typography.titleSmall)
      if (r.error != null) {
        Text("error: ${r.error}", color = MaterialTheme.colorScheme.error)
        return@Column
      }
      val tutor = r.prompts.filter { it.jsonValid == null && it.outputTokens > 0 }
      fun avg(f: (Double) -> Double, xs: List<Double>) = if (xs.isEmpty()) 0.0 else f(xs.average())
      val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
      Text("backend ${r.backend}  load ${r.loadMs} ms  warm-up ${r.warmupMs} ms  peak PSS ${r.peakPssMb} MB", style = mono)
      Text(
        "tutor avg TTFT ${avg({ it }, tutor.map { it.timeToFirstTokenMs.toDouble() }).toInt()} ms  decode ${"%.1f".format(Locale.US, avg({ it }, tutor.map { it.decodeTokensPerSecond }))} tok/s",
        style = mono,
      )
      Text("thermal ${r.thermalBefore} → ${r.thermalAfter}  JSON valid ${r.jsonValidityRate?.let { "%.0f%%".format(Locale.US, it * 100) } ?: "n/a"}", style = mono)
      TextButton(onClick = { open = !open }) { Text(if (open) "Hide answers" else "Show answers") }
      if (open) {
        r.prompts.forEach { p ->
          Text(
            "${p.promptId} · TTFT ${p.timeToFirstTokenMs} ms · ${"%.1f".format(Locale.US, p.decodeTokensPerSecond)} tok/s · ${p.totalMs} ms" +
              (p.jsonValid?.let { " · JSON ${if (it) "valid" else "INVALID"}" } ?: ""),
            style = MaterialTheme.typography.labelMedium,
          )
          Text(p.answer, style = MaterialTheme.typography.bodySmall)
        }
      }
    }
  }
}

private fun mb(b: Long) = b / (1024 * 1024)

private fun statusText(state: ModelInstallState?, received: Long, total: Long, sideloaded: Boolean): String =
  when (state) {
    ModelInstallState.READY -> if (sideloaded) "ready (sideloaded)" else "ready"
    ModelInstallState.DOWNLOADING -> "downloading ${if (total > 0) received * 100 / total else 0}%"
    ModelInstallState.QUEUED -> "queued (waiting for network)"
    ModelInstallState.PAUSED -> "paused at ${mb(received)} MB (tap download to resume)"
    ModelInstallState.VERIFYING -> "verifying SHA-256…"
    ModelInstallState.FAILED -> "failed"
    else -> "not downloaded"
  }
