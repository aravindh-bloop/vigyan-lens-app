package `in`.synacle.vigyanlens.feature.lab.impl

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.synacle.vigyanlens.core.designsystem.api.VlBanner
import `in`.synacle.vigyanlens.core.designsystem.api.VlCard
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.core.designsystem.api.VlPill
import `in`.synacle.vigyanlens.core.designsystem.api.VlPrimaryButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlSecondaryButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlShadow
import `in`.synacle.vigyanlens.core.designsystem.api.VlStroke
import `in`.synacle.vigyanlens.core.designsystem.api.vlHardShadow
import `in`.synacle.vigyanlens.domain.experiments.api.AiSource
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentKind
import `in`.synacle.vigyanlens.domain.experiments.api.GraphPoint
import `in`.synacle.vigyanlens.domain.experiments.api.GuessVerdict
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyController
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyUiState
import `in`.synacle.vigyanlens.domain.experiments.api.RunPhase
import `in`.synacle.vigyanlens.domain.experiments.api.StageKind
import kotlin.math.PI
import kotlin.math.sqrt
import `in`.synacle.vigyanlens.platform.ar.api.HandsPort

@Composable
internal fun StagePage(
  kind: StageKind,
  s: JourneyUiState,
  j: JourneyController,
  onClose: () -> Unit,
  onOpenAr: (Float, Float, Float) -> Unit,
  onOpenLimeAr: (Float, Float, Boolean) -> Unit,
  debug: Boolean,
  hands: HandsPort? = null,
) {
  val title = s.stages.firstOrNull { it.kind == kind }?.title ?: kind.name
  when (kind) {
    StageKind.LEARN -> LearnPage(title, s, j, onClose)
    StageKind.PREDICT -> PredictPage(title, s, j, onClose)
    StageKind.SETUP -> SetupPage(title, s, j, onClose)
    StageKind.MEASURE -> if (s.kind == ExperimentKind.LIME_WATER) MilkMeasurePage(s, j, onClose, debug, hands) else MeasurePage(title, s, j, onClose, debug)
    StageKind.GHOST -> GhostPage(title, s, j, onClose, onOpenAr, onOpenLimeAr)
    StageKind.DISCOVER -> DiscoverPage(title, s, j, onClose)
    StageKind.EXPLORE -> ExplorePage(title, s, j, onClose)
    StageKind.WHY -> WhyPage(title, s, j, onClose)
    StageKind.QUIZ -> QuizPage(title, s, j, onClose)
    StageKind.RECORD -> RecordPage(title, s, onClose)
  }
}

// ---------- small shared pieces ----------

@Composable
private fun H(text: String) = Text(text, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)

@Composable
private fun P(text: String, color: Color = VlColors.Ink) = Text(text, style = MaterialTheme.typography.bodyLarge, color = color)

@Composable
private fun Card(color: Color = VlColors.Paper, content: @Composable () -> Unit) =
  VlCard(Modifier.fillMaxWidth(), color = color.compositeOver(VlColors.Paper)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } }

@Composable
private fun DoneBar(text: String, enabled: Boolean, onClick: () -> Unit) = VlPrimaryButton(text, onClick, Modifier.fillMaxWidth(), enabled = enabled)

@Composable
private fun Listen(j: JourneyController, text: String) = VlSecondaryButton("🔊 Listen", { j.speak(text) }, Modifier.fillMaxWidth())

@Composable
private fun Choice(text: String, selected: Boolean, right: Boolean?, onClick: () -> Unit) {
  val bg = when { right == true -> VlColors.Grass.copy(alpha = 0.35f); right == false && selected -> VlColors.Coral.copy(alpha = 0.4f); selected -> VlColors.Sun.copy(alpha = 0.5f); else -> VlColors.Paper }
  val shape = RoundedCornerShape(18.dp)
  Box(Modifier.fillMaxWidth().vlHardShadow(offset = VlShadow.control, radius = 18.dp).clip(shape).background(bg).border(VlStroke.control, VlColors.Ink, shape).clickable(role = Role.Button, onClick = onClick).padding(14.dp)) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
  }
}

private fun fmt(v: Double, d: Int = 2) = String.format(java.util.Locale.US, "%.${d}f", v)

private fun firstSentences(text: String, n: Int): String = text.split(Regex("(?<=[.!?])\\s+")).take(n).joinToString(" ")

// ---------- 1. Learn: swipeable cards, each with something that moves ----------

private data class LearnCard(val title: String, val body: String, val extra: String?, val sim: @Composable () -> Unit)

@Composable
private fun ConceptSim(id: String) {
  var length by remember { mutableFloatStateOf(0.5f) }
  var amp by remember { mutableFloatStateOf(10f) }
  when (id) {
    "length" -> {
      PendulumView(lengthM = 0.9f, amplitudeDeg = 12f, ghostPeriodS = periodOf(0.2f), ghostColor = VlColors.SkyDeep)
      Text("Coral: long string. Blue: short string. See which one is quicker.", style = MaterialTheme.typography.labelMedium, color = VlColors.Muted)
    }
    "small_swings" -> {
      PendulumView(lengthM = 0.6f, amplitudeDeg = amp)
      Text("Swing size: ${fmt(amp.toDouble(), 0)}°. Time for one swing: ${fmt(periodOf(0.6f) * (1 + (amp * PI.toFloat() / 180f).let { it * it } / 16).toDouble(), 2)} s", style = MaterialTheme.typography.labelLarge, color = VlColors.Ink)
      Slider(amp, { amp = it }, valueRange = 3f..30f)
    }
    "energy" -> {
      PendulumView(lengthM = 0.6f, amplitudeDeg = 25f, showEnergy = true)
      Text("Yellow: height energy. Green: speed energy. They trade places.", style = MaterialTheme.typography.labelMedium, color = VlColors.Muted)
    }
    "period", "frequency" -> {
      PendulumView(lengthM = length, amplitudeDeg = 12f)
      Text("String ${fmt(length * 100.0, 0)} cm: one swing takes ${fmt(periodOf(length).toDouble())} s, so ${fmt(1.0 / periodOf(length), 2)} swings per second.", style = MaterialTheme.typography.labelLarge, color = VlColors.Ink)
      Slider(length, { length = it }, valueRange = 0.1f..1.5f)
    }
    else -> PendulumView(lengthM = 0.6f, amplitudeDeg = 14f)
  }
}

