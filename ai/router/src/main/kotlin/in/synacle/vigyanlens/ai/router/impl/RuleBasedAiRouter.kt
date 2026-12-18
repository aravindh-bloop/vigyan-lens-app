package `in`.synacle.vigyanlens.ai.router.impl

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.ai.cloud.api.CloudConfig
import `in`.synacle.vigyanlens.ai.llm.api.LlmLoadState
import `in`.synacle.vigyanlens.ai.llm.api.ModelInstallState
import `in`.synacle.vigyanlens.ai.llm.api.ModelManager
import `in`.synacle.vigyanlens.ai.llm.api.TutorEngine
import `in`.synacle.vigyanlens.ai.router.api.AiRouter
import `in`.synacle.vigyanlens.ai.router.api.AiSettings
import `in`.synacle.vigyanlens.ai.router.api.AiTask
import `in`.synacle.vigyanlens.ai.router.api.RouteDecision
import `in`.synacle.vigyanlens.ai.router.api.Target
import `in`.synacle.vigyanlens.core.common.api.DeviceProfileProvider
import `in`.synacle.vigyanlens.core.perf.api.QualityTierSource
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * [AiRouter] over [RoutingPolicy]. Inputs are read at decision time: connectivity (a validated
 * network, tracked by a callback), battery (the sticky ACTION_BATTERY_CHANGED intent; no
 * receiver, no polling), device tier, quality tier, the tier model's download/load state, the
 * cloud setting and whether a server is configured. Every decision and every report is logged
 * (logcat `VL_ROUTER`; task, target, reason, latency, tokens, cost) and kept in [recent].
 */
@Singleton
internal class RuleBasedAiRouter
@Inject
constructor(
  @ApplicationContext private val context: Context,
  private val device: DeviceProfileProvider,
  private val quality: QualityTierSource,
  private val engine: TutorEngine,
  private val models: ModelManager,
  private val settings: AiSettings,
  private val cloudConfig: CloudConfig,
) : AiRouter {
  private val _last = MutableStateFlow<RouteDecision?>(null)
  override val lastDecision: StateFlow<RouteDecision?> = _last

  private val online = AtomicBoolean(false)
  private val registered = AtomicBoolean(false)

  /** The last [LOG_SIZE] log lines, newest last (for the perf report / debug screen). */
  val recent = ArrayDeque<String>()

  private fun ensureNetworkCallback() {
    if (!registered.compareAndSet(false, true)) return
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return
    cm.activeNetwork?.let { n -> online.set(cm.getNetworkCapabilities(n)?.let(::validated) == true) }
    cm.registerDefaultNetworkCallback(
      object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
          online.set(validated(caps))
        }

        override fun onLost(network: Network) {
          online.set(false)
        }
      }
    )
  }

  private fun validated(c: NetworkCapabilities) =
    c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

  internal fun inputs(): RouterInputs {
    ensureNetworkCallback()
    val profile = device.profile.value
    val llmId = profile.chosenLlmId
    val loaded = engine.state.value as? LlmLoadState.Loaded
    val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val plugged = (battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    return RouterInputs(
      online = online.get(),
      cloudConfigured = cloudConfig.baseUrl.isNotBlank(),
      tier = profile.tier,
      modelDownloaded = llmId != null && models.statuses.value[llmId]?.state == ModelInstallState.READY,
      modelLoaded = loaded != null && (llmId == null || loaded.model.id == llmId),
      modelSupportsImage = loaded?.model?.supportsImage == true,
      batteryPct = if (level >= 0 && scale > 0) level * 100 / scale else -1,
      charging = plugged,
      quality = quality.tier.value,
      useCloud = settings.useCloudForBetterAnswers.value,
    )
  }

  override fun decide(task: AiTask): RouteDecision {
    val d = RoutingPolicy.decide(task, inputs())
    _last.value = d
    log("decide ${name(task)} -> ${d.target} then ${d.fallbacks}: ${d.reason}")
    return d
  }

  override fun report(decision: RouteDecision, usedTarget: Target, latencyMs: Long, tokens: Int, estimatedCostUsd: Double) {
    log("report ${name(decision.task)} planned=${decision.target} used=$usedTarget latency=${latencyMs}ms tokens=$tokens cost=$${"%.5f".format(estimatedCostUsd)}")
  }

  private fun name(t: AiTask) = t::class.simpleName ?: "task"

  @Synchronized
  private fun log(line: String) {
    Log.i(TAG, line)
    recent.addLast(line)
    while (recent.size > LOG_SIZE) recent.removeFirst()
  }

  companion object {
    private const val TAG = "VL_ROUTER"
    private const val LOG_SIZE = 200
  }
}
