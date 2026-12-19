package `in`.synacle.vigyanlens.platform.ar.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Pose
import com.google.ar.core.TrackingState
import dev.romainguy.kotlin.math.Float3
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.ar.node.AnchorNode
import io.github.sceneview.math.Rotation
import io.github.sceneview.node.CubeNode
import io.github.sceneview.node.CylinderNode
import io.github.sceneview.node.Node
import io.github.sceneview.node.SphereNode
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The pendulum in AR. No flat surface is needed: a pendulum hangs from a point in the air, so the pivot is placed where you tap, in front of
 * the camera, and ARCore's motion tracking keeps it fixed in the room while you walk around it. The coral pendulum swings with the period the
 * phone measured; the blue one swings with the student's guess. Both start together, so a wrong guess drifts out of step. Lengths are real size.
 */
@Composable
fun PendulumArScreen(lengthM: Float, measuredPeriodS: Float, guessPeriodS: Float?, onClose: () -> Unit) {
  val context = LocalContext.current
  var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
  val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
  LaunchedEffect(Unit) { if (!granted) ask.launch(Manifest.permission.CAMERA) }
  val availability = remember { ArCoreApk.getInstance().checkAvailability(context) }
  Box(Modifier.fillMaxSize().background(Color(0xFF101A26))) {
    when {
      !granted -> Message("Allow the camera to see the pendulum in your room.", "Allow camera", { ask.launch(Manifest.permission.CAMERA) }, onClose)
      availability.isTransient -> Message("Checking AR on this phone…", null, {}, onClose)
      !availability.isSupported -> Message("This phone does not support AR. The side-by-side pendulums on the previous page show the same thing.", null, {}, onClose)
      availability != ArCoreApk.Availability.SUPPORTED_INSTALLED -> Message("Google Play Services for AR must be installed or updated from the Play Store.", null, {}, onClose)
      else -> ArPendulum(lengthM, measuredPeriodS, guessPeriodS, onClose)
    }
  }
}

@Composable
private fun Message(text: String, action: String?, onAction: () -> Unit, onClose: () -> Unit) {
  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
    Text(text, color = Color.White, style = MaterialTheme.typography.titleMedium)
    action?.let { Chip(it, true, onAction) }
    Chip("Back", false, onClose)
  }
}

@Composable
private fun Chip(text: String, primary: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Box(
    Modifier.clip(shape).background(if (primary) Color(0xFF58CC02) else Color.White).border(3.dp, Color(0xFF1E2A3A), shape).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
    contentAlignment = Alignment.Center,
  ) { Text(text, fontWeight = FontWeight.ExtraBold, maxLines = 1, color = if (primary) Color.White else Color(0xFF1E2A3A)) }
}

private class Pend(val arm: Node, val period: Float)

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ArPendulum(lengthM: Float, measured: Float, guess: Float?, onClose: () -> Unit) {
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  var tracking by remember { mutableStateOf(false) }
  var placed by remember { mutableStateOf(false) }
  var paused by remember { mutableStateOf(false) }
  var showGhost by remember { mutableStateOf(true) }
  var scale by remember { mutableFloatStateOf(1f) }
  var lost by remember { mutableStateOf(false) }
  var why by remember { mutableStateOf("") }
  // Handles shared with the render callback (main thread).
  val box = remember { Holder() }
  box.paused = paused; box.ghost = showGhost; box.scale = scale

  DisposableEffect(Unit) { onDispose { box.release() } }

  Box(Modifier.fillMaxSize()) {
    AndroidView(
      modifier = Modifier.fillMaxSize(),
      factory = { ctx ->
        val view = object : ARSceneView(
          context = ctx,
          sessionConfiguration = { _, config ->
            config.planeFindingMode = Config.PlaneFindingMode.DISABLED // no table or floor is needed
            config.depthMode = Config.DepthMode.DISABLED
            config.lightEstimationMode = Config.LightEstimationMode.AMBIENT_INTENSITY
            config.focusMode = Config.FocusMode.AUTO
          },
          onSessionUpdated = { session, frame ->
            val cam = frame.camera
            val ok = cam.trackingState == TrackingState.TRACKING
            if (ok != tracking) tracking = ok
            val reason = if (ok) "" else when (cam.trackingFailureReason) {
              com.google.ar.core.TrackingFailureReason.INSUFFICIENT_LIGHT -> "It is too dark. Turn on a light."
              com.google.ar.core.TrackingFailureReason.INSUFFICIENT_FEATURES -> "Point at something with detail, like a bookshelf. A plain wall or desk cannot be tracked."
              com.google.ar.core.TrackingFailureReason.EXCESSIVE_MOTION -> "Too fast. Move the phone slowly."
              com.google.ar.core.TrackingFailureReason.CAMERA_UNAVAILABLE -> "The camera is busy in another app."
              else -> "Hold the phone up and move it slowly."
            }
            if (reason != why) { why = reason; android.util.Log.i("VL_AR", "tracking=$ok reason=${cam.trackingFailureReason}") }
            lost = placed && !ok
            if (box.tap && ok) {
              box.tap = false
              box.clear()
              val p = cam.pose
              val fwd = p.transformPoint(floatArrayOf(0f, 0f, -1f)).let { f -> floatArrayOf(f[0] - p.tx(), f[1] - p.ty(), f[2] - p.tz()) }
              val dist = 0.9f
              // Hang the pivot so the whole pendulum sits in the middle of the view.
              val px = p.tx() + fwd[0] * dist
              val py = p.ty() + fwd[1] * dist + lengthM / 2f + 0.06f
              val pz = p.tz() + fwd[2] * dist
              val yaw = atan2(p.tx() - px, p.tz() - pz) // face the camera
              val q = floatArrayOf(0f, sin(yaw / 2f), 0f, cos(yaw / 2f))
              box.view?.let { v -> box.build(v, session.createAnchor(Pose(floatArrayOf(px, py, pz), q)), lengthM, measured, guess); placed = true }
            }
            if (!box.paused) box.now = SystemClock.uptimeMillis()
            box.update()
          },
          onSessionFailed = { tracking = false },
        ) {
          override val activity: ComponentActivity? get() = null
        }
        view.lifecycle = lifecycle
        box.view = view
        view.setOnTouchListener { v, e ->
          if (e.action == android.view.MotionEvent.ACTION_UP) { box.tap = true; v.performClick() }
          true
        }
        view
      },
    )
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Chip("‹ Back", false, onClose)
        Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.9f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
          Text(
            when {
              lost -> "Lost tracking. Move slowly back to where you were."
              !tracking -> why.ifEmpty { "Starting AR…" }
              !placed -> "Tap anywhere to hang the pendulum"
              else -> "Walk around it. It stays where you hung it."
            },
            fontWeight = FontWeight.Bold, color = Color(0xFF1E2A3A),
          )
        }
      }
      Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.93f)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("● Coral: your measured pendulum, one swing = ${"%.2f".format(measured)} s", color = Color(0xFFD9482B), fontWeight = FontWeight.ExtraBold)
        if (guess != null) Text("● Blue: your guess, one swing = ${"%.2f".format(guess)} s", color = Color(0xFF1E88E5), fontWeight = FontWeight.ExtraBold)
        Text("String ${"%.0f".format(lengthM * 100)} cm, real size × ${"%.0f".format(scale)}", color = Color(0xFF5B6B80))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Chip(if (paused) "▶ Play" else "❚❚ Pause", true) { paused = !paused }
          Chip(if (placed) "Move it" else "Place", false) { box.tap = true }
          if (guess != null) Chip(if (showGhost) "Hide guess" else "Show guess", false) { showGhost = !showGhost }
          Chip("Size ×${if (scale >= 3f) 1 else (scale + 1).toInt()}", false) { scale = if (scale >= 3f) 1f else scale + 1f }
        }
      }
    }
  }
}

