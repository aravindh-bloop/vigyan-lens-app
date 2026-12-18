package `in`.synacle.vigyanlens.feature.heroes.debug

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.synacle.vigyanlens.ai.llm.api.LlmLoadState
import `in`.synacle.vigyanlens.domain.experiments.api.LabController
import `in`.synacle.vigyanlens.domain.experiments.api.LabStatus
import `in`.synacle.vigyanlens.domain.experiments.api.PhaseKind
import `in`.synacle.vigyanlens.domain.experiments.lab.LabViewModel

/**
 * Debug-only lab screen (developer tool, English only, not student UI). It uses exactly the API a
 * real screen uses ([LabController] / [LabUiState]) and draws every field as plain text, plus a
 * small diagnostics header. The WORLD/UI side builds the real lab screens on the same API.
 */
@Composable
fun DebugLabScreen(
  experimentId: String,
  demo: Boolean,
  auto: LabAutoplayOptions? = null,
  lab: LabController = hiltViewModel<LabViewModel>(),
  info: DebugInfoViewModel = hiltViewModel(),
) {
  LaunchedEffect(experimentId, demo) {
    lab.start(experimentId, demo)
    if (auto != null) LabAutoplay(lab, auto).run()
  }
  val activity = LocalActivity.current
  DisposableEffect(Unit) {
    activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
  }
  val st by lab.state.collectAsStateWithLifecycle()
  val scene by lab.scene.collectAsStateWithLifecycle()
  val decision by info.lastDecision.collectAsStateWithLifecycle()
  val engine by info.engineState.collectAsStateWithLifecycle()
  val profile by info.profile.collectAsStateWithLifecycle()
  var showHud by remember { mutableStateOf(auto != null) }
  var length by remember { mutableStateOf("") }
  var question by remember { mutableStateOf("") }
  val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)

  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("Debug lab: $experimentId${if (demo) "  [DEMO signal]" else ""}", style = MaterialTheme.typography.titleMedium)
    st.error?.let { e ->
      Text(e.message, color = Color(0xFFB00020))
      OutlinedButton(onClick = { if (st.status == LabStatus.ERROR) lab.restart() else lab.dismissError() }) { Text(if (st.status == LabStatus.ERROR) "Try again" else "OK") }
    }
    Text(
      "device ${profile.tier} ${"%.1f".format(profile.ramGb)} GB, llm ${profile.chosenLlmId ?: "none"} | engine " +
        when (val e = engine) {
          is LlmLoadState.Loaded -> "loaded ${e.model.id} ${e.backend} (${e.loadMs} ms)"
          is LlmLoadState.Loading -> "loading ${e.model.id}"
          is LlmLoadState.Failed -> "failed: ${e.error.message}"
          LlmLoadState.Unloaded -> "unloaded"
        },
      style = mono,
    )
    // Debug HUD toggle (PERFORMANCE_RULES §16): off by default, so nothing is polled until it is switched on.
    OutlinedButton(onClick = { showHud = !showHud }) { Text(if (showHud) "HUD: on" else "HUD: off") }
    if (showHud) {
      val hud by remember(info) { info.hudSnapshots() }.collectAsStateWithLifecycle(null)
      Text(
        hud?.let { "pss ${it.pssMb} MB | free ${it.availMemMb} MB | batt ${it.batteryTempC ?: "?"} °C | thermal ${it.thermalStatus} headroom ${it.thermalHeadroom ?: "n/a"} | tier ${it.tier}" } ?: "HUD: waiting for the first reading",
        style = mono,
      )
    }
    HorizontalDivider()
    if (st.status == LabStatus.LOADING) Text("loading…")
    Text("${st.phaseLabel}  (${st.phaseIndex + 1}/${st.phaseCount})", fontWeight = FontWeight.Bold)
    Text(st.tutorLine.ifEmpty { if (st.askedQuestion != null && !st.aiStreaming) "(I can't answer that right now.)" else "" } + if (st.aiStreaming) " …" else "")
    Text("source: ${st.aiSource ?: "pre-written"}${st.askedQuestion?.let { " | asked: $it" } ?: ""}", style = mono)
    st.steps.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodySmall) }

    st.choices.forEachIndexed { i, c ->
      if (st.selectedChoice == i) Button(onClick = { lab.answerPrediction(i) }, Modifier.fillMaxWidth()) { Text(c) }
      else OutlinedButton(onClick = { lab.answerPrediction(i) }, Modifier.fillMaxWidth()) { Text(c) }
    }
    st.predictionCorrect?.let { Text("prediction correct: $it (right choice ${st.correctChoice})", style = mono) }
    st.inputs.forEach { f ->
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(length, { length = it }, label = { Text("${f.label} (${f.unit})${f.value?.let { v -> " = $v" } ?: ""}") }, singleLine = true, enabled = st.inputsEditable, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        Button(onClick = { length.toDoubleOrNull()?.let { lab.setLength(it) } }, enabled = st.inputsEditable) { Text("Set") }
      }
    }
    if (st.showGraph) {
      val live by lab.live.collectAsStateWithLifecycle()
      val g = live.graph
      Text("graph: " + (g?.let { sparkline(it.values) } ?: "…") + live.values.firstOrNull()?.let { "  now ${"%.1f".format(it.value)}${it.unit}" }.orEmpty(), style = mono)
    }
    st.checks.forEach { c ->
      Text("${if (c.passed) "✓" else "✗"} ${c.label}: ${c.detail}${if (!c.passed && c.fix.isNotEmpty()) "\n   → ${c.fix}" else ""}", style = mono, color = if (c.passed) Color(0xFF2E7D32) else Color(0xFFB00020))
    }
    if (st.results.isNotEmpty()) {
      Text("results${if (st.resultTrusted == false) " (not fully trusted)" else ""}:\n" + st.results.joinToString("\n") { "  ${it.label}: ${it.value} ${it.unit}" }, style = mono)
      st.resultNotes.forEach { Text("note: $it", style = mono) }
    }
    st.quiz?.let { quiz ->
      quiz.questions.forEach { q ->
        Text("Q${q.index + 1}. ${q.question}", fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          q.options.forEachIndexed { oi, o ->
            if (q.chosen == oi) Button(onClick = { lab.answerQuiz(q.index, oi) }) { Text(o + if (q.correct == oi) " ✓" else "") }
            else OutlinedButton(onClick = { lab.answerQuiz(q.index, oi) }) { Text(o) }
          }
        }
        q.explain?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
      }
      Text("score: ${quiz.score} / ${quiz.questions.size}", style = mono)
    }
    st.labRecordPath?.let { Text("lab record: $it", style = mono) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(onClick = { lab.back() }, enabled = st.canGoBack) { Text("Back") }
      OutlinedButton(onClick = { lab.retry() }, enabled = st.canRetry) { Text("Retry") }
      Button(onClick = { if (st.isLastPhase) lab.finish() else lab.next() }, enabled = st.nextEnabled) { Text(if (st.isLastPhase) "Finish" else "Next") }
    }
    st.nextBlockedReason?.let { Text("Next is off: $it", style = mono) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(question, { question = it }, label = { Text("Ask the tutor") }, singleLine = true, modifier = Modifier.weight(1f))
      Button(onClick = { lab.ask(question); question = "" }) { Text("Ask") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(onClick = { lab.toggleMute() }) { Text(if (st.speechMuted) "Unmute" else "Mute") }
      OutlinedButton(onClick = { lab.skipSpeech() }) { Text("Skip speech") }
      OutlinedButton(onClick = { lab.restart() }) { Text("Restart") }
    }
    HorizontalDivider()
    Text("router: ${decision?.let { "${it.task::class.simpleName} -> ${it.target} ${it.fallbacks} | ${it.reason}" } ?: "-"}", style = mono)
    Text("SceneState:\n" + scene.asMap().entries.sortedBy { it.key }.joinToString("\n") { (k, v) -> "  $k = $v" }, style = mono)
  }
}

/** A text sparkline of the last 40 values, for a quick look at the swing. */
private fun sparkline(v: FloatArray): String {
  if (v.isEmpty()) return "…"
  val tail = v.takeLast(40)
  val lo = tail.min(); val hi = tail.max()
  val bars = "▁▂▃▄▅▆▇█"
  return tail.joinToString("") { x -> bars[if (hi - lo < 1e-3f) 3 else ((x - lo) / (hi - lo) * 7).toInt().coerceIn(0, 7)].toString() }
}
