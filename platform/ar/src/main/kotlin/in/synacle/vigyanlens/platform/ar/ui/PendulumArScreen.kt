package `in`.synacle.vigyanlens.platform.ar.ui

import android.Manifest
import android.content.pm.PackageManager
import android.opengl.Matrix
import android.os.SystemClock
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.ar.core.Anchor
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState
import dev.romainguy.kotlin.math.Float3
import dev.romainguy.kotlin.math.Quaternion
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.node.CubeNode
import io.github.sceneview.node.CylinderNode
import io.github.sceneview.node.Node
import io.github.sceneview.node.SphereNode
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

private val Orange = Color(0xFFFF5A1F)
private val Blue = Color(0xFF2979FF)
private val InkC = Color(0xFF1E2A3A)

/**
 * The pendulum in AR, hands-on. No flat surface is needed: a pendulum hangs from a point in the air, so a tap hangs a real-size rig in front of
 * the camera and ARCore keeps it fixed in the room while you walk around it.
 *
 * Two pendulums hang side by side so they cannot be confused: the ORANGE ball (left) swings with the period the phone measured, the BLUE
 * cube (right) with the student's guess. Touch: drag a ball back and let go to start both swinging from that angle (a wrong guess drifts out
 * of step); drag anywhere else to carry the whole rig through the room; pinch to resize.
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
    Modifier.clip(shape).background(if (primary) Color(0xFF58CC02) else Color.White).border(3.dp, InkC, shape).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) { Text(text, fontWeight = FontWeight.ExtraBold, maxLines = 1, color = if (primary) Color.White else InkC) }
}

private class Label(val text: String, val color: Color, val x: Float, val y: Float)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArPendulum(lengthM: Float, measured: Float, guess: Float?, onClose: () -> Unit) {
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val density = LocalDensity.current.density
  var tracking by remember { mutableStateOf(false) }
  var placed by remember { mutableStateOf(false) }
  var lost by remember { mutableStateOf(false) }
  var why by remember { mutableStateOf("") }
  var paused by remember { mutableStateOf(false) }
  var showGuess by remember { mutableStateOf(true) }
  var scaleText by remember { mutableStateOf(1f) }
  var holding by remember { mutableStateOf(false) }
  var labels by remember { mutableStateOf(emptyList<Label>()) }
  val rig = remember { Rig(lengthM, measured, guess, density) }
  rig.showGuess = showGuess
  rig.setPaused(paused)
  DisposableEffect(Unit) { onDispose { rig.release() } }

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
            lost = placed && !ok
            val reason = if (ok) "" else when (cam.trackingFailureReason) {
              TrackingFailureReason.INSUFFICIENT_LIGHT -> "It is too dark. Turn on a light."
              TrackingFailureReason.INSUFFICIENT_FEATURES -> "Point at something with detail, like a bookshelf. A plain wall or desk cannot be tracked."
              TrackingFailureReason.EXCESSIVE_MOTION -> "Too fast. Move the phone slowly."
              TrackingFailureReason.CAMERA_UNAVAILABLE -> "The camera is busy in another app."
              else -> "Hold the phone up and move it slowly."
            }
            if (reason != why) { why = reason; android.util.Log.i("VL_AR", "tracking=$ok reason=${cam.trackingFailureReason}") }
            cam.getViewMatrix(rig.viewM, 0)
            cam.getProjectionMatrix(rig.projM, 0, 0.05f, 50f)
            rig.session = session
            if (ok && rig.placeRequest && !rig.placed) {
              rig.placeRequest = false
              rig.place(cam.pose.translation, rig.cameraForward(), session)
              placed = true
            }
            if (rig.placed) {
              rig.update()
              if (scaleText != rig.scale) scaleText = rig.scale
              if (holding != rig.holding) holding = rig.holding
              if (++rig.frameCount % 3 == 0) labels = rig.labels()
            }
          },
          onSessionFailed = { tracking = false },
        ) {
          override val activity: ComponentActivity? get() = null
        }
        view.lifecycle = lifecycle
        rig.view = view
        view.setOnTouchListener { v, e -> rig.touch(e, v.width, v.height).also { if (e.action == MotionEvent.ACTION_UP) v.performClick() } }
        view
      },
    )
    if (placed) labels.forEach { l ->
      Box(
        Modifier.offset { IntOffset((l.x - 60 * density).toInt(), l.y.toInt()) }.clip(RoundedCornerShape(50)).background(l.color).border(2.dp, Color.White, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
      ) { Text(l.text, color = Color.White, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.labelMedium) }
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Chip("‹ Back", false, onClose)
        Box(Modifier.weight(1f, fill = false).clip(RoundedCornerShape(24.dp)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
          Text(
            when {
              lost -> "Lost tracking. Move slowly back to where you were."
              !tracking -> why.ifEmpty { "Starting AR…" }
              !placed -> "Tap anywhere to hang the pendulums"
              holding -> "Holding. Let go to swing."
              else -> "Drag a ball back and let go. Drag elsewhere to move. Pinch to resize."
            },
            fontWeight = FontWeight.Bold, color = InkC,
          )
        }
      }
      Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.93f)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Box(Modifier.clip(CircleShape).background(Orange).padding(8.dp))
          Text("Orange ball: measured, one swing = ${"%.2f".format(measured)} s", color = Orange, fontWeight = FontWeight.ExtraBold)
        }
        if (guess != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Box(Modifier.background(Blue).padding(8.dp))
          Text("Blue cube: your guess, one swing = ${"%.2f".format(guess)} s", color = Blue, fontWeight = FontWeight.ExtraBold)
        }
        Text("String ${"%.0f".format(lengthM * 100)} cm · size ×${"%.1f".format(scaleText)}", color = Color(0xFF5B6B80))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Chip(if (paused) "▶ Play" else "❚❚ Pause", true) { paused = !paused }
          Chip("Swing again", false) { rig.swingAgain() }
          if (guess != null) Chip(if (showGuess) "Hide guess" else "Show guess", false) { showGuess = !showGuess }
          Chip(if (placed) "Place again" else "Place", false) { rig.placeAgain(); placed = false }
        }
      }
    }
  }
}

/** The AR rig: all geometry, gestures and timing. Everything runs on the main thread (touch and ARCore frame callbacks). */
private class Rig(private val length: Float, private val measured: Float, private val guess: Float?, private val density: Float) {
  var view: ARSceneView? = null
  var session: Session? = null
  val viewM = FloatArray(16)
  val projM = FloatArray(16)
  private val vp = FloatArray(16)
  private val inv = FloatArray(16)
  var placeRequest = false
  var placed = false
  var holding = false
  var scale = 1f
  var showGuess = true
  var frameCount = 0
  private var root: Node? = null
  private var anchor: Anchor? = null
  private var pivot = floatArrayOf(0f, 0f, 0f)
  private var yaw = 0f
  private val pends = ArrayList<Pend>()
  private var pausedAt = 0L
  private var pausedTotal = 0L
  private var heldAngle = 0f

