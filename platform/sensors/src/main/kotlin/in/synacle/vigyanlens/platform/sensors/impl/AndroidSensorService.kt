package `in`.synacle.vigyanlens.platform.sensors.impl

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.platform.sensors.api.SensorSample
import `in`.synacle.vigyanlens.platform.sensors.api.SensorService
import `in`.synacle.vigyanlens.platform.sensors.api.SensorType
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow

/**
 * [SensorService] over SensorManager (PERFORMANCE_RULES §6):
 * - the listener is registered only while the flow is collected, on its own HandlerThread, and
 *   unregistered (thread quit) when collection stops;
 * - the rate is capped per type ([SensorRates]); batching via maxReportLatency when asked;
 * - samples come from a preallocated pool: no allocation per event.
 */
@Singleton
internal class AndroidSensorService @Inject constructor(@ApplicationContext context: Context) : SensorService {
  private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager

  override fun isAvailable(type: SensorType): Boolean = manager.getDefaultSensor(androidType(type)) != null

  override fun stream(type: SensorType, rateHz: Int, maxReportLatencyMs: Int): Flow<SensorSample> =
    callbackFlow {
        val sensor = manager.getDefaultSensor(androidType(type))
        if (sensor == null) {
          Log.w(TAG, "$type not available")
          close()
          return@callbackFlow
        }
        val hz = SensorRates.cap(type, rateHz)
        val pool = RecyclingPool(CHANNEL_CAPACITY) { SensorSample(type, FloatArray(MAX_VALUES)) }
        val thread = HandlerThread("sensor-$type", Process.THREAD_PRIORITY_MORE_FAVORABLE).apply { start() }
        val listener =
          object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
              val s = pool.obtain()
              val n = minOf(event.values.size, MAX_VALUES)
              System.arraycopy(event.values, 0, s.values, 0, n)
              s.size = n
              s.timestampNs = event.timestamp
              s.accuracy = event.accuracy
              trySend(s)
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {}
          }
        manager.registerListener(listener, sensor, 1_000_000 / hz, maxReportLatencyMs * 1000, Handler(thread.looper))
        Log.i(TAG, "$type registered at $hz Hz (asked $rateHz), batch ${maxReportLatencyMs} ms")
        awaitClose {
          manager.unregisterListener(listener)
          thread.quitSafely()
          Log.i(TAG, "$type unregistered")
        }
      }
      .buffer(CHANNEL_CAPACITY, BufferOverflow.DROP_OLDEST)

  private fun androidType(type: SensorType): Int =
    when (type) {
      SensorType.GYROSCOPE -> Sensor.TYPE_GYROSCOPE
      SensorType.ACCELEROMETER -> Sensor.TYPE_ACCELEROMETER
      SensorType.MAGNETOMETER -> Sensor.TYPE_MAGNETIC_FIELD
      SensorType.ROTATION_VECTOR -> Sensor.TYPE_ROTATION_VECTOR
      SensorType.GAME_ROTATION_VECTOR -> Sensor.TYPE_GAME_ROTATION_VECTOR
      SensorType.GRAVITY -> Sensor.TYPE_GRAVITY
      SensorType.LINEAR_ACCELERATION -> Sensor.TYPE_LINEAR_ACCELERATION
    }

  companion object {
    private const val TAG = "VL_Sensors"
    internal const val CHANNEL_CAPACITY = 64
    private const val MAX_VALUES = 5 // rotation vector: x, y, z, w, accuracy
  }
}

/** Per-type rate caps: the lowest rate that meets accuracy (PERFORMANCE_RULES §6). */
internal object SensorRates {
  fun maxHz(type: SensorType): Int =
    when (type) {
      SensorType.GYROSCOPE, SensorType.ACCELEROMETER, SensorType.LINEAR_ACCELERATION, SensorType.GRAVITY -> 100
      SensorType.ROTATION_VECTOR, SensorType.GAME_ROTATION_VECTOR -> 60
      SensorType.MAGNETOMETER -> 50
    }

  fun cap(type: SensorType, requestedHz: Int): Int = requestedHz.coerceIn(1, maxHz(type))
}