@Composable
private fun FormulaSim(display: String) {
  var length by remember { mutableFloatStateOf(0.5f) }
  Text(display, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.SkyDeep)
  PendulumView(lengthM = length, amplitudeDeg = 12f, height = 190.dp)
  Text("L = ${fmt(length * 100.0, 0)} cm  gives  T = ${fmt(periodOf(length).toDouble())} s", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
  Slider(length, { length = it }, valueRange = 0.1f..1.5f)
}

@Composable
private fun LearnPage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit) {
  val isLime = s.kind == ExperimentKind.LIME_WATER
  val cards = buildList {
    s.textbook?.let { t ->
      add(LearnCard(t.title, firstSentences(t.paragraphs.firstOrNull().orEmpty(), 2), t.paragraphs.getOrNull(1)?.let { firstSentences(it, 2) }) {
        if (isLime) LimeGlassView(milkiness = 0.65f, bubbling = true, showCross = true) else PendulumView(lengthM = 0.6f, amplitudeDeg = 15f)
      })
    }
    s.lesson?.concepts?.forEach { c ->
      add(LearnCard(c.title, c.simpleExplanation, c.analogy.takeIf { it.isNotBlank() }) {
        if (isLime) LimeConceptSim(c.id) else ConceptSim(c.id)
      })
    }
    s.lesson?.formulas?.firstOrNull()?.let { f ->
      add(LearnCard(if (isLime) "The chemical equation" else "The rule", f.whenItApplies, f.origin.takeIf { it.isNotBlank() }) {
        if (isLime) AtomBalanceCard() else FormulaSim(f.display.ifBlank { f.expression })
      })
    }
    s.textbook?.let { t ->
      add(LearnCard("Remember", t.keyIdea, null) {
        if (isLime) LimeGlassView(milkiness = 0.85f, settled = 0.7f, showCross = false) else PendulumView(lengthM = 0.5f, amplitudeDeg = 10f, showEnergy = true)
      })
    }
  }
  val pager = rememberPagerState(pageCount = { cards.size })
  val current = cards.getOrNull(pager.currentPage)
  LaunchedEffect(pager.currentPage) { current?.let { j.speak("${it.title}. ${it.body}") } }
  DisposableEffect(Unit) { onDispose { j.stopSpeaking() } }
  Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      BackTile(onClose)
      Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink, modifier = Modifier.weight(1f))
    }
    HorizontalPager(pager, Modifier.weight(1f), pageSpacing = 12.dp) { i ->
      val c = cards[i]
      androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
          Card {
            VlPill("${i + 1} / ${cards.size}", containerColor = VlColors.Sun)
            Text(c.title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
            c.sim()
            Text(c.body, style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
            c.extra?.let { P(it, VlColors.Muted) }
            Listen(j, "${c.title}. ${c.body} ${c.extra.orEmpty()}")
          }
        }
        if (i == cards.lastIndex) item { LearnMore(s) }
      }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
      repeat(cards.size) { i -> Box(Modifier.padding(3.dp).size(if (i == pager.currentPage) 12.dp else 8.dp).clip(CircleShape).background(if (i == pager.currentPage) VlColors.Ink else VlColors.Muted.copy(alpha = 0.4f))) }
    }
    DoneBar(if (pager.currentPage == cards.lastIndex) "Done: let's predict" else "Swipe for the next card ›", pager.currentPage == cards.lastIndex, onClose)
    Box(Modifier.height(8.dp))
  }
}

@Composable
private fun LearnMore(s: JourneyUiState) {
  var open by remember { mutableStateOf(false) }
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    VlSecondaryButton(if (open) "Hide the full textbook page" else "Read the full textbook page", { open = !open }, Modifier.fillMaxWidth())
    if (open) s.textbook?.let { t -> Card { t.paragraphs.forEach { P(it) } } }
    s.lesson?.misconceptions?.takeIf { it.isNotEmpty() }?.let { ms ->
      H("Common mistakes")
      ms.forEach { m -> Card(color = VlColors.Coral.copy(alpha = 0.15f)) { Text("✗  ${m.wrongIdea}", fontWeight = FontWeight.ExtraBold, color = VlColors.Ink); P("Why it is wrong: ${m.whyWrong}"); if (m.quickTest.isNotBlank()) P("Try it: ${m.quickTest}", VlColors.GrassDeep) } }
    }
    s.lesson?.realLife?.takeIf { it.isNotEmpty() }?.let { rl -> H("In real life"); rl.forEach { r -> Card { Text(r.where, fontWeight = FontWeight.ExtraBold, color = VlColors.SkyDeep); P(r.howItConnects) } } }
    s.lesson?.glossary?.takeIf { it.isNotEmpty() }?.let { gl -> H("Words to know"); Card { gl.forEach { g -> P("${g.term}: ${g.meaning}") } } }
  }
}

// ---------- 2. Predict: watch, then guess with a pendulum you control ----------

@Composable
private fun PredictPage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit) {
  val isLime = s.kind == ExperimentKind.LIME_WATER
  val d = s.prediction.direction
  var guess by remember(s.kind) { mutableFloatStateOf(s.prediction.periodGuessS?.toFloat() ?: if (isLime) 10f else 1.0f) }
  val ready = d?.selected != null && s.prediction.periodGuessS != null
  LaunchedEffect(Unit) { d?.let { j.speak(it.question) } }
  DisposableEffect(Unit) { onDispose { j.stopSpeaking() } }
  StageScaffold(title, onClose, bottom = { DoneBar("Done: set up the experiment", ready) { j.completeStage(StageKind.PREDICT); onClose() } }) {
    if (d != null) {
      Card {
        VlPill("QUESTION 1", containerColor = VlColors.Sun)
        Text(d.question, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
        if (isLime) {
          LimeGlassView(milkiness = 0.2f, bubbling = true, height = 150.dp, showCross = true)
        } else {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) { PendulumView(lengthM = 0.2f, amplitudeDeg = 14f, height = 170.dp); Text("Short string", color = VlColors.Muted, style = MaterialTheme.typography.labelMedium) }
            Column(Modifier.weight(1f)) { PendulumView(lengthM = 0.8f, amplitudeDeg = 14f, height = 170.dp); Text("Long string", color = VlColors.Muted, style = MaterialTheme.typography.labelMedium) }
          }
        }
        Listen(j, d.question)
      }
      d.choices.forEachIndexed { i, c -> Choice(c, d.selected == i, if (d.selected != null && d.correctChoice == i) true else if (d.selected == i) false else null) { if (d.selected == null) j.answerDirection(i) } }
      d.explain?.let { VlBanner(it, color = if (d.correct == true) VlColors.Grass else VlColors.Sky, icon = if (d.correct == true) "✓" else "i") }
    }
    if (d?.selected != null) {
      val locked = s.prediction.periodGuessS != null
      Card {
        VlPill("QUESTION 2", containerColor = VlColors.Sun)
        Text(
          if (isLime) s.predictQuestion.ifBlank { "How many breaths at rest will it take to turn the lime water milky?" }
          else "How long does one full swing of a 30 cm pendulum take? Slide until the pendulum looks right.",
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
          color = VlColors.Ink,
        )
        if (isLime) {
          LimeGlassView(milkiness = ((guess - s.predictMin) / (s.predictMax - s.predictMin)).coerceIn(0f, 1f), height = 160.dp, showCross = true)
          Text("Your guess: ${fmt(guess.toDouble(), 0)} ${s.predictUnit}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Coral)
          Slider(guess, { if (!locked) guess = it }, valueRange = s.predictMin..s.predictMax, enabled = !locked)
        } else {
          PendulumView(lengthM = 0.3f, amplitudeDeg = 14f, periodS = guess, ghostPeriodS = if (locked) periodOf(0.3f) else null, height = 200.dp)
          Text("Your guess: ${fmt(guess.toDouble())} s per swing", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Coral)
          Slider(guess, { if (!locked) guess = it }, valueRange = 0.2f..3.0f, enabled = !locked)
        }
        if (!locked) VlPrimaryButton("Lock in my guess", { j.guessPeriod(if (isLime) kotlin.math.round(guess).toDouble() else guess.toDouble()) }, Modifier.fillMaxWidth())
      }
      if (isLime && locked) {
        VlBanner(s.prediction.periodExplain.orEmpty(), color = VlColors.Sky, icon = "i")
      } else {
        s.prediction.periodVerdict?.let { v ->
          VlBanner(
            "${when (v) { GuessVerdict.CLOSE -> "Close!"; GuessVerdict.TOO_HIGH -> "A bit slow."; GuessVerdict.TOO_LOW -> "A bit fast." }} The formula gives ${s.prediction.expectedS} s (the blue ghost). ${s.prediction.periodExplain.orEmpty()}",
            color = if (v == GuessVerdict.CLOSE) VlColors.Grass else VlColors.Sky, icon = if (v == GuessVerdict.CLOSE) "✓" else "i",
          )
        }
      }
    }
  }
}