private class Holder {
  var view: ARSceneView? = null
  var tap = false
  var paused = false
  var ghost = true
  var scale = 1f
  var now = 0L
  private var anchorNode: AnchorNode? = null
  private var pends = emptyList<Pend>()
  private var ghostPend: Pend? = null
  private var t0 = 0L
  private var frozenAt = 0L
  private var pausedTotal = 0L
  private var lastPaused = false
  private var lastScale = 1f
  private var lastGhost = true
  private var amplitude = Math.toRadians(14.0)

  fun clear() {
    anchorNode?.let { n -> view?.removeChildNode(n); n.destroy() }
    anchorNode = null; pends = emptyList(); ghostPend = null
  }

  fun release() {
    clear()
    view?.let { it.lifecycle = null; it.destroy() }
    view = null
  }

  /** Builds the support bar and the two pendulums (coral = measured, blue = guess) under an anchor at [pivot]. */
  fun build(v: io.github.sceneview.ar.ARSceneView, anchor: com.google.ar.core.Anchor, length: Float, measured: Float, guess: Float?) {
    val engine = v.engine
    val m = v.materialLoader
    val coral = m.createColorInstance(Color(0xFFFF7A59).toArgb(), 0f, 0.5f, 0.5f)
    val blue = m.createColorInstance(Color(0xFF1E88E5).toArgb(), 0f, 0.5f, 0.5f)
    val ink = m.createColorInstance(Color(0xFF1E2A3A).toArgb(), 0f, 0.6f, 0.4f)
    val node = AnchorNode(engine, anchor)
    node.addChildNode(CubeNode(engine, Float3(0.24f, 0.012f, 0.03f), Float3(0f, 0.006f, 0f), ink))
    fun arm(color: com.google.android.filament.MaterialInstance, z: Float, bob: Float, period: Float): Pend {
      val a = Node(engine)
      a.position = Float3(0f, 0f, z)
      a.addChildNode(CylinderNode(engine, 0.0022f, length, Float3(0f, -length / 2f, 0f), 12, color))
      a.addChildNode(SphereNode(engine, bob, Float3(0f, -length, 0f), 24, 24, color))
      node.addChildNode(a)
      return Pend(a, period)
    }
    val main = arm(coral, 0.02f, 0.028f, measured)
    pends = listOf(main)
    if (guess != null) ghostPend = arm(blue, -0.02f, 0.024f, guess)
    anchorNode = node
    v.addChildNode(node)
    t0 = SystemClock.uptimeMillis(); pausedTotal = 0; lastPaused = false
  }

  fun update() {
    val node = anchorNode ?: return
    if (paused && !lastPaused) frozenAt = now
    if (!paused && lastPaused) pausedTotal += SystemClock.uptimeMillis() - frozenAt
    lastPaused = paused
    val t = ((if (paused) frozenAt else SystemClock.uptimeMillis()) - t0 - pausedTotal) / 1000f
    if (scale != lastScale) { node.scale = Float3(scale); lastScale = scale }
    ghostPend?.let { it.arm.isVisible = ghost }
    (pends + listOfNotNull(ghostPend)).forEach { p ->
      val th = (amplitude * cos(2 * PI * t / p.period)).toFloat()
      p.arm.rotation = Rotation(0f, 0f, Math.toDegrees(th.toDouble()).toFloat())
    }
  }
}

private fun Pose.tx() = translation[0]
private fun Pose.ty() = translation[1]
private fun Pose.tz() = translation[2]