  private class Pend(val arm: Node, val period: Float, val xOff: Float, val name: String, val color: Color) {
    var amp = Math.toRadians(14.0).toFloat()
    var tr = 0f
  }

  private fun nowS(): Float = ((if (pausedAt != 0L) pausedAt else SystemClock.uptimeMillis()) - pausedTotal) / 1000f

  fun setPaused(p: Boolean) {
    if (p && pausedAt == 0L) pausedAt = SystemClock.uptimeMillis()
    if (!p && pausedAt != 0L) { pausedTotal += SystemClock.uptimeMillis() - pausedAt; pausedAt = 0L }
  }

  // ---- math: screen <-> world ----

  private fun updateVp() { Matrix.multiplyMM(vp, 0, projM, 0, viewM, 0); Matrix.invertM(inv, 0, vp, 0) }

  private fun unproject(nx: Float, ny: Float, nz: Float): FloatArray {
    val o = FloatArray(4)
    Matrix.multiplyMV(o, 0, inv, 0, floatArrayOf(nx, ny, nz, 1f), 0)
    return floatArrayOf(o[0] / o[3], o[1] / o[3], o[2] / o[3])
  }

  /** Ray through a touch point: origin and unit direction in world space. */
  private fun ray(px: Float, py: Float, w: Int, h: Int): Pair<FloatArray, FloatArray> {
    updateVp()
    val nx = 2f * px / w - 1f
    val ny = 1f - 2f * py / h
    val a = unproject(nx, ny, -1f)
    val b = unproject(nx, ny, 1f)
    val d = floatArrayOf(b[0] - a[0], b[1] - a[1], b[2] - a[2])
    val n = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2])
    return a to floatArrayOf(d[0] / n, d[1] / n, d[2] / n)
  }

  /** The camera looks along -z of its own frame; the view matrix holds that axis in its third row. */
  fun cameraForward(): FloatArray = floatArrayOf(-viewM[2], -viewM[6], -viewM[10])

  private fun project(p: FloatArray, w: Int, h: Int): Offset? {
    updateVp()
    val o = FloatArray(4)
    Matrix.multiplyMV(o, 0, vp, 0, floatArrayOf(p[0], p[1], p[2], 1f), 0)
    if (o[3] <= 0f) return null
    return Offset((o[0] / o[3] + 1f) / 2f * w, (1f - o[1] / o[3]) / 2f * h)
  }

  private fun hitPlane(r: Pair<FloatArray, FloatArray>, p0: FloatArray, n: FloatArray): FloatArray? {
    val (o, d) = r
    val den = n[0] * d[0] + n[1] * d[1] + n[2] * d[2]
    if (abs(den) < 1e-5f) return null
    val t = (n[0] * (p0[0] - o[0]) + n[1] * (p0[1] - o[1]) + n[2] * (p0[2] - o[2])) / den
    if (t < 0f) return null
    return floatArrayOf(o[0] + d[0] * t, o[1] + d[1] * t, o[2] + d[2] * t)
  }

  // The rig's frame: z points at the camera as placed, x is to the right of it, y is up.
  private fun xAxis() = floatArrayOf(cos(yaw), 0f, -sin(yaw))

  private fun zAxis() = floatArrayOf(sin(yaw), 0f, cos(yaw))

  private fun bobWorld(p: Pend, theta: Float): FloatArray {
    val x = xAxis()
    val lx = p.xOff * scale + length * scale * sin(theta)
    val ly = -length * scale * cos(theta)
    return floatArrayOf(pivot[0] + x[0] * lx, pivot[1] + ly, pivot[2] + x[2] * lx)
  }

  private fun angleOf(p: Pend, t: Float): Float = if (holding) heldAngle else p.amp * cos((2 * PI * (t - p.tr) / p.period).toFloat())

  // ---- placing ----

  fun place(cam: FloatArray, fwd: FloatArray, s: Session) {
    val dist = 0.9f
    val px = cam[0] + fwd[0] * dist
    val pz = cam[2] + fwd[2] * dist
    val py = cam[1] + fwd[1] * dist + length / 2f + 0.06f // the whole pendulum sits in the middle of the view
    pivot = floatArrayOf(px, py, pz)
    yaw = atan2(cam[0] - px, cam[2] - pz)
    anchorAt(s)
    build()
    placed = true
  }

  private fun anchorAt(s: Session) {
    anchor?.detach()
    anchor = s.createAnchor(Pose(pivot, floatArrayOf(0f, sin(yaw / 2f), 0f, cos(yaw / 2f))))
  }

  fun placeAgain() {
    clear()
    placeRequest = true
  }

  private fun build() {
    val v = view ?: return
    val engine = v.engine
    val m = v.materialLoader
    val orange = m.createColorInstance(Orange.toArgb(), 0f, 0.35f, 0.5f)
    val blue = m.createColorInstance(Blue.toArgb(), 0f, 0.35f, 0.5f)
    val ink = m.createColorInstance(InkC.toArgb(), 0f, 0.6f, 0.4f)
    val node = Node(engine)
    node.addChildNode(CubeNode(engine, Float3(0.34f, 0.014f, 0.035f), Float3(0f, 0.007f, 0f), ink))
    fun arm(color: com.google.android.filament.MaterialInstance, x: Float, cube: Boolean, period: Float, name: String, c: Color): Pend {
      val a = Node(engine)
      a.position = Float3(x, 0f, 0f)
      a.addChildNode(CylinderNode(engine, 0.0025f, length, Float3(0f, -length / 2f, 0f), 12, color))
      a.addChildNode(
        if (cube) CubeNode(engine, Float3(0.05f, 0.05f, 0.05f), Float3(0f, -length, 0f), color)
        else SphereNode(engine, 0.032f, Float3(0f, -length, 0f), 24, 24, color),
      )
      node.addChildNode(a)
      return Pend(a, period, x, name, c)
    }
    pends.clear()
    pends += arm(orange, if (guess != null) -0.09f else 0f, false, measured, "Measured ${"%.2f".format(measured)} s", Orange)
    if (guess != null) pends += arm(blue, 0.09f, true, guess, "Your guess ${"%.2f".format(guess)} s", Blue)
    root = node
    v.addChildNode(node)
    swingAgain()
  }

  fun swingAgain() {
    pends.forEach { it.amp = Math.toRadians(14.0).toFloat(); it.tr = nowS() }
    holding = false
  }

  private fun clear() {
    root?.let { n -> view?.removeChildNode(n); n.destroy() }
    root = null
    pends.clear()
    placed = false
    holding = false
    anchor?.detach()
    anchor = null
  }

  fun release() {
    clear()
    view?.let { it.lifecycle = null; it.destroy() }
    view = null
  }

  // ---- per frame ----

  fun update() {
    val node = root ?: return
    if (!dragging) anchor?.let { a -> if (a.trackingState == TrackingState.TRACKING) { val t = a.pose.translation; pivot = floatArrayOf(t[0], t[1], t[2]) } }
    node.worldPosition = Float3(pivot[0], pivot[1], pivot[2])
    node.worldQuaternion = Quaternion(0f, sin(yaw / 2f), 0f, cos(yaw / 2f))
    node.scale = Float3(scale, scale, scale)
    val t = nowS()
    pends.forEachIndexed { i, p ->
      p.arm.rotation = io.github.sceneview.math.Rotation(0f, 0f, Math.toDegrees(angleOf(p, t).toDouble()).toFloat())
      if (i == 1) p.arm.isVisible = showGuess
    }
  }

  /** Floating names under each ball, projected from the 3D positions. */
  fun labels(): List<Label> {
    val v = view ?: return emptyList()
    val t = nowS()
    return pends.filterIndexed { i, _ -> i == 0 || showGuess }.mapNotNull { p ->
      project(bobWorld(p, angleOf(p, t)), v.width, v.height)?.let { Label(p.name, p.color, it.x, it.y + 40 * density) }
    }
  }

  // ---- touch ----

  private enum class Mode { NONE, BOB, MOVE, PINCH }

  private var mode = Mode.NONE
  private var dragging = false
  private var downX = 0f
  private var downY = 0f
  private var moved = false
  private var pivot0 = floatArrayOf(0f, 0f, 0f)
  private var hit0: FloatArray? = null
  private var pinch0 = 1f
  private var scale0 = 1f

  fun touch(e: MotionEvent, w: Int, h: Int): Boolean {
    when (e.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        downX = e.x; downY = e.y; moved = false; mode = Mode.NONE
        if (placed) {
          val t = nowS()
          val near = pends.indices.firstOrNull { i ->
            if (i == 1 && !showGuess) return@firstOrNull false
            project(bobWorld(pends[i], angleOf(pends[i], t)), w, h)?.let { hypot(it.x - e.x, it.y - e.y) < 70 * density } == true
          }
          if (near != null) {
            mode = Mode.BOB; holding = true; dragBob(e.x, e.y, w, h)
          } else {
            mode = Mode.MOVE; dragging = true; pivot0 = pivot.copyOf()
            hit0 = hitPlane(ray(e.x, e.y, w, h), pivot0, cameraForward())
          }
        }
      }
      MotionEvent.ACTION_POINTER_DOWN -> if (placed && e.pointerCount == 2) {
        if (mode == Mode.BOB) letGo()
        mode = Mode.PINCH; dragging = false
        pinch0 = hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)).coerceAtLeast(1f); scale0 = scale
      }
      MotionEvent.ACTION_MOVE -> {
        if (hypot(e.x - downX, e.y - downY) > 12 * density) moved = true
        when (mode) {
          Mode.BOB -> dragBob(e.x, e.y, w, h)
          Mode.MOVE -> hit0?.let { h0 ->
            hitPlane(ray(e.x, e.y, w, h), pivot0, cameraForward())?.let { hh ->
              pivot = floatArrayOf(pivot0[0] + hh[0] - h0[0], pivot0[1] + hh[1] - h0[1], pivot0[2] + hh[2] - h0[2])
            }
          }
          Mode.PINCH -> if (e.pointerCount >= 2) scale = (scale0 * hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1)) / pinch0).coerceIn(0.5f, 4f)
          Mode.NONE -> Unit
        }
      }
      MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
        when {
          mode == Mode.BOB -> letGo()
          mode == Mode.MOVE && moved -> { dragging = false; session?.let { anchorAt(it) } }
          mode == Mode.NONE && !placed && e.actionMasked == MotionEvent.ACTION_UP && !moved -> placeRequest = true
        }
        dragging = false
        mode = Mode.NONE
      }
    }
    return true
  }

  /** Pulls the ball to where the finger is, as an angle on the swing plane. */
  private fun dragBob(x: Float, y: Float, w: Int, h: Int) {
    val p = hitPlane(ray(x, y, w, h), pivot, zAxis()) ?: return
    val ax = xAxis()
    val dx = (p[0] - pivot[0]) * ax[0] + (p[2] - pivot[2]) * ax[2]
    heldAngle = atan2(dx, -(p[1] - pivot[1])).coerceIn(-1.05f, 1.05f) // up to about 60 degrees
  }

  /** Letting go starts both pendulums from the held angle, at the same instant. */
  private fun letGo() {
    val t = nowS()
    pends.forEach { it.amp = heldAngle; it.tr = t }
    holding = false
  }
}