// ---------- 3. Set up: the camera guide ----------

@Composable
private fun SetupPage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit) {
  val isLime = s.kind == ExperimentKind.LIME_WATER
  var guide by remember { mutableStateOf(false) }
  if (guide) { ArGuide(s, j, onClose = { guide = false }, onDone = { j.completeStage(StageKind.SETUP); guide = false; onClose() }); return }
  StageScaffold(title, onClose, bottom = { DoneBar("Start the camera guide", true) { guide = true } }) {
    if (isLime) {
      Card(color = VlColors.Sky.copy(alpha = 0.2f)) {
        H("A virtual lab over your camera")
        P("Point your camera at a desk or open space. The guide places a virtual beaker, conical flask, clear lime water, straw, and cross card on top of what you see, and reads each step out loud.")
        P("No real chemicals or glassware are needed — everything runs safely in AR.", VlColors.Muted)
      }
      Card(color = VlColors.Coral.copy(alpha = 0.14f)) {
        H("Safety & privacy")
        P("•  This lab runs safely in AR; never prepare real lime water without an adult.")
        P("•  No audio and no video are saved or sent; the mic only counts loudness bursts (~10×/s).")
      }
    } else {
      Card(color = VlColors.Sky.copy(alpha = 0.2f)) {
        H("A guide over your camera")
        P("Point your camera at a room. The guide draws the pouch, the string, the tape, the rod and the angle on top of what you see, and tells you each step out loud.")
        P("It uses your phone's tilt sensor to show the swing angle, live.", VlColors.Muted)
      }
    }
    s.setupGuide.forEachIndexed { i, st ->
      Card {
        Text("${i + 1}. ${st.title}", fontWeight = FontWeight.ExtraBold, color = VlColors.Ink)
        if (st.picture.isNotBlank()) SetupPicture(st.picture)
        P(st.text)
        if (st.commonMistake.isNotBlank()) P("Avoid: ${st.commonMistake}", VlColors.Coral)
      }
    }
    if (s.sensors.isNotEmpty()) {
      H("Your phone's sensors in this experiment")
      s.sensors.forEach { c -> Card(color = VlColors.Cream) { Text(c.title, fontWeight = FontWeight.ExtraBold, color = VlColors.SkyDeep); P(c.howWeUseIt, VlColors.Muted) } }
    }
  }
}

// ---------- 4. Measure: its own full-screen page ----------

@Composable
private fun MeasurePage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit, debug: Boolean) {
  val run = s.run
  val done = s.trialLengthsCm.isNotEmpty() && s.trials.size >= s.trialLengthsCm.size && s.redoTrialNo == null
  DisposableEffect(Unit) { onDispose { if (s.run.running) j.stopTrial(); j.stopSpeaking() } }
  Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      BackTile { if (run.running) j.stopTrial(); onClose() }
      Column(Modifier.weight(1f)) {
        Text(if (done) "All trials done" else if (s.redoTrialNo != null) "Measuring trial ${s.redoTrialNo} again" else "Trial ${s.trials.size + 1} of ${s.trialLengthsCm.size}", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
        if (!done) Text("String length ${s.nextTrialLengthCm} cm", style = MaterialTheme.typography.titleMedium, color = VlColors.Muted)
      }
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { s.trialLengthsCm.forEachIndexed { i, _ -> Box(Modifier.size(28.dp).clip(CircleShape).background(if (i < s.trials.size) VlColors.Grass else VlColors.Paper).border(3.dp, VlColors.Ink, CircleShape)) } }
    }
    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
      androidx.compose.foundation.lazy.LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
          when {
            run.running && run.phase == RunPhase.HANG -> HangPanel(run.stillness)
            run.running && run.phase == RunPhase.PULL -> PullPanel(run.preAngleDeg, s.tilt.maxDeg)
            run.running -> SwingPanel(s)
            done -> DonePanel(s)
            else -> ReadyPanel(s)
          }
        }
        run.message?.let { m -> item { VlBanner(m, color = if (m.startsWith("Trial saved")) VlColors.Grass else VlColors.Coral, icon = if (m.startsWith("Trial saved")) "✓" else "!") } }
        item { s.trials.forEach { t -> Card(color = VlColors.Cream) { Text("Trial ${t.no}: ${t.lengthCm} cm  →  T = ${t.period} s", fontWeight = FontWeight.ExtraBold, color = VlColors.Ink); P("${t.swings} swings · T² = ${t.periodSquared} s²", VlColors.Muted); if (!run.running) VlSecondaryButton(if (s.redoTrialNo == t.no) "Measuring this again…" else "Measure this again", { j.redoTrial(t.no) }, Modifier.fillMaxWidth()) }; Box(Modifier.height(8.dp)) } }
      }
    }
    when {
      run.running -> VlPrimaryButton("Stop and save", { j.stopTrial() }, Modifier.fillMaxWidth(), containerColor = VlColors.Coral)
      done -> DoneBar("Done: see the prediction", true) { j.completeStage(StageKind.MEASURE); onClose() }
      else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        VlPrimaryButton(if (s.redoTrialNo != null) "Start trial ${s.redoTrialNo} again" else if (s.trials.isEmpty()) "Start measuring" else "Start trial ${s.trials.size + 1}", { j.startTrial(false) }, Modifier.fillMaxWidth())
        if (s.redoTrialNo != null) VlSecondaryButton("Keep the old reading", { j.cancelRedo() }, Modifier.fillMaxWidth())
        if (debug) VlSecondaryButton("Simulate a swing (debug)", { j.startTrial(true) }, Modifier.fillMaxWidth())
      }
    }
    Box(Modifier.height(6.dp))
  }
}

