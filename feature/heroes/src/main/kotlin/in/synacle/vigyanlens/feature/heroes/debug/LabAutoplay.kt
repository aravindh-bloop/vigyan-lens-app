package `in`.synacle.vigyanlens.feature.heroes.debug

import android.util.Log
import `in`.synacle.vigyanlens.domain.experiments.api.LabController
import `in`.synacle.vigyanlens.domain.experiments.api.LabUiState
import `in`.synacle.vigyanlens.domain.experiments.api.PhaseKind
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Debug launch options: `--ez lab_wait_ai`, `--ez lab_ask`, `--ei lab_minutes N`. */
data class LabAutoplayOptions(val waitForAi: Boolean = false, val ask: Boolean = false, val minutes: Int = 0)

/**
 * Plays the Pendulum through the public [LabController] API only (the same calls a real screen
 * makes), logging every phase to `VL_DebugLab`. Used for unattended end-to-end checks (airplane
 * mode, thermal run). With [waitForAi] it waits up to [AI_WAIT_MS] in the personalised phases for
 * the on-device line to be swapped in, and logs whether it arrived and from where.
 */
class LabAutoplay(private val lab: LabController, private val opts: LabAutoplayOptions) {
  private val waitForAi: Boolean
    get() = opts.waitForAi

  /** Runs the experiment once, or again and again until [LabAutoplayOptions.minutes] have passed. */
  suspend fun run() {
    val t0 = System.nanoTime()
    var runNo = 1
    while (true) {
      runOnce(runNo)
      val elapsedMin = (System.nanoTime() - t0) / 60e9
      if (opts.minutes <= 0 || elapsedMin >= opts.minutes) break
      log("run $runNo done after ${"%.1f".format(elapsedMin)} min of ${opts.minutes}; restarting")
      runNo++
      lab.restart()
      delay(1_000)
    }
    log("autoplay finished: $runNo run(s) in ${"%.1f".format((System.nanoTime() - t0) / 60e9)} min")
  }

  private suspend fun runOnce(runNo: Int) {
    lab.state.first { it.status != `in`.synacle.vigyanlens.domain.experiments.api.LabStatus.LOADING && !it.finished }
    log("run $runNo start: ${lab.state.value.title}")
    var last = -1
    while (!lab.state.value.finished) {
      val s = lab.state.value
      if (s.error != null && s.status == `in`.synacle.vigyanlens.domain.experiments.api.LabStatus.ERROR) {
        log("ERROR ${s.error?.message}")
        return
      }
      if (s.phaseIndex != last) {
        last = s.phaseIndex
        log("phase ${s.phaseIndex + 1} ${s.phase} [prewritten] ${s.prewrittenLine}")
      }
      act(s)
    }
    delay(1_500)
    val s = lab.state.value
    log("finished=${s.finished} prediction=${s.selectedChoice} correct=${s.predictionCorrect} quiz=${s.quiz?.score} record=${s.labRecordPath}")
  }

  private suspend fun act(s: LabUiState) {
    when (s.phase) {
      PhaseKind.HOOK -> { delay(3_000); advance() }
      PhaseKind.PREDICT -> { delay(1_000); lab.answerPrediction(1); delay(500); advance() }
      PhaseKind.SETUP -> { delay(1_000); lab.setLength(1.0); delay(500); advance() }
      PhaseKind.MEASURE -> { measure(); advance() }
      PhaseKind.VISUALIZE -> { delay(3_000); advance() }
      PhaseKind.ANALYZE -> { settle(s); if (opts.ask) askTutor(); advance() }
      PhaseKind.COMPARE -> { settle(s); advance() }
      PhaseKind.APPLY -> { delay(500); lab.setLength(0.25); measure(); settle(s); advance() }
      PhaseKind.QUIZ_RECORD -> {
        val answers = listOf(1, 0, 1, 1)
        s.quiz?.questions?.forEach { q -> lab.answerQuiz(q.index, answers.getOrElse(q.index) { 0 }); delay(300) }
        delay(500)
        lab.finish()
        delay(1_000)
      }
    }
  }

  /** Waits for the swing checks to pass (the controller enables Next), then a moment more. */
  private suspend fun measure() {
    val ok = withTimeoutOrNull(60_000) { lab.state.first { it.nextEnabled && it.checks.isNotEmpty() } } != null
    val s = lab.state.value
    log("checks ${s.checks.joinToString { "${it.label}=${if (it.passed) "ok" else "FAIL(${it.fix})"} [${it.detail}]" }} ready=$ok")
    delay(1_500)
  }

  /** Optionally waits for the personalised line of this phase, then logs the final tutor line. */
  private suspend fun settle(s: LabUiState) {
    if (waitForAi) withTimeoutOrNull(AI_WAIT_MS) { lab.state.first { it.phaseIndex != s.phaseIndex || it.aiLine != null } }
    val now = lab.state.value
    log("phase ${now.phaseIndex + 1} ${now.phase} line=[${now.aiSource ?: "PREWRITTEN"}] ${now.tutorLine}")
    if (now.results.isNotEmpty()) log("results ${now.results.joinToString { "${it.label}=${it.value}${it.unit}" }} trusted=${now.resultTrusted}")
    delay(1_000)
  }

  /** A follow-up question, answered on the device when possible. Logs the source and how long it took. */
  private suspend fun askTutor() {
    val t0 = System.nanoTime()
    lab.ask("Why does a longer string swing slower?")
    val done = withTimeoutOrNull(ASK_WAIT_MS) { lab.state.first { it.askedQuestion != null && !it.aiStreaming && it.aiLine != null } }
    val s = lab.state.value
    log("ask answered=${done != null} source=${s.aiSource} after ${(System.nanoTime() - t0) / 1_000_000} ms: ${s.aiLine}")
    delay(1_500) // let the speaker read it
  }

  private suspend fun advance() {
    withTimeoutOrNull(10_000) { lab.state.first { it.nextEnabled } }
    lab.next()
    delay(300)
  }

  private fun log(msg: String) {
    Log.i("VL_DebugLab", msg)
  }

  companion object {
    const val AI_WAIT_MS = 45_000L
    const val ASK_WAIT_MS = 90_000L
  }
}
