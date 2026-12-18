package `in`.synacle.vigyanlens.platform.ar.impl

import android.content.Context
import android.util.Log
import com.google.ar.core.ArCoreApk
import `in`.synacle.vigyanlens.platform.ar.api.ArCapability
import `in`.synacle.vigyanlens.platform.ar.api.ArCapabilityManager
import `in`.synacle.vigyanlens.platform.ar.api.ArCheckIssue
import `in`.synacle.vigyanlens.platform.ar.api.ArServiceStatus
import `in`.synacle.vigyanlens.platform.ar.api.ArSupport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal class ArCoreCapabilityManager(context: Context) : ArCapabilityManager {
  private val appContext = context.applicationContext

  override suspend fun check(): ArCapability = withContext(Dispatchers.IO) {
    try {
      val arCore = ArCoreApk.getInstance()
      repeat(10) {
        val availability = arCore.checkAvailability(appContext)
        if (!availability.isTransient) return@withContext availability.toCapability()
        delay(200)
      }
      ArCapability(ArSupport.UNKNOWN, issue = ArCheckIssue.TIMED_OUT)
    } catch (error: CancellationException) {
      throw error
    } catch (error: RuntimeException) {
      Log.w("ArCapabilityManager", "ARCore availability check failed", error)
      ArCapability(ArSupport.UNKNOWN, issue = ArCheckIssue.CHECK_FAILED)
    }
  }
}

internal fun ArCoreApk.Availability.toCapability(): ArCapability = when (this) {
  ArCoreApk.Availability.SUPPORTED_INSTALLED ->
    ArCapability(ArSupport.SUPPORTED, ArServiceStatus.INSTALLED)
  ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED ->
    ArCapability(ArSupport.SUPPORTED, ArServiceStatus.INSTALL_REQUIRED)
  ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD ->
    ArCapability(ArSupport.SUPPORTED, ArServiceStatus.UPDATE_REQUIRED)
  ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE ->
    ArCapability(ArSupport.UNSUPPORTED)
  ArCoreApk.Availability.UNKNOWN_CHECKING ->
    ArCapability(ArSupport.UNKNOWN, issue = ArCheckIssue.CHECKING)
  ArCoreApk.Availability.UNKNOWN_TIMED_OUT ->
    ArCapability(ArSupport.UNKNOWN, issue = ArCheckIssue.TIMED_OUT)
  ArCoreApk.Availability.UNKNOWN_ERROR ->
    ArCapability(ArSupport.UNKNOWN, issue = ArCheckIssue.CHECK_FAILED)
  else -> ArCapability(ArSupport.UNKNOWN, issue = ArCheckIssue.CHECK_FAILED)
}
