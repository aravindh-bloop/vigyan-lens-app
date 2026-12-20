package `in`.synacle.vigyanlens.feature.lab.impl

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import `in`.synacle.vigyanlens.core.designsystem.api.VlBanner
import `in`.synacle.vigyanlens.core.designsystem.api.VlCard
import `in`.synacle.vigyanlens.core.designsystem.api.VlChoiceRow
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.core.designsystem.api.VlIconButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlPill
import `in`.synacle.vigyanlens.core.designsystem.api.VlPrimaryButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlProgressBar
import `in`.synacle.vigyanlens.core.designsystem.api.VlSecondaryButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlShapes
import `in`.synacle.vigyanlens.core.designsystem.api.VlSpacing
import `in`.synacle.vigyanlens.core.designsystem.api.VlStroke
import `in`.synacle.vigyanlens.domain.experiments.api.AiSource
import `in`.synacle.vigyanlens.domain.experiments.api.CheckUi
import `in`.synacle.vigyanlens.domain.experiments.api.GraphWindow
import `in`.synacle.vigyanlens.domain.experiments.api.InputFieldUi
import `in`.synacle.vigyanlens.domain.experiments.api.LabController
import `in`.synacle.vigyanlens.domain.experiments.api.LabStatus
import `in`.synacle.vigyanlens.domain.experiments.api.LabUiState
import `in`.synacle.vigyanlens.domain.experiments.api.LiveUi
import `in`.synacle.vigyanlens.domain.experiments.api.QuizQuestionUi
import `in`.synacle.vigyanlens.domain.experiments.api.QuizUi
import `in`.synacle.vigyanlens.domain.experiments.api.ResultUi
import `in`.synacle.vigyanlens.domain.experiments.lab.LabViewModel
import `in`.synacle.vigyanlens.feature.lab.R
import kotlin.math.max

/** Thin route: collects the flows and forwards the actions. All drawing lives in [LabScreen]. */
@Composable
fun LabRoute(
  experimentId: String,
  modifier: Modifier = Modifier,
  lab: LabController = hiltViewModel<LabViewModel>(),
) {
  LaunchedEffect(experimentId) { lab.start(experimentId) }
  val state by lab.state.collectAsStateWithLifecycle()
  LabScreen(state = state, live = lab.live, lab = lab, modifier = modifier)
}

/**
 * The lab screen. Stateless: it draws [state], collects [live] only inside [GraphCard] so the whole
 * screen does not recompose at sensor rate, and calls back into [lab]. No experiment logic, no
 * number formatting and no invented numbers live here (docs/UI_CONTRACT.md).
 */
@Composable
fun LabScreen(
  state: LabUiState,
  live: StateFlow<LiveUi>,
  lab: LabController,
  modifier: Modifier = Modifier,
) {
  val activity = LocalActivity.current
  DisposableEffect(state.measuring) {
    val window = activity?.window
    if (state.measuring) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .background(VlColors.Cream)
      .statusBarsPadding()
      .navigationBarsPadding(),
  ) {
    when (state.status) {
      LabStatus.LOADING -> LoadingView(
        modifier = Modifier
          .fillMaxSize()
          .padding(VlSpacing.lg),
      )
      LabStatus.ERROR -> ErrorView(
        state = state,
        onRetry = lab::restart,
        modifier = Modifier
          .fillMaxSize()
          .padding(VlSpacing.lg),
      )
      LabStatus.READY -> ReadyView(state = state, live = live, lab = lab)
    }
  }
}

@Composable
private fun LoadingView(modifier: Modifier = Modifier) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    CircularProgressIndicator(color = VlColors.SkyDeep, strokeWidth = 4.dp)
    Spacer(Modifier.height(VlSpacing.md))
    Text(
      stringResource(R.string.lab_loading),
      style = MaterialTheme.typography.titleMedium,
      color = VlColors.Ink,
    )
  }
}