@Composable
private fun ReadyPanel(s: JourneyUiState) {
  Card {
    H("Get ready")
    P("1. Make the string ${s.nextTrialLengthCm} cm long (knot to the middle of the phone).")
    P("2. Hang the phone and let it hang still. The app waits until it is still.")
    P("3. Pull it gently to one side, less than 15°, and let go. Measuring starts by itself.")
    PendulumView(lengthM = (s.nextTrialLengthCm ?: 30) / 100f, amplitudeDeg = 12f, height = 170.dp)
  }
}

@Composable
private fun HangPanel(stillness: Float) {
  Card {
    H("1. Let the phone hang still")
    Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
      Canvas(Modifier.size(150.dp)) {
        drawArc(VlColors.Cream, 0f, 360f, false, style = Stroke(22f))
        drawArc(VlColors.Grass, -90f, 360f * stillness, false, style = Stroke(22f, cap = StrokeCap.Round))
      }
      Text(if (stillness >= 1f) "✓" else "${(stillness * 100).toInt()}%", style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
    }
    P("The ring fills while the phone is still. Then the app remembers this as the hanging position.", VlColors.Muted)
  }
}

@Composable
private fun PullPanel(preAngle: Float?, maxDeg: Int) {
  val ok = preAngle != null && preAngle <= maxDeg
  Card(color = if (ok) VlColors.Grass.copy(alpha = 0.2f) else VlColors.Paper) {
    H("2. Pull it a little to one side and let go")
    Text("${fmt((preAngle ?: 0f).toDouble(), 0)}°", style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.ExtraBold), color = if (ok) VlColors.GrassDeep else VlColors.Coral)
    P(if (ok) "Good, a small swing (under $maxDeg°). Let go gently." else "Too far. Keep it under $maxDeg°.", VlColors.Muted)
    Canvas(Modifier.fillMaxWidth().height(70.dp)) {
      val w = size.width
      drawRoundRect(VlColors.Cream, Offset.Zero, size, androidx.compose.ui.geometry.CornerRadius(20f))
      val zone = w * (maxDeg / 45f) / 2f
      drawRect(VlColors.Grass.copy(alpha = 0.4f), Offset(w / 2 - zone, 0f), androidx.compose.ui.geometry.Size(2 * zone, size.height))
      val x = w / 2 + w / 2 * ((preAngle ?: 0f) / 45f).coerceIn(-1f, 1f)
      drawCircle(if (ok) VlColors.Grass else VlColors.Coral, 18f, Offset(x, size.height / 2))
    }
  }
}

@Composable
private fun SwingPanel(s: JourneyUiState) {
  val run = s.run
  Card {
    Text("Measuring… ${run.secondsLeft} s left", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Muted)
    AngleGraph(run.graph, 180)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
      Stat("Swings", "${run.swings}"); Stat("Swing time", run.periodS?.let { "${fmt(it)} s" } ?: "…"); Stat("Angle", "${fmt(run.angleDeg.toDouble(), 0)}°")
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { Stat("Push felt (accelerometer)", "${fmt(run.accelMs2.toDouble(), 2)} m/s²") }
    P("The gyroscope times the swings. The accelerometer feels the string pull harder at the bottom of each swing, so it reads a bit more than 9.8 there.", VlColors.Muted)
  }
  run.checks.forEach { c -> Card(color = if (c.passed) VlColors.Paper else VlColors.Coral.copy(alpha = 0.18f)) { Text("${if (c.passed) "✓" else "✗"}  ${c.label}: ${c.detail}", fontWeight = FontWeight.Bold, color = VlColors.Ink); if (!c.passed && c.fix.isNotBlank()) P("Fix: ${c.fix}") } }
}

@Composable
private fun DonePanel(s: JourneyUiState) {
  Card(color = VlColors.Grass.copy(alpha = 0.2f)) {
    H("All three measurements are in")
    s.trials.forEach { P("${it.lengthCm} cm  →  T = ${it.period} s") }
    P("Next you will compare them with your guess, then find the law.", VlColors.Muted)
  }
}

@Composable
private fun Stat(label: String, value: String) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
    Text(label, style = MaterialTheme.typography.labelMedium, color = VlColors.Muted)
  }
}

@Composable
private fun AngleGraph(values: List<Float>, heightDp: Int) {
  Canvas(Modifier.fillMaxWidth().height(heightDp.dp).clip(RoundedCornerShape(14.dp)).background(VlColors.Cream)) {
    val mid = size.height / 2
    for (a in listOf(-15f, 15f)) drawLine(VlColors.Grass.copy(alpha = 0.5f), Offset(0f, mid - a * size.height / 2 / 25f), Offset(size.width, mid - a * size.height / 2 / 25f), 3f)
    drawLine(VlColors.Muted.copy(alpha = 0.5f), Offset(0f, mid), Offset(size.width, mid), 2f)
    if (values.size < 2) return@Canvas
    val scale = size.height / 2 / 25f // ±25 degrees
    val dx = size.width / 149f
    for (i in 1 until values.size) drawLine(VlColors.Coral, Offset((i - 1) * dx, mid - values[i - 1].coerceIn(-25f, 25f) * scale), Offset(i * dx, mid - values[i].coerceIn(-25f, 25f) * scale), 5f, StrokeCap.Round)
  }
}

// ---------- 5. See your prediction ----------

