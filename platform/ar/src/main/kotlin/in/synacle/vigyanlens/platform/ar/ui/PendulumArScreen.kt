package `in`.synacle.vigyanlens.platform.ar.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import `in`.synacle.vigyanlens.platform.ar.api.HandsPort
import `in`.synacle.vigyanlens.platform.ar.api.HandsStatus
import `in`.synacle.vigyanlens.platform.ar.api.PinchPhase
import `in`.synacle.vigyanlens.platform.ar.impl.OverlayPreview
import `in`.synacle.vigyanlens.platform.ar.overlay.BobKind
import `in`.synacle.vigyanlens.platform.ar.overlay.GyroAnchor
import `in`.synacle.vigyanlens.platform.ar.overlay.Palette
import `in`.synacle.vigyanlens.platform.ar.overlay.PendulumArt.pendulum
import `in`.synacle.vigyanlens.platform.ar.overlay.PendulumArt.pivotPin
import `in`.synacle.vigyanlens.platform.ar.overlay.PendulumArt.plumb
import `in`.synacle.vigyanlens.platform.ar.overlay.PendulumArt.protractor
import `in`.synacle.vigyanlens.platform.ar.overlay.PendulumArt.rigBar
import `in`.synacle.vigyanlens.platform.ar.overlay.PendulumArt.trail
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val Ink = Palette.ink

/**
 * The pendulums on the camera, as a 2D overlay. The CameraX picture is the background. On top, two beautifully drawn pendulums hang from a
 * small lab rig: a polished copper ball swinging with the period the phone measured, and a blue crystal ball with the student's guess. The
 * rig is anchored with the gyroscope, so it stays fixed in the room as the phone turns, and the string always hangs towards the real down.
 * Grab a ball with a touch or a pinch of your hand (MediaPipe), pull it back and let go: both start swinging from that angle at the same
 * instant, and a wrong guess drifts out of step. Drag elsewhere to carry the rig, pinch with two fingers to resize.
 * No ARCore: only the camera, the rotation sensor and (optionally) hand tracking.
 */
@Composable
fun PendulumArScreen(lengthM: Float, measuredPeriodS: Float, guessPeriodS: Float?, hands: HandsPort? = null, onClose: () -> Unit) {
  val context = LocalContext.current
  var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
  val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
  LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
  Box(Modifier.fillMaxSize().background(Color(0xFF101A26))) {
    if (!granted) {
      Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Text("Allow the camera to see the pendulums in your room.", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Chip("Allow camera", true) { ask.launch(Manifest.permission.CAMERA) }
        Chip("Back", false, onClose)
      }
    } else Overlay(lengthM, measuredPeriodS, guessPeriodS, hands, onClose)
  }
}

@Composable
private fun Chip(text: String, primary: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Box(
    Modifier.clip(shape).background(if (primary) Color(0xFF58CC02) else Color.White).border(3.dp, Ink, shape).clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 7.dp),
    contentAlignment = Alignment.Center,
  ) { Text(text, fontWeight = FontWeight.ExtraBold, maxLines = 1, fontSize = 13.sp, color = if (primary) Color.White else Ink) }
}

/** The pendulum rig: geometry, timing and gestures. Main thread only, except [r], which the sensor callback replaces. */
private class Rig(val lengthM: Float, val measured: Float, val guess: Float?, val density: Float) {
  @Volatile var r: FloatArray? = null
  var vw = 1; var vh = 1
  var f = 1000f
  var pivotW: FloatArray? = null
  var scale = 1f
  var showGuess = true
  var paused = false
  private var pausedAt = 0L
  private var pausedTotal = 0L
  var holding = false
  var heldAngle = 0f // radians, 0 is straight down, positive to the right
  private val amp = floatArrayOf(Math.toRadians(14.0).toFloat(), Math.toRadians(14.0).toFloat())
  private val tr = floatArrayOf(0f, 0f)
  val trails = listOf(ArrayDeque<Offset>(), ArrayDeque<Offset>())
  private var lastFrameNs = 0L

  val period get() = floatArrayOf(measured, guess ?: measured)
  val xOffM get() = floatArrayOf(if (guess != null) -0.10f else 0f, 0.10f)
  val count get() = if (guess != null && showGuess) 2 else 1
  val pxPerM get() = f * scale // pendulum is imagined 1 m away

  fun nowS(frameNs: Long): Float = ((if (paused) pausedAt else frameNs) - pausedTotal) / 1e9f

