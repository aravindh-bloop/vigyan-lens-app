package `in`.synacle.vigyanlens.feature.lab.impl

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.core.designsystem.api.VlPrimaryButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlSecondaryButton
import `in`.synacle.vigyanlens.domain.experiments.api.ExperimentKind
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyController
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyUiState
import `in`.synacle.vigyanlens.domain.experiments.api.SetupStep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The set-up guide: the live camera with an interactive AR guide drawn over it, read aloud.
 * For Pendulum, it shows pouch, string, rod, protractor and live tilt.
 * For Lime Water, every single step is hands-on in AR: tap the screen to place the beaker & flask,
 * pour lime water, drop the straw, test all 3 gases, snap the cross card, and test the bubbles!
 */
@Composable
internal fun ArGuide(s: JourneyUiState, j: JourneyController, onClose: () -> Unit, onDone: () -> Unit) {
  val steps = s.setupGuide
  var step by remember { mutableIntStateOf(0) }
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current
  var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
  val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
  LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
  val isLime = s.kind == ExperimentKind.LIME_WATER
  val tm = rememberTextMeasurer()

  // Interactive step state for Lime Water AR setup
  var stepPlaced by remember { mutableStateOf(false) }
  var pouredLevel by remember { mutableFloatStateOf(0.12f) }
  var isPouring by remember { mutableStateOf(false) }
  var strawDown by remember { mutableStateOf(false) }
  var selectedGas by remember { mutableIntStateOf(0) }
  var crossSnapped by remember { mutableStateOf(false) }
  var bubbleBurst by remember { mutableFloatStateOf(0f) }

  val stepDone = when (step) {
    0 -> stepPlaced
    1 -> pouredLevel >= 0.58f
    2 -> strawDown
    3 -> true
    4 -> crossSnapped
    else -> true
  }

  DisposableEffect(isLime) {
    if (!isLime) j.startTilt()
    onDispose {
      if (!isLime) j.stopTilt()
      j.stopSpeaking()
    }
  }
  val cur = steps.getOrNull(step)
  LaunchedEffect(step) { cur?.let { j.speak("${it.title}. ${it.text} ${it.tip}") } }
  var t by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(Unit) {
    var last = 0L
    while (true) {
      androidx.compose.runtime.withFrameNanos { n ->
        val dt = if (last == 0L) 0.016f else ((n - last) / 1e9f).coerceIn(0f, 0.08f)
        last = n
        t += dt
        if (isPouring) {
          pouredLevel = (pouredLevel + dt * 0.42f).coerceAtMost(0.68f)
          if (pouredLevel >= 0.68f) isPouring = false
        }
        if (bubbleBurst > 0f) bubbleBurst = (bubbleBurst - dt * 0.6f).coerceAtLeast(0f)
      }
    }
  }

  fun performLimeAction() {
    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    when (step) {
      0 -> stepPlaced = true
      1 -> {
        isPouring = true
        pouredLevel = if (pouredLevel >= 0.66f) 0.14f else (pouredLevel + 0.18f).coerceAtMost(0.68f)
      }
      2 -> {
        strawDown = !strawDown
        if (strawDown) bubbleBurst = 1f
      }
      3 -> {
        selectedGas = (selectedGas + 1) % 3
        bubbleBurst = 1f
      }
      4 -> crossSnapped = !crossSnapped
      else -> bubbleBurst = 1f
    }
  }

  Box(Modifier.fillMaxSize().background(Color(0xFF1B2A3A))) {
    if (granted) CameraBackdrop() else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF9ADCFF), Color(0xFFFFF1D0)))))
    Canvas(
      Modifier
        .fillMaxSize()
        .then(
          if (isLime) {
            Modifier.pointerInput(step) {
              detectTapGestures { performLimeAction() }
            }
          } else Modifier,
        ),
    ) {
      if (isLime) {
        drawLimeGuide(
          step = step,
          t = t,
          tm = tm,
          placed = stepPlaced,
          fillLevel = pouredLevel,
          pouring = isPouring,
          strawDown = strawDown,
          selectedGas = selectedGas,
          crossSnapped = crossSnapped,
          bubbleBurst = bubbleBurst,
        )
      } else {
        drawGuide(step, t, s.tilt.angleDeg, s.tilt.maxDeg, s.tilt.calibrated)
      }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BackTile(onClose)
        Box(Modifier.clip(RoundedCornerShape(50)).background(VlColors.Paper.copy(alpha = 0.94f)).border(2.dp, VlColors.Ink, RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 8.dp)) {
          Text("Step ${step + 1} of ${steps.size}", fontWeight = FontWeight.ExtraBold, color = VlColors.Ink)
        }
        if (isLime && stepDone) {
          Box(Modifier.clip(RoundedCornerShape(50)).background(VlColors.Grass).border(2.dp, VlColors.Ink, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text("✓ Done", fontWeight = FontWeight.ExtraBold, color = Color.White, fontSize = 12.sp)
          }
        }
      }
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        cur?.let {
          val actionLabel = if (isLime) when (step) {
            0 -> if (stepPlaced) "✓ Placed! Tap to go on" else "Tap to place Beaker & Flask"
            1 -> if (pouredLevel >= 0.58f) "Pour more lime water" else "Tap to pour lime water"
            2 -> if (strawDown) "Straw in! Tap to lift" else "Tap to lower the straw"
            3 -> "Try gas: ${listOf("Plain air", "Rest breath", "After jumps")[(selectedGas + 1) % 3]}"
            4 -> if (crossSnapped) "✓ Cross card snapped!" else "Tap to snap cross card"
            else -> "Test bubbles!"
          } else null
          Caption(it, s, j, actionLabel = actionLabel, onAction = { performLimeAction() })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          VlSecondaryButton("Back", { if (step > 0) step-- else onClose() }, Modifier.weight(1f))
          if (step < steps.lastIndex) VlPrimaryButton("Next ›", { step++ }, Modifier.weight(1f)) else VlPrimaryButton("Start AR Lab ›", onDone, Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun Caption(
  step: SetupStep,
  s: JourneyUiState,
  j: JourneyController,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
) {
  Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(VlColors.Paper.copy(alpha = 0.96f)).border(3.dp, VlColors.Ink, RoundedCornerShape(22.dp)).padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(step.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
    Text(step.text, style = MaterialTheme.typography.bodyMedium, color = VlColors.Ink)
    if (actionLabel != null && onAction != null) {
      VlPrimaryButton(actionLabel, onAction, Modifier.fillMaxWidth(), containerColor = VlColors.SkyDeep, minHeight = 48.dp)
    }
    if (step.id == "small_angle") {
      val t = s.tilt
      Text(
        if (!t.calibrated) "Hang the phone still, then tap “Set zero”." else "Pulled ${"%.0f".format(t.angleDeg ?: 0f)}°: ${if (t.ok) "good, under ${t.maxDeg}°" else "too wide, keep it under ${t.maxDeg}°"}",
        fontWeight = FontWeight.ExtraBold, color = if (t.ok) VlColors.GrassDeep else VlColors.Coral,
      )
      VlSecondaryButton("Set zero: the phone is hanging still", { j.calibrateHang() }, Modifier.fillMaxWidth())
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
      if (step.tip.isNotBlank()) Text("Tip: ${step.tip}", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = VlColors.GrassDeep)
      VlSecondaryButton("🔊 Read", { j.speak("${step.title}. ${step.text}") })
    }
  }
}

@Composable
private fun CameraBackdrop() {
  val context = LocalContext.current
  val owner = LocalLifecycleOwner.current
  val view = androidx.compose.runtime.remember(context) { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
  // The guide is bound to the Activity lifecycle, so it must unbind on leaving the page;
  // otherwise its Preview stays attached and blocks the Measure camera.
  androidx.compose.runtime.DisposableEffect(owner, view) {
    var disposed = false
    var provider: ProcessCameraProvider? = null
    val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
    val future = ProcessCameraProvider.getInstance(context)
    future.addListener({
      if (!disposed) runCatching {
        provider = future.get()
        provider?.unbindAll()
        provider?.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
      }
    }, ContextCompat.getMainExecutor(context))
    onDispose { disposed = true; provider?.unbind(preview) }
  }
  AndroidView(modifier = Modifier.fillMaxSize(), factory = { view })
}

// ---------- Pendulum drawn guide ----------

private val ink = Color(0xFF1E2A3A)

private fun DrawScope.phone(center: Offset, w: Float, h: Float, tilt: Float = 0f, alpha: Float = 1f) {
  val tl = Offset(center.x - w / 2, center.y - h / 2)
  rotate(tilt, center) {
    drawRoundRect(ink.copy(alpha = alpha), tl, Size(w, h), CornerRadius(18f))
    drawRoundRect(Color(0xFF58CC02).copy(alpha = alpha), Offset(tl.x + 8, tl.y + 14), Size(w - 16, h - 28), CornerRadius(10f))
  }
}

private fun DrawScope.drawGuide(step: Int, t: Float, tiltDeg: Float?, maxDeg: Int, calibrated: Boolean) {
  val cx = size.width / 2
  val top = size.height * 0.16f
  val white = Color.White
  when (step) {
    0 -> {
      val knot = Offset(cx, top + 30)
      val pouchTop = size.height * 0.40f
      val pouchBottom = size.height * 0.62f
      drawLine(white, knot, Offset(cx - 110, pouchTop), 7f, StrokeCap.Round); drawLine(white, knot, Offset(cx + 110, pouchTop), 7f, StrokeCap.Round)
      drawCircle(Color(0xFFFFCC33), 14f, knot)
      val slide = (0.5f + 0.5f * sin(t * 1.6f))
      phone(Offset(cx, pouchTop - 90 + slide * 170), 120f, 220f)
      val pouch = Path().apply { moveTo(cx - 120, pouchTop + 30); lineTo(cx + 120, pouchTop + 30); lineTo(cx + 95, pouchBottom); lineTo(cx - 95, pouchBottom); close() }
      drawPath(pouch, Color(0xFFFF7A59).copy(alpha = 0.85f)); drawPath(pouch, ink, style = Stroke(5f))
    }
    1 -> {
      val cm = listOf(20, 30, 60)[((t / 2.2f).toInt()) % 3]
      val knot = Offset(cx, top)
      val len = size.height * (0.18f + 0.5f * (cm / 60f))
      val mid = Offset(cx, knot.y + len)
      drawCircle(Color(0xFFFFCC33), 14f, knot)
      drawLine(white, knot, mid, 7f)
      phone(mid.copy(y = mid.y + 40), 110f, 200f)
      val tx = cx + 90
      drawLine(Color(0xFFFFCC33), Offset(tx, knot.y), Offset(tx, mid.y), 22f)
      for (i in 0..cm / 5) drawLine(ink, Offset(tx - 11, knot.y + len * i * 5 / cm), Offset(tx + 11, knot.y + len * i * 5 / cm), 3f)
      drawCircle(Color(0xFFFF5D8F), 12f, mid)
    }
    2 -> {
      val rodY = top + 20
      drawLine(white, Offset(cx - 200, rodY), Offset(cx + 200, rodY), 14f, StrokeCap.Round)
      for (sx in listOf(cx - 190, cx + 190)) { drawLine(Color(0xFFD99E00), Offset(sx, rodY), Offset(sx, size.height * 0.75f), 12f); drawLine(Color(0xFFD99E00), Offset(sx - 50, size.height * 0.75f), Offset(sx + 50, size.height * 0.75f), 12f) }
      val th = (6 * sin(t * 2.2f)) * (PI / 180).toFloat()
      val len = size.height * 0.38f
      val bob = Offset(cx + len * sin(th), rodY + len * cos(th))
      drawLine(white, Offset(cx, rodY), bob, 6f)
      phone(bob.copy(y = bob.y + 40), 100f, 180f, tilt = th * 180f / PI.toFloat())
    }
    3 -> {
      val pivot = Offset(cx, size.height * 0.28f)
      val r = size.width * 0.38f
      drawArc(Color(0x66FFFFFF), 0f, 180f, true, Offset(pivot.x - r, pivot.y - r), Size(2 * r, 2 * r))
      drawArc(Color(0xAA58CC02), 90f - maxDeg, 2f * maxDeg, true, Offset(pivot.x - r, pivot.y - r), Size(2 * r, 2 * r))
      for (d in -90..90 step 15) { val a = Math.toRadians(d.toDouble()); drawLine(ink, Offset(pivot.x + (r - 16) * sin(a).toFloat(), pivot.y + (r - 16) * cos(a).toFloat()), Offset(pivot.x + r * sin(a).toFloat(), pivot.y + r * cos(a).toFloat()), 3f) }
      val deg = if (calibrated && tiltDeg != null) tiltDeg else 10f * sin(t * 1.8f)
      val a = Math.toRadians(deg.toDouble())
      val tip = Offset(pivot.x + r * 0.9f * sin(a).toFloat(), pivot.y + r * 0.9f * cos(a).toFloat())
      drawLine(if (deg <= maxDeg) Color(0xFF58CC02) else Color(0xFFFF7A59), pivot, tip, 9f, StrokeCap.Round)
      phone(Offset(tip.x, tip.y + 40), 90f, 160f, tilt = -deg)
      drawCircle(Color(0xFFFFCC33), 12f, pivot)
    }
    else -> {
      val pivot = Offset(cx, top)
      val th = (12 * cos(t * 3.0f)) * (PI / 180).toFloat()
      val len = size.height * 0.4f
      val bob = Offset(pivot.x + len * sin(th), pivot.y + len * cos(th))
      drawLine(white, pivot, bob, 6f); phone(bob.copy(y = bob.y + 40), 100f, 180f, tilt = th * 180f / PI.toFloat())
      drawCircle(Color(0xFFFFCC33), 12f, pivot)
    }
  }
}

// ---------- Interactive Chemistry AR setup guide ----------

private fun DrawScope.pulseRing(center: Offset, baseR: Float, t: Float, color: Color = Color(0xFF58CC02)) {
  val p = (t * 1.4f) % 1f
  drawCircle(color.copy(alpha = (1f - p) * 0.7f), baseR + p * 36f, center, style = Stroke(5f))
}

private fun DrawScope.arTablePlane(cx: Float, tableY: Float) {
  val w = size.width * 0.88f
  val h = 76f
  val plane = Path().apply {
    moveTo(cx - w * 0.38f, tableY - h * 0.5f)
    lineTo(cx + w * 0.38f, tableY - h * 0.5f)
    lineTo(cx + w * 0.52f, tableY + h * 0.5f)
    lineTo(cx - w * 0.52f, tableY + h * 0.5f)
    close()
  }
  drawPath(plane, Color(0x4458CC02))
  drawPath(plane, Color(0xEEFFFFFF), style = Stroke(3.5f))
}

private fun DrawScope.arBeaker(cx: Float, bottomY: Float, w: Float, h: Float, fillFrac: Float, milkiness: Float = 0f, alpha: Float = 1f) {
  val left = cx - w / 2f
  val top = bottomY - h
  drawOval(Color.Black.copy(alpha = 0.25f * alpha), Offset(left - 8f, bottomY - 10f), Size(w + 16f, 22f))
  val f = fillFrac.coerceIn(0f, 0.86f)
  if (f > 0.01f) {
    val lh = h * f
    val lTop = bottomY - lh
    drawRoundRect(Color(0xFFBFE4FF).copy(alpha = 0.75f * alpha), Offset(left + 5f, lTop), Size(w - 10f, lh - 3f), CornerRadius(14f))
    if (milkiness > 0.01f) {
      drawRoundRect(Color.White.copy(alpha = milkiness.coerceIn(0f, 1f) * 0.88f * alpha), Offset(left + 5f, lTop), Size(w - 10f, lh - 3f), CornerRadius(14f))
    }
    drawLine(Color.White.copy(alpha = 0.9f * alpha), Offset(left + 10f, lTop + 2f), Offset(left + w - 10f, lTop + 2f), 4f, StrokeCap.Round)
  }
  // target fill line
  val targetY = bottomY - h * 0.62f
  drawLine(Color(0xFFFFCC33).copy(alpha = 0.85f * alpha), Offset(left + 10f, targetY), Offset(left + w - 10f, targetY), 3f)
  for (i in 1..4) {
    val my = bottomY - h * (i * 0.2f)
    drawLine(ink.copy(alpha = 0.5f * alpha), Offset(left + w * 0.68f, my), Offset(left + w * 0.88f, my), 3f, StrokeCap.Round)
  }
  drawRoundRect(Color.White.copy(alpha = 0.22f * alpha), Offset(left, top), Size(w, h), CornerRadius(16f))
  drawRoundRect(Color.White.copy(alpha = alpha), Offset(left, top), Size(w, h), CornerRadius(16f), style = Stroke(6f))
  drawRoundRect(ink.copy(alpha = alpha), Offset(left, top), Size(w, h), CornerRadius(16f), style = Stroke(2.5f))
  drawLine(Color.White.copy(alpha = alpha), Offset(left - 10f, top), Offset(left + w + 10f, top), 9f, StrokeCap.Round)
  drawLine(Color.White.copy(alpha = 0.72f * alpha), Offset(left + 16f, top + 20f), Offset(left + 16f, bottomY - 22f), 6f, StrokeCap.Round)
}

private fun DrawScope.arConicalFlask(cx: Float, bottomY: Float, w: Float, h: Float, tiltDeg: Float = 0f, fillFrac: Float = 0.68f, alpha: Float = 1f) {
  val neckW = w * 0.30f
  val neckH = h * 0.34f
  val pivot = Offset(cx, bottomY - h * 0.45f)
  rotate(tiltDeg, pivot) {
    val path = Path().apply {
      moveTo(cx - neckW / 2f, bottomY - h)
      lineTo(cx + neckW / 2f, bottomY - h)
      lineTo(cx + neckW / 2f, bottomY - h + neckH)
      lineTo(cx + w / 2f, bottomY - 12f)
      quadraticTo(cx + w / 2f, bottomY, cx + w / 2f - 14f, bottomY)
      lineTo(cx - w / 2f + 14f, bottomY)
      quadraticTo(cx - w / 2f, bottomY, cx - w / 2f, bottomY - 12f)
      lineTo(cx - neckW / 2f, bottomY - h + neckH)
      close()
    }
    drawPath(path, Color.White.copy(alpha = 0.22f * alpha))
    if (fillFrac > 0.02f) {
      val liqH = (h - neckH) * fillFrac.coerceIn(0f, 0.92f)
      val liqTop = bottomY - liqH
      val halfWAtTop = (neckW / 2f) + (w - neckW) / 2f * ((liqTop - (bottomY - h + neckH)) / (h - neckH)).coerceIn(0f, 1f)
      val liq = Path().apply {
        moveTo(cx - halfWAtTop + 5f, liqTop)
        lineTo(cx + halfWAtTop - 5f, liqTop)
        lineTo(cx + w / 2f - 5f, bottomY - 10f)
        quadraticTo(cx + w / 2f - 5f, bottomY - 3f, cx + w / 2f - 16f, bottomY - 3f)
        lineTo(cx - w / 2f + 16f, bottomY - 3f)
        quadraticTo(cx - w / 2f + 5f, bottomY - 3f, cx - w / 2f + 5f, bottomY - 10f)
        close()
      }
      drawPath(liq, Color(0xFFBFE4FF).copy(alpha = 0.78f * alpha))
    }
    drawPath(path, Color.White.copy(alpha = alpha), style = Stroke(6f))
    drawPath(path, ink.copy(alpha = alpha), style = Stroke(2.2f))
    drawLine(Color.White.copy(alpha = alpha), Offset(cx - neckW / 2f - 8f, bottomY - h), Offset(cx + neckW / 2f + 8f, bottomY - h), 8f, StrokeCap.Round)
  }
}

private fun DrawScope.arCrossCard(cx: Float, bottomY: Float, w: Float, h: Float, alpha: Float = 1f) {
  val left = cx - w / 2f
  val top = bottomY - h
  drawRoundRect(Color.White.copy(alpha = alpha), Offset(left, top), Size(w, h), CornerRadius(12f))
  drawRoundRect(ink.copy(alpha = alpha), Offset(left, top), Size(w, h), CornerRadius(12f), style = Stroke(4f))
  val cr = minOf(w, h) * 0.24f
  val cy = top + h * 0.50f
  drawLine(Color.Black.copy(alpha = alpha), Offset(cx - cr, cy - cr), Offset(cx + cr, cy + cr), 16f, StrokeCap.Round)
  drawLine(Color.Black.copy(alpha = alpha), Offset(cx + cr, cy - cr), Offset(cx - cr, cy + cr), 16f, StrokeCap.Round)
}

private fun DrawScope.labelBadge(tm: TextMeasurer, text: String, center: Offset, bg: Color) {
  val lay = tm.measure(text, TextStyle(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = Color.White))
  val w = lay.size.width + 26f
  val h = lay.size.height + 12f
  val tl = Offset(center.x - w / 2f, center.y - h / 2f)
  drawRoundRect(bg, tl, Size(w, h), CornerRadius(h / 2f))
  drawRoundRect(Color.White.copy(alpha = 0.85f), tl, Size(w, h), CornerRadius(h / 2f), style = Stroke(2.5f))
  drawText(lay, topLeft = tl + Offset(13f, 6f))
}

private fun DrawScope.drawLimeGuide(
  step: Int,
  t: Float,
  tm: TextMeasurer,
  placed: Boolean,
  fillLevel: Float,
  pouring: Boolean,
  strawDown: Boolean,
  selectedGas: Int,
  crossSnapped: Boolean,
  bubbleBurst: Float,
) {
  val cx = size.width / 2f
  val tableY = size.height * 0.52f
  arTablePlane(cx, tableY)

  when (step) {
    0 -> {
      val a = if (placed) 1f else 0.42f
      val bob = if (placed) 0f else sin(t * 2.8f) * 12f
      if (!placed) pulseRing(Offset(cx, tableY - 70f), 86f, t)
      arBeaker(cx - 105f, tableY + bob, 165f, 200f, fillFrac = 0.14f, alpha = a)
      arConicalFlask(cx + 120f, tableY + bob, 165f, 225f, fillFrac = 0.72f, alpha = a)
      labelBadge(tm, if (placed) "Beaker placed ✓" else "Tap to place!", Offset(cx, tableY + 46f), if (placed) Color(0xFF3F9A00) else Color(0xFF1B4FBF))
    }
    1 -> {
      val tilt = if (pouring) -46f else 0f
      if (fillLevel < 0.58f) pulseRing(Offset(cx + 115f, tableY - 190f), 62f, t)
      arBeaker(cx - 75f, tableY, 175f, 210f, fillFrac = fillLevel)
      arConicalFlask(cx + 115f, tableY - (if (pouring) 125f else 0f), 145f, 195f, tiltDeg = tilt, fillFrac = (0.85f - fillLevel * 0.6f).coerceAtLeast(0.2f))
      if (pouring) {
        drawLine(Color(0xFFD5EFFF).copy(alpha = 0.90f), Offset(cx + 32f, tableY - 210f), Offset(cx - 58f, tableY - 22f), 12f, StrokeCap.Round)
      }
      labelBadge(tm, "Lime water · ${(fillLevel / 0.62f * 100f).toInt().coerceAtMost(100)}%", Offset(cx, tableY + 46f), if (fillLevel >= 0.58f) Color(0xFF3F9A00) else Color(0xFF1B4FBF))
    }
    2 -> {
      arBeaker(cx, tableY, 190f, 220f, fillFrac = 0.64f)
      val tipY = if (strawDown) tableY - 35f else tableY - 185f + sin(t * 2.2f) * 8f
      if (!strawDown) pulseRing(Offset(cx - 25f, tableY - 190f), 50f, t, Color(0xFFFF7A2F))
      drawLine(Color(0xFFFF7A59), Offset(cx - 55f, tipY - 210f), Offset(cx - 6f, tipY), 14f, StrokeCap.Round)
      drawLine(Color.White.copy(alpha = 0.72f), Offset(cx - 50f, tipY - 210f), Offset(cx - 1f, tipY), 4f, StrokeCap.Round)
      if (strawDown || bubbleBurst > 0f) {
        for (b in 0..4) {
          val p = (t * 1.4f + b * 0.2f) % 1f
          drawCircle(Color.White.copy(alpha = 0.9f), 5f + b * 1.5f, Offset(cx - 6f + sin(p * 8f + b) * 16f, tipY - p * 100f), style = Stroke(2.5f))
        }
      }
      labelBadge(tm, if (strawDown) "Straw dipped ✓" else "Tap to lower straw", Offset(cx, tableY + 46f), if (strawDown) Color(0xFF3F9A00) else Color(0xFF9A3A0B))
    }
    3 -> {
      val labels = listOf("1. Plain air (stays clear)", "2. Normal breath at rest", "3. Breath after 20 jumps")
      val colors = listOf(Color(0xFF1E88E5), Color(0xFFFF7A2F), Color(0xFF3F9A00))
      val milk = when (selectedGas) { 0 -> 0.0f; 1 -> 0.45f; else -> 0.85f }
      pulseRing(Offset(cx, tableY - 120f), 85f, t, colors[selectedGas])
      arBeaker(cx, tableY, 190f, 220f, fillFrac = 0.65f, milkiness = milk)
      drawLine(colors[selectedGas], Offset(cx - 50f, tableY - 290f), Offset(cx - 4f, tableY - 40f), 14f, StrokeCap.Round)
      for (b in 0..5) {
        val p = (t * (1.1f + selectedGas * 0.55f) + b * 0.17f) % 1f
        drawCircle(Color.White.copy(alpha = 0.92f), 5f + b, Offset(cx - 4f + sin(p * 7f + b) * 18f, tableY - 40f - p * 110f), style = Stroke(2.5f))
      }
      labelBadge(tm, labels[selectedGas], Offset(cx, tableY + 46f), colors[selectedGas])
    }
    4 -> {
      val cardCx = if (crossSnapped) cx else cx + 110f
      if (!crossSnapped) pulseRing(Offset(cx, tableY - 105f), 78f, t)
      arCrossCard(cardCx, tableY - 8f, 200f, 185f, alpha = if (crossSnapped) 0.95f else 0.55f)
      arBeaker(cx, tableY, 185f, 215f, fillFrac = 0.64f, milkiness = 0.05f)
      drawRoundRect(if (crossSnapped) Color(0xFF58CC02) else Color(0xFFFFCC33), Offset(cx - 72f, tableY - 168f), Size(144f, 144f), CornerRadius(14f), style = Stroke(5f))
      labelBadge(tm, if (crossSnapped) "Clarity: 100% locked ✓" else "Tap to snap cross card", Offset(cx, tableY + 46f), if (crossSnapped) Color(0xFF3F9A00) else Color(0xFF1B4FBF))
    }
    else -> {
      arCrossCard(cx - 45f, tableY - 8f, 185f, 175f, alpha = 0.95f)
      arBeaker(cx - 45f, tableY, 175f, 210f, fillFrac = 0.64f, milkiness = 0.12f + bubbleBurst * 0.45f)
      arConicalFlask(cx + 128f, tableY, 125f, 175f, fillFrac = 0.58f)
      drawLine(Color(0xFFFF7A59), Offset(cx - 95f, tableY - 280f), Offset(cx - 48f, tableY - 38f), 12f, StrokeCap.Round)
      for (b in 0..4) {
        val p = (t * (1.2f + bubbleBurst * 1.4f) + b * 0.2f) % 1f
        drawCircle(Color.White.copy(alpha = 0.9f), 4f + b, Offset(cx - 48f + sin(p * 6f + b) * 14f, tableY - 38f - p * 100f), style = Stroke(2.2f))
      }
      labelBadge(tm, "AR Lab Bench Ready ✓", Offset(cx, tableY + 46f), Color(0xFF3F9A00))
    }
  }
}