@Composable
private fun GhostPage(
  title: String,
  s: JourneyUiState,
  j: JourneyController,
  onClose: () -> Unit,
  onOpenAr: (Float, Float, Float) -> Unit,
  onOpenLimeAr: (Float, Float, Boolean) -> Unit,
) {
  if (s.kind == ExperimentKind.LIME_WATER) {
    val restTrial = s.trials.getOrNull(1) ?: s.trials.firstOrNull { !it.noChange }
    val measuredBreaths = (restTrial?.outputValue ?: 0.0).toFloat()
    val guessBreaths = s.prediction.periodGuessS?.toFloat()
    val noChange = restTrial?.noChange == true
    StageScaffold(title, onClose, bottom = { DoneBar("Done: discover the law", true) { j.completeStage(StageKind.GHOST); onClose() } }) {
      Card {
        H("Your guess against your measured pace")
        if (restTrial != null && guessBreaths != null && measuredBreaths > 0f) {
          DualTubeGhostView(measuredBreaths, guessBreaths)
          Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat("Measured (copper)", "${measuredBreaths.toInt()} breaths")
            Stat("Your guess (blue)", "${guessBreaths.toInt()} breaths")
          }
          val gap = kotlin.math.abs(guessBreaths - measuredBreaths) / measuredBreaths
          VlBanner(
            when {
              gap <= 0.25f -> "Close! Both tubes turned milky almost together."
              guessBreaths > measuredBreaths -> "Your guess clouded late — your real breath worked faster."
              else -> "Your guess clouded early — your real breath took a few more breaths."
            },
            color = if (gap <= 0.25f) VlColors.Grass else VlColors.Sky,
            icon = if (gap <= 0.25f) "✓" else "i",
          )
        } else {
          P("Finish the three gas trials and lock in a guess to compare the two glass tubes here.")
        }
      }
      Card(color = VlColors.Sky.copy(alpha = 0.2f)) {
        H("Two glass tubes in AR")
        P("See both tubes over your camera. Copper clouds at your measured pace, blue at your guessed pace. Pinch the jug and tilt your hand to pour, move your pinched hand in a circle to stir, or blow into the mic.")
        VlPrimaryButton(
          "See it in AR",
          { onOpenLimeAr(if (measuredBreaths > 0f) measuredBreaths else 10f, guessBreaths ?: 10f, noChange) },
          Modifier.fillMaxWidth(),
          containerColor = VlColors.SkyDeep,
        )
      }
    }
    return
  }
  val measured = s.trials.firstOrNull()
  val guess = s.prediction.periodGuessS?.toFloat()
  StageScaffold(title, onClose, bottom = { DoneBar("Done: discover the law", true) { j.completeStage(StageKind.GHOST); onClose() } }) {
    Card {
      H("Your guess against the real pendulum")
      if (measured != null && guess != null) {
        PendulumView(lengthM = (measured.lengthCm.toFloatOrNull() ?: 30f) / 100f, periodS = measured.periodS.toFloat(), ghostPeriodS = guess, amplitudeDeg = 14f, height = 260.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) { Stat("Measured (coral)", "${fmt(measured.periodS)} s"); Stat("Your guess (blue)", "${fmt(guess.toDouble())} s") }
        val gap = kotlin.math.abs(guess - measured.periodS) / measured.periodS
        VlBanner(if (gap < 0.08) "Together! Your guess was very good." else if (gap < 0.2) "Drifting apart… you were a little off." else "Out of step! Watch how far they drift.", color = if (gap < 0.08) VlColors.Grass else VlColors.Sky, icon = if (gap < 0.08) "✓" else "i")
      } else P("Measure first, and make a guess, then the two pendulums swing here.")
    }
    Card(color = VlColors.Sky.copy(alpha = 0.2f)) {
      H("The same, in your room")
      P("Your camera shows the room, and two pendulums hang in it: the copper ball swings as your phone measured, the blue glass ball swings as you guessed. Touch a ball, or pinch it with your fingers in front of the camera, pull it back and let go. Turn the phone and they stay where they are.")
      VlPrimaryButton("See it in AR", { onOpenAr((measured?.lengthCm?.toFloatOrNull() ?: 30f) / 100f, (measured?.periodS ?: 1.1).toFloat(), guess ?: 0f) }, Modifier.fillMaxWidth(), enabled = measured != null, containerColor = VlColors.SkyDeep)
    }
  }
}

// ---------- 6. Discover the law ----------

private val CurveColors = listOf(Color(0xFF1E88E5) to android.graphics.Color.rgb(30, 136, 229), Color(0xFFFF7A2F) to android.graphics.Color.rgb(255, 122, 47), Color(0xFF3F9A00) to android.graphics.Color.rgb(63, 154, 0))

private fun limeMultiGraph(s: JourneyUiState): MultiSeriesGraphSpec =
  MultiSeriesGraphSpec(
    title = "Clarity against breaths (3 gases)",
    xLabel = "Breaths",
    yLabel = "Clarity (%)",
    series = s.curves.mapIndexed { i, c ->
      val pair = CurveColors[i % CurveColors.size]
      SeriesSpec(c.label, pair.first, pair.second, c.points.map { it.x to it.y })
    },
    xDecimals = 0,
    yDecimals = 0,
    yMaxFixed = 100f,
  )

@Composable
private fun DiscoverPage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit) {
  if (s.kind == ExperimentKind.LIME_WATER) {
    StageScaffold(title, onClose, bottom = { DoneBar("Back to the chapter", true, onClose) }) {
      if (s.curves.isEmpty()) { Card { P("Measure all three gases first, then your three clarity curves appear here.") }; return@StageScaffold }
      Card {
        H("Clarity curves for the three gases")
        MultiSeriesAxisGraph(limeMultiGraph(s), heightDp = 310)
        P("Each curve shows how quickly the cross faded as breaths were added. A steeper drop means more carbon dioxide in that gas.", VlColors.Muted)
      }
      Card(color = VlColors.Grass.copy(alpha = 0.2f)) {
        H("Breaths to milky")
        s.trials.forEach { t ->
          val note = if (t.countedByHand) " (counted by hand)" else ""
          P("${t.inputLabel}: ${t.outputLabel}$note")
        }
      }
      AtomBalanceCard()
    }
    return
  }
  var sqrtMode by remember { mutableStateOf(false) }
  var shown by remember { mutableIntStateOf(0) }
  val fit = s.fit
  LaunchedEffect(sqrtMode, fit?.points?.size) { shown = 0; repeat(fit?.points?.size ?: 0) { kotlinx.coroutines.delay(500); shown++ } }
  StageScaffold(title, onClose, bottom = { DoneBar("Back to the chapter", true, onClose) }) {
    if (fit == null) { Card { P("Measure all three lengths first, then the graph appears here.") }; return@StageScaffold }
    Card {
      H("Plot your three points")
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        VlPill("T against L: a curve", Modifier.clickable { sqrtMode = false }, containerColor = if (!sqrtMode) VlColors.Sun else VlColors.Paper)
        VlPill("T against √L: a line", Modifier.clickable { sqrtMode = true }, containerColor = if (sqrtMode) VlColors.Sun else VlColors.Paper)
      }
      val k = (fit.points.sumOf { (it.sqrtLength * it.periodS).toDouble() } / fit.points.sumOf { (it.sqrtLength * it.sqrtLength).toDouble() }).toFloat()
      AxisGraph(
        if (sqrtMode) GraphSpec("T against √L", "√L  (√m)", "T  (s)", fit.points.map { it.sqrtLength to it.periodS }, k, "T = ${fmt(k.toDouble())} √L")
        else GraphSpec("T against L", "L  (m)", "T  (s)", fit.points.map { it.sqrtLength * it.sqrtLength to it.periodS }, k, "T = ${fmt(k.toDouble())} √L", curve = true),
        heightDp = 300,
      )
      P(if (sqrtMode) "On T against √L the points fall on a straight line through the origin. That is the law: T is proportional to √L." else "On T against L the points bend. Switch to √L to straighten them.", VlColors.Muted)
    }
    fit.warning?.let { VlBanner(it, color = VlColors.Coral, icon = "!") }
    Card(color = if (fit.trusted) VlColors.Grass.copy(alpha = 0.2f) else VlColors.Paper) {
      H("What your numbers say")
      P("Slope of the line: k = ${fit.slope} s/√m   (r² = ${fit.rSquared})")
      P("g = 4π² / k² = ${fit.g} m/s²")
      P("Compared with 9.8 m/s²: ${fit.errorPercent}% off")
    }
  }
}

