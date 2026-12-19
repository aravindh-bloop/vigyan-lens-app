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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import `in`.synacle.vigyanlens.domain.experiments.api.GraphPoint
import `in`.synacle.vigyanlens.domain.experiments.api.GuessVerdict
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyController
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyUiState
import `in`.synacle.vigyanlens.domain.experiments.api.StageKind

@Composable
internal fun StagePage(kind: StageKind, s: JourneyUiState, j: JourneyController, onClose: () -> Unit, onOpenAr: () -> Unit, debug: Boolean) {
  val title = s.stages.firstOrNull { it.kind == kind }?.title ?: kind.name
  when (kind) {
    StageKind.LEARN -> LearnPage(title, s, onClose)
    StageKind.PREDICT -> PredictPage(title, s, j, onClose)
    StageKind.SETUP -> SetupPage(title, s, j, onClose)
    StageKind.MEASURE -> MeasurePage(title, s, j, onClose, debug)
    StageKind.GHOST -> GhostPage(title, s, j, onClose, onOpenAr)
    StageKind.DISCOVER -> DiscoverPage(title, s, onClose)
    StageKind.EXPLORE -> ExplorePage(title, s, j, onClose)
    StageKind.WHY -> WhyPage(title, s, onClose)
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
  VlCard(Modifier.fillMaxWidth(), color = color) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } }

@Composable
private fun DoneBar(text: String, enabled: Boolean, onClick: () -> Unit) = VlPrimaryButton(text, onClick, Modifier.fillMaxWidth(), enabled = enabled)

@Composable
private fun Choice(text: String, selected: Boolean, right: Boolean?, onClick: () -> Unit) {
  val bg = when { right == true -> VlColors.Grass.copy(alpha = 0.35f); right == false && selected -> VlColors.Coral.copy(alpha = 0.4f); selected -> VlColors.Sun.copy(alpha = 0.5f); else -> VlColors.Paper }
  val shape = RoundedCornerShape(18.dp)
  Box(Modifier.fillMaxWidth().vlHardShadow(offset = VlShadow.control, radius = 18.dp).clip(shape).background(bg).border(VlStroke.control, VlColors.Ink, shape).clickable(role = Role.Button, onClick = onClick).padding(14.dp)) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
  }
}

private fun fmt(v: Double, d: Int = 2) = String.format(java.util.Locale.US, "%.${d}f", v)

// ---------- 1. Learn ----------

