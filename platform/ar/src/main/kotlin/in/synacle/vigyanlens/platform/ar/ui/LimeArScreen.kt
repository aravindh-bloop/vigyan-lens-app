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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import `in`.synacle.vigyanlens.platform.ar.overlay.GyroAnchor
import `in`.synacle.vigyanlens.platform.ar.overlay.LimeArt.glassTube
import `in`.synacle.vigyanlens.platform.ar.overlay.LimeArt.limeJug
import `in`.synacle.vigyanlens.platform.ar.overlay.Palette
import `in`.synacle.vigyanlens.platform.ar.overlay.PrecipitateSystem
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.flow.Flow

private val Ink = Palette.ink

/**
 * Lime Water AR screen: CameraX preview behind a gyro-anchored 2D overlay with two glass test
 * tubes (copper = measured pace, blue crystal = student's guess), optional MediaPipe hand pinch +
 * tilt to pour from the lime-water jug, circular stir gesture to lift settled calcium carbonate,
 * real mic breath events ([breathEvents]), and an optional Explore toggle for baking soda + vinegar
 * (adult setup note). Touch does everything when hand tracking is off.
 */
@Composable
fun LimeArScreen(
  measuredBreaths: Float,
  guessBreaths: Float,
  noChange: Boolean = false,
  hands: HandsPort? = null,
  breathEvents: Flow<Int>? = null,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
  val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
  LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
  Box(Modifier.fillMaxSize().background(Color(0xFF101A26))) {
    if (!granted) {
      Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Text("Allow the camera to see the lime water tubes in your room.", color = Color.White, style = MaterialTheme.typography.titleMedium)
        LimeChip("Allow camera", true) { ask.launch(Manifest.permission.CAMERA) }
        LimeChip("Back", false, onClose)
      }
    } else {
      LimeOverlay(measuredBreaths, guessBreaths, noChange, hands, breathEvents, onClose)
    }
  }
}

