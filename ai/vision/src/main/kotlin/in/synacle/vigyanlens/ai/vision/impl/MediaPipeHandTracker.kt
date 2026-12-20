package `in`.synacle.vigyanlens.ai.vision.impl

import android.content.Context
import android.os.SystemClock
import android.os.Build
import android.os.PowerManager
import android.util.Log
import com.google.mediapipe.framework.image.ByteBufferImageBuilder
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult
import `in`.synacle.vigyanlens.ai.vision.api.*
import `in`.synacle.vigyanlens.core.common.api.*
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** All native creation, submission and destruction use the same worker (GPU affinity).
 * The only borrowed camera memory is a copied NV21 slot. No Bitmap allocation.
 */
internal class MediaPipeHandTracker(private val context: Context, private val model: File) : HandTracker, CameraFrameConsumer {
  private val mutable = MutableStateFlow(HandTrackingState())
  override val state = mutable.asStateFlow()
  override val frames: CameraFrameConsumer get() = this
  private val dispatcher = Executors.newSingleThreadExecutor { r -> Thread(r, "VigyanHands") }.asCoroutineDispatcher()
  private val scope = CoroutineScope(SupervisorJob() + dispatcher)
  private val generation = AtomicInteger()
  private val gate = FrameGate()
  private val timestamps = MonotonicTimestamp()
  private var landmarker: HandLandmarker? = null
  private var config = HandTrackingConfig()
  private var slot: CopiedCameraFrame? = null
  private var rgb: ByteBuffer? = null
  private var rgbArray = ByteArray(0)
  private var input: MPImage? = null
  private var smoothers = mutableMapOf<String, LandmarkSmoother>()
  private var previousWrists = mutableMapOf<String, HandPoint>()
  private var submittedAt = 0L
  private var lastResultAt = 0L
  private var lastHandResultAt = 0L
  private var conversionMs = 0f
  @Volatile private var closed = false
  private var watchdog: Job? = null
  @Volatile private var reservationGeneration = -1
  private val sourceGeneration = AtomicInteger()
  @Volatile private var reservationSource = -1
  private var pendingSource = -1

