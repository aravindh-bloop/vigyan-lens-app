package `in`.synacle.vigyanlens.debugtools

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import `in`.synacle.vigyanlens.ai.cloud.api.CloudAi
import `in`.synacle.vigyanlens.ai.cloud.api.CloudException
import `in`.synacle.vigyanlens.ai.cloud.api.CloudPartial
import `in`.synacle.vigyanlens.ai.cloud.api.CloudRequest
import `in`.synacle.vigyanlens.ai.cloud.api.ShowLearnStage
import `in`.synacle.vigyanlens.BuildConfig
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CloudCheckState(val log: String = "", val running: Boolean = false)

/** Debug-only end-to-end check of the server (Checkpoint D): health, one tutor stream, one vision call. */
@HiltViewModel
class CloudCheckViewModel @Inject constructor(private val cloud: CloudAi, @ApplicationContext private val context: Context) : ViewModel() {
  private val _state = MutableStateFlow(CloudCheckState(log = "Server: ${BuildConfig.SERVER_BASE_URL.ifEmpty { "(none)" }}\n"))
  val state: StateFlow<CloudCheckState> = _state
  private var job: Job? = null

  private fun log(line: String) {
    _state.update { it.copy(log = it.log + line) }
    if (line.isNotBlank()) android.util.Log.i("VL_CLOUD", line.trimEnd())
  }

  /** Health, then one tutor stream, then one vision call, one after another. */
  fun all() {
    if (job?.isActive == true) return
    job =
      viewModelScope.launch {
        _state.update { it.copy(running = true) }
        for ((name, step) in listOf<Pair<String, suspend () -> Unit>>("health" to ::doHealth, "tutor" to ::doTutor, "vision" to ::doVision)) {
          log("\n== $name\n")
          try {
            step()
          } catch (e: CloudException) {
            log("error: ${e.error::class.simpleName}: ${e.error.message}\n")
          }
        }
        log("== all done\n")
        _state.update { it.copy(running = false) }
      }
  }

  fun health() = run("health") { doHealth() }

  fun tutor() = run("tutor") { doTutor() }

  fun vision() = run("vision") { doVision() }

  private suspend fun doHealth() {
    val t = cloud.health()
    log("health: ${t.getOrNull()?.let { "$it ms" } ?: t.errorOrNull()?.message}\n")
  }

  private suspend fun doTutor() {
    val t0 = System.nanoTime()
    var first = -1L
    cloud
      .stream(
        CloudRequest.Tutor(
          system = "You are a friendly science tutor for Class 6-8. Reply in 2 short sentences. Use only the numbers given.",
          user = "Measured by the app: period 1.42 s at 50 cm. Why does a longer string swing more slowly?",
        )
      )
      .collect { p ->
        if (first < 0) first = (System.nanoTime() - t0) / 1_000_000
        when (p) {
          is CloudPartial.Text -> log(p.delta)
          is CloudPartial.Json -> log("\n${p.json}")
          is CloudPartial.Done -> log("\n[${p.provider}, first event ${first} ms, total ${(System.nanoTime() - t0) / 1_000_000} ms, cached=${p.cached}]\n")
        }
      }
  }

  private suspend fun doVision() {
    val bmp = withContext(Dispatchers.IO) { context.assets.open("fan.jpg").use { BitmapFactory.decodeStream(it) } }
    val t0 = System.nanoTime()
    cloud.stream(CloudRequest.ShowLearn(bmp, ShowLearnStage.PARTS)).collect { p ->
      when (p) {
        is CloudPartial.Text -> Unit
        is CloudPartial.Json -> log("result: ${p.json}\n")
        is CloudPartial.Done -> log("[${p.provider}, total ${(System.nanoTime() - t0) / 1_000_000} ms, cached=${p.cached}]\n")
      }
    }
  }

  private fun run(name: String, block: suspend () -> Unit) {
    if (job?.isActive == true) return
    _state.update { it.copy(running = true) }
    log("\n== $name\n")
    job =
      viewModelScope.launch {
        try {
          block()
        } catch (e: CloudException) {
          log("error: ${e.error::class.simpleName}: ${e.error.message}\n")
        } finally {
          _state.update { it.copy(running = false) }
        }
      }
  }
}

@Composable
fun CloudCheckScreen(autoRun: Boolean = false, vm: CloudCheckViewModel = hiltViewModel()) {
  val s by vm.state.collectAsStateWithLifecycle()
  androidx.compose.runtime.LaunchedEffect(Unit) { if (autoRun) vm.all() }
  Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("Cloud check", style = MaterialTheme.typography.headlineSmall)
    Text("Run the server on the PC, then: adb reverse tcp:8080 tcp:8080", style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Button(onClick = vm::health, enabled = !s.running) { Text("Health") }
      Button(onClick = vm::tutor, enabled = !s.running) { Text("Tutor") }
      Button(onClick = vm::vision, enabled = !s.running) { Text("Vision") }
    }
    Text(s.log, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), modifier = Modifier.verticalScroll(rememberScrollState()))
  }
}
