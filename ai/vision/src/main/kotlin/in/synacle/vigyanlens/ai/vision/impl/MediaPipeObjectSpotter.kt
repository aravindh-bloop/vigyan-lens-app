package `in`.synacle.vigyanlens.ai.vision.impl

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import com.google.mediapipe.framework.image.ByteBufferImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.imageclassifier.ImageClassifier
import `in`.synacle.vigyanlens.ai.vision.api.ObjectSpotter
import `in`.synacle.vigyanlens.ai.vision.api.SpotGuess
import `in`.synacle.vigyanlens.ai.vision.api.SpotState
import `in`.synacle.vigyanlens.ai.vision.api.SpotStatus
import `in`.synacle.vigyanlens.core.common.api.CameraFrameConsumer
import `in`.synacle.vigyanlens.core.common.api.CopiedCameraFrame
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * MediaPipe ImageClassifier (EfficientNet-Lite0, ImageNet), IMAGE mode on one worker, CPU. Frames come through the copied-NV21 seam,
 * at most [start]'s rate (2 a second at thermal SEVERE, none at CRITICAL); a frame that arrives while one is being classified is dropped.
 * The model is checked by size-independent SHA-256 before it is opened.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class MediaPipeObjectSpotter(private val context: Context, private val model: File) : ObjectSpotter, CameraFrameConsumer {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1))
  private val mutable = MutableStateFlow(SpotState())
  override val state: StateFlow<SpotState> = mutable.asStateFlow()
  override val frames: CameraFrameConsumer get() = this

  private val gate = FrameGate()
  private val generation = AtomicInteger(0)
  private var classifier: ImageClassifier? = null
  private var slot: CopiedCameraFrame? = null
  private var rgbArray = ByteArray(0)
  private var rgb: ByteBuffer? = null
  private var maxHz = 4
  @Volatile private var closed = false

  override fun start(maxHz: Int) {
    if (closed) return
    val token = generation.incrementAndGet()
    this.maxHz = maxHz.coerceIn(1, 10)
    gate.stop()
    mutable.value = SpotState(SpotStatus.LOADING)
    scope.launch {
      if (token != generation.get()) return@launch
      if (classifier == null) {
        val problem = check()
        if (problem != null) { mutable.value = SpotState(SpotStatus.UNAVAILABLE, error = problem); return@launch }
        try {
          val options = ImageClassifier.ImageClassifierOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath(model.absolutePath).setDelegate(Delegate.CPU).build())
            .setRunningMode(RunningMode.IMAGE).setMaxResults(5).setScoreThreshold(0.02f).build()
          classifier = ImageClassifier.createFromOptions(context, options)
        } catch (e: Exception) {
          Log.w(TAG, "classifier failed to load", e)
          mutable.value = SpotState(SpotStatus.UNAVAILABLE, error = "MODEL_LOAD_FAILED"); return@launch
        } catch (e: LinkageError) {
          Log.w(TAG, "classifier native load failed", e)
          mutable.value = SpotState(SpotStatus.UNAVAILABLE, error = "MODEL_LOAD_FAILED"); return@launch
        }
      }
      if (token != generation.get()) return@launch
      gate.start(this@MediaPipeObjectSpotter.maxHz)
      mutable.value = SpotState(SpotStatus.LOOKING)
      Log.i(TAG, "ready hz=${this@MediaPipeObjectSpotter.maxHz}")
    }
  }

  override fun acquire(timestampMs: Long): Boolean = !closed && gate.acquire(timestampMs)

  override fun buffer(width: Int, height: Int): CopiedCameraFrame {
    val old = slot
    return if (old != null && old.width == width && old.height == height) old else CopiedCameraFrame(width, height).also { slot = it }
  }

  override fun cancel() = gate.release()

  override fun submit(frame: CopiedCameraFrame) {
    val token = generation.get()
    scope.launch {
      try {
        val c = classifier ?: return@launch
        if (token != generation.get()) return@launch
        val thermal = if (Build.VERSION.SDK_INT >= 29) (context.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus else 0
        if (thermal >= PowerManager.THERMAL_STATUS_CRITICAL) { gate.stop(); mutable.value = SpotState(SpotStatus.UNAVAILABLE, error = "THERMAL_PAUSED"); return@launch }
        gate.limitHz(if (thermal >= PowerManager.THERMAL_STATUS_SEVERE) minOf(maxHz, 2) else maxHz)
        val w = if (frame.rotationDegrees % 180 == 0) frame.width else frame.height
        val h = if (frame.rotationDegrees % 180 == 0) frame.height else frame.width
        if (rgbArray.size != w * h * 3) rgbArray = ByteArray(w * h * 3)
        var bytes = rgb
        if (bytes == null || bytes.capacity() != w * h * 3) { bytes = ByteBuffer.allocateDirect(w * h * 3); rgb = bytes }
        convertRgb(frame, rgbArray)
        bytes!!.clear(); bytes.put(rgbArray); bytes.rewind()
        val image = ByteBufferImageBuilder(bytes, w, h, MPImage.IMAGE_FORMAT_RGB).build()
        val t0 = SystemClock.elapsedRealtimeNanos()
        val result = try { c.classify(image) } finally { image.close() }
        val ms = (SystemClock.elapsedRealtimeNanos() - t0) / 1_000_000f
        val cats = result.classificationResult().classifications().firstOrNull()?.categories().orEmpty()
        if (token == generation.get()) mutable.value = SpotState(SpotStatus.LOOKING, cats.map { SpotGuess(it.categoryName(), it.score()) }, frame.timestampMs, ms)
      } catch (e: Exception) {
        Log.w(TAG, "classify failed", e)
      } finally {
        gate.release()
      }
    }
  }

  override fun sourceStopped() = Unit

  override fun stop() {
    generation.incrementAndGet()
    gate.stop()
    mutable.value = SpotState(SpotStatus.OFF)
  }

  override fun close() {
    if (closed) return
    closed = true
    stop()
    scope.launch { classifier?.close(); classifier = null; scope.cancel() }
  }

  /** Null when the model file is present and its hash matches; otherwise the reason. */
  private fun check(): String? {
    AssetModel.ensure(context, "vision/efficientnet_lite0.tflite", model)
    if (!model.isFile) return "MODEL_MISSING"
    val digest = MessageDigest.getInstance("SHA-256")
    val ok = runCatching { model.inputStream().use { s -> val b = ByteArray(8192); while (true) { val n = s.read(b); if (n < 0) break; digest.update(b, 0, n) } } }.isSuccess
    if (!ok) return "MODEL_READ_FAILED"
    return if (digest.digest().joinToString("") { "%02x".format(it) } == CLASSIFIER_MODEL_SHA256) null else "MODEL_HASH_MISMATCH"
  }

  private companion object {
    const val TAG = "VL_Spotter"
  }
}

/** MediaPipe EfficientNet-Lite0 float32 v1 (18,582,189 bytes), ImageNet labels; provisioned to files/vision/ (see ai/vision README). */
internal const val CLASSIFIER_MODEL_SHA256 = "6c7ab0a6" + "e5dcbf38" + "a8c33b96" + "0996a55a" + "3b4300b3" + "6a018c45" + "45801de3" + "a3c8bde0"