@Composable
private fun LawGraph(points: List<GraphPoint>, k: Float, sqrtMode: Boolean, shown: Int) {
  Canvas(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(14.dp)).background(VlColors.Cream)) {
    val pad = 36f
    val xs = points.map { if (sqrtMode) it.sqrtLength else it.sqrtLength * it.sqrtLength }
    val xMax = (xs.maxOrNull() ?: 1f) * 1.15f
    val yMax = (points.maxOfOrNull { it.periodS } ?: 1f) * 1.2f
    fun px(x: Float) = pad + x / xMax * (size.width - 2 * pad)
    fun py(y: Float) = size.height - pad - y / yMax * (size.height - 2 * pad)
    drawLine(VlColors.Ink, Offset(pad, size.height - pad), Offset(size.width - pad / 2, size.height - pad), 3f)
    drawLine(VlColors.Ink, Offset(pad, size.height - pad), Offset(pad, pad / 2), 3f)
    var prev: Offset? = null
    for (i in 0..60) {
      val x = xMax * i / 60f
      val y = if (sqrtMode) k * x else k * sqrt(x)
      val o = Offset(px(x), py(y))
      prev?.let { drawLine(VlColors.SkyDeep, it, o, 5f, StrokeCap.Round) }
      prev = o
    }
    points.forEachIndexed { i, p -> if (i < shown) { val o = Offset(px(xs[i]), py(p.periodS)); drawCircle(VlColors.Ink, 15f, o); drawCircle(VlColors.Coral, 11f, o) } }
  }
}

@Composable
private fun PointsGraph(points: List<GraphPoint>, lineEnd: GraphPoint) {
  Canvas(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(14.dp)).background(VlColors.Cream)) {
    val pad = 36f
    val xMax = maxOf(lineEnd.sqrtLength, points.maxOfOrNull { it.sqrtLength } ?: 1f) * 1.05f
    val yMax = maxOf(lineEnd.periodS, points.maxOfOrNull { it.periodS } ?: 1f) * 1.1f
    fun px(x: Float) = pad + x / xMax * (size.width - 2 * pad)
    fun py(y: Float) = size.height - pad - y / yMax * (size.height - 2 * pad)
    drawLine(VlColors.Ink, Offset(pad, size.height - pad), Offset(size.width - pad / 2, size.height - pad), 3f)
    drawLine(VlColors.Ink, Offset(pad, size.height - pad), Offset(pad, pad / 2), 3f)
    drawLine(VlColors.SkyDeep, Offset(px(0f), py(0f)), Offset(px(lineEnd.sqrtLength), py(lineEnd.periodS)), 6f, StrokeCap.Round)
    points.forEach { p -> drawCircle(VlColors.Ink, 14f, Offset(px(p.sqrtLength), py(p.periodS))); drawCircle(VlColors.Coral, 10f, Offset(px(p.sqrtLength), py(p.periodS))) }
  }
}

// ---------- 7. Explore: a simulation for every idea ----------

@Composable
private fun ExploreSim(id: String) {
  var mass by remember(id) { mutableFloatStateOf(1f) }
  var amp by remember(id) { mutableFloatStateOf(8f) }
  var length by remember(id) { mutableFloatStateOf(0.5f) }
  var planet by remember(id) { mutableIntStateOf(0) }
  val planets = listOf("Earth" to 9.8f, "Moon" to 1.6f, "Mars" to 3.7f, "Jupiter" to 24.8f)
  when (id) {
    "weight" -> {
      PendulumView(lengthM = 0.5f, bobScale = 0.7f + mass * 0.5f, amplitudeDeg = 12f)
      Text("Bob mass: ${fmt(mass.toDouble(), 1)} kg. Time for one swing: ${fmt(periodOf(0.5f).toDouble())} s, the same for every mass.", fontWeight = FontWeight.Bold, color = VlColors.Ink)
      Slider(mass, { mass = it }, valueRange = 0.2f..2f)
    }
    "swing_size" -> {
      PendulumView(lengthM = 0.5f, amplitudeDeg = amp)
      val th = amp * PI.toFloat() / 180f
      Text("Swing ${fmt(amp.toDouble(), 0)}°: one swing takes ${fmt(periodOf(0.5f) * (1 + th * th / 16).toDouble(), 3)} s", fontWeight = FontWeight.Bold, color = VlColors.Ink)
      Slider(amp, { amp = it }, valueRange = 3f..40f)
    }
    "length_idea" -> {
      PendulumView(lengthM = length, amplitudeDeg = 12f, ghostPeriodS = periodOf(0.25f))
      Text("L = ${fmt(length * 100.0, 0)} cm: T = ${fmt(periodOf(length).toDouble())} s (blue: 25 cm, T = ${fmt(periodOf(0.25f).toDouble())} s)", fontWeight = FontWeight.Bold, color = VlColors.Ink)
      Slider(length, { length = it }, valueRange = 0.1f..2f)
    }
    "gravity" -> {
      PendulumView(lengthM = 0.5f, gravity = planets[planet].second, amplitudeDeg = 12f)
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { planets.forEachIndexed { i, p -> VlPill(p.first, Modifier.clickable { planet = i }, containerColor = if (i == planet) VlColors.Sun else VlColors.Paper) } }
      Text("g = ${planets[planet].second} m/s²: T = ${fmt(periodOf(0.5f, planets[planet].second).toDouble())} s for a 50 cm pendulum", fontWeight = FontWeight.Bold, color = VlColors.Ink)
    }
    "energy" -> {
      PendulumView(lengthM = 0.6f, amplitudeDeg = 25f, showEnergy = true)
      Text("Yellow: energy of height. Green: energy of speed.", color = VlColors.Muted)
    }
    else -> PendulumView(lengthM = 0.9f, amplitudeDeg = 10f)
  }
}

@Composable
private fun ExplorePage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit) {
  var tab by remember { mutableIntStateOf(0) }
  var picked by remember(tab) { mutableStateOf<Int?>(null) }
  var deeper by remember(tab) { mutableStateOf(false) }
  var more by remember(tab) { mutableStateOf(false) }
  StageScaffold(title, onClose, bottom = { DoneBar("Done: why does it work?", true) { j.completeStage(StageKind.EXPLORE); onClose() } }) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(s.explore.size) { i -> VlPill(s.explore[i].title, Modifier.clickable { tab = i }, containerColor = if (i == tab) VlColors.Sun else VlColors.Paper) }
    }
    val t = s.explore.getOrNull(tab) ?: return@StageScaffold
    Card {
      H(t.title)
      if (s.kind == ExperimentKind.LIME_WATER) LimeConceptSim(t.id) else ExploreSim(t.id)
      Text(firstSentences(t.idea, 2), style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
      Listen(j, "${t.title}. ${t.idea}")
      if (t.more.isNotBlank()) VlSecondaryButton(if (more) "Show less" else "Tell me more", { more = !more }, Modifier.fillMaxWidth())
      if (more) P(t.more, VlColors.Muted)
    }
    Card(color = VlColors.Sky.copy(alpha = 0.2f)) { H("Did you know?"); P(t.fact) }
    Card(color = VlColors.Grass.copy(alpha = 0.2f)) { H("Try it with your phone"); P(t.tryIt) }
    t.quickCheck?.let { q ->
      Card {
        H("Quick check")
        P(q.question)
        q.options.forEachIndexed { i, o -> Choice(o, picked == i, if (picked != null && q.answer == i) true else if (picked == i) false else null) { if (picked == null) picked = i } }
        if (picked != null) P(q.explain, VlColors.Muted)
      }
    }
    VlSecondaryButton(if (deeper) "Hide the worked example" else "Go deeper: a worked example", { deeper = !deeper }, Modifier.fillMaxWidth())
    if (deeper) Card {
      P(t.goDeeper.problem)
      t.goDeeper.steps.forEachIndexed { i, st -> P("${i + 1}. $st", VlColors.Muted) }
      Text(t.goDeeper.answer, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.GrassDeep)
    }
  }
}

