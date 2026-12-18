package `in`.synacle.vigyanlens.domain.showlearn

import android.graphics.Bitmap
import `in`.synacle.vigyanlens.ai.cloud.api.CloudPartial
import `in`.synacle.vigyanlens.ai.cloud.api.CloudRequest
import `in`.synacle.vigyanlens.ai.cloud.api.ShowLearnStage
import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.core.common.api.AppError
import `in`.synacle.vigyanlens.core.testing.FakeAiRouter
import `in`.synacle.vigyanlens.core.testing.FakeCloudAi
import `in`.synacle.vigyanlens.core.testing.TestAppDispatchers
import `in`.synacle.vigyanlens.domain.showlearn.api.LessonSource
import `in`.synacle.vigyanlens.domain.showlearn.api.ShowLearnState
import `in`.synacle.vigyanlens.domain.showlearn.impl.DefaultShowLearnService
import `in`.synacle.vigyanlens.domain.showlearn.impl.ShowLearnContent
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** No real photos anywhere: the "photo" is an empty Bitmap object that the fakes never read. */
@OptIn(ExperimentalCoroutinesApi::class)
class ShowLearnServiceTest {
  private val root = File("../../content")
  private val content =
    object : ShowLearnContent {
      override fun packs() = File(root, "showlearn").listFiles { f -> f.name.endsWith(".json") }!!.map { it.readText() }

      override fun schema(name: String) = File(root, "schemas/$name.schema.json").readText()
    }

  private fun photo(): Bitmap {
    val f = sun.misc.Unsafe::class.java.getDeclaredField("theUnsafe").apply { isAccessible = true }
    return (f.get(null) as sun.misc.Unsafe).allocateInstance(Bitmap::class.java) as Bitmap
  }

  private val partsJson = """{"object":"Desk lamp","parts":[{"name":"Shade","role":"Spreads the light.","box":[0.1,0.1,0.9,0.4]},{"name":"Bad box","role":"Inverted box.","box":[0.6,0.6,0.5,0.9]},{"name":"Base","role":"Keeps it steady.","box":[0.2,0.8,0.8,0.98]}]}"""
  private val detailsJson = """{"xray":[],"steps":["It plugs in.","Current flows.","The bulb glows."],"quiz":[{"q":"Why a base?","options":["a","b","c"],"answer":1}]}"""

  private fun service(scope: TestScope, cloud: FakeCloudAi, router: FakeAiRouter) =
    DefaultShowLearnService(router, cloud, content, TestAppDispatchers(StandardTestDispatcher(scope.testScheduler)))

  private fun cloudOk() =
    FakeCloudAi(reply = { r ->
      val stage = (r as CloudRequest.ShowLearn).stage
      listOf(CloudPartial.Json(if (stage == ShowLearnStage.PARTS) partsJson else detailsJson), CloudPartial.Done("fake", false, 1))
    })

  @Test
  fun packMatchIsOfflineAndNeverCallsTheCloud() = runTest {
    val cloud = cloudOk()
    val s = service(this, cloud, FakeAiRouter { Target.PREWRITTEN })
    s.identify(photo(), "electric fan, ceiling fan")
    advanceUntilIdle()
    val l = (s.state.value as ShowLearnState.Ready).lesson
    assertEquals(LessonSource.PACK, l.source)
    assertEquals("Ceiling fan", l.objectName)
    assertTrue(l.parts.isNotEmpty() && l.parts.all { it.fact.isNotBlank() })
    assertTrue(l.quiz.isNotEmpty() && l.complete)
    assertTrue(cloud.requests.isEmpty())
  }

  @Test
  fun unknownObjectGoesToTheCloudPartsFirstThenQuizAndDropsBadData() = runTest {
    val cloud = cloudOk()
    val s = service(this, cloud, FakeAiRouter { Target.CLOUD })
    s.identify(photo(), "desk lamp")
    advanceUntilIdle()
    val l = (s.state.value as ShowLearnState.Ready).lesson
    assertEquals(LessonSource.CLOUD, l.source)
    assertEquals(listOf("Shade", "Base"), l.parts.map { it.name }) // an inverted box passes the schema but is dropped here
    assertEquals(1, l.quiz.size)
    assertTrue(l.complete)
    assertEquals(listOf(ShowLearnStage.PARTS, ShowLearnStage.DETAILS), cloud.requests.map { (it as CloudRequest.ShowLearn).stage })
  }

  @Test
  fun offlineWithNoPackIsNeedsInternet() = runTest {
    val s = service(this, FakeCloudAi(failWith = AppError.Offline("no network")), FakeAiRouter { Target.CLOUD })
    s.identify(photo(), "desk lamp")
    advanceUntilIdle()
    assertEquals(ShowLearnState.NeedsInternet, s.state.value)
    val s2 = service(this, cloudOk(), FakeAiRouter { Target.PREWRITTEN })
    s2.identify(photo(), null)
    advanceUntilIdle()
    assertEquals(ShowLearnState.NeedsInternet, s2.state.value)
  }

  @Test
  fun invalidCloudReplyIsFailedNeverShown() = runTest {
    val cloud = FakeCloudAi(reply = { listOf(CloudPartial.Json("""{"object":"x","parts":[]}"""), CloudPartial.Done("fake", false, 1)) })
    val s = service(this, cloud, FakeAiRouter { Target.CLOUD })
    s.identify(photo(), "desk lamp")
    advanceUntilIdle()
    assertTrue(s.state.value is ShowLearnState.Failed)
  }

  @Test
  fun detailsFailureKeepsTheUsableParts() = runTest {
    val cloud = FakeCloudAi(reply = { r ->
      val json = if ((r as CloudRequest.ShowLearn).stage == ShowLearnStage.PARTS) partsJson else "{}"
      listOf(CloudPartial.Json(json), CloudPartial.Done("fake", false, 1))
    })
    val s = service(this, cloud, FakeAiRouter { Target.CLOUD })
    s.identify(photo(), null)
    advanceUntilIdle()
    val l = (s.state.value as ShowLearnState.Ready).lesson
    assertEquals(2, l.parts.size)
    assertTrue(l.quiz.isEmpty() && l.complete)
  }
}