@Composable
private fun LearnPage(title: String, s: JourneyUiState, onClose: () -> Unit) {
  StageScaffold(title, onClose, bottom = { DoneBar("Back to the chapter", true, onClose) }) {
    s.textbook?.let { t ->
      Card {
        if (t.pageLabel.isNotBlank()) VlPill(t.pageLabel.uppercase(), containerColor = VlColors.Sun)
        Text(t.title, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
        t.paragraphs.forEach { P(it) }
      }
      VlBanner(t.keyIdea, color = VlColors.Sun, icon = "★")
    }
    s.lesson?.formulas?.forEach { f ->
      Card(color = VlColors.Cream) {
        H("The formula")
        Text(f.display.ifBlank { f.expression }, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.SkyDeep)
        f.symbols.forEach { y -> P("${y.symbol}  =  ${y.meaning}" + if (y.unit.isNotBlank()) "  (${y.unit})" else "") }
        if (f.origin.isNotBlank()) { H("Where it comes from"); P(f.origin) }
        if (f.whenItApplies.isNotBlank()) { H("When it works"); P(f.whenItApplies) }
        if (f.limits.isNotBlank()) { H("Where it stops working"); P(f.limits) }
      }
    }
    s.lesson?.concepts?.forEach { c ->
      Card {
        H(c.title)
        P(c.simpleExplanation)
        if (c.analogy.isNotBlank()) P("Think of it like this: ${c.analogy}", VlColors.Muted)
      }
    }
    s.lesson?.workedExamples?.takeIf { it.isNotEmpty() }?.let { ex ->
      H("Worked examples")
      ex.forEach { w ->
        Card {
          P(w.problem)
          w.steps.forEachIndexed { i, st -> P("${i + 1}. $st", VlColors.Muted) }
          Text(w.answer, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.GrassDeep)
        }
      }
    }
    s.lesson?.misconceptions?.takeIf { it.isNotEmpty() }?.let { ms ->
      H("Common mistakes")
      ms.forEach { m ->
        Card(color = VlColors.Coral.copy(alpha = 0.15f)) {
          Text("✗  ${m.wrongIdea}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
          if (m.whyStudentsThinkIt.isNotBlank()) P(m.whyStudentsThinkIt, VlColors.Muted)
          P("Why it is wrong: ${m.whyWrong}")
          if (m.quickTest.isNotBlank()) P("Try it: ${m.quickTest}", VlColors.GrassDeep)
        }
      }
    }
    s.lesson?.realLife?.takeIf { it.isNotEmpty() }?.let { rl ->
      H("In real life")
      rl.forEach { r -> Card { Text(r.where, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.SkyDeep); P(r.howItConnects) } }
    }
    s.lesson?.glossary?.takeIf { it.isNotEmpty() }?.let { gl ->
      H("Words to know")
      Card { gl.forEach { g -> P("${g.term}: ${g.meaning}") } }
    }
  }
}

// ---------- 2. Predict ----------

@Composable
private fun PredictPage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit) {
  val d = s.prediction.direction
  var text by remember { mutableStateOf(s.prediction.periodGuessS?.let { fmt(it) } ?: "") }
  val ready = d?.selected != null && s.prediction.periodGuessS != null
  StageScaffold(title, onClose, bottom = { DoneBar("Done: set up the experiment", ready) { j.completeStage(StageKind.PREDICT); onClose() } }) {
    if (d != null) {
      Card {
        VlPill("QUESTION 1", containerColor = VlColors.Sun)
        Text(d.question, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
      }
      d.choices.forEachIndexed { i, c -> Choice(c, d.selected == i, if (d.selected != null && d.correctChoice == i) true else if (d.selected == i) false else null) { if (d.selected == null) j.answerDirection(i) } }
      d.explain?.let { VlBanner(it, color = if (d.correct == true) VlColors.Grass else VlColors.Sky, icon = if (d.correct == true) "✓" else "i") }
    }
    Card {
      VlPill("QUESTION 2", containerColor = VlColors.Sun)
      Text("Guess the time for one full swing (there and back) of a 30 cm pendulum, in seconds.", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
      OutlinedTextField(text, { text = it }, label = { Text("Your guess (s)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
      VlSecondaryButton("Check my guess", { text.replace(',', '.').toDoubleOrNull()?.let { j.guessPeriod(it) } }, Modifier.fillMaxWidth())
    }
    s.prediction.periodVerdict?.let { v ->
      VlBanner(
        "${when (v) { GuessVerdict.CLOSE -> "Close!"; GuessVerdict.TOO_HIGH -> "A bit high."; GuessVerdict.TOO_LOW -> "A bit low." }} The formula gives ${s.prediction.expectedS} s. ${s.prediction.periodExplain.orEmpty()}",
        color = if (v == GuessVerdict.CLOSE) VlColors.Grass else VlColors.Sky, icon = if (v == GuessVerdict.CLOSE) "✓" else "i",
      )
    }
  }
}

// ---------- 3. Set up ----------

@Composable
private fun TiltCard(s: JourneyUiState, j: JourneyController) {
  DisposableEffect(Unit) { j.startTilt(); onDispose { j.stopTilt() } }
  val t = s.tilt
  Card(color = if (t.ok) VlColors.Grass.copy(alpha = 0.25f) else VlColors.Paper) {
    H("Release angle (from the phone's tilt sensor)")
    Text(
      t.angleDeg?.let { "${fmt(it.toDouble(), 1)}°" } ?: if (t.active) "Hold the phone still…" else "—",
      style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold), color = if (t.ok) VlColors.GrassDeep else VlColors.Ink,
    )
    P(if (t.ok) "Good. This is a small swing (under ${t.maxDeg}°)." else if (t.angleDeg != null) "Too wide. Keep it under ${t.maxDeg}°." else "Let the phone hang still. The app learns its resting position.", VlColors.Muted)
    VlSecondaryButton("The phone is hanging still: set zero", { j.calibrateHang() }, Modifier.fillMaxWidth())
  }
}

@Composable
private fun SetupPage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit) {
  StageScaffold(title, onClose, bottom = { DoneBar("Done: ready to measure", true) { j.completeStage(StageKind.SETUP); onClose() } }) {
    s.setupGuide.forEachIndexed { i, st ->
      Card {
        VlPill("STEP ${i + 1}", containerColor = VlColors.Sun)
        Text(st.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
        P(st.text)
        if (st.tip.isNotBlank()) P("Tip: ${st.tip}", VlColors.GrassDeep)
        if (st.whyItMatters.isNotBlank()) P("Why it matters: ${st.whyItMatters}", VlColors.Muted)
        if (st.commonMistake.isNotBlank()) P("Avoid: ${st.commonMistake}", VlColors.Coral)
      }
    }
    if (s.sensors.isNotEmpty()) {
      H("Your phone's sensors in this experiment")
      s.sensors.forEach { c ->
        Card(color = VlColors.Cream) {
          Text(c.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.SkyDeep)
          P("What it measures: ${c.whatItMeasures}")
          P("How we use it: ${c.howWeUseIt}", VlColors.Muted)
          P("Try it: ${c.tryIt}", VlColors.GrassDeep)
        }
      }
    }
    TiltCard(s, j)
  }
}

// ---------- 4. Measure ----------

@Composable
private fun MeasurePage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit, debug: Boolean) {
  val run = s.run
  val done = s.trials.size >= s.trialLengthsCm.size && s.trialLengthsCm.isNotEmpty()
  StageScaffold(title, onClose, bottom = { DoneBar(if (done) "Done: see the prediction" else "Measure ${s.trialLengthsCm.size - s.trials.size} more", done) { j.completeStage(StageKind.MEASURE); onClose() } }) {
    Card {
      Text(if (done) "All ${s.trialLengthsCm.size} trials done" else "Trial ${s.trials.size + 1} of ${s.trialLengthsCm.size}: string length ${s.nextTrialLengthCm} cm", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        s.trialLengthsCm.forEachIndexed { i, l -> Box(Modifier.size(34.dp).clip(CircleShape).background(if (i < s.trials.size) VlColors.Grass else VlColors.Paper).border(3.dp, VlColors.Ink, CircleShape), contentAlignment = Alignment.Center) { Text("${i + 1}", fontWeight = FontWeight.Bold, color = if (i < s.trials.size) VlColors.White else VlColors.Ink) } }
      }
      if (!done) P("Make the string ${s.nextTrialLengthCm} cm long (knot to the middle of the phone), hang the phone, pull it a little to the side and let go. Then tap Start.", VlColors.Muted)
    }
    s.trials.forEach { t -> Card(color = VlColors.Cream) { Text("Trial ${t.no}: ${t.lengthCm} cm", fontWeight = FontWeight.ExtraBold, color = VlColors.Ink); P("T = ${t.period} s over ${t.swings} swings"); P("T² = ${t.periodSquared} s²", VlColors.Muted) } }
    if (!done) {
      if (!run.running) TiltCard(s, j)
      if (run.running) {
        Card {
          Text("Measuring… ${run.secondsLeft} s left", style = MaterialTheme.typography.titleMedium, color = VlColors.Muted)
          AngleGraph(run.graph)
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stat("Swings", "${run.swings}"); Stat("Period", run.periodS?.let { "${fmt(it)} s" } ?: "…"); Stat("Angle", "${fmt(run.angleDeg.toDouble(), 0)}°"); Stat("Accel", "${fmt(run.accelMs2.toDouble(), 1)}")
          }
          P("The acceleration (m/s²) is highest at the bottom of each swing and about 9.8 at rest.", VlColors.Muted)
        }
        run.checks.forEach { c -> Card(color = if (c.passed) VlColors.Paper else VlColors.Coral.copy(alpha = 0.18f)) { Text("${if (c.passed) "✓" else "✗"}  ${c.label}: ${c.detail}", fontWeight = FontWeight.Bold, color = VlColors.Ink); if (!c.passed && c.fix.isNotBlank()) P("Fix: ${c.fix}", VlColors.Ink) } }
        VlPrimaryButton("Stop and save", { j.stopTrial() }, Modifier.fillMaxWidth(), containerColor = VlColors.Coral)
      } else {
        VlPrimaryButton("Start measuring", { j.startTrial(false) }, Modifier.fillMaxWidth())
        if (debug) VlSecondaryButton("Simulate a swing (debug)", { j.startTrial(true) }, Modifier.fillMaxWidth())
      }
    }
    run.message?.let { VlBanner(it, color = if (it.startsWith("Trial saved")) VlColors.Grass else VlColors.Coral, icon = if (it.startsWith("Trial saved")) "✓" else "!") }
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
private fun AngleGraph(values: List<Float>) {
  Canvas(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(14.dp)).background(VlColors.Cream)) {
    val mid = size.height / 2
    drawLine(VlColors.Muted.copy(alpha = 0.4f), Offset(0f, mid), Offset(size.width, mid), 2f)
    if (values.size < 2) return@Canvas
    val scale = size.height / 2 / 20f // ±20 degrees
    val dx = size.width / 149f
    for (i in 1 until values.size) drawLine(VlColors.Coral, Offset((i - 1) * dx, mid - values[i - 1] * scale), Offset(i * dx, mid - values[i] * scale), 5f, StrokeCap.Round)
  }
}

// ---------- 5. See your prediction ----------

@Composable
private fun GhostPage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit, onOpenAr: () -> Unit) {
  val measured = s.trials.firstOrNull()
  StageScaffold(title, onClose, bottom = { DoneBar("Done: discover the law", true) { j.completeStage(StageKind.GHOST); onClose() } }) {
    Card {
      H("Your guess against the real pendulum")
      s.prediction.periodGuessS?.let { P("You guessed T = ${fmt(it)} s for a 30 cm pendulum.") }
      s.prediction.expectedS?.let { P("The formula says T = $it s.") }
      measured?.let { P("Your phone measured T = ${it.period} s at ${it.lengthCm} cm.") }
      s.prediction.periodVerdict?.let { P(when (it) { GuessVerdict.CLOSE -> "Your guess was close, so your pendulum and your guess stay almost in step."; GuessVerdict.TOO_HIGH -> "Your guess was slow, so the ghost pendulum would lag behind the real one."; GuessVerdict.TOO_LOW -> "Your guess was fast, so the ghost pendulum would swing ahead of the real one." }, VlColors.Muted) }
    }
    Card(color = VlColors.Sky.copy(alpha = 0.2f)) {
      H("See it in AR")
      P("In AR, two pendulums hang over your camera: the coral one is measured, the translucent blue one is your guess. If your guess was off they drift apart.")
      VlPrimaryButton("Open the AR stage", onOpenAr, Modifier.fillMaxWidth(), containerColor = VlColors.SkyDeep)
    }
  }
}

// ---------- 6. Discover the law ----------

@Composable
private fun DiscoverPage(title: String, s: JourneyUiState, onClose: () -> Unit) {
  StageScaffold(title, onClose, bottom = { DoneBar("Back to the chapter", true, onClose) }) {
    val fit = s.fit
    if (fit == null) { Card { P("Measure all three lengths first, then the graph appears here.") }; return@StageScaffold }
    Card {
      H("T against √L")
      P("If T is proportional to √L, the points lie on a straight line through the origin.", VlColors.Muted)
      PointsGraph(fit.points, fit.lineEnd)
    }
    fit.warning?.let { VlBanner(it, color = VlColors.Coral, icon = "!") }
    Card(color = if (fit.trusted) VlColors.Grass.copy(alpha = 0.2f) else VlColors.Paper) {
      H("What your numbers say")
      P("Slope of the line: k = ${fit.slope} s/√m   (r² = ${fit.rSquared})")
      P("g = 4π² / k² = ${fit.g} m/s²")
      P("Compared with 9.8 m/s²: ${fit.errorPercent}% off")
      s.record?.result?.let { P(it, VlColors.Muted) }
    }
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

// ---------- 7. Explore ----------

@Composable
private fun ExplorePage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit) {
  var tab by remember { mutableStateOf(0) }
  var picked by remember(tab) { mutableStateOf<Int?>(null) }
  var deeper by remember(tab) { mutableStateOf(false) }
  StageScaffold(title, onClose, bottom = { DoneBar("Done: why does it work?", true) { j.completeStage(StageKind.EXPLORE); onClose() } }) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      items(s.explore.size) { i -> VlPill(s.explore[i].title, Modifier.clickable { tab = i }, containerColor = if (i == tab) VlColors.Sun else VlColors.Paper) }
    }
    val t = s.explore.getOrNull(tab) ?: return@StageScaffold
    Card { H(t.title); P(t.idea); if (t.more.isNotBlank()) P(t.more, VlColors.Muted) }
    Card(color = VlColors.Sky.copy(alpha = 0.2f)) { H("Did you know?"); P(t.fact) }
    Card(color = VlColors.Grass.copy(alpha = 0.2f)) { H("Try it"); P(t.tryIt) }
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

// ---------- 8. Why? ----------

@Composable
private fun WhyPage(title: String, s: JourneyUiState, onClose: () -> Unit) {
  StageScaffold(title, onClose, bottom = { DoneBar("Back to the chapter", true, onClose) }) {
    val w = s.why
    if (w == null) { Card { P("Finish the measurements first.") }; return@StageScaffold }
    w.directionLine?.let { Card(color = VlColors.Sky.copy(alpha = 0.2f)) { H("Your prediction"); P(it) } }
    w.periodLine?.let { Card(color = VlColors.Sky.copy(alpha = 0.2f)) { H("Your guess for the period"); P(it) } }
    s.fit?.let { f -> Card { H("Your numbers"); P("Your measured g was ${f.g} m/s², ${f.errorPercent}% from 9.8."); f.warning?.let { P(it, VlColors.Coral) } } }
    Card { H("The big idea"); P(w.bigIdea) }
    Card(color = VlColors.Cream) { H("Remember"); w.remember.forEach { P("•  $it") } }
  }
}

// ---------- 9. Quiz ----------

@Composable
private fun QuizPage(title: String, s: JourneyUiState, j: JourneyController, onClose: () -> Unit) {
  val q = s.quiz
  StageScaffold(title, onClose, bottom = { DoneBar(if (q?.allAnswered == true) "Done: see your lab record" else "Answer all questions", q?.allAnswered == true, onClose) }) {
    if (q == null) { Card { P("No quiz for this chapter yet.") }; return@StageScaffold }
    q.questions.forEach { qu ->
      Card {
        VlPill("QUESTION ${qu.index + 1} OF ${q.questions.size}", containerColor = VlColors.Sun)
        Text(qu.question, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
        qu.options.forEachIndexed { i, o -> Choice(o, qu.chosen == i, if (qu.correct == i) true else if (qu.chosen == i) false else null) { if (qu.chosen == null) j.answerQuiz(qu.index, i) } }
        qu.explain?.let { P(it, VlColors.Muted) }
      }
    }
    if (q.allAnswered) VlBanner("Score: ${q.score} of ${q.questions.size}", color = VlColors.Grass, icon = "★")
  }
}

// ---------- 10. Lab record ----------

@Composable
private fun RecordPage(title: String, s: JourneyUiState, onClose: () -> Unit) {
  val r = s.record
  val context = LocalContext.current
  StageScaffold(title, onClose, bottom = {
    if (r != null) VlPrimaryButton("Share the record", { context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, r.plainText), "Share your lab record")) }, Modifier.fillMaxWidth())
  }) {
    if (r == null) { Card { P("The record appears once you have measured.") }; return@StageScaffold }
    Card {
      VlPill("PRACTICAL RECORD · PHYSICS", containerColor = VlColors.Sun)
      Text(r.title, style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
      P("Date: ${r.date}", VlColors.Muted)
    }
    @Composable fun Section(name: String, body: @Composable () -> Unit) = Card { Text(name, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp), color = VlColors.GrassDeep); body() }
    Section("AIM") { P(r.aim) }
    Section("APPARATUS") { P(r.apparatus) }
    Section("THEORY") { P(r.theory) }
    Section("PROCEDURE") { r.procedure.forEachIndexed { i, st -> P("${i + 1}. $st") } }
    if (r.observations.isNotEmpty()) {
      Section("OBSERVATIONS") {
        Row(Modifier.fillMaxWidth()) { listOf("No.", "L (cm)", "√L", "Swings", "T (s)", "T²").forEach { Text(it, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 12.sp, color = VlColors.Ink) } }
        r.observations.forEach { o -> Row(Modifier.fillMaxWidth()) { listOf("${o.no}", o.lengthCm, o.sqrtLength, "${o.swings}", o.period, o.periodSquared).forEach { Text(it, Modifier.weight(1f), fontSize = 12.sp, color = VlColors.Ink) } } }
        r.predictionLine?.let { P(it, VlColors.Muted) }
      }
      s.fit?.let { Section("GRAPH") { PointsGraph(it.points, it.lineEnd) } }
      Section("CALCULATION") { r.calculation.forEach { P(it) } }
      r.result?.let { Section("RESULT") { P(it) } }
    }
    Section("PRECAUTIONS AND SOURCES OF ERROR") { (r.precautions + r.sourcesOfError).forEach { P("•  $it") } }
  }
}
