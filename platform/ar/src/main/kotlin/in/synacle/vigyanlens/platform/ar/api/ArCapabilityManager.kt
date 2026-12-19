package `in`.synacle.vigyanlens.platform.ar.api

/** Checks platform readiness independently of a camera session or renderer. */
fun interface ArCapabilityManager {
  suspend fun check(): ArCapability
}

enum class ArSupport { SUPPORTED, UNSUPPORTED, UNKNOWN }
enum class ArServiceStatus { INSTALLED, INSTALL_REQUIRED, UPDATE_REQUIRED, UNKNOWN }
enum class ArCheckIssue { CHECKING, TIMED_OUT, CHECK_FAILED }

data class ArCapability(
  val support: ArSupport,
  val service: ArServiceStatus = ArServiceStatus.UNKNOWN,
  val issue: ArCheckIssue? = null,
) {
  val arReady: Boolean
    get() = support == ArSupport.SUPPORTED && service == ArServiceStatus.INSTALLED
}