@Composable
private fun ErrorView(state: LabUiState, onRetry: () -> Unit, modifier: Modifier = Modifier) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.Center,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    VlBanner(
      text = state.error?.message.orEmpty(),
      modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(VlSpacing.lg))
    VlPrimaryButton(text = stringResource(R.string.lab_try_again), onClick = onRetry)
  }
}

@Composable
private fun ReadyView(
  state: LabUiState,
  live: StateFlow<LiveUi>,
  lab: LabController,
) {
  var sessionRevision by rememberSaveable(state.experimentId) { mutableStateOf(0) }
  key(state.experimentId, sessionRevision) {
  Column(Modifier.fillMaxSize()) {
    ResetLabSessionButton(
      experimentId = state.experimentId,
      modifier = Modifier.align(Alignment.End).padding(horizontal = VlSpacing.screen),
      onReset = { lab.skipSpeech(); lab.restart(); sessionRevision++ },
    )
    LabHeader(state = state, lab = lab)

    Column(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = VlSpacing.screen),
      verticalArrangement = Arrangement.spacedBy(VlSpacing.md),
    ) {
      if (!state.finished) {
        TutorBubble(state = state)

        state.error?.let { error ->
          VlBanner(
            text = error.message,
            icon = "!",
            trailing = {
              VlSecondaryButton(
                text = stringResource(if (error.retryable) R.string.lab_retry else R.string.lab_dismiss),
                onClick = { if (error.retryable) lab.retry() else lab.dismissError() },
                minHeight = VlSpacing.touch,
                textStyle = MaterialTheme.typography.labelMedium,
              )
            },
          )
        }

        if (state.steps.isNotEmpty()) StepList(steps = state.steps)
        if (state.choices.isNotEmpty()) ChoiceList(state = state, lab = lab)
        if (state.inputs.isNotEmpty()) InputList(state = state, lab = lab)
        if (state.showGraph) GraphCard(live = live, label = state.title)
        if (state.checks.isNotEmpty()) CheckList(checks = state.checks)
        if (state.results.isNotEmpty()) ResultList(state = state)
        state.quiz?.let { QuizCard(quiz = it, lab = lab) }
      } else {
        FinishedCard(state = state)
      }

      Spacer(Modifier.height(VlSpacing.md))
    }

    if (!state.finished) {
      BottomBar(state = state, lab = lab)
    }
  }
  }
}

@Composable
private fun LabHeader(state: LabUiState, lab: LabController) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = VlSpacing.screen, vertical = VlSpacing.md),
    verticalArrangement = Arrangement.spacedBy(VlSpacing.sm),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(VlSpacing.sm),
    ) {
      Column(Modifier.weight(1f)) {
        Text(state.title, style = MaterialTheme.typography.headlineMedium, color = VlColors.Ink, maxLines = 1)
        Text(state.summary, style = MaterialTheme.typography.bodyMedium, color = VlColors.Muted, maxLines = 2)
      }
      VlIconButton(
        label = stringResource(if (state.speechMuted) R.string.lab_voice_unmute else R.string.lab_voice_mute),
        onClick = lab::toggleMute,
        containerColor = if (state.speechMuted) VlColors.Cream else VlColors.Paper,
      ) {
        Text(if (state.speechMuted) "🔇" else "🔊", style = MaterialTheme.typography.titleLarge)
      }
    }
    val phaseText = stringResource(R.string.lab_phase, state.phaseLabel, state.phaseIndex + 1, state.phaseCount)
    VlPill(
      text = phaseText,
      containerColor = VlColors.Sun,
      textStyle = MaterialTheme.typography.labelMedium,
    )
    VlProgressBar(
      progress = if (state.phaseCount > 0) (state.phaseIndex + 1f) / state.phaseCount else 0f,
      modifier = Modifier.semantics { contentDescription = phaseText },
    )
  }
}