  override fun start(config: HandTrackingConfig) {
    if (closed) return
    val token = generation.incrementAndGet()
    gate.stop()
    mutable.value = HandTrackingState(status = HandTrackingStatus.LOADING)
    scope.launch {
      destroyNative()
      if (token != generation.get()) return@launch
      this@MediaPipeHandTracker.config = config
      AssetModel.ensure(context, "vision/hand_landmarker.task", model)
      if (!model.isFile) {
        mutable.value = HandTrackingState(status = HandTrackingStatus.UNAVAILABLE, error = "MODEL_MISSING")
        return@launch
      }
      val digest = MessageDigest.getInstance("SHA-256")
      val readable = runCatching { model.inputStream().use { stream ->
        val bytes = ByteArray(8192)
        while (true) { val n = stream.read(bytes); if (n < 0) break; digest.update(bytes, 0, n) }
      } }.isSuccess
      if (!readable) {
        mutable.value = HandTrackingState(status = HandTrackingStatus.UNAVAILABLE, error = "MODEL_READ_FAILED")
        return@launch
      }
      val hash = digest.digest().joinToString("") { "%02x".format(it) }
      if (hash != HAND_MODEL_SHA256) {
        mutable.value = HandTrackingState(status = HandTrackingStatus.UNAVAILABLE, error = "MODEL_HASH_MISMATCH")
        return@launch
      }
      var fallback: String? = null
      for (delegate in delegateOrder(config.delegate)) {
        try {
          val options = HandLandmarker.HandLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath(model.absolutePath)
              .setDelegate(if (delegate == HandDelegate.GPU) Delegate.GPU else Delegate.CPU).build())
            .setRunningMode(RunningMode.LIVE_STREAM).setNumHands(config.maxHands)
            .setMinHandDetectionConfidence(config.detectionThreshold)
            .setMinHandPresenceConfidence(config.presenceThreshold)
            .setMinTrackingConfidence(config.trackingThreshold)
            .setResultListener { result, _ -> scope.launch { result(token, result) } }
            .setErrorListener { error -> scope.launch { fail(token, error) } }
            .build()
          landmarker = HandLandmarker.createFromOptions(context, options)
          if (token != generation.get()) { destroyNative(); return@launch }
          mutable.value = HandTrackingState(status = HandTrackingStatus.SEARCHING, delegate = delegate, fallbackReason = fallback)
          gate.start(config.maxHz)
          lastResultAt = SystemClock.uptimeMillis()
          watchdog = scope.launch {
            while (isActive && token == generation.get()) {
              delay(50)
              val now = SystemClock.uptimeMillis()
              val thermal = if (Build.VERSION.SDK_INT >= 29)
                (context.getSystemService(Context.POWER_SERVICE) as PowerManager).currentThermalStatus else 0
              gate.limitHz(if (thermal >= PowerManager.THERMAL_STATUS_SEVERE) minOf(config.maxHz, 10) else config.maxHz)
              if (thermal >= PowerManager.THERMAL_STATUS_CRITICAL) {
                gate.stop()
                destroyNative()
                mutable.value = mutable.value.copy(status = HandTrackingStatus.UNAVAILABLE, hands = emptyList(), error = "THERMAL_PAUSED")
                return@launch
              }
              if (!isFreshHandFrame(lastHandResultAt, now) && mutable.value.hands.isNotEmpty()) {
                smoothers.clear(); previousWrists.clear()
                mutable.value = mutable.value.copy(status = HandTrackingStatus.LOST, hands = emptyList(), effectiveHz = 0f)
              }
              if (input != null && now - submittedAt > 5000) fail(token, IllegalStateException("INFERENCE_TIMEOUT"))
            }
          }
          Log.i("VigyanHands", "ready delegate=$delegate hands=${config.maxHands} hz=${config.maxHz}")
          return@launch
        } catch (e: Exception) { fallback = e.javaClass.simpleName; Log.w("VigyanHands", "delegate=$delegate failed", e) }
          catch (e: LinkageError) { fallback = e.javaClass.simpleName; Log.w("VigyanHands", "native delegate failed", e) }
      }
      if (token == generation.get()) mutable.value = HandTrackingState(status = HandTrackingStatus.ERROR, error = "MODEL_LOAD_FAILED")
    }
  }

  override fun acquire(timestampMs: Long): Boolean {
    if (closed || !gate.acquire(timestampMs)) return false
    reservationGeneration = generation.get()
    reservationSource = sourceGeneration.get()
    return true
  }
  override fun buffer(width: Int, height: Int): CopiedCameraFrame {
    val old = slot
    return if (old != null && old.width == width && old.height == height) old
      else CopiedCameraFrame(width, height).also { slot = it }
  }
  override fun cancel() { gate.release() }
  override fun submit(frame: CopiedCameraFrame) {
    val token = reservationGeneration
    val source = reservationSource
    scope.launch {
      if (token != generation.get() || source != sourceGeneration.get() || landmarker == null) { gate.release(); return@launch }
      try {
        val started = SystemClock.elapsedRealtimeNanos()
        val w = if (frame.rotationDegrees % 180 == 0) frame.width else frame.height
        val h = if (frame.rotationDegrees % 180 == 0) frame.height else frame.width
        var bytes = rgb
        if (bytes == null || bytes.capacity() != w * h * 3) {
          bytes = ByteBuffer.allocateDirect(w * h * 3); rgb = bytes
        }
        if (rgbArray.size != w * h * 3) rgbArray = ByteArray(w * h * 3)
        convertRgb(frame, rgbArray)
        bytes.clear(); bytes.put(rgbArray); bytes.rewind()
        conversionMs = frame.copyMs + (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000f
        input = ByteBufferImageBuilder(bytes, w, h, MPImage.IMAGE_FORMAT_RGB).build()
        submittedAt = SystemClock.uptimeMillis()
        pendingSource = source
        landmarker!!.detectAsync(input!!, timestamps.next(frame.timestampMs))
      } catch (e: Exception) { fail(token, e) }
    }
  }

  private fun result(token: Int, result: HandLandmarkerResult) {
    if (token != generation.get() || input == null) return
    if (pendingSource != sourceGeneration.get()) { input?.close(); input = null; gate.release(); return }
    val frame = slot ?: return
    val now = SystemClock.uptimeMillis()
    if (!isFreshHandFrame(frame.timestampMs, now)) {
      smoothers.clear(); previousWrists.clear()
      mutable.value = mutable.value.copy(status = HandTrackingStatus.LOST, hands = emptyList(), effectiveHz = 0f)
      input?.close(); input = null; gate.release()
      return
    }
    val seen = mutableSetOf<String>()
    val hands = result.landmarks().mapIndexedNotNull { index, points ->
      if (points.size != 21) return@mapIndexedNotNull null
      val category = result.handedness().getOrNull(index)?.firstOrNull()
      val side = when (category?.categoryName()) { "Left" -> Handedness.LEFT; "Right" -> Handedness.RIGHT; else -> Handedness.UNKNOWN }
      val raw = points.map { p ->
        val (x, y) = unrotate(p.x(), p.y(), frame.rotationDegrees)
        HandPoint(frame.mapping.x(x, y), frame.mapping.y(x, y), p.z())
      }
      val key = "${side}_${result.handedness().take(index).count { it.firstOrNull()?.categoryName() == category?.categoryName() }}"
      seen.add(key)
      val previous = previousWrists[key]
      if (previous != null && kotlin.math.abs(previous.x - raw[0].x) + kotlin.math.abs(previous.y - raw[0].y) > .3f) smoothers.remove(key)
      previousWrists[key] = raw[0]
      val smoothed = if (config.smoothing) smoothers.getOrPut(key) { LandmarkSmoother() }.apply(raw, result.timestampMs()) else raw
      TrackedHand(side, category?.score() ?: 0f, raw, smoothed)
    }
    smoothers.keys.retainAll(seen); previousWrists.keys.retainAll(seen)
    if (hands.isNotEmpty()) lastHandResultAt = now
    val hz = if (lastResultAt > 0 && now > lastResultAt) 1000f / (now - lastResultAt) else 0f
    lastResultAt = now
    mutable.value = mutable.value.copy(
      status = if (hands.isEmpty()) HandTrackingStatus.LOST else HandTrackingStatus.TRACKING,
      hands = hands, timestampMs = result.timestampMs(), inferenceMs = (now - submittedAt).toFloat(),
      conversionMs = conversionMs, effectiveHz = hz, skippedFrames = gate.skipped,
    )
    Log.d("VigyanHands", "hands=${hands.size} latencyMs=${now - submittedAt} conversionMs=$conversionMs hz=$hz skipped=${gate.skipped}")
    input?.close(); input = null; gate.release()
  }

  private fun fail(token: Int, error: Exception) {
    if (token != generation.get()) return
    gate.stop()
    Log.w("VigyanHands", "inference failed", error)
    destroyNative()
    mutable.value = mutable.value.copy(status = HandTrackingStatus.ERROR, hands = emptyList(), error = "INFERENCE_FAILED")
  }
  override fun sourceStopped() {
    // A mode switch invalidates the source mapping without reopening the model or camera.
    sourceGeneration.incrementAndGet()
    if (!closed) scope.launch {
      smoothers.clear(); previousWrists.clear()
      mutable.value = mutable.value.copy(hands = emptyList(), effectiveHz = 0f,
        status = if (landmarker != null) HandTrackingStatus.SEARCHING else mutable.value.status)
    }
  }
  override fun stop() {
    generation.incrementAndGet(); gate.stop()
    mutable.value = HandTrackingState()
    if (!closed) scope.launch { destroyNative() }
  }
  override fun close() {
    if (closed) return
    stop(); closed = true
    scope.launch { destroyNative(); scope.cancel(); dispatcher.close() }
  }
  private fun destroyNative() {
    watchdog?.cancel(); watchdog = null
    landmarker?.close(); landmarker = null
    input?.close(); input = null
    smoothers.clear(); previousWrists.clear(); lastResultAt = 0L; lastHandResultAt = 0L
    gate.release()
  }
}

