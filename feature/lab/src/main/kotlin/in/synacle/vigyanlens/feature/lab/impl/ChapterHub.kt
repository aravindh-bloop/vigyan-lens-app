package `in`.synacle.vigyanlens.feature.lab.impl

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.core.designsystem.api.VlPill
import `in`.synacle.vigyanlens.core.designsystem.api.VlPrimaryButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlProgressBar
import `in`.synacle.vigyanlens.core.designsystem.api.VlShadow
import `in`.synacle.vigyanlens.core.designsystem.api.VlStroke
import `in`.synacle.vigyanlens.core.designsystem.api.vlHardShadow
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentKind
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyController
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyUiState
import `in`.synacle.vigyanlens.domain.experiments.api.LabStatus
import `in`.synacle.vigyanlens.domain.experiments.api.StageKind
import `in`.synacle.vigyanlens.domain.experiments.api.StageStatus
import `in`.synacle.vigyanlens.domain.experiments.api.StageUi
import `in`.synacle.vigyanlens.domain.experiments.journey.JourneyViewModel
import `in`.synacle.vigyanlens.platform.ar.api.HandsPort

/**
 * The chapter: a hub of 10 stages (Learn, Predict, Set up, Measure, See your prediction, Discover the law, Explore, Why?, Quiz,
 * Lab record) and one page per stage. All logic lives in [JourneyController]; this only draws its state.
 * [onOpenAr] opens the AR stage (the AR owner's screen); [debug] shows the "simulate a swing" button.
 */
@Composable
fun ChapterRoute(
  experimentId: String,
  onBack: () -> Unit,
  onOpenAr: (lengthM: Float, measuredS: Float, guessS: Float) -> Unit,
  modifier: Modifier = Modifier,
  debug: Boolean = false,
  onOpenLimeAr: (measuredBreaths: Float, guessBreaths: Float, noChange: Boolean) -> Unit = { _, _, _ -> },
  journey: JourneyController = hiltViewModel<JourneyViewModel>(),
  hands: HandsPort? = null,
) {
  LaunchedEffect(experimentId) { journey.open(experimentId) }
  val state by journey.state.collectAsStateWithLifecycle()
  ChapterScreen(state, journey, onBack, onOpenAr, debug, modifier, onOpenLimeAr, hands)
}

@Composable
fun ChapterScreen(
  state: JourneyUiState,
  journey: JourneyController,
  onBack: () -> Unit,
  onOpenAr: (lengthM: Float, measuredS: Float, guessS: Float) -> Unit,
  debug: Boolean,
  modifier: Modifier = Modifier,
  onOpenLimeAr: (measuredBreaths: Float, guessBreaths: Float, noChange: Boolean) -> Unit = { _, _, _ -> },
  hands: HandsPort? = null,
) {
  var page by rememberSaveable(state.experimentId) { mutableStateOf<StageKind?>(null) }
  var sessionRevision by rememberSaveable(state.experimentId) { mutableStateOf(0) }
  BackHandler(enabled = page != null) { page = null }
  Box(modifier.fillMaxSize().background(VlColors.Cream).safeDrawingPadding()) {
    Column(Modifier.fillMaxSize()) {
      if (state.status == LabStatus.READY) {
        ResetLabSessionButton(
          experimentId = state.experimentId,
          modifier = Modifier.align(Alignment.End).padding(horizontal = 16.dp),
          onReset = {
            page = null
            resetJourneySession(journey)
            sessionRevision++
          },
        )
      }
      // Dispose remembered apparatus, quiz selection and scroll state from the old session.
      key(state.experimentId, sessionRevision) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
          when {
      state.status == LabStatus.ERROR -> ErrorPage(state.error?.message ?: "Something went wrong.", onBack)
      state.status == LabStatus.LOADING -> Text("Loading...", Modifier.padding(24.dp), style = MaterialTheme.typography.titleMedium, color = VlColors.Muted)
      page == null -> Hub(state, onBack, open = { k -> journey.openStage(k); page = k }, onContinue = { state.current?.let { k -> journey.openStage(k); page = k } })
      else -> StagePage(page!!, state, journey, onClose = { page = null }, onOpenAr = onOpenAr, onOpenLimeAr = onOpenLimeAr, debug = debug, hands = hands)
          }
        }
      }
    }
  }
}