  fun setPause(p: Boolean, frameNs: Long) {
    if (p == paused) return
    if (p) pausedAt = frameNs else pausedTotal += frameNs - pausedAt
    paused = p
  }

  fun angle(i: Int, t: Float): Float = if (holding) heldAngle else amp[i] * cos((2 * PI * (t - tr[i]) / period[i]).toFloat())

  fun swingAgain(t: Float) { for (i in 0..1) { amp[i] = Math.toRadians(14.0).toFloat(); tr[i] = t }; holding = false; trails.forEach { it.clear() } }

  fun letGo(t: Float) { for (i in 0..1) { amp[i] = heldAngle; tr[i] = t }; holding = false }

  // ---- geometry: world <-> screen ----

  fun centreOnScreen(): Offset? {
    val rr = r ?: return null
    val w = pivotW ?: return null
    val p = GyroAnchor.project(rr, w) ?: return null
    return Offset(vw / 2f + f * p[0], vh / 2f - f * p[1])
  }

  fun place(atX: Float = vw / 2f, atY: Float = vh * 0.30f) {
    val rr = r ?: return
    pivotW = GyroAnchor.unproject(rr, (atX - vw / 2f) / f, -(atY - vh / 2f) / f)
  }

  val rollDeg get() = r?.let { GyroAnchor.rollDeg(it) } ?: 0f

  /** Rig coordinates (upright, relative to the rig centre) to the screen. */
  fun toScreen(c: Offset, q: Offset): Offset {
    val a = Math.toRadians(rollDeg.toDouble())
    return Offset(c.x + q.x * cos(a).toFloat() - q.y * sin(a).toFloat(), c.y + q.x * sin(a).toFloat() + q.y * cos(a).toFloat())
  }

  fun toRig(c: Offset, s: Offset): Offset {
    val a = Math.toRadians(-rollDeg.toDouble())
    val dx = s.x - c.x; val dy = s.y - c.y
    return Offset(dx * cos(a).toFloat() - dy * sin(a).toFloat(), dx * sin(a).toFloat() + dy * cos(a).toFloat())
  }

  val lengthPx get() = lengthM * pxPerM
  val bobR get() = max(0.034f * pxPerM, 26f * density)

  fun pivotRig(i: Int) = Offset(xOffM[i] * pxPerM, 0f)

  fun bobRig(i: Int, t: Float): Offset { val th = angle(i, t); return pivotRig(i) + Offset(lengthPx * sin(th), lengthPx * cos(th)) }

  // ---- gestures ----

  private enum class Mode { NONE, BOB, MOVE }

  private var mode = Mode.NONE
  private var grabOffset = Offset.Zero
  private var pinch0 = 0f
  private var scale0 = 1f

  /** Returns the index of the pendulum whose ball is under [p], or null. */
  fun hitBob(p: Offset, t: Float, slop: Float): Int? {
    val c = centreOnScreen() ?: return null
    return (0 until count).firstOrNull { i -> hypot(toScreen(c, bobRig(i, t)).x - p.x, toScreen(c, bobRig(i, t)).y - p.y) < slop }
  }

  /** A touch anywhere in the open space under the bar grabs the nearest ball, so a moving ball is easy to catch. */
  fun nearestBelowBar(p: Offset, t: Float): Int? {
    val c = centreOnScreen() ?: return null
    val q = toRig(c, p)
    if (q.y < 24f * density || hypot(q.x, q.y - lengthPx * 0.6f) > lengthPx * 1.3f + 120f * density) return null
    return (0 until count).minByOrNull { i -> val b = bobRig(i, t); hypot(b.x - q.x, b.y - q.y) }
  }

  /** The angle of a point on the screen as seen from pendulum [i]'s pin, in radians (0 = straight down). */
  fun angleAt(i: Int, p: Offset): Float {
    val c = centreOnScreen() ?: return 0f
    val q = toRig(c, p) - pivotRig(i)
    return atan2(q.x, q.y).coerceIn(-1.05f, 1.05f) // up to about 60 degrees
  }

  fun touchDown(p: Offset, t: Float) {
    val hit = hitBob(p, t, 70f * density) ?: nearestBelowBar(p, t)
    if (hit != null) { mode = Mode.BOB; holding = true; heldAngle = angleAt(hit, p); grabIndex = hit }
    else { mode = Mode.MOVE; grabOffset = centreOnScreen()?.let { it - p } ?: Offset.Zero }
  }

  private var grabIndex = 0

  fun touchMove(p: Offset) {
    when (mode) {
      Mode.BOB -> heldAngle = angleAt(grabIndex, p)
      Mode.MOVE -> { val q = p + grabOffset; place(q.x, q.y) }
      Mode.NONE -> Unit
    }
  }

