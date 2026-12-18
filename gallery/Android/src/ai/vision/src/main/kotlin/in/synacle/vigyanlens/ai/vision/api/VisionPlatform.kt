package `in`.synacle.vigyanlens.ai.vision.api

import android.content.Context
import `in`.synacle.vigyanlens.ai.vision.impl.MediaPipeHandTracker
import java.io.File

object VisionPlatform {
  /** Verified task is provisioned separately; no model or network dependency in the APK. */
  fun handTracker(context: Context): HandTracker = MediaPipeHandTracker(
    context.applicationContext, File(context.filesDir, "vision/hand_landmarker.task"),
  )
}