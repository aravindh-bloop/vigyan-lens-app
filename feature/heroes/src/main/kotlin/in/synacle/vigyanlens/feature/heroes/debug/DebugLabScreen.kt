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
import `in`.synacle.vigyanlens.domain.experiments.api.PhaseKind
import `in`.synacle.vigyanlens.domain.experiments.api.StudentAction

/**
 * Debug-only lab screen (developer tool, English only, not student UI): every runtime field as
 * plain text plus buttons for the student actions. The WORLD side builds the real lab UI.
 */
@Composable
fun DebugLabScreen(experimentId: String, demo: Boolean, autoplay: Boolean = false, vm: DebugLabViewModel = hiltViewModel()) {
  LaunchedEffect(experimentId, demo) {
    vm.start(experimentId, demo)
    if (autoplay) vm.autoplay()
  }
  val activity = LocalActivity.current
  DisposableEffect(Unit) {
    activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
  }
  val st by vm.state.collectAsStateWithLifecycle()
  val scene by vm.scene.collectAsStateWithLifecycle()
  val decision by vm.lastDecision.collectAsStateWithLifecycle()
  val engine by vm.engineState.collectAsStateWithLifecycle()
  val profile by vm.profile.collectAsStateWithLifecycle()
  val spec by vm.spec.collectAsStateWithLifecycle()
  val error by vm.error.collectAsStateWithLifecycle()
  var length by remember { mutableStateOf("") }
  var question by remember { mutableStateOf("") }
  val mono = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)

  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("Debug lab: $experimentId${if (demo) "  [DEMO signal]" else ""}", style = MaterialTheme.typography.titleMedium)
    error?.let { Text(it, color = Color(0xFFB00020)) }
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
    HorizontalDivider()
    Text("Phase ${st.phaseIndex + 1}/9: ${st.phase.name}", fontWeight = FontWeight.Bold)
    st.tutor?.let { t ->
      Text("[${t.source}${if (t.streaming) " …" else ""}] ${t.text.ifEmpty { "(no answer available offline)" }}")
    }
    spec?.phases?.getOrNull(st.phaseIndex)?.steps?.forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodySmall) }

    if (st.choices.isNotEmpty()) {
      st.choices.forEachIndexed { i, c ->
        val chosen = st.prediction == i
        if (chosen) Button(onClick = { vm.act(StudentAction.Predict(i)) }, Modifier.fillMaxWidth()) { Text(c) }
        else OutlinedButton(onClick = { vm.act(StudentAction.Predict(i)) }, Modifier.fillMaxWidth()) { Text(c) }
      }
    }
    if (st.phase == PhaseKind.SETUP || st.phase == PhaseKind.MEASURE || st.phase == PhaseKind.APPLY) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(length, { length = it }, label = { Text("String length (m)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        Button(onClick = { length.toDoubleOrNull()?.let { vm.act(StudentAction.SetInput("length", it)) } }) { Text("Set") }
      }
      Text("inputs: ${st.inputs}", style = mono)
    }
    st.latestReading?.let { r -> Text("reading: " + r.values.entries.joinToString { (k, v) -> "$k=${"%.3f".format(v)}" }, style = mono) }
    if (st.gates.isNotEmpty()) st.gates.forEach { g -> Text("${if (g.passed) "✓" else "✗"} ${g.id}: ${g.detail}", style = mono, color = if (g.passed) Color(0xFF2E7D32) else Color(0xFFB00020)) }
    st.result?.let { r ->
      Text("result (trusted=${r.trusted}) " + r.values.entries.joinToString { (k, v) -> "$k=${"%.4f".format(v)}" } + if (r.notes.isNotEmpty()) " notes=${r.notes}" else "", style = mono)
    }
    st.predictionCorrect?.let { Text("prediction correct: $it", style = mono) }

    if (st.phase == PhaseKind.QUIZ_RECORD) {
      spec?.quiz?.forEachIndexed { qi, q ->
        Text("Q${qi + 1}. ${q.q}", fontWeight = FontWeight.Medium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          q.options.forEachIndexed { oi, o ->
            if (st.quizAnswers[qi] == oi) Button(onClick = { vm.act(StudentAction.AnswerQuiz(qi, oi)) }) { Text(o) }
            else OutlinedButton(onClick = { vm.act(StudentAction.AnswerQuiz(qi, oi)) }) { Text(o) }
          }
        }
      }
      Text("score: ${st.quizScore ?: 0} / ${spec?.quiz?.size ?: 0}", style = mono)
      st.labRecordPath?.let { Text("lab record: $it", style = mono) }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(onClick = { vm.act(StudentAction.Back) }) { Text("Back") }
      OutlinedButton(onClick = { vm.act(StudentAction.Retry) }) { Text("Retry") }
      Button(onClick = { vm.act(StudentAction.Next) }, enabled = !st.finished) { Text(if (st.phase == PhaseKind.QUIZ_RECORD) "Finish" else "Next") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedTextField(question, { question = it }, label = { Text("Ask the tutor") }, singleLine = true, modifier = Modifier.weight(1f))
      Button(onClick = { vm.act(StudentAction.Ask(question)); question = "" }) { Text("Ask") }
    }
    HorizontalDivider()
    Text("router: ${decision?.let { "${it.task::class.simpleName} -> ${it.target} ${it.fallbacks} | ${it.reason}" } ?: "-"}", style = mono)
    Text("SceneState (FakeArScene):\n" + scene.asMap().entries.sortedBy { it.key }.joinToString("\n") { (k, v) -> "  $k = $v" }, style = mono)
  }
}
