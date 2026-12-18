package `in`.synacle.vigyanlens.platform.sensors.impl

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process
import android.os.SystemClock
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.platform.sensors.api.MicFrame
import `in`.synacle.vigyanlens.platform.sensors.api.MicService
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.concurrent.thread
import kotlin.math.log10
import kotlin.math.sqrt
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow

/**
 * [MicService] over AudioRecord, 16 kHz mono PCM16 (PERFORMANCE_RULES §6). Recording runs on its
 * own thread only while [levels] is collected. Frames come from a preallocated pool. Raw audio
 * stays in these reused buffers: it is never written to disk, logged or sent anywhere.
 * Without RECORD_AUDIO the flow completes at once; check [hasPermission] first.
 */
@Singleton
internal class AndroidMicService @Inject constructor(@ApplicationContext private val context: Context) : MicService {
  override fun hasPermission(): Boolean =
    context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

  @SuppressLint("MissingPermission") // checked by hasPermission() just above the use
  override fun levels(blockSize: Int): Flow<MicFrame> =
    callbackFlow {
        if (!hasPermission()) {
          Log.w(TAG, "no RECORD_AUDIO permission")
          close()
          return@callbackFlow
        }
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record =
          AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, blockSize * 4 * 2))
        if (record.state != AudioRecord.STATE_INITIALIZED) {
          Log.w(TAG, "AudioRecord failed to initialise")
          record.release()
          close()
          return@callbackFlow
        }
        val pool = RecyclingPool(CHANNEL_CAPACITY) { MicFrame(ShortArray(blockSize), SAMPLE_RATE) }
        val running = AtomicBoolean(true)
        record.startRecording()
        val reader =
          thread(name = "mic-reader") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            while (running.get()) {
              val f = pool.obtain()
              val n = record.read(f.pcm, 0, blockSize)
              if (n <= 0) continue
              f.size = n
              f.timestampNs = SystemClock.elapsedRealtimeNanos()
              f.rmsDbfs = MicLevels.rmsDbfs(f.pcm, n)
              trySend(f)
            }
          }
        awaitClose {
          running.set(false)
          record.stop()
          reader.join(500)
          record.release()
        }
      }
      .buffer(CHANNEL_CAPACITY, BufferOverflow.DROP_OLDEST)

  companion object {
    private const val TAG = "VL_Mic"
    const val SAMPLE_RATE = 16_000
    private const val CHANNEL_CAPACITY = 32
  }
}

internal object MicLevels {
  /** RMS of pcm[0 until n] in dBFS (full-scale sine = -3 dBFS); -120 for silence. */
  fun rmsDbfs(pcm: ShortArray, n: Int): Float {
    if (n <= 0) return -120f
    var sum = 0.0
    for (i in 0 until n) {
      val v = pcm[i] / 32768.0
      sum += v * v
    }
    val rms = sqrt(sum / n)
    return if (rms <= 1e-6) -120f else (20 * log10(rms)).toFloat()
  }
}