  fun touchUp(t: Float) { if (mode == Mode.BOB) letGo(t); mode = Mode.NONE }

  fun pinchStart(d: Float) { pinch0 = d.coerceAtLeast(1f); scale0 = scale; if (mode == Mode.BOB) { /* keep holding with the first finger lifted off */ } }

  fun pinchMove(d: Float) { scale = (scale0 * d / pinch0).coerceIn(0.5f, 3f) }

  // ---- hand input ----

  private var handGrab = false
  private var handTarget = 0f // hand results arrive only a few times a second, so the held ball eases towards the latest one

  var handNear = false; private set
  private var handLostAt = -1f

  /**
   * Forgiving grab. A pinch that starts anywhere near a ball, or that is already closed when it moves onto one, takes the nearest ball.
   * Losing the hand for a moment (the camera only sees it a few times a second) does not drop the ball; only opening the fingers
   * or a long loss does.
   */
  fun hand(phase: PinchPhase, p: Offset, t: Float) {
    if (phase != PinchPhase.CANCEL) handLostAt = -1f
    when (phase) {
      PinchPhase.START, PinchPhase.HOLD -> {
        if (!handGrab) {
          val hit = hitBob(p, t, 130f * density) ?: nearestBelowBar(p, t)
          if (hit != null) { handGrab = true; holding = true; grabIndex = hit; heldAngle = angleAt(hit, p); handTarget = heldAngle }
        } else handTarget = angleAt(grabIndex, p)
      }
      PinchPhase.RELEASE -> if (handGrab) { handGrab = false; letGo(t) }
      PinchPhase.CANCEL -> if (handGrab && handLostAt < 0f) handLostAt = t
      PinchPhase.OPEN -> handNear = hitBob(p, t, 130f * density) != null
    }
    if (phase != PinchPhase.OPEN) handNear = handGrab || hitBob(p, t, 130f * density) != null
  }

