package `in`.synacle.vigyanlens.feature.home.impl

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlin.math.abs

/** Normalised look direction: yaw/pitch in roughly [-1, 1]. */
@Stable
interface LookController {
  val yaw: Float
  val pitch: Float
  val hasSensor: Boolean
  val motionEnabled: Boolean
  fun setMotionEnabled(enabled: Boolean)
  fun recenter()
  fun setLook(yaw: Float, pitch: Float = 0f)
  fun nudge(dx: Float, dy: Float)
}

@Stable
class FakeLookController(initialYaw: Float = 0f, initialPitch: Float = 0f) : LookController {
  override var yaw by mutableFloatStateOf(initialYaw)
    private set
  override var pitch by mutableFloatStateOf(initialPitch)
    private set
  override val hasSensor: Boolean = false
  private var _motionEnabled by mutableStateOf(false)
  override val motionEnabled: Boolean get() = _motionEnabled

  override fun setMotionEnabled(enabled: Boolean) { _motionEnabled = enabled }
  override fun recenter() { yaw = 0f; pitch = 0f }
  override fun setLook(yaw: Float, pitch: Float) {
    this.yaw = yaw.coerceIn(-1f, 1f)
    this.pitch = pitch.coerceIn(-1f, 1f)
  }
  override fun nudge(dx: Float, dy: Float) {
    yaw = (yaw + dx).coerceIn(-1f, 1f)
    pitch = (pitch + dy).coerceIn(-1f, 1f)
  }
}

@Stable
internal class SensorLookController(context: Context) : LookController, SensorEventListener {
  private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
  private val rotationSensor: Sensor? =
    sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
      ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

  override val hasSensor: Boolean = rotationSensor != null

  override var yaw by mutableFloatStateOf(0f)
    private set
  override var pitch by mutableFloatStateOf(0f)
    private set
  private var _motionEnabled by mutableStateOf(hasSensor)
  override val motionEnabled: Boolean get() = _motionEnabled

  // Preallocated to avoid per-sample allocation.
  private val rotationMatrix = FloatArray(9)
  private val adjustedMatrix = FloatArray(9)
  private val orientation = FloatArray(3)

  private var hasCenter = false
  private var hasRaw = false
  private var lastRawYaw = 0f
  private var lastRawPitch = 0f
  private var centerYaw = 0f
  private var centerPitch = 0f
  private var filteredYaw = 0f
  private var filteredPitch = 0f
  private var active = false
  private var lastPublishNs = 0L

  override fun setMotionEnabled(enabled: Boolean) {
    val want = enabled && hasSensor
    if (_motionEnabled == want) return
    _motionEnabled = want
    if (want) register() else unregister()
  }

  override fun recenter() {
    hasCenter = false
    filteredYaw = 0f
    filteredPitch = 0f
    yaw = 0f
    pitch = 0f
  }

  override fun setLook(yaw: Float, pitch: Float) {
    val targetYaw = wrapUnit(yaw)
    val targetPitch = pitch.coerceIn(-1f, 1f)
    this.yaw = targetYaw
    this.pitch = targetPitch
    filteredYaw = targetYaw * YAW_RANGE_RAD
    filteredPitch = -targetPitch * PITCH_RANGE_RAD
    if (hasRaw) {
      centerYaw = lastRawYaw - filteredYaw
      centerPitch = lastRawPitch + targetPitch * PITCH_RANGE_RAD
      hasCenter = true
    } else {
      hasCenter = false
    }
  }

  override fun nudge(dx: Float, dy: Float) {
    // Drag nudges the visual center; wraps seamlessly around 360 degrees.
    centerYaw -= dx * YAW_RANGE_RAD
    centerPitch = (centerPitch - dy * PITCH_RANGE_RAD).coerceIn(-PITCH_LIMIT_RAD, PITCH_LIMIT_RAD)
    if (!motionEnabled) {
      yaw = wrapUnit(yaw + dx)
      pitch = (pitch + dy).coerceIn(-1f, 1f)
    }
  }

  fun onResume() {
    if (motionEnabled && hasSensor) register()
  }

  fun onPause() {
    unregister()
  }

  private fun register() {
    if (active) return
    val sensor = rotationSensor ?: return
    sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    active = true
  }

  private fun unregister() {
    if (!active) return
    sensorManager.unregisterListener(this)
    active = false
  }

  override fun onSensorChanged(event: SensorEvent) {
    if (!motionEnabled) return
    SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
    // Remap for portrait; keeps yaw intuitive when phone is held upright.
    SensorManager.remapCoordinateSystem(
      rotationMatrix,
      SensorManager.AXIS_X,
      SensorManager.AXIS_Z,
      adjustedMatrix,
    )
    SensorManager.getOrientation(adjustedMatrix, orientation)
    val rawYaw = orientation[0]
    val rawPitch = orientation[1]
    lastRawYaw = rawYaw
    lastRawPitch = rawPitch
    hasRaw = true

    if (!hasCenter) {
      centerYaw = rawYaw
      centerPitch = rawPitch
      filteredYaw = 0f
      filteredPitch = 0f
      hasCenter = true
    }

    val dyaw = wrapRad(rawYaw - centerYaw)
    val dpitch = (rawPitch - centerPitch).coerceIn(-PITCH_LIMIT_RAD, PITCH_LIMIT_RAD)

    filteredYaw = wrapRad(filteredYaw + ALPHA * wrapRad(dyaw - filteredYaw))
    filteredPitch += ALPHA * (dpitch - filteredPitch)

    val ny = wrapUnit(filteredYaw / YAW_RANGE_RAD)
    val np = (-filteredPitch / PITCH_RANGE_RAD).coerceIn(-1f, 1f)

    // UI state publishes at most 30 Hz; filtering still runs at sensor rate.
    if (event.timestamp - lastPublishNs >= PUBLISH_INTERVAL_NS) {
      lastPublishNs = event.timestamp
      if (abs(wrapUnit(ny - yaw)) > 0.0015f) yaw = ny
      if (abs(np - pitch) > 0.0015f) pitch = np
    }
  }

  override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

  private companion object {
    const val ALPHA = 0.14f
    const val YAW_RANGE_RAD = Math.PI.toFloat() // full 360 degrees mapped to [-1, 1]
    const val PITCH_RANGE_RAD = 0.45f
    const val PITCH_LIMIT_RAD = 0.7f
    const val PUBLISH_INTERVAL_NS = 33_000_000L
  }
}

private fun wrapRad(value: Float): Float {
  var v = value
  while (v > Math.PI) v -= (2.0 * Math.PI).toFloat()
  while (v < -Math.PI) v += (2.0 * Math.PI).toFloat()
  return v
}

private fun wrapUnit(value: Float): Float {
  var v = (value + 1f) % 2f
  if (v < 0f) v += 2f
  return v - 1f
}

@Composable
internal fun rememberLookController(): LookController {
  val context = LocalContext.current
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val controller = remember(context) { SensorLookController(context.applicationContext) }
  DisposableEffect(lifecycle, controller) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> controller.onResume()
        Lifecycle.Event.ON_PAUSE -> controller.onPause()
        else -> Unit
      }
    }
    lifecycle.addObserver(observer)
    controller.onResume()
    onDispose {
      lifecycle.removeObserver(observer)
      controller.onPause()
    }
  }
  return controller
}
