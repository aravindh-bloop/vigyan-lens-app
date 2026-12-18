package `in`.synacle.vigyanlens.platform.ar

import `in`.synacle.vigyanlens.platform.ar.api.*
import `in`.synacle.vigyanlens.platform.ar.impl.ObjectController
import org.junit.Assert.*
import org.junit.Test

class ObjectControllerTest {
  @Test fun placementRejectsBadTransformsAndPreservesIdentityOnReplacement() {
    val scene = ObjectController()
    assertFalse(scene.placed(Vector3(), "a"))
    scene.ready()
    assertFalse(scene.placed(Vector3(Float.NaN), "a"))
    assertTrue(scene.placed(Vector3(1f, 0f, 2f), "a"))
    val first = scene.objects.value.objectState!!
    assertEquals("a", first.anchorId)
    scene.dispatch(ObjectAction.Reposition)
    assertTrue(scene.placed(Vector3(), "b"))
    assertEquals(first.id, scene.objects.value.objectState!!.id)
    assertEquals("b", scene.objects.value.objectState!!.anchorId)
    assertFalse(scene.placed(Vector3(), "c"))
  }

  @Test fun overlaySelectionRotationAndRemovalAreValidated() {
    val scene = ObjectController()
    scene.ready()
    scene.placed(Vector3(), null)
    assertNull(scene.objects.value.objectState!!.anchorId)
    assertFalse(scene.dispatch(ObjectAction.Rotate(Float.POSITIVE_INFINITY)))
    assertFalse(scene.dispatch(ObjectAction.Rotate(1000f)))
    scene.dispatch(ObjectAction.Select)
    assertFalse(scene.dispatch(ObjectAction.Rotate(30f)))
    scene.dispatch(ObjectAction.Select)
    assertTrue(scene.dispatch(ObjectAction.Rotate(30f)))
    assertEquals(30f, scene.objects.value.objectState!!.rotation.y)
    val firstId = scene.objects.value.objectState!!.id
    scene.dispatch(ObjectAction.Remove)
    assertNull(scene.objects.value.objectState)
    scene.placed(Vector3(), null)
    assertNotEquals(firstId, scene.objects.value.objectState!!.id)
  }

  @Test fun trackingAndResetDisposeSceneState() {
    val scene = ObjectController()
    scene.ready()
    scene.placed(Vector3(), "anchor")
    scene.tracking(false)
    assertEquals(ObjectLifecycle.TRACKING_LOST, scene.objects.value.objectState!!.lifecycle)
    scene.tracking(true)
    assertEquals(ObjectLifecycle.ACTIVE, scene.objects.value.objectState!!.lifecycle)
    scene.dispatch(ObjectAction.Reset)
    assertNull(scene.objects.value.objectState)
    scene.clear()
    assertEquals(PlacementStatus.LOADING, scene.objects.value.status)
  }
}
