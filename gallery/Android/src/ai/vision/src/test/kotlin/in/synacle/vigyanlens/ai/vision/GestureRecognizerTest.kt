package `in`.synacle.vigyanlens.ai.vision
import `in`.synacle.vigyanlens.ai.vision.api.*
import org.junit.Assert.*
import org.junit.Test
class GestureRecognizerTest {
  private fun sample(t: Long, gap: Float, size: Float=.2f, hand: Handedness=Handedness.RIGHT): HandTrackingState {
    val p=MutableList(21) { HandPoint(.5f,.5f,0f) }
    p[0]=HandPoint(.5f,.7f,0f); p[9]=HandPoint(.5f,.7f-size,0f)
    p[5]=HandPoint(.5f-size/2,.5f,0f); p[17]=HandPoint(.5f+size/2,.5f,0f)
    p[4]=HandPoint(.5f-gap*size/2,.4f,0f); p[8]=HandPoint(.5f+gap*size/2,.4f,0f)
    return HandTrackingState(HandTrackingStatus.TRACKING,listOf(TrackedHand(hand,1f,p,p)),t)
  }
  @Test fun normalizedPinchReleaseAndHysteresis() {
    for(size in listOf(.1f,.3f)) {
      val r=GestureRecognizer()
      assertEquals(GesturePhase.CANCELLED,r.process(sample(100,1f,size))!!.phase)
      assertEquals(GesturePhase.OPEN,r.process(sample(200,1f,size))!!.phase)
      r.process(sample(400,.1f,size))
      assertEquals(GesturePhase.PINCH_START,r.process(sample(500,.1f,size))!!.phase)
      assertEquals(GesturePhase.PINCH_HOLD,r.process(sample(600,.4f,size))!!.phase)
      r.process(sample(800,1f,size))
      assertEquals(GesturePhase.PINCH_RELEASE,r.process(sample(900,1f,size))!!.phase)
    }
  }
  @Test fun identityLossResetAndOutOfOrder() {
    val r=GestureRecognizer(); r.process(sample(100,1f)); r.process(sample(200,1f))
    r.process(sample(400,.1f)); r.process(sample(500,.1f))
    assertNull(r.process(sample(499,.1f)))
    assertEquals(GesturePhase.CANCELLED,r.process(sample(600,.1f,hand=Handedness.LEFT))!!.phase)
    assertEquals(GesturePhase.OPEN,r.process(sample(700,.1f,hand=Handedness.LEFT))!!.phase)
    assertEquals(GesturePhase.CANCELLED,r.process(HandTrackingState())!!.phase)
    assertEquals(GesturePhase.CANCELLED,r.process(sample(800,.1f))!!.phase)
    assertEquals(GesturePhase.OPEN,r.process(sample(900,.1f))!!.phase)
  }
  @Test fun briefPinchDoesNotGrab() {
    val r=GestureRecognizer();r.process(sample(100,1f));r.process(sample(200,1f))
    assertEquals(GesturePhase.OPEN,r.process(sample(300,.1f))!!.phase)
    assertEquals(GesturePhase.OPEN,r.process(sample(320,1f))!!.phase)
  }
}
