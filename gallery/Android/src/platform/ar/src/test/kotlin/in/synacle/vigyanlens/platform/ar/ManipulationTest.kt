package `in`.synacle.vigyanlens.platform.ar
import `in`.synacle.vigyanlens.platform.ar.api.*
import `in`.synacle.vigyanlens.platform.ar.impl.*
import org.junit.Assert.*
import org.junit.Test
class ManipulationTest {
 @Test fun selectionTransitionsAndCancellation() {
   val m=InteractionMachine()
   assertEquals(InteractionPhase.IDLE,m.update(PinchPhase.START,true))
   assertEquals(InteractionPhase.HOVERING,m.update(PinchPhase.OPEN,true))
   assertEquals(InteractionPhase.IDLE,m.update(PinchPhase.START,false))
   m.update(PinchPhase.OPEN,true)
   assertEquals(InteractionPhase.GRABBED,m.update(PinchPhase.START,true))
   assertEquals(InteractionPhase.MANIPULATING,m.update(PinchPhase.HOLD,false))
   assertEquals(InteractionPhase.RELEASED,m.update(PinchPhase.RELEASE,false))
   assertEquals(InteractionPhase.IDLE,m.update(PinchPhase.HOLD,true))
   assertEquals(InteractionPhase.CANCELLED,m.update(PinchPhase.CANCEL,false))
 }
 @Test fun invalidCommandsAndDisable() {
   val p=HandInteraction();p.submit(ManipulationCommand(1,PinchPhase.START,Float.NaN))
   assertEquals(PinchPhase.CANCEL,p.command!!.phase)
   p.submit(ManipulationCommand(2,PinchPhase.OPEN,.5f,.5f));p.cancel()
   assertEquals(PinchPhase.CANCEL,p.command!!.phase)
 }
 @Test fun transformsPreserveScaleAndRejectLostObject() {
   val c=ObjectController();c.ready();c.placed(Vector3(),"anchor")
   val o=c.objects.value.objectState!!
   assertFalse(c.transform("wrong",Vector3(),Vector3()))
   assertFalse(c.transform(o.id,Vector3(Float.NaN),Vector3()))
   assertTrue(c.transform(o.id,Vector3(.1f),Vector3(30f)))
   assertEquals(o.scale,c.objects.value.objectState!!.scale)
   assertEquals(o.anchorId,c.objects.value.objectState!!.anchorId)
   c.tracking(false);assertFalse(c.transform(o.id,Vector3(),Vector3()))
 }
 @Test fun tiltedBoundingBoxClearsSupport() {
   assertEquals(0f,supportClearance(Vector3(.07f,.09f,.07f),1f,Vector3()),.00001f)
   assertTrue(supportClearance(Vector3(.07f,.09f,.07f),1f,Vector3(45f))>.02f)
 }
}