// ---------- 8. Why? : the tutor ----------

@Composable
private fun Bubble(who: String, text: String, tint: Color, source: AiSource? = null, onListen: (() -> Unit)? = null) {
  Card(color = tint) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(who, fontWeight = FontWeight.ExtraBold, color = VlColors.Ink)
      source?.let { VlPill(if (it == AiSource.DEVICE) "AI on your phone" else "AI in the cloud", containerColor = VlColors.Paper) }
    }
    P(text)
    onListen?.let { VlSecondaryButton("🔊 Listen", it, Modifier.fillMaxWidth()) }
  }
}

@Composable
private fun WhyPage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit) {
  var question by remember { mutableStateOf("") }
  DisposableEffect(Unit) { onDispose { j.stopSpeaking() } }
  StageScaffold(title, onClose, bottom = { DoneBar("Back to the chapter", true, onClose) }) {
    val w = s.why
    if (w == null) { Card { P("Finish the measurements first.") }; return@StageScaffold }
    w.directionLine?.let { Bubble("Your tutor", it, VlColors.Sky.copy(alpha = 0.22f)) { j.speak(it) } }
    w.periodLine?.let { Bubble("Your tutor", it, VlColors.Sky.copy(alpha = 0.22f)) { j.speak(it) } }
    s.fit?.let { f -> Bubble("Your numbers", "Your measured g was ${f.g} m/s², which is ${f.errorPercent}% from 9.8." + (f.warning?.let { " $it" } ?: ""), VlColors.Cream) }
    if (s.tutor.question == null && s.tutor.answer.isNotEmpty()) Bubble("Your AI tutor", s.tutor.answer, VlColors.Grass.copy(alpha = 0.2f), s.tutor.source) { j.speak(s.tutor.answer) }
    Bubble("The big idea", w.bigIdea, VlColors.Paper) { j.speak(w.bigIdea) }
    Card(color = VlColors.Cream) { H("Remember"); w.remember.forEach { P("•  $it") } }
    Card {
      H("Ask your tutor anything about this experiment")
      OutlinedTextField(question, { question = it }, label = { Text(if (s.kind == ExperimentKind.LIME_WATER) "For example: isn't the milk just bubbles?" else "For example: why does mass not matter?") }, modifier = Modifier.fillMaxWidth())
      VlPrimaryButton("Ask", { j.askTutor(question) }, Modifier.fillMaxWidth(), enabled = question.isNotBlank() && !s.tutor.streaming)
    }
    s.tutor.question?.let { q ->
      Bubble("You asked", q, VlColors.Paper)
      when {
        s.tutor.fromLesson -> {
          Bubble("From your lesson", "The AI is not available right now (the phone may be warm, or offline), so here is the part of your lesson that matches your question:", VlColors.Coral.copy(alpha = 0.15f))
          Bubble("Your lesson says", s.tutor.answer, VlColors.Paper) { j.speak(s.tutor.answer) }
        }
        s.tutor.failed -> Bubble("Your tutor", "I could not answer that just now. Try asking in a different way, or read the big idea above.", VlColors.Coral.copy(alpha = 0.15f))
        s.tutor.answer.isEmpty() -> Bubble("Your tutor", "Thinking…", VlColors.Grass.copy(alpha = 0.2f))
        else -> Bubble("Your AI tutor", s.tutor.answer, VlColors.Grass.copy(alpha = 0.2f), s.tutor.source) { j.speak(s.tutor.answer) }
      }
    }
  }
}

// ---------- 9. Quiz: one question at a time ----------