/** Downsampled NV21 -> upright RGB. Buffers are reused and conversion stays off rendering thread. */
internal fun convertRgb(frame: CopiedCameraFrame, output: ByteArray) {
  val w = frame.width; val h = frame.height; val data = frame.nv21
  val outW = if (frame.rotationDegrees % 180 == 0) w else h
  for (y in 0 until h) for (x in 0 until w) {
    val lum = (data[y * w + x].toInt() and 255) - 16
    val uv = w * h + (y / 2) * w + (x / 2) * 2
    val v = (data[uv].toInt() and 255) - 128
    val u = (data[uv + 1].toInt() and 255) - 128
    val dx: Int; val dy: Int
    when (frame.rotationDegrees) {
      90 -> { dx = h - 1 - y; dy = x }
      180 -> { dx = w - 1 - x; dy = h - 1 - y }
      270 -> { dx = y; dy = w - 1 - x }
      else -> { dx = x; dy = y }
    }
    val i = (dy * outW + dx) * 3
    val c = maxOf(0, lum) * 298
    output[i] = ((c + 409 * v + 128) shr 8).coerceIn(0, 255).toByte()
    output[i + 1] = ((c - 100 * u - 208 * v + 128) shr 8).coerceIn(0, 255).toByte()
    output[i + 2] = ((c + 516 * u + 128) shr 8).coerceIn(0, 255).toByte()
  }
}