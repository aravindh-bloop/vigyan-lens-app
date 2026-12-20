package `in`.synacle.vigyanlens.platform.ar.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import `in`.synacle.vigyanlens.platform.ar.api.HandsPort
import `in`.synacle.vigyanlens.platform.ar.api.HandsStatus
import `in`.synacle.vigyanlens.platform.ar.api.PinchPhase
import `in`.synacle.vigyanlens.platform.ar.api.SpotPort
import `in`.synacle.vigyanlens.platform.ar.api.SpotPortStatus
import `in`.synacle.vigyanlens.platform.ar.impl.OverlayPreview
import `in`.synacle.vigyanlens.platform.ar.impl.RoutedFrames
import `in`.synacle.vigyanlens.platform.ar.overlay.AirParticles
import `in`.synacle.vigyanlens.platform.ar.overlay.ArPart
import `in`.synacle.vigyanlens.platform.ar.overlay.ArXray
import `in`.synacle.vigyanlens.platform.ar.overlay.Callout
import `in`.synacle.vigyanlens.platform.ar.overlay.FanArt
import `in`.synacle.vigyanlens.platform.ar.overlay.FanArt.callout
import `in`.synacle.vigyanlens.platform.ar.overlay.FanArt.ghostRotor
import `in`.synacle.vigyanlens.platform.ar.overlay.FanArt.landingPulse
import `in`.synacle.vigyanlens.platform.ar.overlay.FanArt.reticle
import `in`.synacle.vigyanlens.platform.ar.overlay.FanArt.xrayPanel
import `in`.synacle.vigyanlens.platform.ar.overlay.FanPalette
import `in`.synacle.vigyanlens.platform.ar.overlay.GyroAnchor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

enum class FanArPhase { SCAN, ASK, TEACH }

/** A part of the real object, as the screen draws it (box = where it sits in the lesson's reference picture, fractions). */
data class FanArPart(val name: String, val role: String, val x0: Float, val y0: Float, val x1: Float, val y1: Float)

/** One piece of the "inside view" (pack units, y up). */
data class FanArXray(val label: String, val shape: String, val x: Float, val y: Float, val w: Float, val h: Float, val argb: Long, val spin: Boolean, val pulse: Boolean)

data class FanArQuiz(val index: Int, val count: Int, val question: String, val options: List<String>, val answerIndex: Int, val chosen: Int?, val explain: String, val score: Int)

/** Everything the Show & Learn AR screen shows; built from the view model by the caller (platform/ar does not know the domain). */
data class FanArUi(
  val phase: FanArPhase = FanArPhase.SCAN,
  val objectName: String? = null,
  val parts: List<FanArPart> = emptyList(),
  val xray: List<FanArXray> = emptyList(),
  val steps: List<String> = emptyList(),
  val step: Int = 0,
  val lookingConfidence: Float = 0f,
  val manualOffer: Boolean = false,
  val message: String? = null,
  val question: String = "",
  val askedQuestion: String? = null,
  val listening: Boolean = false,
  val voiceLevel: Float = 0f,
  val answer: String = "",
  /** "AI on your phone", "AI in the cloud", "From the fan lesson", or null while waiting. */
  val answerSource: String? = null,
  val answering: Boolean = false,
  val quiz: FanArQuiz? = null,
  val hasQuiz: Boolean = false,
  val muted: Boolean = false,
  val suggestions: List<String> = emptyList(),
)

/** What the screen asks the caller to do. */
interface FanArActions {
  fun onLooking(confidence: Float)
  fun onSpotted(label: String)
  fun teachAnyway()
  fun setQuestion(text: String)
  fun startVoice()
  fun stopVoice()
  fun submit()
  fun nextStep()
  fun prevStep()
  fun askAgain()
  fun scanAgain()
  fun openQuiz()
  fun answerQuiz(choice: Int)
  fun nextQuiz()
  fun closeQuiz()
  fun toggleMute()
  fun dismissMessage()
}

private val Ink = FanPalette.ink

/**
 * Show & Learn in AR, built like the chemistry and pendulum overlays: the CameraX picture behind, a Canvas on top anchored with the
 * rotation sensor, touch and (optionally) a hand pinch. SCAN: the object spotter looks a few times a second. ASK: a small bar with a text
 * box, a mic and quick questions. TEACH: everything else goes, and the lesson builds itself over the object: labels, ghost blades and
 * moving air, the motor cut-away, the "how it works" steps and the answer to the student's own question.
 */