@Composable
private fun QuizPage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit) {
  val q = s.quiz
  var idx by remember { mutableIntStateOf(0) }
  StageScaffold(title, onClose, bottom = {
    val cur = q?.questions?.getOrNull(idx)
    if (q != null && cur != null) {
      if (cur.chosen != null && idx < q.questions.lastIndex) DoneBar("Next question ›", true) { idx++ } else if (q.allAnswered) DoneBar("Done: see your lab record", true, onClose) else DoneBar("Pick an answer", false) {}
    }
  }) {
    if (q == null) { Card { P("No quiz for this chapter yet.") }; return@StageScaffold }
    val qu = q.questions.getOrNull(idx) ?: return@StageScaffold
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { q.questions.forEachIndexed { i, x -> Box(Modifier.size(16.dp).clip(CircleShape).background(if (x.chosen != null) (if (x.chosen == x.correct) VlColors.Grass else VlColors.Coral) else if (i == idx) VlColors.Sun else VlColors.Paper).border(2.dp, VlColors.Ink, CircleShape)) } }
    Card {
      VlPill("QUESTION ${qu.index + 1} OF ${q.questions.size}", containerColor = VlColors.Sun)
      Text(qu.question, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
      Listen(j, qu.question)
    }
    qu.options.forEachIndexed { i, o -> Choice(o, qu.chosen == i, if (qu.correct == i) true else if (qu.chosen == i) false else null) { if (qu.chosen == null) j.answerQuiz(qu.index, i) } }
    qu.explain?.let { VlBanner(it, color = if (qu.chosen == qu.correct) VlColors.Grass else VlColors.Sky, icon = if (qu.chosen == qu.correct) "✓" else "i") }
    if (q.allAnswered) VlBanner("Score: ${q.score} of ${q.questions.size}", color = VlColors.Grass, icon = "★")
  }
}

// ---------- 10. Lab record: a school practical record ----------

private fun graphsFor(s: JourneyUiState): List<GraphSpec> {
  val pts = s.fit?.points ?: return emptyList()
  if (pts.size < 2) return emptyList()
  val k = (pts.sumOf { (it.sqrtLength * it.periodS).toDouble() } / pts.sumOf { (it.sqrtLength * it.sqrtLength).toDouble() }).toFloat()
  return listOf(
    GraphSpec("T against √L", "√L  (√m)", "T  (s)", pts.map { it.sqrtLength to it.periodS }, k, "T = ${fmt(k.toDouble())} √L", 2, 2),
    GraphSpec("T² against L", "L  (m)", "T²  (s²)", pts.map { it.sqrtLength * it.sqrtLength to it.periodS * it.periodS }, k * k, "T² = ${fmt((k * k).toDouble())} L", 2, 2),
  )
}

@Composable
private fun RecordPage(title: String, s: JourneyUiState, onClose: () -> Unit) {
  val isLime = s.kind == ExperimentKind.LIME_WATER
  val r = s.record
  val context = LocalContext.current
  val graphs = remember(s.fit) { if (isLime) emptyList() else graphsFor(s) }
  val multiGraphs = remember(s.curves) { if (isLime && s.curves.isNotEmpty()) listOf(limeMultiGraph(s)) else emptyList() }
  var status by remember { mutableStateOf<String?>(null) }
  StageScaffold(title, onClose, bottom = {
    if (r != null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      VlPrimaryButton("Save as PDF and share", {
        runCatching {
          val file = RecordPdf.write(context, r, graphs, multiGraphs, chemistryTable = isLime)
          val uri = androidx.core.content.FileProvider.getUriForFile(context, context.packageName + ".files", file)
          val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).apply { clipData = android.content.ClipData.newRawUri("Lab record", uri) }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
          context.startActivity(Intent.createChooser(send, "Share your lab record").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure { status = "Could not make the PDF: ${it.message}" }
      }, Modifier.fillMaxWidth())
      VlSecondaryButton("Share as text", { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, r.plainText), "Share your lab record")) }, Modifier.fillMaxWidth())
    }
  }) {
    if (r == null) { Card { P("The record appears once you have measured.") }; return@StageScaffold }
    status?.let { VlBanner(it, color = VlColors.Coral, icon = "!") }
    // The sheet
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).background(Color.White).border(2.dp, VlColors.Ink, RoundedCornerShape(6.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text("VIGYAN LENS · PRACTICAL RECORD", style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold), color = VlColors.Muted)
      Text(r.title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Name", "Class").forEach { f -> Column(Modifier.weight(1f)) { Text(f, style = MaterialTheme.typography.labelSmall, color = VlColors.Muted); Box(Modifier.fillMaxWidth().height(1.5.dp).background(VlColors.Ink).padding(top = 20.dp)); Box(Modifier.height(10.dp)) } }
        Column(Modifier.weight(1.3f)) { Text("Date", style = MaterialTheme.typography.labelSmall, color = VlColors.Muted); Text(r.date, fontWeight = FontWeight.Bold, color = VlColors.Ink) }
      }
      Box(Modifier.fillMaxWidth().height(3.dp).background(VlColors.Grass))
      @Composable fun Sec(n: Int, name: String, body: @Composable () -> Unit) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Box(Modifier.size(24.dp).clip(CircleShape).background(VlColors.Grass), contentAlignment = Alignment.Center) { Text("$n", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp) }
          Text(name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp), color = VlColors.GrassDeep)
        }
        body()
      }
      var n = 0
      Sec(++n, "AIM") { P(r.aim) }
      Sec(++n, "APPARATUS") { P(r.apparatus) }
      Sec(++n, "THEORY") { P(r.theory) }
      Sec(++n, "PROCEDURE") { r.procedure.forEachIndexed { i, st -> P("${i + 1}. $st") } }
      if (r.observations.isNotEmpty()) {
        Sec(++n, "OBSERVATIONS") {
          if (isLime) {
            val cols = listOf("No.", "Gas", "Breaths", "Note")
            val ws = listOf(0.6f, 2.2f, 1.2f, 1.2f)
            Column(Modifier.fillMaxWidth().border(1.5.dp, VlColors.Ink)) {
              Row(Modifier.fillMaxWidth().background(VlColors.Cream)) { cols.forEachIndexed { i, c -> Cell(c, true, ws[i]) } }
              r.observations.forEach { o ->
                Box(Modifier.fillMaxWidth().height(1.dp).background(VlColors.Ink))
                Row(Modifier.fillMaxWidth()) {
                  listOf("${o.no}", o.inputLabel, o.outputLabel, if (o.countedByHand) "by hand" else "camera+mic").forEachIndexed { i, c -> Cell(c, false, ws[i]) }
                }
              }
            }
          } else {
            val cols = listOf("No.", "L (cm)", "√L (√m)", "Swings", "T (s)", "T² (s²)")
            Column(Modifier.fillMaxWidth().border(1.5.dp, VlColors.Ink)) {
              val ws = listOf(0.7f, 1f, 1.1f, 1f, 2.1f, 1.3f)
              Row(Modifier.fillMaxWidth().background(VlColors.Cream)) { cols.forEachIndexed { i, c -> Cell(c, true, ws[i]) } }
              r.observations.forEach { o -> Box(Modifier.fillMaxWidth().height(1.dp).background(VlColors.Ink)); Row(Modifier.fillMaxWidth()) { listOf("${o.no}", o.lengthCm, o.sqrtLength, "${o.swings}", o.period, o.periodSquared).forEachIndexed { i, c -> Cell(c, false, ws[i]) } } }
            }
          }
          r.predictionLine?.let { P(it, VlColors.Muted) }
        }
        graphs.forEach { g -> Sec(++n, "GRAPH: ${g.title.uppercase()}") { AxisGraph(g, heightDp = 290); P("Each point is one of your trials. The blue line is the best straight line through the origin.", VlColors.Muted) } }
        multiGraphs.forEach { g -> Sec(++n, "GRAPH: ${g.title.uppercase()}") { MultiSeriesAxisGraph(g, heightDp = 310); P("Each curve shows clarity (%) against breaths for one gas.", VlColors.Muted) } }
        Sec(++n, if (isLime) "EQUATION CHECK" else "CALCULATION") { Column(Modifier.fillMaxWidth().background(VlColors.Cream).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { r.calculation.forEach { P(it) } } }
        r.result?.let { res ->
          Sec(++n, "RESULT") {
            val good = isLime || s.fit?.trusted == true
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(if (good) VlColors.Grass.copy(alpha = 0.18f) else VlColors.Coral.copy(alpha = 0.18f)).border(2.dp, if (good) VlColors.GrassDeep else VlColors.Coral, RoundedCornerShape(8.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              if (!isLime) s.fit?.let { f -> Text("g = ${f.g} m/s²", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink); Text("accepted value 9.8 m/s²  ·  difference ${f.errorPercent}%  ·  r² = ${f.rSquared}", color = VlColors.Muted, style = MaterialTheme.typography.bodyMedium) }
              P(res)
            }
          }
        }
      }
      Sec(++n, "PRECAUTIONS") { r.precautions.forEach { P("•  $it") } }
      Sec(++n, "SOURCES OF ERROR") { r.sourcesOfError.forEach { P("•  $it") } }
    }
  }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Cell(text: String, header: Boolean, weight: Float = 1f) {
  Box(Modifier.weight(weight).border(0.5.dp, VlColors.Ink.copy(alpha = 0.4f)).padding(vertical = 8.dp, horizontal = 4.dp), contentAlignment = Alignment.Center) {
    Text(text, fontSize = 11.sp, fontWeight = if (header) FontWeight.ExtraBold else FontWeight.Normal, color = VlColors.Ink, maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
  }
}
