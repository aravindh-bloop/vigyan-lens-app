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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.core.designsystem.api.VlPrimaryButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlSecondaryButton
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyController
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyUiState
import `in`.synacle.vigyanlens.domain.experiments.api.SetupStep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The set-up guide: the live camera with a guide drawn over it, one animated picture per step, read aloud. It is the "orientation only"
 * kind of AR (no plane tracking): what you see is the real room, and the drawn phone, pouch, string, tape, rod and protractor show
 * where things go. Step 4's needle is the phone's real tilt sensor. Needs the camera permission for the live picture; without it the
 * same guide is drawn on a plain background.
 */
@Composable
internal fun ArGuide(s: JourneyUiState, j: JourneyController, onClose: () -> Unit, onDone: () -> Unit) {
  val steps = s.setupGuide
  var step by remember { mutableIntStateOf(0) }
  val context = LocalContext.current
  var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
  val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
  LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
  DisposableEffect(Unit) { j.startTilt(); onDispose { j.stopTilt(); j.stopSpeaking() } }
  val cur = steps.getOrNull(step)
  LaunchedEffect(step) { cur?.let { j.speak("${it.title}. ${it.text} ${it.tip}") } }
  var t by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(Unit) { var last = 0L; while (true) androidx.compose.runtime.withFrameNanos { n -> if (last != 0L) t += (n - last) / 1e9f; last = n } }

  Box(Modifier.fillMaxSize().background(Color(0xFF1B2A3A))) {
    if (granted) CameraBackdrop() else Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF9ADCFF), Color(0xFFFFF1D0)))))
    Canvas(Modifier.fillMaxSize()) { drawGuide(step, t, s.tilt.angleDeg, s.tilt.maxDeg, s.tilt.calibrated) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BackTile(onClose)
        Box(Modifier.clip(RoundedCornerShape(50)).background(VlColors.Paper.copy(alpha = 0.92f)).padding(horizontal = 14.dp, vertical = 8.dp)) {
          Text("Step ${step + 1} of ${steps.size}", fontWeight = FontWeight.ExtraBold, color = VlColors.Ink)
        }
        if (!granted) Text("Camera off: allow it for the live view", color = VlColors.Ink, style = MaterialTheme.typography.labelMedium)
      }
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        cur?.let { Caption(it, s, j) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          VlSecondaryButton("Back", { if (step > 0) step-- else onClose() }, Modifier.weight(1f))
          if (step < steps.lastIndex) VlPrimaryButton("Next", { step++ }, Modifier.weight(1f)) else VlPrimaryButton("Ready to measure", onDone, Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun Caption(step: SetupStep, s: JourneyUiState, j: JourneyController) {
  Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(VlColors.Paper.copy(alpha = 0.95f)).border(3.dp, VlColors.Ink, RoundedCornerShape(22.dp)).padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(step.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink)
    Text(step.text, style = MaterialTheme.typography.bodyLarge, color = VlColors.Ink)
    if (step.tip.isNotBlank()) Text("Tip: ${step.tip}", style = MaterialTheme.typography.bodyMedium, color = VlColors.GrassDeep)
    if (step.id == "small_angle") {
      val t = s.tilt
      Text(
        if (!t.calibrated) "Hang the phone still, then tap “Set zero”." else "Pulled ${"%.0f".format(t.angleDeg ?: 0f)}°: ${if (t.ok) "good, under ${t.maxDeg}°" else "too wide, keep it under ${t.maxDeg}°"}",
        fontWeight = FontWeight.ExtraBold, color = if (t.ok) VlColors.GrassDeep else VlColors.Coral,
      )
      VlSecondaryButton("Set zero: the phone is hanging still", { j.calibrateHang() }, Modifier.fillMaxWidth())
    }
    VlSecondaryButton("🔊 Read it again", { j.speak("${step.title}. ${step.text}") }, Modifier.fillMaxWidth())
  }
}

@Composable
private fun CameraBackdrop() {
  val context = LocalContext.current
  val owner = LocalLifecycleOwner.current
  AndroidView(
    modifier = Modifier.fillMaxSize(),
    factory = { ctx ->
      val view = PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
      val future = ProcessCameraProvider.getInstance(ctx)
      future.addListener(
        {
          runCatching {
            val provider = future.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
            provider.unbindAll()
            provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
          }
        },
        ContextCompat.getMainExecutor(context),
      )
      view
    },
  )
}

// ---------- the drawn guide, one picture per step ----------

private val ink = Color(0xFF1E2A3A)

private fun DrawScope.phone(center: Offset, w: Float, h: Float, tilt: Float = 0f, alpha: Float = 1f) {
  val tl = Offset(center.x - w / 2, center.y - h / 2)
  rotate(tilt, center) {
    drawRoundRect(ink.copy(alpha = alpha), tl, Size(w, h), androidx.compose.ui.geometry.CornerRadius(18f))
    drawRoundRect(Color(0xFF58CC02).copy(alpha = alpha), Offset(tl.x + 8, tl.y + 14), Size(w - 16, h - 28), androidx.compose.ui.geometry.CornerRadius(10f))
  }
}

private fun DrawScope.drawGuide(step: Int, t: Float, tiltDeg: Float?, maxDeg: Int, calibrated: Boolean) {
  val cx = size.width / 2
  val top = size.height * 0.16f
  val white = Color.White
  when (step) {
    0 -> { // pouch: the phone slides down into a cloth pouch hung by two strings in a V
      val knot = Offset(cx, top + 30)
      val pouchTop = size.height * 0.40f
      val pouchBottom = size.height * 0.62f
      drawLine(white, knot, Offset(cx - 110, pouchTop), 7f, StrokeCap.Round); drawLine(white, knot, Offset(cx + 110, pouchTop), 7f, StrokeCap.Round)
      drawCircle(Color(0xFFFFCC33), 14f, knot)
      val slide = (0.5f + 0.5f * sin(t * 1.6f)) // 0..1
      phone(Offset(cx, pouchTop - 90 + slide * 170), 120f, 220f)
      val pouch = Path().apply { moveTo(cx - 120, pouchTop + 30); lineTo(cx + 120, pouchTop + 30); lineTo(cx + 95, pouchBottom); lineTo(cx - 95, pouchBottom); close() }
      drawPath(pouch, Color(0xFFFF7A59).copy(alpha = 0.85f)); drawPath(pouch, ink, style = Stroke(5f))
    }
    1 -> { // string length: a tape runs from the knot to the middle of the phone; the length cycles 20, 30, 60 cm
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
    2 -> { // hang: a rod over two chairs, the string tied to it
      val rodY = top + 20
      drawLine(white, Offset(cx - 200, rodY), Offset(cx + 200, rodY), 14f, StrokeCap.Round)
      for (sx in listOf(cx - 190, cx + 190)) { drawLine(Color(0xFFD99E00), Offset(sx, rodY), Offset(sx, size.height * 0.75f), 12f); drawLine(Color(0xFFD99E00), Offset(sx - 50, size.height * 0.75f), Offset(sx + 50, size.height * 0.75f), 12f) }
      val th = (6 * sin(t * 2.2f)) * (PI / 180).toFloat()
      val len = size.height * 0.38f
      val bob = Offset(cx + len * sin(th), rodY + len * cos(th))
      drawLine(white, Offset(cx, rodY), bob, 6f)
      phone(bob.copy(y = bob.y + 40), 100f, 180f, tilt = th * 180f / PI.toFloat())
    }
    3 -> { // small angle: protractor with a green zone, the needle is the real tilt
      val pivot = Offset(cx, size.height * 0.28f)
      val r = size.width * 0.38f
      drawArc(Color(0x66FFFFFF), 0f, 180f, true, Offset(pivot.x - r, pivot.y - r), Size(2 * r, 2 * r))
      drawArc(Color(0xAA58CC02), 90f - maxDeg, 2f * maxDeg, true, Offset(pivot.x - r, pivot.y - r), Size(2 * r, 2 * r))
      for (d in -90..90 step 15) { val a = Math.toRadians(d.toDouble()); drawLine(ink, Offset(pivot.x + (r - 16) * sin(a).toFloat(), pivot.y + (r - 16) * cos(a).toFloat()), Offset(pivot.x + r * sin(a).toFloat(), pivot.y + r * cos(a).toFloat()), 3f) }
      val deg = if (calibrated && tiltDeg != null) tiltDeg else 10f * sin(t * 1.8f) // demo wobble until the real tilt is set
      val a = Math.toRadians(deg.toDouble())
      val tip = Offset(pivot.x + r * 0.9f * sin(a).toFloat(), pivot.y + r * 0.9f * cos(a).toFloat())
      drawLine(if (deg <= maxDeg) Color(0xFF58CC02) else Color(0xFFFF7A59), pivot, tip, 9f, StrokeCap.Round)
      phone(Offset(tip.x, tip.y + 40), 90f, 160f, tilt = -deg)
      drawCircle(Color(0xFFFFCC33), 12f, pivot)
    }
    else -> { // hands free: the phone swings; the student stands back
      val pivot = Offset(cx, top)
      val th = (12 * cos(t * 3.0f)) * (PI / 180).toFloat()
      val len = size.height * 0.4f
      val bob = Offset(pivot.x + len * sin(th), pivot.y + len * cos(th))
      drawLine(white, pivot, bob, 6f); phone(bob.copy(y = bob.y + 40), 100f, 180f, tilt = th * 180f / PI.toFloat())
      drawCircle(Color(0xFFFFCC33), 12f, pivot)
    }
  }
}