@Composable
fun FanArScreen(ui: FanArUi, actions: FanArActions, spot: SpotPort?, hands: HandsPort?, onClose: () -> Unit) {
  val context = LocalContext.current
  var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
  val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
  LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
  Box(Modifier.fillMaxSize().background(Color(0xFF101A26))) {
    if (!granted) {
      Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Text("Allow the camera so I can see what you are showing me.", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Chip("Allow camera", true) { ask.launch(Manifest.permission.CAMERA) }
        Chip("Back", false, onClose)
      }
    } else Overlay(ui, actions, spot, hands, onClose)
  }
}

@Composable
private fun Chip(text: String, primary: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Box(
    Modifier.clip(shape).background(if (primary) FanPalette.found else Color.White).border(3.dp, Ink, shape).clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 7.dp),
    contentAlignment = Alignment.Center,
  ) { Text(text, fontWeight = FontWeight.ExtraBold, maxLines = 1, fontSize = 13.sp, color = if (primary) Color.White else Ink) }
}

@Composable
private fun GlassCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
  Box(modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.94f)).border(2.dp, Ink.copy(alpha = 0.15f), RoundedCornerShape(20.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) { content() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Overlay(ui: FanArUi, actions: FanArActions, spot: SpotPort?, hands: HandsPort?, onClose: () -> Unit) {
  val context = LocalContext.current
  val owner = LocalLifecycleOwner.current
  val density = LocalDensity.current.density
  val tm = rememberTextMeasurer()
  val fov = remember { GyroAnchor.fovLongDeg(context) }
  val phase by rememberUpdatedState(ui.phase)
  val act by rememberUpdatedState(actions)

  var vw by remember { mutableIntStateOf(1) }
  var vh by remember { mutableIntStateOf(1) }
  var focal by remember { mutableFloatStateOf(1000f) }
  var rot by remember { mutableStateOf<FloatArray?>(null) }
  var anchorW by remember { mutableStateOf<FloatArray?>(null) }
  var scale by remember { mutableFloatStateOf(1f) }
  var still by remember { mutableStateOf<Bitmap?>(null) }
  var frameNs by remember { mutableLongStateOf(0L) }
  var teachStartNs by remember { mutableLongStateOf(0L) }
  var selected by remember { mutableStateOf<Int?>(null) }
  var showXray by remember { mutableStateOf(true) }
  var handsOn by remember { mutableStateOf(false) }
  var callouts by remember { mutableStateOf<List<Callout>>(emptyList()) }
  val air = remember { AirParticles() }
  val spotStatus = spot?.status?.collectAsState()?.value ?: SpotPortStatus.UNAVAILABLE
  val handStatus = hands?.status?.collectAsState()?.value ?: HandsStatus.OFF

  // One camera binding; its frames go to the spotter while scanning and to hand tracking while teaching.
  val routed = remember { RoutedFrames() }
  val preview = remember { OverlayPreview(context, owner, routed) { } }
  DisposableEffect(Unit) { preview.start(); onDispose { preview.close() } }
  LaunchedEffect(ui.phase, handsOn) {
    val spotting = ui.phase == FanArPhase.SCAN
    routed.target = if (spotting) spot?.frames else if (ui.phase == FanArPhase.TEACH && handsOn) hands?.frames else null
    spot?.setEnabled(spotting)
    hands?.setEnabled(ui.phase == FanArPhase.TEACH && handsOn)
  }
  DisposableEffect(Unit) { onDispose { spot?.setEnabled(false); hands?.setEnabled(false); routed.target = null } }

  // Rotation sensor for anchoring.
  DisposableEffect(Unit) {
    val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val sensor = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val tmp = FloatArray(9)
    val listener = object : SensorEventListener {
      override fun onSensorChanged(e: SensorEvent) { SensorManager.getRotationMatrixFromVector(tmp, e.values); rot = tmp.copyOf() }
      override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
    }
    if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
    onDispose { sm.unregisterListener(listener) }
  }

  // What the spotter sees: the ring while scanning, and the moment it is sure.
  LaunchedEffect(spot) {
    spot?.sighting?.collect { s ->
      if (phase != FanArPhase.SCAN) return@collect
      act.onLooking(s.confidence)
      if (s.stable && s.label != null) act.onSpotted(s.label)
    }
  }

  // Entering ASK (spotted or "teach me anyway"): keep a still of the moment and anchor the lesson where the camera points now.
  LaunchedEffect(ui.phase) {
    when (ui.phase) {
      FanArPhase.SCAN -> { anchorW = null; still = null; selected = null; scale = 1f; teachStartNs = 0L }
      FanArPhase.ASK -> {
        if (still == null) still = runCatching { preview.view.bitmap }.getOrNull()
        if (anchorW == null) rot?.let { anchorW = GyroAnchor.unproject(it, 0f, 0.02f) }
      }
      FanArPhase.TEACH -> { teachStartNs = 0L; selected = null; if (anchorW == null) rot?.let { anchorW = GyroAnchor.unproject(it, 0f, 0.02f) } }
    }
  }

  // One frame loop: time, air particles, hand pinch on labels.
  LaunchedEffect(Unit) {
    var last = 0L
    var routedCmd: Any? = null
    while (true) {
      withFrameNanos { ns ->
        val dt = if (last == 0L) 0f else ((ns - last) / 1e9f).coerceAtMost(0.1f)
        last = ns
        frameNs = ns
        if (phase == FanArPhase.TEACH && teachStartNs == 0L) teachStartNs = ns
        air.step(dt, 1f)
        val cmd = hands?.interaction?.command
        if (handsOn && cmd != null && cmd !== routedCmd) {
          routedCmd = cmd
          if (cmd.phase == PinchPhase.START) {
            val p = Offset(cmd.x * vw, cmd.y * vh)
            callouts.minByOrNull { hypot(it.point.x - p.x, it.point.y - p.y) }?.let { c ->
              if (c.hit(p, 60f * density) || hypot(c.point.x - p.x, c.point.y - p.y) < 90f * density) selected = c.index
            }
          }
        }
      }
    }
  }

  val tS = frameNs / 1e9f
  val teachS = if (teachStartNs == 0L) 0f else (frameNs - teachStartNs) / 1e9f
  val center: Offset? = run {
    val rr = rot ?: return@run null
    val w = anchorW ?: return@run null
    GyroAnchor.project(rr, w)?.let { Offset(vw / 2f + focal * it[0], vh / 2f - focal * it[1]) }
  }
  val radius = 0.27f * min(vw, vh) * scale
  val stepText = ui.steps.getOrNull(ui.step)
  val lit = FanArt.mentioned(stepText, ui.parts.map { it.name } + ui.xray.map { it.label })

  Box(Modifier.fillMaxSize().onSizeChanged { vw = it.width; vh = it.height; focal = GyroAnchor.focalPx(max(it.width, it.height).toFloat(), fov) }) {
    AndroidView(factory = { preview.view }, modifier = Modifier.fillMaxSize())
    Canvas(
      Modifier.fillMaxSize().pointerInput(ui.phase) {
        if (ui.phase != FanArPhase.TEACH) return@pointerInput
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          val hit = callouts.firstOrNull { it.hit(down.position, 12f * density) }
          var moved = false
          var pinch0 = 0f; var scale0 = scale
          var grab = center?.let { it - down.position } ?: Offset.Zero
          do {
            val ev = awaitPointerEvent()
            val pts = ev.changes.filter { it.pressed }
            if (pts.size >= 2) {
              val d = hypot(pts[0].position.x - pts[1].position.x, pts[0].position.y - pts[1].position.y)
              if (pinch0 == 0f) { pinch0 = d.coerceAtLeast(1f); scale0 = scale } else scale = (scale0 * d / pinch0).coerceIn(0.5f, 2.5f)
              moved = true
            } else if (pts.size == 1 && pinch0 == 0f) {
              val p = pts[0].position
              if (hypot(p.x - down.position.x, p.y - down.position.y) > 14f * density) moved = true
              if (moved && hit == null) rot?.let { r -> val q = p + grab; anchorW = GyroAnchor.unproject(r, (q.x - vw / 2f) / focal, -(q.y - vh / 2f) / focal) }
            }
            ev.changes.forEach { it.consume() }
          } while (ev.changes.any { it.pressed })
          if (!moved && hit != null) selected = if (selected == hit.index) null else hit.index
          if (!moved && hit == null) selected = null
          grab = Offset.Zero
        }
      },
    ) {
      when (ui.phase) {
        FanArPhase.SCAN -> reticle(Offset(size.width / 2, size.height * 0.46f), min(size.width, size.height) * 0.3f, tS, ui.lookingConfidence, false)
        FanArPhase.ASK -> {
          val c = center ?: Offset(size.width / 2, size.height * 0.4f)
          reticle(c, min(size.width, size.height) * 0.3f, tS, 1f, true)
        }
        FanArPhase.TEACH -> {
          val c = center ?: return@Canvas
          landingPulse(c, radius, teachS / 0.8f)
          val rotorIn = FanArt.ease((teachS - 0.9f) / 0.8f)
          val bladesLit = lit.any { it.contains("blade", ignoreCase = true) }
          ghostRotor(c, radius, FanArt.spinDeg(tS, 220f), 0.55f, rotorIn, bladesLit)
          with(air) { draw(c, radius, 0.55f, rotorIn * (if (lit.any { it.contains("air", true) } || ui.step >= 3) 1f else 0.55f)) }
          // The cut-away sits just above the step card; labels stay between the answer card and it.
          val xw = min(size.width * 0.92f, 880f); val xh = min(size.height * 0.21f, 500f)
          val xtl = Offset((size.width - xw) / 2, size.height * 0.64f - xh)
          val laid = FanArt.layoutCallouts(
            ui.parts.map { ArPart(it.name, it.role, it.x0, it.y0, it.x1, it.y1) }, c, radius, size.width, size.height, tm,
            top = size.height * 0.22f, bottom = if (showXray) xtl.y - 8f else size.height * 0.64f,
          )
          if (laid != callouts) callouts = laid
          laid.forEach { co -> callout(co, tm, FanArt.ease((teachS - 0.6f - co.index * 0.35f) / 0.5f), co.name in lit, selected == co.index) }
          if (showXray) {
            xrayPanel(
              xtl, Size(xw, xh),
              ui.xray.filter { it.shape != "box" || !it.label.equals("Blade", true) }.map { ArXray(it.label, it.shape, it.x, it.y, it.w, it.h, Color(it.argb), it.spin, it.pulse) },
              tS, lit, tm, FanArt.ease((teachS - 2.4f) / 0.7f),
            )
          }
          val cmd = hands?.interaction?.command
          if (handsOn && cmd != null && cmd.phase != PinchPhase.CANCEL) {
            val p = Offset(cmd.x * size.width, cmd.y * size.height)
            val pinching = cmd.phase == PinchPhase.START || cmd.phase == PinchPhase.HOLD
            drawCircle(Color.White.copy(alpha = if (pinching) 0.85f else 0.3f), 26f, p)
            drawCircle(if (pinching) FanPalette.accent else Color.White, 26f, p, style = androidx.compose.ui.graphics.drawscope.Stroke(5f))
          }
        }
      }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
      // ---- top ----
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
          Chip("‹ Back", false, onClose)
          when (ui.phase) {
            FanArPhase.SCAN -> GlassCard(Modifier.weight(1f)) {
              Text(
                when (spotStatus) {
                  SpotPortStatus.LOADING -> "Getting ready to look…"
                  SpotPortStatus.UNAVAILABLE -> "The object finder is not set up on this phone. Tap \"This is a fan\" below."
                  else -> "Point the camera at a fan. I will spot it."
                },
                fontWeight = FontWeight.Bold, color = Ink, fontSize = 14.sp,
              )
            }
            FanArPhase.ASK -> Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              still?.let { Image(it.asImageBitmap(), "What you showed", Modifier.size(56.dp, 72.dp).clip(RoundedCornerShape(10.dp)).border(2.dp, Color.White, RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop) }
              GlassCard { Text("✓ ${ui.objectName ?: "Object"} spotted. Ask me anything about it.", fontWeight = FontWeight.ExtraBold, color = Ink, fontSize = 14.sp) }
            }
            FanArPhase.TEACH -> Spacer(Modifier.weight(1f))
          }
        }
        AnimatedVisibility(ui.phase == FanArPhase.TEACH && ui.askedQuestion != null, enter = fadeIn() + slideInVertically { -it / 2 }, exit = fadeOut()) {
          GlassCard(Modifier.fillMaxWidth().heightIn(max = 200.dp)) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("You asked: ${ui.askedQuestion}", color = Ink.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.weight(1f))
                ui.answerSource?.let { Text(it, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(50)).background(Ink).padding(horizontal = 8.dp, vertical = 3.dp)) }
              }
              Text(if (ui.answer.isEmpty()) (if (ui.answering) "Thinking…" else "") else ui.answer, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
          }
        }
      }

      // ---- middle: a selected label's fact ----
      if (ui.phase == FanArPhase.TEACH) {
        val sel = callouts.firstOrNull { it.index == selected }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
          if (sel != null) GlassCard(Modifier.width(300.dp)) { Column { Text(sel.name, fontWeight = FontWeight.ExtraBold, color = Ink); Text(sel.role, color = Ink, fontSize = 14.sp) } }
        }
      }

      // ---- bottom ----
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ui.message?.let { m -> GlassCard(Modifier.fillMaxWidth().clickable { actions.dismissMessage() }) { Text(m, color = Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp) } }
        when (ui.phase) {
          FanArPhase.SCAN -> Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(
              if (ui.lookingConfidence > 0.05f) "Looking… ${(ui.lookingConfidence * 100).toInt()}% sure it is a fan" else "Looking…",
              color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp,
              modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 14.dp, vertical = 6.dp),
            )
            if (ui.manualOffer || spotStatus == SpotPortStatus.UNAVAILABLE) {
              Chip("This is a fan, teach me", true) { actions.teachAnyway() }
              Text("For now I can teach fans. More objects will come.", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
            }
          }
          FanArPhase.ASK -> AskBar(ui, actions)
          FanArPhase.TEACH -> {
            if (ui.quiz != null) QuizCard(ui.quiz, actions)
            else if (stepText != null) GlassCard(Modifier.fillMaxWidth()) {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("How it works · step ${ui.step + 1} of ${ui.steps.size}", color = FanPalette.ink.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(stepText, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Chip("‹", false) { actions.prevStep() }
                  Chip("›", true) { actions.nextStep() }
                }
              }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Chip("Ask again", true) { actions.askAgain() }
              if (ui.hasQuiz && ui.quiz == null) Chip("Quick check", false) { actions.openQuiz() }
              Chip(if (showXray) "Hide inside" else "Show inside", false) { showXray = !showXray }
              if (hands != null) Chip(if (handsOn) "Hand: on" else "Use my hand", handsOn) { handsOn = !handsOn }
              Chip(if (ui.muted) "🔇 Sound off" else "🔊 Sound on", false) { actions.toggleMute() }
              Chip("Scan again", false) { actions.scanAgain() }
            }
            if (handsOn && handStatus != HandsStatus.TRACKING) Text(
              when (handStatus) { HandsStatus.UNAVAILABLE -> "Hand tracking could not start."; HandsStatus.PAUSED_HOT -> "Hand tracking paused: the phone is too warm."; else -> "Show your hand, then pinch a label." },
              color = Color.White, fontSize = 12.sp,
            )
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AskBar(ui: FanArUi, actions: FanArActions) {
  val context = LocalContext.current
  val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> if (ok) actions.startVoice() }
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      ui.suggestions.forEach { s -> Chip(s, false) { actions.setQuestion(s); actions.submit() } }
    }
    Row(
      Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Color.White).border(3.dp, Ink, RoundedCornerShape(28.dp)).padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      OutlinedTextField(
        ui.question, { actions.setQuestion(it) },
        placeholder = { Text(if (ui.listening) "Listening…" else "Ask about this ${ui.objectName?.lowercase() ?: "object"}…", fontSize = 14.sp) },
        modifier = Modifier.weight(1f), singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { actions.submit() }),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent),
      )
      val ring = 44.dp + (ui.voiceLevel * 10).dp
      Box(
        Modifier.size(ring).clip(CircleShape).background(if (ui.listening) Color(0xFFFF5A4E) else FanPalette.scan).clickable {
          if (ui.listening) actions.stopVoice()
          else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) actions.startVoice()
          else mic.launch(Manifest.permission.RECORD_AUDIO)
        },
        contentAlignment = Alignment.Center,
      ) { Text(if (ui.listening) "■" else "🎤", fontSize = 18.sp, color = Color.White) }
      Box(Modifier.size(44.dp).clip(CircleShape).background(FanPalette.found).clickable { actions.submit() }, contentAlignment = Alignment.Center) {
        Text("➤", fontSize = 18.sp, color = Color.White, fontWeight = FontWeight.ExtraBold)
      }
    }
    Spacer(Modifier.height(2.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { Chip("Scan again", false) { actions.scanAgain() } }
  }
}

@Composable
private fun QuizCard(q: FanArQuiz, actions: FanArActions) {
  GlassCard(Modifier.fillMaxWidth()) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("Quick check · ${q.index + 1} of ${q.count}", color = Ink.copy(alpha = 0.6f), fontSize = 12.sp, fontWeight = FontWeight.Bold)
      Text(q.question, color = Ink, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
      q.options.forEachIndexed { i, o ->
        val bg = when { q.chosen == null -> Color.White; i == q.answerIndex -> Color(0xFFD7F5C2); i == q.chosen -> Color(0xFFFFD6D1); else -> Color.White }
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(bg).border(2.dp, Ink.copy(alpha = 0.3f), RoundedCornerShape(14.dp)).clickable { actions.answerQuiz(i) }.padding(10.dp)) {
          Text(o, color = Ink, fontSize = 14.sp)
        }
      }
      if (q.chosen != null) {
        Text(q.explain, color = Ink, fontSize = 13.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Chip(if (q.index + 1 < q.count) "Next question" else "Done (${q.score} of ${q.count})", true) { actions.nextQuiz() }
        }
      } else Chip("Close", false) { actions.closeQuiz() }
    }
  }
}