@Composable
private fun LimeChip(text: String, primary: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Box(
    Modifier
      .clip(shape)
      .background(if (primary) Color(0xFF58CC02) else Color.White)
      .border(3.dp, Ink, shape)
      .clickable(onClick = onClick)
      .padding(horizontal = 13.dp, vertical = 7.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(text, fontWeight = FontWeight.ExtraBold, maxLines = 1, fontSize = 13.sp, color = if (primary) Color.White else Ink)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LimeOverlay(
  measuredBreaths: Float,
  guessBreaths: Float,
  noChange: Boolean,
  hands: HandsPort?,
  breathEvents: Flow<Int>?,
  onClose: () -> Unit,
) {
  val context = LocalContext.current
  val owner = LocalLifecycleOwner.current
  val density = LocalDensity.current.density
  val haptics = LocalHapticFeedback.current
  val tm = rememberTextMeasurer()
  val fov = remember { GyroAnchor.fovLongDeg(context) }

  var vw by remember { mutableIntStateOf(1) }
  var vh by remember { mutableIntStateOf(1) }
  var focal by remember { mutableFloatStateOf(1000f) }
  var rot by remember { mutableStateOf<FloatArray?>(null) }
  var pivotW by remember { mutableStateOf<FloatArray?>(null) }

  var handsOn by remember { mutableStateOf(false) }
  var sodaMode by remember { mutableStateOf(false) }
  var autoRace by remember { mutableStateOf(false) }
  var fillLevel by remember { mutableFloatStateOf(0.55f) }
  var breaths by remember { mutableFloatStateOf(0f) }
  var pouring by remember { mutableStateOf(false) }
  var stirring by remember { mutableStateOf(false) }
  var jugTilt by remember { mutableFloatStateOf(0f) }
  var frameNs by remember { mutableLongStateOf(0L) }
  var lastFrameNs by remember { mutableLongStateOf(0L) }

  val measuredSpecks = remember { PrecipitateSystem(56) }
  val guessSpecks = remember { PrecipitateSystem(56) }
  val handStatus = hands?.status?.collectAsState()?.value ?: HandsStatus.OFF

  val preview = remember { OverlayPreview(context, owner, hands?.frames) { } }
  DisposableEffect(Unit) { preview.start(); onDispose { preview.close() } }
  DisposableEffect(handsOn) { hands?.setEnabled(handsOn); onDispose { if (handsOn) hands?.setEnabled(false) } }

  // Rotation vector keeps the virtual tubes anchored in the room.
  DisposableEffect(Unit) {
    val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    val sensor = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR) ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    val tmp = FloatArray(9)
    val listener = object : SensorEventListener {
      override fun onSensorChanged(e: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(tmp, e.values)
        rot = tmp.copyOf()
      }
      override fun onAccuracyChanged(s: Sensor?, accuracy: Int) = Unit
    }
    if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
    onDispose { sm.unregisterListener(listener) }
  }

  // Auto-race loop lets students watch both tubes cloud side-by-side hands-free.
  LaunchedEffect(autoRace, sodaMode, measuredBreaths, guessBreaths) {
    if (!autoRace) return@LaunchedEffect
    val limit = maxOf(measuredBreaths, guessBreaths, 10f) * 1.1f
    while (autoRace && breaths < limit) {
      delay(420)
      breaths += 1f
    }
    autoRace = false
  }

  // Real microphone breath pulses (when supplied by the app).
  LaunchedEffect(breathEvents) {
    breathEvents?.collect {
      breaths = (breaths + 1f).coerceAtMost(maxOf(measuredBreaths, guessBreaths, 10f) * 1.4f)
    }
  }

  // Main animation + hand gesture loop.
  LaunchedEffect(Unit) {
    var routed: Any? = null
    while (true) {
      withFrameNanos { ns ->
        val dt = if (lastFrameNs == 0L) 0.016f else ((ns - lastFrameNs) / 1e9f).coerceIn(0f, 0.08f)
        lastFrameNs = ns
        frameNs = ns
        val rr = rot
        if (pivotW == null && rr != null && vw > 1) {
          pivotW = GyroAnchor.unproject(rr, 0f, -0.05f)
        }
        val cmd = hands?.interaction?.command
        if (handsOn && cmd != null && cmd !== routed) {
          routed = cmd
          val pinched = cmd.phase == PinchPhase.START || cmd.phase == PinchPhase.HOLD
          val nearJug = cmd.x > 0.62f && cmd.y < 0.56f
          pouring = pinched && nearJug && abs(cmd.roll) > 15f
          jugTilt = if (pouring) -38f else if (pinched && nearJug) cmd.roll.coerceIn(-42f, 15f) else 0f
          stirring = pinched && cmd.isStirring && !nearJug
        } else if (!handsOn) {
          if (!pouring) jugTilt += (0f - jugTilt) * 0.2f
        }
        if (pouring) fillLevel = (fillLevel + dt * 0.20f).coerceAtMost(0.84f)
        measuredSpecks.update(dt, stirring, ns / 1e9f)
        guessSpecks.update(dt, stirring, ns / 1e9f)
      }
    }
  }

  val effMeasured = if (sodaMode) maxOf(measuredBreaths * 0.35f, 1.5f) else maxOf(measuredBreaths, 1f)
  val effGuess = maxOf(guessBreaths, 1f)
  val mMilk = if (noChange && !sodaMode) 0f else (breaths / effMeasured).coerceIn(0f, 1f)
  val gMilk = (breaths / effGuess).coerceIn(0f, 1f)

  Box(
    Modifier
      .fillMaxSize()
      .onSizeChanged { vw = it.width; vh = it.height; focal = GyroAnchor.focalPx(max(it.width, it.height).toFloat(), fov) },
  ) {
    AndroidView(factory = { preview.view }, modifier = Modifier.fillMaxSize())
    Canvas(
      Modifier
        .fillMaxSize()
        .pointerInput(Unit) {
          detectTapGestures { p ->
            val nearJug = p.x > vw * 0.66f && p.y < vh * 0.56f
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            if (nearJug) {
              pouring = true
              jugTilt = -38f
              fillLevel = (fillLevel + 0.08f).coerceAtMost(0.84f)
            } else {
              breaths += 1f
            }
          }
        }
        .pointerInput(Unit) {
          detectDragGestures(
            onDragStart = { p ->
              val nearJug = p.x > vw * 0.66f && p.y < vh * 0.55f
              if (nearJug) { pouring = true; jugTilt = -38f } else { stirring = true }
            },
            onDragEnd = { pouring = false; stirring = false; jugTilt = 0f },
            onDragCancel = { pouring = false; stirring = false; jugTilt = 0f },
            onDrag = { change, drag ->
              change.consume()
              if (hypot(drag.x, drag.y) > 2f && !pouring) stirring = true
            },
          )
        },
    ) {
      val t = frameNs / 1e9f
      val rr = rot
      val pw = pivotW
      val centre = if (rr != null && pw != null) {
        GyroAnchor.project(rr, pw)?.let { Offset(vw / 2f + focal * it[0], vh / 2f - focal * it[1]) }
      } else Offset(vw / 2f, vh * 0.48f)
      val c = centre ?: Offset(vw / 2f, vh * 0.48f)

      val tubeW = 72f * density
      val tubeH = 215f * density
      val gap = 28f * density
      val mTl = Offset(c.x - tubeW - gap / 2f, c.y - tubeH / 2f)
      val gTl = Offset(c.x + gap / 2f, c.y - tubeH / 2f)

      glassTube(mTl, tubeW, tubeH, fillLevel, mMilk, measuredSpecks, Palette.copper, breaths > 0f && mMilk < 1f, t)
      glassTube(gTl, tubeW, tubeH, fillLevel, gMilk, guessSpecks, Palette.crystal, breaths > 0f && gMilk < 1f, t)

      // Labels directly beneath each glass tube
      val mText = if (noChange && !sodaMode) "Measured: clear" else if (sodaMode) "Soda+vinegar (fast)" else "Measured: ${measuredBreaths.toInt()}"
      val gText = "Your guess: ${guessBreaths.toInt()}"
      val mLay = tm.measure(mText, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White))
      val gLay = tm.measure(gText, TextStyle(fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White))
      val mChip = Offset((mTl.x + tubeW / 2f - mLay.size.width / 2f - 10f).coerceAtLeast(8f), mTl.y + tubeH + 14f)
      val gChip = Offset((gTl.x + tubeW / 2f - gLay.size.width / 2f - 10f).coerceAtMost(vw - gLay.size.width - 28f), gTl.y + tubeH + 14f)
      drawRoundRect(Palette.copperDark.copy(alpha = 0.92f), mChip, Size(mLay.size.width + 20f, mLay.size.height + 10f), CornerRadius(24f))
      drawText(mLay, topLeft = mChip + Offset(10f, 5f))
      drawRoundRect(Palette.crystalDark.copy(alpha = 0.92f), gChip, Size(gLay.size.width + 20f, gLay.size.height + 10f), CornerRadius(24f))
      drawText(gLay, topLeft = gChip + Offset(10f, 5f))

      // Lime-water jug + pour stream
      val jugCenter = Offset(vw * 0.82f, c.y - tubeH * 0.56f)
      val jugSize = 54f * density
      if (pouring) {
        drawLine(Color(0xFFD5EFFF).copy(alpha = 0.85f), jugCenter + Offset(-jugSize * 0.55f, 8f), Offset(gTl.x + tubeW * 0.5f, gTl.y + 40f), 10f, StrokeCap.Round)
      }
      limeJug(jugCenter, jugSize, jugTilt, highlighted = pouring)

      // Hand pinch ring indicator
      val cmd = hands?.interaction?.command
      if (handsOn && cmd != null && cmd.phase != PinchPhase.CANCEL) {
        val p = Offset(cmd.x * vw, cmd.y * vh)
        val pinching = cmd.phase == PinchPhase.START || cmd.phase == PinchPhase.HOLD
        val ringR = if (cmd.isStirring) 42f else 28f
        drawCircle(Color.White.copy(alpha = if (pinching) 0.78f else 0.25f), ringR, p)
        drawCircle(if (cmd.isStirring) Color(0xFF58CC02) else if (pinching) Palette.copper else Color.White, ringR, p, style = Stroke(6f))
      }
    }

    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        LimeChip("‹ Back", false, onClose)
        Box(Modifier.weight(1f, fill = false).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 14.dp, vertical = 8.dp)) {
          Text(
            when {
              pouring -> "Pouring lime water into the tubes…"
              stirring -> "Stirring! Suspended precipitate floats again."
              handsOn && handStatus == HandsStatus.PAUSED_HOT -> "Hand tracking paused (device warm). Use touch."
              handsOn && handStatus == HandsStatus.UNAVAILABLE -> "Hand tracking unavailable. Use touch."
              handsOn && handStatus == HandsStatus.TRACKING -> "Pinch the jug & tilt to pour. Trace a circle to stir."
              else -> "Breaths: ${breaths.toInt()} · Drag the jug to pour, circle to stir."
            },
            fontWeight = FontWeight.Bold,
            color = Ink,
            fontSize = 13.sp,
          )
        }
      }

      Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.clip(CircleShape).background(Palette.copper).padding(6.dp))
            Text("Copper: measured (${measuredBreaths.toInt()} breaths)", color = Palette.copperDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.clip(CircleShape).background(Palette.crystal).padding(6.dp))
            Text("Crystal: guess (${guessBreaths.toInt()} breaths)", color = Palette.crystalDark, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
          LimeChip("Blow +1", true) { haptics.performHapticFeedback(HapticFeedbackType.LongPress); breaths += 1f }
          LimeChip(if (autoRace) "Stop race" else "Watch race", autoRace) { if (!autoRace && breaths >= maxOf(effMeasured, effGuess)) breaths = 0f; autoRace = !autoRace }
          LimeChip("Blow again", false) { autoRace = false; breaths = 0f; measuredSpecks.resetSuspended(); guessSpecks.resetSuspended() }
          LimeChip(if (sodaMode) "Soda+vinegar: ON" else "Soda+vinegar", sodaMode) { sodaMode = !sodaMode; breaths = 0f }
          if (hands != null) LimeChip(if (handsOn) "Hand: on" else "Use my hand", handsOn) { handsOn = !handsOn }
        }
      }
    }
  }
}
