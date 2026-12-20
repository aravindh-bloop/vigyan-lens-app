package `in`.synacle.vigyanlens.ai.router.impl

import `in`.synacle.vigyanlens.ai.router.api.AiTask
import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.ai.router.api.Target.CLOUD
import `in`.synacle.vigyanlens.ai.router.api.Target.DEVICE
import `in`.synacle.vigyanlens.ai.router.api.Target.PREWRITTEN
import `in`.synacle.vigyanlens.core.common.api.DeviceTier
import `in`.synacle.vigyanlens.core.perf.api.QualityTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoutingPolicyTest {
  /** A healthy MID phone (the Redmi), model loaded, online with a server, cloud setting off. */
  private val base =
    RouterInputs(
      online = true,
      cloudConfigured = true,
      tier = DeviceTier.MID,
      modelDownloaded = true,
      modelLoaded = true,
      modelSupportsImage = false,
      batteryPct = 80,
      charging = false,
      quality = QualityTier.HIGH,
      useCloud = false,
    )
  private val textTasks =
    listOf(
      AiTask.Narration("phys-pendulum", "analyze"),
      AiTask.ExplainResult("phys-pendulum"),
      AiTask.FollowUpQuestion("phys-pendulum", "why?"),
      AiTask.PageScan,
      AiTask.LessonPlan("magnets"),
    )
  private val allTasks = textTasks + listOf(AiTask.BuiltInContent("phys-pendulum", "hook"), AiTask.ObjectName, AiTask.ObjectParts)

  private fun route(task: AiTask, s: RouterInputs) = RoutingPolicy.decide(task, s)

  @Test
  fun builtInContentIsAlwaysPrewrittenWithNoFallbacks() {
    for (s in listOf(base, base.copy(online = false), base.copy(useCloud = true), base.copy(tier = DeviceTier.LOW))) {
      val d = route(AiTask.BuiltInContent("x", "hook"), s)
      assertEquals(PREWRITTEN, d.target)
      assertTrue(d.fallbacks.isEmpty())
    }
  }

  @Test
  fun textTasksAreOnDeviceFirstWhenTheModelIsLoaded() {
    for (t in textTasks) {
      val d = route(t, base)
      assertEquals(t.toString(), DEVICE, d.target)
      assertEquals(listOf(CLOUD, PREWRITTEN), d.fallbacks)
    }
  }

  @Test
  fun airplaneModeStillRunsOnDeviceWithPrewrittenFallback() {
    for (t in textTasks) {
      val d = route(t, base.copy(online = false))
      assertEquals(DEVICE, d.target)
      assertEquals(listOf(PREWRITTEN), d.fallbacks)
    }
    // Offline with the model downloaded but not loaded: load it rather than give up.
    assertEquals(DEVICE, route(textTasks[0], base.copy(online = false, modelLoaded = false)).target)
  }

  @Test
  fun cloudSettingPutsCloudFirstButKeepsDeviceAsFallback() {
    val d = route(textTasks[0], base.copy(useCloud = true))
    assertEquals(CLOUD, d.target)
    assertEquals(listOf(DEVICE, PREWRITTEN), d.fallbacks)
    // ...but only when the cloud is reachable.
    assertEquals(DEVICE, route(textTasks[0], base.copy(useCloud = true, online = false)).target)
    assertEquals(DEVICE, route(textTasks[0], base.copy(useCloud = true, cloudConfigured = false)).target)
  }

  @Test
  fun notLoadedModelUsesCloudMeanwhileInsteadOfMakingTheStudentWait() {
    val d = route(textTasks[0], base.copy(modelLoaded = false))
    assertEquals(CLOUD, d.target)
    assertEquals(listOf(DEVICE, PREWRITTEN), d.fallbacks)
  }

  @Test
  fun aWarmPhoneAtQualityLowStillRunsTheShortTextTutorOnDevice() {
    val d = route(textTasks[0], base.copy(quality = QualityTier.LOW))
    assertEquals(DEVICE, d.target)
  }

  @Test
  fun unhealthyDeviceSkipsTheLocalLlm() {
    for (s in listOf(base.copy(quality = QualityTier.CRITICAL), base.copy(batteryPct = 15, charging = false))) {
      val d = route(textTasks[0], s)
      assertEquals(CLOUD, d.target)
      assertEquals(listOf(PREWRITTEN), d.fallbacks)
      assertEquals(PREWRITTEN, route(textTasks[0], s.copy(online = false)).target)
    }
    // Low battery while charging is fine; MEDIUM quality still allows the LLM.
    assertEquals(DEVICE, route(textTasks[0], base.copy(batteryPct = 10, charging = true)).target)
    assertEquals(DEVICE, route(textTasks[0], base.copy(quality = QualityTier.MEDIUM)).target)
  }

  @Test
  fun lowTierOrNoModelGoesCloudThenPrewritten() {
    for (s in listOf(base.copy(tier = DeviceTier.LOW), base.copy(modelDownloaded = false, modelLoaded = false))) {
      assertEquals(CLOUD, route(textTasks[0], s).target)
      assertEquals(PREWRITTEN, route(textTasks[0], s.copy(online = false)).target)
    }
  }

  @Test
  fun objectNameIsTheOnDeviceClassifier() {
    assertEquals(DEVICE, route(AiTask.ObjectName, base).target)
    assertEquals(DEVICE, route(AiTask.ObjectName, base.copy(tier = DeviceTier.LOW, online = false)).target)
  }

  @Test
  fun objectPartsOnDeviceOnlyOnHighWithAVisionModel() {
    val high = base.copy(tier = DeviceTier.HIGH, modelSupportsImage = true)
    assertEquals(DEVICE, route(AiTask.ObjectParts, high).target)
    assertEquals(DEVICE, route(AiTask.ObjectParts, high.copy(online = false)).target)
    // MID (D-035): unknown objects go to the cloud; offline -> labels only.
    assertEquals(CLOUD, route(AiTask.ObjectParts, base).target)
    assertEquals(PREWRITTEN, route(AiTask.ObjectParts, base.copy(online = false)).target)
    // HIGH but hot: cloud.
    assertEquals(CLOUD, route(AiTask.ObjectParts, high.copy(quality = QualityTier.LOW)).target)
  }

  @Test
  fun everyDecisionEndsInPrewrittenAndNeverRepeatsATarget() {
    val variants =
      listOf(true, false).flatMap { online ->
        listOf(true, false).flatMap { loaded ->
          DeviceTier.entries.flatMap { tier ->
            QualityTier.entries.flatMap { q ->
              listOf(true, false).map { cloudSetting ->
                base.copy(online = online, modelLoaded = loaded, tier = tier, quality = q, useCloud = cloudSetting, modelSupportsImage = tier == DeviceTier.HIGH)
              }
            }
          }
        }
      }
    for (s in variants) for (t in allTasks) {
      val d = route(t, s)
      val chain = listOf(d.target) + d.fallbacks
      assertEquals("$t $s", chain.distinct(), chain)
      if (t !is AiTask.BuiltInContent) assertEquals("$t $s", PREWRITTEN, chain.last())
      if (!s.online) assertTrue("$t offline must not use cloud: $chain", CLOUD !in chain)
      assertTrue(d.reason.isNotBlank())
    }
  }
}
