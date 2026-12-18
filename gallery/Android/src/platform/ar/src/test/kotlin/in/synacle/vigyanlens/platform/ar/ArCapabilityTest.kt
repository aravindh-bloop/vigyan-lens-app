package `in`.synacle.vigyanlens.platform.ar

import com.google.ar.core.ArCoreApk.Availability
import `in`.synacle.vigyanlens.platform.ar.api.ArCapability
import `in`.synacle.vigyanlens.platform.ar.api.ArCapabilityManager
import `in`.synacle.vigyanlens.platform.ar.api.ArCheckIssue
import `in`.synacle.vigyanlens.platform.ar.api.ArServiceStatus
import `in`.synacle.vigyanlens.platform.ar.api.ArSupport
import `in`.synacle.vigyanlens.platform.ar.impl.toCapability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal class FakeArCapabilityManager(var result: ArCapability) : ArCapabilityManager {
  override suspend fun check(): ArCapability = result
}

class ArCapabilityTest {
  @Test fun mapsSupportedServiceStates() {
    assertTrue(Availability.SUPPORTED_INSTALLED.toCapability().arReady)
    assertEquals(ArServiceStatus.INSTALL_REQUIRED, Availability.SUPPORTED_NOT_INSTALLED.toCapability().service)
    assertEquals(ArServiceStatus.UPDATE_REQUIRED, Availability.SUPPORTED_APK_TOO_OLD.toCapability().service)
    assertFalse(Availability.SUPPORTED_APK_TOO_OLD.toCapability().arReady)
  }

  @Test fun mapsUnsupportedWithoutAssumingServicePresence() {
    val result = Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE.toCapability()
    assertEquals(ArSupport.UNSUPPORTED, result.support)
    assertEquals(ArServiceStatus.UNKNOWN, result.service)
    assertFalse(result.arReady)
  }

  @Test fun mapsTransientAndErrorStates() {
    assertEquals(ArCheckIssue.CHECKING, Availability.UNKNOWN_CHECKING.toCapability().issue)
    assertEquals(ArCheckIssue.TIMED_OUT, Availability.UNKNOWN_TIMED_OUT.toCapability().issue)
    assertEquals(ArCheckIssue.CHECK_FAILED, Availability.UNKNOWN_ERROR.toCapability().issue)
    assertFalse(Availability.UNKNOWN_ERROR.toCapability().arReady)
  }
}
