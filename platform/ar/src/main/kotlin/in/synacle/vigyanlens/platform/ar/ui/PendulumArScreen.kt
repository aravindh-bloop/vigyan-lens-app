package `in`.synacle.vigyanlens.platform.ar.ui

import android.Manifest
import android.content.pm.PackageManager
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as GSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import `in`.synacle.vigyanlens.platform.ar.ball.Blob
import `in`.synacle.vigyanlens.platform.ar.ball.BallAnalyzer
import `in`.synacle.vigyanlens.platform.ar.ball.BallFinder
import `in`.synacle.vigyanlens.platform.ar.ball.ColourLearner
import `in`.synacle.vigyanlens.platform.ar.ball.ColourTarget
import `in`.synacle.vigyanlens.platform.ar.ball.RgbFrame
import `in`.synacle.vigyanlens.platform.ar.ball.SwingTracker
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

private val Orange = Color(0xFFFF5A1F)
private val Blue = Color(0xFF2979FF)
private val Green = Color(0xFF1FA84F)
private val InkC = Color(0xFF1E2A3A)

/**
 * The pendulum on camera, with a coloured ball as the prop. The student ties a bright ball (or sticker) to a real string, taps the ball so the
 * app learns its colour, taps the point where the string is tied, and the app follows the ball in the video: it reads the swing angle and
 * period from the picture (a second, independent measurement) and draws two ghost pendulums from the same pivot, locked in step with the
 * real ball at the start: blue for the student's guess, green for the formula. A wrong guess drifts away from the real ball.
 * No plane detection and no room tracking, so it works in any room that is lit well enough to see the ball.
 */
@Composable
fun PendulumArScreen(lengthM: Float, measuredPeriodS: Float, guessPeriodS: Float?, onClose: () -> Unit) {
  val context = LocalContext.current
  var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
  val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
  LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
  Box(Modifier.fillMaxSize().background(Color(0xFF101A26))) {
    if (!granted) {
      Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
        Text("Allow the camera so the app can follow your ball.", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Chip("Allow camera", true) { ask.launch(Manifest.permission.CAMERA) }
        Chip("Back", false, onClose)
      }
    } else BallScreen(lengthM, measuredPeriodS, guessPeriodS, onClose)
  }
}

