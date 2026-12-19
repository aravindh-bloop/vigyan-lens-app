package `in`.synacle.vigyanlens.ai.vision

import `in`.synacle.vigyanlens.ai.vision.api.*
import `in`.synacle.vigyanlens.ai.vision.impl.*
import `in`.synacle.vigyanlens.core.common.api.ViewportMapping
import org.junit.Assert.*
import org.junit.Test

class TrackingMathTest {
  @Test fun officialTaskHashIsExactlySha256Length() {
    assertEquals(64, HAND_MODEL_SHA256.length)
    assertEquals(listOf("fbc2a300", "80c3c557", "093b5ddf", "c3346981", "32eb3410", "44ccee32", "2ccf8bcf", "3607cde1").joinToString(""), HAND_MODEL_SHA256)
  }
  @Test fun staleResultsCannotReviveLostHands() {
    assertTrue(isFreshHandFrame(1000, 1300))
    assertFalse(isFreshHandFrame(1000, 1301))
    assertFalse(isFreshHandFrame(1000, 999))
  }
  @Test fun freshResultDoesNotExpireBeforeNextThermallyLimitedResult() {
    // 150 ms processing plus 200 ms input spacing: source age is not display-loss duration.
    assertTrue(isFreshHandFrame(1000, 1150))
    assertTrue(isFreshHandFrame(1150, 1350))
    assertFalse(isFreshHandFrame(1150, 1451))
  }
  @Test fun cropCornersMapToTheirActualViewportLocations() {
    val crop = ViewportMapping.fromCorners(floatArrayOf(.1f, .2f, .9f, .2f, .1f, .8f))
    assertEquals(.1f, crop.x(0f, 0f), .0001f)
    assertEquals(.8f, crop.y(1f, 1f), .0001f)
    assertEquals(.5f, crop.x(.5f, .5f), .0001f)
  }
  @Test fun disabledAndBusyFramesNeverQueue() {
    val gate = FrameGate()
    assertFalse(gate.acquire(1000))
    gate.start(10)
    assertTrue(gate.acquire(1000))
    assertFalse(gate.acquire(1200))
    gate.release()
    assertTrue(gate.acquire(1201))
    gate.release()
    assertFalse(gate.acquire(1202))
    assertEquals(2L, gate.skipped)
    gate.stop()
    assertFalse(gate.acquire(2000))
  }
  @Test fun timestampsIncreaseEvenOnDuplicateAndRegressingSources() {
    val clock = MonotonicTimestamp()
    assertEquals(10L, clock.next(10)); assertEquals(11L, clock.next(10))
    assertEquals(12L, clock.next(1)); assertEquals(100L, clock.next(100))
  }
  @Test fun clockwiseRotationsInvertToImageCoordinates() {
    assertEquals(.2f to .3f, unrotate(.2f, .3f, 0))
    val a = unrotate(.7f, .2f, 90)
    assertEquals(.2f, a.first, .0001f); assertEquals(.3f, a.second, .0001f)
    val b = unrotate(.8f, .7f, 180)
    assertEquals(.2f, b.first, .0001f); assertEquals(.3f, b.second, .0001f)
    val c = unrotate(.3f, .8f, 270)
    assertEquals(.2f, c.first, .0001f); assertEquals(.3f, c.second, .0001f)
  }
  @Test fun affineMappingIncludesRotationCropAndMirror() {
    val map = ViewportMapping.fromCorners(floatArrayOf(1.2f, -.1f, 1.2f, 1.1f, -.2f, -.1f))
    assertEquals(.5f, map.x(.5f, .5f), .0001f)
    assertEquals(.5f, map.y(.5f, .5f), .0001f)
    assertTrue(map.x(0f, 0f) > 1f) // Do not clamp cropped landmarks onto viewport edges.
  }
  @Test fun oneEuroReducesNoiseAndResetsOnTrackingGap() {
    val filter = OneEuro()
    assertEquals(.5f, filter.filter(.5f, 1000), .0001f)
    val smoothed = filter.filter(.6f, 1100)
    assertTrue(smoothed > .5f && smoothed < .6f)
    assertEquals(.9f, filter.filter(.9f, 1500), .0001f)
  }
  @Test fun twentyOneLandmarksPreserveShapeAndRawValues() {
    val raw = List(21) { HandPoint(it / 21f, .5f, -.01f) }
    val result = LandmarkSmoother().apply(raw, 1000)
    assertEquals(raw, result); assertEquals(21, result.size)
  }
  @Test fun gpuFallsBackOnlyToCpuAndCpuDoesNotClaimNpu() {
    assertEquals(listOf(HandDelegate.GPU, HandDelegate.CPU), delegateOrder(HandDelegate.GPU))
    assertEquals(listOf(HandDelegate.CPU), delegateOrder(HandDelegate.CPU))
  }
  @Test(expected = IllegalArgumentException::class) fun rejectsUnsupportedHandCount() {
    HandTrackingConfig(maxHands = 3)
  }
}