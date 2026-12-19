package `in`.synacle.vigyanlens.platform.ar.api

import android.content.Context
import `in`.synacle.vigyanlens.platform.ar.impl.ArCoreCapabilityManager

/** Factory used by the app's dependency injection wiring. */
object ArPlatform {
  fun capabilityManager(context: Context): ArCapabilityManager = ArCoreCapabilityManager(context)
}