  fun recordTrails(t: Float, frameNs: Long) {
    if (handGrab && handLostAt >= 0f && t - handLostAt > 0.8f) { handGrab = false; letGo(t) }
    if (handGrab && holding) heldAngle += (handTarget - heldAngle) * 0.3f
    if (paused || frameNs == lastFrameNs) return
    lastFrameNs = frameNs
    for (i in 0 until count) { val tr = trails[i]; tr.addLast(bobRig(i, t)); if (tr.size > 26) tr.removeFirst() }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Overlay(lengthM: Float, measured: Float, guess: Float?, hands: HandsPort?, onClose: () -> Unit) {
  val context = LocalContext.current
  val owner = LocalLifecycleOwner.current
  val density = LocalDensity.current.density
  val tm = rememberTextMeasurer()
  val rig = remember { Rig(lengthM, measured, guess, density) }
  val fov = remember { GyroAnchor.fovLongDeg(context) }
  var frameNs by remember { mutableLongStateOf(0L) }
  var paused by remember { mutableStateOf(false) }
  var showGuess by remember { mutableStateOf(true) }
  var handsOn by remember { mutableStateOf(false) }
  var hasSensor by remember { mutableStateOf(true) }
  var placedTick by remember { mutableIntStateOf(0) }
  val handStatus = hands?.status?.collectAsState()?.value ?: HandsStatus.OFF

  rig.showGuess = showGuess

  // The camera picture, and the camera frames for hand tracking (the tracker only takes them while it is on).
  val preview = remember { OverlayPreview(context, owner, hands?.frames) { } }
  DisposableEffect(Unit) { preview.start(); onDispose { preview.close() } }

  // The rotation sensor: registered while this screen is up, released when it goes.
  DisposableEffect(Unit) {
    val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val sensor = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val tmp = FloatArray(9)
    val listener = object : SensorEventListener {
      override fun onSensorChanged(e: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(tmp, e.values)
        rig.r = tmp.copyOf()
      }
      override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
    }
    if (sensor == null) hasSensor = false else sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
    onDispose { sm.unregisterListener(listener) }
  }

  DisposableEffect(handsOn) { hands?.setEnabled(handsOn); onDispose { if (handsOn) hands?.setEnabled(false) } }

  // One loop drives the animation, the hand input and the trails.
  LaunchedEffect(Unit) {
    var routed: Any? = null
    while (true) {
      androidx.compose.runtime.withFrameNanos { ns ->
        rig.setPause(paused, ns)
        frameNs = ns
        if (rig.pivotW == null && rig.r != null && rig.vw > 1) { rig.place(); rig.swingAgain(rig.nowS(ns)); placedTick++ }
        val t = rig.nowS(ns)
        val cmd = hands?.interaction?.command
        if (handsOn && cmd != null && cmd !== routed) { routed = cmd; rig.hand(cmd.phase, Offset(cmd.x * rig.vw, cmd.y * rig.vh), t) }
        rig.recordTrails(t, ns)
      }
    }
  }

  Box(
    Modifier.fillMaxSize().onSizeChanged { rig.vw = it.width; rig.vh = it.height; rig.f = GyroAnchor.focalPx(max(it.width, it.height).toFloat(), fov) },
  ) {
    AndroidView(factory = { preview.view }, modifier = Modifier.fillMaxSize())
    Canvas(
      Modifier.fillMaxSize().pointerInput(Unit) {
        awaitEachGesture {
          val down = awaitFirstDown(requireUnconsumed = false)
          val t = rig.nowS(frameNs)
          rig.touchDown(down.position, t)
          var pinching = false
          do {
            val ev = awaitPointerEvent()
            val pts = ev.changes.filter { it.pressed }
            if (pts.size >= 2) {
              val d = hypot(pts[0].position.x - pts[1].position.x, pts[0].position.y - pts[1].position.y)
              if (!pinching) { pinching = true; rig.pinchStart(d) } else rig.pinchMove(d)
            } else if (pts.size == 1 && !pinching) rig.touchMove(pts[0].position)
            ev.changes.forEach { it.consume() }
          } while (ev.changes.any { it.pressed })
          rig.touchUp(rig.nowS(frameNs))
        }
      },
    ) {
      val ns = frameNs
      val t = rig.nowS(ns)
      val c = rig.centreOnScreen()
      if (c != null) {
        val ppm = rig.pxPerM
        val r = rig.bobR
        rotate(rig.rollDeg, c) {
          // everything below is drawn in the upright rig frame; rotate() turns it so that down is the real down
          val measuredPivot = c + rig.pivotRig(0)
          protractor(measuredPivot, rig.lengthPx * 0.62f, 30, Math.toDegrees(rig.angle(0, t).toDouble()).toFloat(), tm, Palette.copper)
          for (i in 0 until rig.count) plumb(c + rig.pivotRig(i), rig.lengthPx * 1.15f)
          rigBar(c, (0.10f + 0.085f) * ppm, max(0.016f * ppm, 11f * density))
          for (i in rig.count - 1 downTo 0) {
            val kind = if (i == 0) BobKind.COPPER else BobKind.CRYSTAL
            trail(rig.trails[i].map { c + it }, if (i == 0) Palette.copper else Palette.crystal, r * 0.5f)
            pendulum(c + rig.pivotRig(i), c + rig.bobRig(i, t), r, kind, dashedThread = i == 1)
          }
          for (i in 0 until rig.count) pivotPin(c + rig.pivotRig(i), max(0.011f * ppm, 8f * density))
        }
        // labels stay upright, under each ball; the second one drops lower when the first is in its way
        var prevRight = -1f; var prevLeft = 0f; var dropY = 0f
        for (i in 0 until rig.count) {
          val b = rig.toScreen(c, rig.bobRig(i, t))
          val text = if (i == 0) "Measured  ${"%.2f".format(measured)} s" else "Your guess  ${"%.2f".format(guess ?: 0f)} s"
          val layout = tm.measure(text, TextStyle(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color.White))
          val w = layout.size.width + 28f; val h = layout.size.height + 14f
          val left = (b.x - w / 2).coerceIn(6f, (rig.vw - w - 6f).coerceAtLeast(6f)); val right = left + w
          dropY = if (i > 0 && left < prevRight && right > prevLeft) h + 8f else 0f
          prevLeft = left; prevRight = right
          val tl = Offset(left, b.y + r + 20f + dropY)
          drawRoundRect(if (i == 0) Palette.copperDark.copy(alpha = 0.92f) else Palette.crystalDark.copy(alpha = 0.92f), tl, Size(w, h), androidx.compose.ui.geometry.CornerRadius(h / 2))
          drawRoundRect(Color.White.copy(alpha = 0.85f), tl, Size(w, h), androidx.compose.ui.geometry.CornerRadius(h / 2), style = Stroke(2.5f))
          drawText(layout, topLeft = tl + Offset(14f, 7f))
        }
        if (rig.holding) {
          val deg = Math.toDegrees(rig.heldAngle.toDouble()).toInt()
          drawText(tm, "${abs(deg)}°", c + Offset(-40f, -rig.lengthPx * 0.5f - 90f), TextStyle(fontSize = 34.sp, fontWeight = FontWeight.ExtraBold, color = Color.White))
        }
      }
      if (rig.r != null && rig.pivotW != null) {
        val margin = 40f
        val off = c == null || c.x < -margin || c.x > rig.vw + margin || c.y < -margin || c.y > rig.vh + margin
        if (off) {
          // an arrow at the edge of the screen pointing the way to the pendulums
          val w = rig.pivotW!!
          val rr = rig.r!!
          val dev = floatArrayOf(rr[0] * w[0] + rr[3] * w[1] + rr[6] * w[2], rr[1] * w[0] + rr[4] * w[1] + rr[7] * w[2])
          val ang = atan2(-dev[1], dev[0]) // screen direction: x right, y down
          val centre = Offset(rig.vw / 2f, rig.vh / 2f)
          val tip = centre + Offset(cos(ang) * rig.vw * 0.40f, sin(ang) * rig.vh * 0.36f)
          val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(tip.x + cos(ang) * 34f, tip.y + sin(ang) * 34f)
            lineTo(tip.x - cos(ang) * 20f - sin(ang) * 30f, tip.y - sin(ang) * 20f + cos(ang) * 30f)
            lineTo(tip.x - cos(ang) * 20f + sin(ang) * 30f, tip.y - sin(ang) * 20f - cos(ang) * 30f)
            close()
          }
          drawPath(path, Palette.copper); drawPath(path, Color.White, style = Stroke(4f))
          drawText(tm, "Pendulums", tip + Offset(-48f, 44f), TextStyle(fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color.White))
        }
      }
      // the hand: a ring where the index finger and thumb meet, filled while pinching
      val cmd = hands?.interaction?.command
      if (handsOn && cmd != null && cmd.phase != PinchPhase.CANCEL) {
        val p = Offset(cmd.x * rig.vw, cmd.y * rig.vh)
        val pinching = cmd.phase == PinchPhase.START || cmd.phase == PinchPhase.HOLD
        val ringR = if (rig.handNear && !pinching) 40f else 28f
        drawCircle(Color.White.copy(alpha = if (pinching) 0.85f else 0.25f), ringR, p)
        drawCircle(if (pinching) Palette.copper else if (rig.handNear) Color(0xFF58CC02) else Color.White, ringR, p, style = Stroke(if (rig.handNear) 7f else 5f))
      }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Chip("‹ Back", false, onClose)
        Box(Modifier.weight(1f, fill = false).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 14.dp, vertical = 8.dp)) {
          @Suppress("UNUSED_EXPRESSION") placedTick
          Text(
            when {
              !hasSensor -> "This phone has no rotation sensor, so the pendulums cannot stay fixed in the room."
              rig.r == null -> "Starting the sensors…"
              rig.holding -> "Holding. Let go to swing."
              handsOn && handStatus == HandsStatus.PAUSED_HOT -> "Hand tracking paused: Android says the phone is too warm. Use your finger for now."
              handsOn && handStatus == HandsStatus.UNAVAILABLE -> "Hand tracking could not start. Use your finger."
              handsOn && handStatus == HandsStatus.LOADING -> "Getting ready to see your hand…"
              handsOn && handStatus != HandsStatus.TRACKING -> "Show your hand to the camera. When the ring turns green, pinch."
              else -> "Pull a ball back and let go. Turn the phone: they stay put."
            },
            fontWeight = FontWeight.Bold, color = Ink, fontSize = 14.sp,
          )
        }
      }
      Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.clip(CircleShape).background(Palette.copper).padding(6.dp)); Text("Copper: measured, one swing ${"%.2f".format(measured)} s", color = Palette.copperDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
          if (guess != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.clip(CircleShape).background(Palette.crystal).border(1.5.dp, Color.White, CircleShape).padding(6.dp)); Text("Crystal: your guess ${"%.2f".format(guess)} s", color = Palette.crystalDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
          Chip(if (paused) "▶ Play" else "❚❚ Pause", true) { paused = !paused }
          Chip("Swing again", false) { rig.swingAgain(rig.nowS(frameNs)) }
          if (guess != null) Chip(if (showGuess) "Hide guess" else "Show guess", false) { showGuess = !showGuess }
          Chip("Place here", false) { rig.place(); placedTick++ }
          if (hands != null) Chip(if (handsOn) "Hand: on" else "Use my hand", handsOn) { handsOn = !handsOn }
        }
      }
    }
  }
}
