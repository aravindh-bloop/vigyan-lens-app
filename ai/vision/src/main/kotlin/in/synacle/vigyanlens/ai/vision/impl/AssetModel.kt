package `in`.synacle.vigyanlens.ai.vision.impl

import android.content.Context
import android.util.Log
import java.io.File

/**
 * Copies a model that ships inside the APK (assets, stored uncompressed) to app-private storage the first time it is needed, or when a
 * file of a different size is there. Returns true when [dest] is present afterwards. A model pushed by hand (adb) with the same size is kept.
 * Blocking disk work: call it from a background dispatcher.
 */
internal object AssetModel {
  fun ensure(context: Context, assetPath: String, dest: File): Boolean =
    try {
      context.assets.openFd(assetPath).use { fd ->
        if (dest.isFile && dest.length() == fd.length) return true
        dest.parentFile?.mkdirs()
        val tmp = File(dest.parentFile, dest.name + ".part")
        fd.createInputStream().use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
        tmp.renameTo(dest)
      }
    } catch (e: Exception) {
      // No such asset (a build without the bundled model) or a disk problem: the caller falls back to whatever file is there.
      Log.w("VL_AssetModel", "could not provision $assetPath: ${e.javaClass.simpleName}")
      dest.isFile
    }
}