@Composable
private fun Chip(text: String, primary: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Box(
    Modifier.clip(shape).background(if (primary) Color(0xFF58CC02) else Color.White).border(3.dp, InkC, shape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    contentAlignment = Alignment.Center,
  ) { Text(text, fontWeight = FontWeight.ExtraBold, maxLines = 1, fontSize = 13.sp, color = if (primary) Color.White else InkC) }
}

private enum class Step { COLOUR, PIVOT, TRACK }

/** All the tracking state; frames arrive on the analyzer thread, results are handled on the main thread. */
private class Session(val lengthM: Float, val measuredS: Float, val guessS: Float?) {
  @Volatile var target: ColourTarget? = null
  @Volatile var latest: RgbFrame? = null
  private var finder: BallFinder? = null
  var frameW = 240
  var frameH = 320

  // main thread
  var step = Step.COLOUR
  var pivot: Offset? = null
  var blob: Blob? = null
  var timeS = 0.0
  val tracker = SwingTracker()
  val trail = ArrayDeque<Offset>()
  var lengthPx = 0f
  var syncPending = true
  var tSync: Double? = null
  var ghostAmpDeg = 10.0
  var thumb: android.graphics.Bitmap? = null
  private var frames = 0

  val formulaS: Double get() = 2 * PI * sqrt(lengthM / 9.8)

  /** Analyzer thread. */
  fun detect(f: RgbFrame): Blob? {
    latest = f
    if (++frames % 6 == 0) { // a small copy of exactly what the detector sees, for the "what I see" corner
      val bmp = thumb?.takeIf { it.width == f.width && it.height == f.height } ?: android.graphics.Bitmap.createBitmap(f.width, f.height, android.graphics.Bitmap.Config.ARGB_8888).also { thumb = it }
      bmp.setPixels(f.argb, 0, f.width, 0, 0, f.width, f.height)
    }
    val t = target ?: return null
    val fd = finder?.takeIf { frameW == f.width && frameH == f.height } ?: BallFinder(f.width, f.height).also { finder = it }
    return fd.find(f, t)
  }

  /** Main thread. */
  fun onFrame(tS: Double, b: Blob?) {
    timeS = tS
    blob = b
    val p = pivot
    if (b != null) {
      trail.addLast(Offset(b.x, b.y)); if (trail.size > 45) trail.removeFirst()
      if (step == Step.TRACK && p != null) {
        val d = hypot(b.x - p.x, b.y - p.y)
        lengthPx = if (lengthPx == 0f) d else lengthPx * 0.9f + d * 0.1f
        if (tracker.add(tS, b.x, b.y, p.x, p.y) && syncPending) {
          tSync = tracker.lastUpCrossS
          ghostAmpDeg = max(tracker.amplitudeDeg, 4.0)
          syncPending = false
        }
      }
    }
  }

  fun resync() { tracker.reset(); tSync = null; syncPending = true }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BallScreen(lengthM: Float, measured: Float, guess: Float?, onClose: () -> Unit) {
  val owner = LocalLifecycleOwner.current
  val context = LocalContext.current
  val session = remember { Session(lengthM, measured, guess) }
  var tick by remember { mutableIntStateOf(0) }
  var step by remember { mutableStateOf(Step.COLOUR) }
  var demo by remember { mutableStateOf(false) }
  var message by remember { mutableStateOf<String?>(null) }
  var viewW by remember { mutableIntStateOf(1) }
  var viewH by remember { mutableIntStateOf(1) }
  val executor = remember { Executors.newSingleThreadExecutor() }
  val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }

  DisposableEffect(owner) {
    val future = ProcessCameraProvider.getInstance(context)
    val selector = ResolutionSelector.Builder()
      .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
      .setResolutionStrategy(ResolutionStrategy(Size(640, 480), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
      .build()
    val listener = Runnable {
      runCatching {
        val provider = future.get()
        val preview = Preview.Builder().setResolutionSelector(selector).build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val analysis = ImageAnalysis.Builder().setResolutionSelector(selector).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        analysis.setAnalyzer(executor, BallAnalyzer { f ->
          val b = session.detect(f)
          val t = f.timestampNs / 1e9
          val w = f.width; val h = f.height
          previewView.post {
            session.frameW = w; session.frameH = h
            if (!demo) { session.onFrame(t, b); tick++ }
          }
        })
        provider.unbindAll()
        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
      }.onFailure { message = "The camera could not start: ${it.message}" }
    }
    future.addListener(listener, ContextCompat.getMainExecutor(context))
    onDispose { runCatching { future.get().unbindAll() }; executor.shutdown() }
  }

  // A simulated ball for trying the screen without a real pendulum (and for demos).
  LaunchedEffect(demo) {
    if (!demo) return@LaunchedEffect
    session.pivot = Offset(session.frameW * 0.5f, session.frameH * 0.2f)
    session.lengthPx = session.frameH * 0.30f
    session.step = Step.TRACK; step = Step.TRACK
    session.tracker.reset(); session.syncPending = true; session.tSync = null
    val t0 = System.nanoTime()
    while (demo) {
      val t = (System.nanoTime() - t0) / 1e9
      val th = Math.toRadians(14.0) * sin(2 * PI * t / session.measuredS)
      val p = session.pivot!!
      session.onFrame(t, Blob(p.x + session.lengthPx * sin(th).toFloat(), p.y + session.lengthPx * cos(th).toFloat(), 8f, 200))
      tick++
      kotlinx.coroutines.delay(33)
    }
  }

  fun toFrame(x: Float, y: Float): Offset {
    val s = max(viewW / session.frameW.toFloat(), viewH / session.frameH.toFloat())
    return Offset((x - viewW / 2f) / s + session.frameW / 2f, (y - viewH / 2f) / s + session.frameH / 2f)
  }

  Box(Modifier.fillMaxSize().onSizeChanged { viewW = it.width; viewH = it.height }) {
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
    Canvas(
      Modifier.fillMaxSize().pointerInput(Unit) {
        detectTapGestures { pos ->
          val f = toFrame(pos.x, pos.y)
          when (session.step) {
            Step.COLOUR -> {
              val fr = session.latest
              val t = if (fr != null) ColourLearner.learn(fr, f.x.toInt(), f.y.toInt()) else null
              if (t == null) message = "That spot is grey, white or dark. Tap the middle of the brightly coloured ball."
              else { session.target = t; session.step = Step.PIVOT; step = Step.PIVOT; message = null }
            }
            Step.PIVOT -> { session.pivot = f; session.step = Step.TRACK; step = Step.TRACK; session.tracker.reset(); session.syncPending = true; session.lengthPx = 0f; message = null }
            Step.TRACK -> Unit
          }
          tick++
        }
      },
    ) {
      @Suppress("UNUSED_EXPRESSION") tick
      val s = max(size.width / session.frameW, size.height / session.frameH)
      fun at(p: Offset) = Offset((p.x - session.frameW / 2f) * s + size.width / 2f, (p.y - session.frameH / 2f) * s + size.height / 2f)
      val piv = session.pivot?.let(::at)
      val b = session.blob
      // the path the ball has just taken
      val pts = session.trail.map(::at)
      for (i in 1 until pts.size) drawLine(Orange.copy(alpha = i / pts.size.toFloat() * 0.8f), pts[i - 1], pts[i], 6f, StrokeCap.Round)
      if (b != null) {
        val c = at(Offset(b.x, b.y)); val r = b.radius * s
        drawCircle(Orange, r + 10f, c, style = Stroke(6f))
        drawLine(Orange, Offset(c.x - r - 18f, c.y), Offset(c.x + r + 18f, c.y), 3f); drawLine(Orange, Offset(c.x, c.y - r - 18f), Offset(c.x, c.y + r + 18f), 3f)
      }
      if (piv != null) {
        drawCircle(Color.White, 14f, piv); drawCircle(InkC, 14f, piv, style = Stroke(4f))
        if (b != null && session.step == Step.TRACK) drawLine(Orange, piv, at(Offset(b.x, b.y)), 5f, StrokeCap.Round)
        // ghosts: from the same pivot, the same length in the picture, locked to the real ball at the first crossing
        val tS = session.tSync
        if (tS != null && session.step == Step.TRACK) {
          val lenPx = session.lengthPx * s
          val amp = Math.toRadians(session.ghostAmpDeg)
          fun ghost(period: Double): Offset { val th = amp * sin(2 * PI * (session.timeS - tS) / period); return Offset(piv.x + lenPx * sin(th).toFloat(), piv.y + lenPx * cos(th).toFloat()) }
          session.guessS?.let { g ->
            val o = ghost(g.toDouble())
            drawLine(Blue.copy(alpha = 0.85f), piv, o, 4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f)))
            drawRect(Blue, Offset(o.x - 20f, o.y - 20f), GSize(40f, 40f)); drawRect(Color.White, Offset(o.x - 20f, o.y - 20f), GSize(40f, 40f), style = Stroke(4f))
          }
          val o2 = ghost(session.formulaS)
          drawLine(Green.copy(alpha = 0.85f), piv, o2, 4f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f)))
          drawCircle(Green, 22f, o2, style = Stroke(8f))
        }
      }
    }
    session.thumb?.let { bmp ->
      @Suppress("UNUSED_EXPRESSION") tick
      androidx.compose.foundation.Image(
        bitmap = bmp.asImageBitmap(), contentDescription = "What the app sees",
        modifier = Modifier.safeDrawingPadding().padding(top = 70.dp, end = 12.dp).align(Alignment.TopEnd).size(64.dp, 86.dp).clip(RoundedCornerShape(8.dp)).border(2.dp, Color.White, RoundedCornerShape(8.dp)),
      )
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Chip("‹ Back", false, onClose)
        Box(Modifier.weight(1f, fill = false).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.93f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
          Text(
            message ?: when (step) {
              Step.COLOUR -> "1. Hang a brightly coloured ball on a string. Tap the middle of the ball."
              Step.PIVOT -> "2. Tap the point where the string is tied."
              Step.TRACK -> if (session.blob == null && !demo) "I cannot see the ball. Keep it in view and well lit." else if (session.tSync == null) "Pull the ball a little to the side and let go." else "Following the ball."
            },
            fontWeight = FontWeight.Bold, color = InkC,
          )
        }
      }
      Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        @Suppress("UNUSED_EXPRESSION") tick
        val tr = session.tracker
        if (step == Step.TRACK) {
          Text(
            "Camera sees ${tr.periodS?.let { "T = ${"%.2f".format(it)} s" } ?: "T = …"} · ${tr.swings} swings · swing size ${"%.0f".format(tr.amplitudeDeg)}°",
            fontWeight = FontWeight.ExtraBold, color = Orange, fontSize = 13.sp,
          )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.clip(CircleShape).background(Orange).padding(5.dp)); Text("Real ball (phone: ${"%.2f".format(measured)} s)", color = InkC, fontSize = 12.sp)
          }
          if (guess != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.background(Blue).padding(5.dp)); Text("Your guess ${"%.2f".format(guess)} s", color = Blue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.clip(CircleShape).border(2.dp, Green, CircleShape).padding(5.dp)); Text("Formula ${"%.2f".format(session.formulaS)} s", color = Green, fontWeight = FontWeight.Bold, fontSize = 12.sp)
          }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Chip("Pick ball", false) { session.target = null; session.step = Step.COLOUR; step = Step.COLOUR; session.trail.clear(); session.resync(); demo = false }
          if (step == Step.TRACK) Chip("Sync ghosts", false) { session.resync() }
          Chip(if (demo) "Stop demo" else "Demo ball", demo) { demo = !demo; if (!demo) { session.step = Step.COLOUR; step = Step.COLOUR; session.pivot = null; session.tracker.reset(); session.tSync = null } }
        }
      }
    }
  }
}