@Composable
private fun TutorBubble(state: LabUiState) {
  val noAnswer = state.askedQuestion != null && state.aiLine == "" && !state.aiStreaming
  val bubbleText = if (noAnswer) stringResource(R.string.lab_no_answer) else state.tutorLine

  Column(verticalArrangement = Arrangement.spacedBy(VlSpacing.sm)) {
    state.askedQuestion?.let { question ->
      Text(
        stringResource(R.string.lab_you_asked, question),
        style = MaterialTheme.typography.bodyMedium,
        color = VlColors.Muted,
      )
    }
    VlCard(modifier = Modifier.fillMaxWidth(), color = VlColors.Paper) {
      Column(Modifier.padding(VlSpacing.md)) {
        Crossfade(targetState = bubbleText, label = "tutor") { line ->
          Text(line, style = MaterialTheme.typography.bodyLarge, color = VlColors.Ink)
        }
        state.aiLine?.let { ai ->
          if (ai.isNotEmpty()) {
            Spacer(Modifier.height(VlSpacing.sm))
            Text(
              text = when (state.aiSource) {
                AiSource.CLOUD -> stringResource(R.string.lab_ai_cloud)
                AiSource.DEVICE -> stringResource(R.string.lab_ai_device)
                null -> ""
              },
              style = MaterialTheme.typography.labelMedium,
              color = VlColors.Muted,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StepList(steps: List<String>) {
  VlCard(modifier = Modifier.fillMaxWidth(), color = VlColors.Paper) {
    Column(Modifier.padding(VlSpacing.md), verticalArrangement = Arrangement.spacedBy(VlSpacing.sm)) {
      Text(stringResource(R.string.lab_steps), style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
      steps.forEachIndexed { index, step ->
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(VlSpacing.sm)) {
          VlPill(
            text = "${index + 1}",
            containerColor = VlColors.Sky,
            textStyle = MaterialTheme.typography.labelMedium,
          )
          Text(step, style = MaterialTheme.typography.bodyLarge, color = VlColors.Ink, modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun ChoiceList(state: LabUiState, lab: LabController) {
  val locked = state.correctChoice != null
  Column(verticalArrangement = Arrangement.spacedBy(VlSpacing.sm)) {
    state.choices.forEachIndexed { index, choice ->
      val selected = state.selectedChoice == index
      val isCorrect = state.correctChoice == index
      val isWrongPick = state.predictionCorrect == false && selected
      val container = when {
        isCorrect -> VlColors.Grass
        isWrongPick -> VlColors.Berry
        selected -> VlColors.Sun
        else -> VlColors.Paper
      }
      VlChoiceRow(
        title = choice,
        subtitle = "",
        color = container,
        onClick = { if (!locked) lab.answerPrediction(index) },
        modifier = Modifier.semantics {
          role = Role.Button
          contentDescription = choice
        },
      )
    }
  }
}

@Composable
private fun InputList(state: LabUiState, lab: LabController) {
  if (!state.inputsEditable) {
    VlCard(modifier = Modifier.fillMaxWidth(), color = VlColors.Paper) {
      Column(Modifier.padding(VlSpacing.md), verticalArrangement = Arrangement.spacedBy(VlSpacing.sm)) {
        state.inputs.forEach { input -> InputRow(input = input, editable = false, onCommit = lab::setLength) }
      }
    }
  } else {
    VlCard(modifier = Modifier.fillMaxWidth(), color = VlColors.Paper) {
      Column(Modifier.padding(VlSpacing.md), verticalArrangement = Arrangement.spacedBy(VlSpacing.md)) {
        state.inputs.forEach { input -> InputRow(input = input, editable = true, onCommit = lab::setLength) }
      }
    }
  }
}

@Composable
private fun InputRow(input: InputFieldUi, editable: Boolean, onCommit: (Double) -> Unit) {
  var text by remember(input.key) { mutableStateOf(input.value?.toString().orEmpty()) }
  LaunchedEffect(input.value) {
    val shown = input.value?.toString().orEmpty()
    if (shown != text && (text.toDoubleOrNull() ?: Double.NaN) != input.value) text = shown
  }

  val label = if (input.unit.isEmpty()) input.label else "${input.label} (${input.unit})"
  if (editable) {
    OutlinedTextField(
      value = text,
      onValueChange = { value ->
        text = value
        value.toDoubleOrNull()?.let(onCommit)
      },
      modifier = Modifier
        .fillMaxWidth()
        .semantics { contentDescription = label },
      label = { Text(label) },
      singleLine = true,
      enabled = editable,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      colors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = VlColors.SkyDeep,
        unfocusedBorderColor = VlColors.Ink,
        focusedLabelColor = VlColors.SkyDeep,
        unfocusedLabelColor = VlColors.Muted,
        cursorColor = VlColors.SkyDeep,
      ),
    )
  } else {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
      modifier = Modifier.fillMaxWidth(),
    ) {
      Text(label, style = MaterialTheme.typography.bodyLarge, color = VlColors.Ink)
      Text(
        input.value?.toString().orEmpty(),
        style = MaterialTheme.typography.titleMedium,
        color = VlColors.Ink,
      )
    }
  }
}

@Composable
private fun CheckList(checks: List<CheckUi>) {
  VlCard(modifier = Modifier.fillMaxWidth(), color = VlColors.Paper) {
    Column(Modifier.padding(VlSpacing.md), verticalArrangement = Arrangement.spacedBy(VlSpacing.sm)) {
      Text(stringResource(R.string.lab_checks), style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
      checks.forEach { check -> CheckRow(check = check) }
    }
  }
}

@Composable
private fun CheckRow(check: CheckUi) {
  val mark = if (check.passed) "✓" else "✗"
  val statusText = stringResource(if (check.passed) R.string.lab_check_passed else R.string.lab_check_failed)
  val borderColor = if (check.passed) VlColors.Grass else VlColors.Berry
  val bgColor = if (check.passed) VlColors.Paper else VlColors.Cream
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .background(bgColor, VlShapes.small)
      .border(if (check.passed) VlStroke.control else VlStroke.card, borderColor, VlShapes.small)
      .padding(VlSpacing.sm)
      .semantics(mergeDescendants = true) { contentDescription = "${check.label}: $statusText" },
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(VlSpacing.sm),
  ) {
    VlPill(
      text = mark,
      containerColor = if (check.passed) VlColors.Grass else VlColors.Berry,
      contentColor = VlColors.White,
      textStyle = MaterialTheme.typography.titleMedium,
    )
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = check.label,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = VlColors.Ink,
      )
      if (check.detail.isNotEmpty()) {
        Text(
          text = check.detail,
          style = MaterialTheme.typography.bodyMedium,
          color = if (check.passed) VlColors.Muted else VlColors.Ink,
        )
      }
      if (!check.passed && check.fix.isNotEmpty()) {
        Text(
          text = stringResource(R.string.lab_check_fix, check.fix),
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
          color = VlColors.Berry,
        )
      }
    }
  }
}

@Composable
private fun ResultList(state: LabUiState) {
  VlCard(modifier = Modifier.fillMaxWidth(), color = VlColors.Paper) {
    Column(Modifier.padding(VlSpacing.md), verticalArrangement = Arrangement.spacedBy(VlSpacing.sm)) {
      Text(stringResource(R.string.lab_results), style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
      state.results.forEachIndexed { index, result ->
        if (index > 0) HorizontalDivider(color = VlColors.Cream, thickness = 2.dp)
        ResultRow(result = result)
      }
      if (state.resultTrusted == false) {
        Spacer(Modifier.height(VlSpacing.xs))
        VlBanner(
          text = stringResource(R.string.lab_careful),
          icon = "!",
          color = VlColors.Sun,
        )
        state.resultNotes.filter { it.isNotEmpty() }.forEach { note ->
          Text(note, style = MaterialTheme.typography.bodyMedium, color = VlColors.Muted)
        }
      }
    }
  }
}

@Composable
private fun ResultRow(result: ResultUi) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      result.label,
      style = MaterialTheme.typography.bodyLarge,
      color = VlColors.Ink,
      modifier = Modifier
        .weight(1f)
        .padding(end = VlSpacing.sm),
    )
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(VlSpacing.xs)) {
      Text(result.value, style = MaterialTheme.typography.headlineMedium, color = VlColors.SkyDeep)
      if (result.unit.isNotEmpty()) {
        Text(result.unit, style = MaterialTheme.typography.labelMedium, color = VlColors.Muted, modifier = Modifier.padding(bottom = 4.dp))
      }
    }
  }
}

@Composable
private fun QuizCard(quiz: QuizUi, lab: LabController) {
  Column(verticalArrangement = Arrangement.spacedBy(VlSpacing.md)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(stringResource(R.string.lab_score, quiz.score, quiz.questions.size), style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
      Text(
        stringResource(R.string.lab_answered, quiz.answered, quiz.questions.size),
        style = MaterialTheme.typography.bodyMedium,
        color = VlColors.Muted,
      )
    }
    quiz.questions.forEach { question -> QuizQuestionCard(question = question, onAnswer = lab::answerQuiz) }
  }
}

@Composable
private fun QuizQuestionCard(question: QuizQuestionUi, onAnswer: (Int, Int) -> Unit) {
  val answered = question.chosen != null
  VlCard(modifier = Modifier.fillMaxWidth(), color = VlColors.Paper) {
    Column(Modifier.padding(VlSpacing.md), verticalArrangement = Arrangement.spacedBy(VlSpacing.sm)) {
      Text(question.question, style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
      question.options.forEachIndexed { index, option ->
        val isChosen = question.chosen == index
        val isCorrect = question.correct == index
        val container = when {
          answered && isCorrect -> VlColors.Grass
          answered && isChosen -> VlColors.Berry
          else -> VlColors.Cream
        }
        VlChoiceRow(
          title = option,
          subtitle = "",
          color = container,
          onClick = { if (!answered) onAnswer(question.index, index) },
        )
      }
      val explain = question.explain
      if (answered && explain != null) {
        Text(explain, style = MaterialTheme.typography.bodyMedium, color = VlColors.Muted)
      }
    }
  }
}

@Composable
private fun FinishedCard(state: LabUiState) {
  VlCard(modifier = Modifier.fillMaxWidth(), color = VlColors.Paper) {
    Column(Modifier.padding(VlSpacing.lg), verticalArrangement = Arrangement.spacedBy(VlSpacing.sm)) {
      VlPill(text = stringResource(R.string.lab_saved), containerColor = VlColors.Grass, contentColor = VlColors.White, textStyle = MaterialTheme.typography.titleMedium)
      Text(stringResource(R.string.lab_saved_detail), style = MaterialTheme.typography.bodyLarge, color = VlColors.Ink)
      state.labRecordPath?.let { path ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(VlSpacing.sm)) {
          Text(stringResource(R.string.lab_record_label), style = MaterialTheme.typography.labelMedium, color = VlColors.Muted)
          Text(path, style = MaterialTheme.typography.bodyMedium, color = VlColors.Ink, modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

/** [LiveValue] carries a raw [Double], so the screen presents it; result rows are never touched. */
private fun liveText(value: Double): String {
  val tenth = kotlin.math.round(value * 10.0) / 10.0
  return if (tenth % 1.0 == 0.0) tenth.toLong().toString() else tenth.toString()
}

/**
 * The graph. This is the only place [live] is collected, so the ~15 Hz updates recompose this
 * card and nothing else (docs/UI_CONTRACT.md rule 4).
 */
@Composable
private fun GraphCard(live: StateFlow<LiveUi>, label: String) {
  val liveState by live.collectAsStateWithLifecycle()
  val graph = liveState.graph
  val graphDescription = stringResource(R.string.lab_graph_desc, label)

  VlCard(modifier = Modifier.fillMaxWidth(), color = VlColors.Paper) {
    Column(Modifier.padding(VlSpacing.md), verticalArrangement = Arrangement.spacedBy(VlSpacing.sm)) {
      Text(stringResource(R.string.lab_graph), style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)

      liveState.values.forEach { value ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Bottom,
        ) {
          Text(value.label, style = MaterialTheme.typography.bodyLarge, color = VlColors.Ink)
          Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(VlSpacing.xs)) {
            Text(liveText(value.value), style = MaterialTheme.typography.titleMedium, color = VlColors.SkyDeep)
            if (value.unit.isNotEmpty()) {
              Text(value.unit, style = MaterialTheme.typography.labelMedium, color = VlColors.Muted, modifier = Modifier.padding(bottom = 2.dp))
            }
          }
        }
      }

      if (graph != null) {
        GraphCanvas(
          graph = graph,
          modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
            .semantics { contentDescription = graphDescription },
        )
      }
    }
  }
}

@Composable
private fun GraphCanvas(graph: GraphWindow, modifier: Modifier = Modifier) {
  val lineColor = VlColors.SkyDeep
  val gridColor = VlColors.Cream
  val axisColor = VlColors.Ink

  Canvas(modifier = modifier.background(VlColors.Sky.copy(alpha = 0.18f), VlShapes.small)) {
    val count = graph.values.size
    if (count < 2) return@Canvas

    val axisSpan = max(graph.axisMax - graph.axisMin, 1e-6f)
    val span = max(-graph.timesS.first(), graph.windowS)
    val step = if (span > 0f) size.width / span else 0f

    fun yFor(v: Float): Float {
      val t = ((v - graph.axisMin) / axisSpan).coerceIn(0f, 1f)
      return size.height - t * size.height
    }

    for (i in 0..3) {
      val y = size.height * i / 3f
      drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 2f)
    }

    val path = Path()
    var started = false
    for (i in 0 until count) {
      val x = (graph.timesS[i] + span) * step
      val y = yFor(graph.values[i])
      if (!started) {
        path.moveTo(x, y)
        started = true
      } else {
        path.lineTo(x, y)
      }
    }
    drawPath(path, lineColor, style = Stroke(width = 6f, cap = StrokeCap.Round))

    drawLine(axisColor, Offset(0f, yFor(graph.axisMin)), Offset(size.width, yFor(graph.axisMin)), strokeWidth = 3f)
    drawLine(
      axisColor,
      Offset(0f, yFor(graph.axisMax)),
      Offset(size.width, yFor(graph.axisMax)),
      strokeWidth = 2f,
    )
    drawCircle(lineColor, radius = 10f, center = Offset((graph.timesS.last() + span) * step, yFor(graph.values.last())))
  }
}

@Composable
private fun BottomBar(state: LabUiState, lab: LabController) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .background(VlColors.Cream)
      .padding(horizontal = VlSpacing.screen, vertical = VlSpacing.md),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(VlSpacing.sm),
  ) {
    val blockedReason = state.nextBlockedReason
    if (!state.nextEnabled && blockedReason != null) {
      Text(
        blockedReason,
        style = MaterialTheme.typography.bodyMedium,
        color = VlColors.Muted,
        modifier = Modifier.widthIn(max = 340.dp),
      )
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(VlSpacing.sm),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (state.canGoBack) {
        VlSecondaryButton(
          text = stringResource(R.string.lab_back),
          onClick = lab::back,
          modifier = Modifier.weight(1f),
          minHeight = VlSpacing.touch,
          textStyle = MaterialTheme.typography.labelMedium,
        )
      }
      if (state.canRetry) {
        VlSecondaryButton(
          text = stringResource(R.string.lab_retry),
          onClick = lab::retry,
          modifier = Modifier.weight(1f),
          minHeight = VlSpacing.touch,
          textStyle = MaterialTheme.typography.labelMedium,
        )
      }
      VlPrimaryButton(
        text = stringResource(if (state.isLastPhase) R.string.lab_finish else R.string.lab_next),
        onClick = { if (state.isLastPhase) lab.finish() else lab.next() },
        enabled = state.nextEnabled,
        modifier = Modifier
          .weight(1.4f)
          .heightIn(min = VlSpacing.button)
          .semantics { role = Role.Button },
        textStyle = MaterialTheme.typography.labelLarge,
      )
    }
  }
}