@Composable
private fun ErrorPage(message: String, onBack: () -> Unit) {
  Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    Text(message, style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
    VlPrimaryButton("Back", onBack)
  }
}

@Composable
private fun Hub(state: JourneyUiState, onBack: () -> Unit, open: (StageKind) -> Unit, onContinue: () -> Unit) {
  Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 8.dp, bottom = 120.dp)) {
      item {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          BackTile(onBack)
          Text(if (state.kind == ExperimentKind.LIME_WATER) "Chemistry" else "Physics", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
        }
      }
      item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          if (state.chapter.isNotBlank()) VlPill("CHAPTER · ${state.chapter.uppercase()}", containerColor = VlColors.Sun)
          Text(state.title, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
          Text(state.summary, style = MaterialTheme.typography.bodyLarge, color = VlColors.Muted)
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { state.chips.forEach { VlPill(it, containerColor = VlColors.Paper) } }
          VlProgressBar(progress = state.progress, modifier = Modifier.fillMaxWidth(), height = 16.dp)
        }
      }
      items(state.stages, key = { it.kind.name }) { StageRow(it, onClick = { open(it.kind) }) }
    }
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(VlColors.Cream).padding(16.dp)) {
      VlPrimaryButton(state.continueLabel, onContinue, Modifier.fillMaxWidth(), enabled = state.current != null || state.stages.any { it.status == StageStatus.DONE })
    }
  }
}

@Composable
internal fun BackTile(onClick: () -> Unit) {
  Box(
    Modifier.size(52.dp).vlHardShadow(offset = VlShadow.control, radius = 16.dp).clip(RoundedCornerShape(16.dp)).background(VlColors.Paper)
      .border(VlStroke.control, VlColors.Ink, RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) { Text("‹", style = MaterialTheme.typography.headlineMedium, color = VlColors.Ink) }
}

@Composable
private fun StageRow(s: StageUi, onClick: () -> Unit) {
  val locked = s.status == StageStatus.LOCKED
  val current = s.status == StageStatus.CURRENT
  val shape = RoundedCornerShape(22.dp)
  Row(
    Modifier.fillMaxWidth().alpha(if (locked) 0.55f else 1f)
      .then(if (current) Modifier.vlHardShadow(offset = VlShadow.card, radius = 22.dp) else Modifier)
      .clip(shape).background(if (current) VlColors.Paper else VlColors.Cream.copy(alpha = 0f))
      .then(if (current) Modifier.border(VlStroke.card, VlColors.Ink, shape) else Modifier)
      .clickable(enabled = !locked, role = Role.Button, onClick = onClick).padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      Modifier.size(52.dp).clip(CircleShape)
        .background(when (s.status) { StageStatus.DONE -> VlColors.Grass; StageStatus.CURRENT -> VlColors.Sun; else -> VlColors.Paper })
        .border(3.dp, if (locked) VlColors.Muted else VlColors.Ink, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        when (s.status) { StageStatus.DONE -> "✓"; StageStatus.LOCKED -> "${s.number}"; else -> "${s.number}" },
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = if (s.status == StageStatus.DONE) VlColors.White else if (locked) VlColors.Muted else VlColors.Ink,
      )
    }
    Column(Modifier.weight(1f)) {
      Text(s.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = if (locked) VlColors.Muted else VlColors.Ink)
      Text(s.subtitle, style = MaterialTheme.typography.bodyMedium, color = VlColors.Muted)
    }
    if (!locked) Text("›", style = MaterialTheme.typography.headlineMedium, color = VlColors.Ink)
  }
}

@Composable
internal fun StageScaffold(title: String, onClose: () -> Unit, bottom: @Composable (() -> Unit)? = null, content: @Composable () -> Unit) {
  Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(top = 8.dp, bottom = if (bottom != null) 110.dp else 32.dp)) {
      item {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          BackTile(onClose)
          Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink, modifier = Modifier.weight(1f))
        }
      }
      item { Column(verticalArrangement = Arrangement.spacedBy(14.dp)) { content() } }
    }
    if (bottom != null) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(VlColors.Cream).padding(16.dp)) { bottom() }
  }
}
