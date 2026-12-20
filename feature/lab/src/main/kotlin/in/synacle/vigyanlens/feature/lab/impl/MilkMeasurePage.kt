package `in`.synacle.vigyanlens.feature.lab.impl

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.core.designsystem.api.VlPrimaryButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlSecondaryButton
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyController
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyUiState
import `in`.synacle.vigyanlens.domain.experiments.api.StageKind
import `in`.synacle.vigyanlens.feature.lab.R
import kotlinx.coroutines.awaitCancellation
import `in`.synacle.vigyanlens.platform.ar.api.HandsPort

/** Guided virtual apparatus; the camera is a backdrop, never a chemical sensor. */
@Composable
@Suppress("UNUSED_PARAMETER") // Preserve the existing chapter-page entry point.
internal fun MilkMeasurePage(s: JourneyUiState, j: JourneyController, onClose: () -> Unit, debug: Boolean, hands: HandsPort? = null) {
  val context = LocalContext.current
  val owner = LocalLifecycleOwner.current
  val total = s.trialInputLabels.size.coerceAtLeast(3)
  val done = s.trials.size >= total && s.redoTrialNo == null
  val trial = s.redoTrialNo?.minus(1) ?: s.trials.size
  var bench by remember(trial, s.redoTrialNo, s.trials.size) { mutableStateOf(LimeBenchState()) }
  var running by remember(trial, s.redoTrialNo, s.trials.size) { mutableStateOf(false) }
  var cameraOn by remember { mutableStateOf(false) }
  var cameraFailed by remember { mutableStateOf(false) }
  val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { cameraOn = it }
  var startWithMicRequested by remember { mutableStateOf(false) }
  val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
    if (it && startWithMicRequested && !done && bench.step == LimeBenchStep.READY) {
      if (running) j.setChemistryMicrophoneEnabled(true) else running = true
    }
    startWithMicRequested = false
  }
  LaunchedEffect(Unit) {
      if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) cameraOn = true
      else cameraPermission.launch(Manifest.permission.CAMERA)
  }
  val ready = !done && bench.step == LimeBenchStep.READY
  val currentRunning by rememberUpdatedState(running)
  LaunchedEffect(owner, running, trial, s.redoTrialNo, s.trials.size) {
    if (running && ready) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      j.startChemistryTrial(false)
      try { awaitCancellation() } finally { j.stopChemistryTrial(); running = false }
    }
  }
  DisposableEffect(j) { onDispose { j.stopChemistryTrial(); j.stopSpeaking() } }
  val clarity = if (running || done) s.clarity.clarityPct else 100f
  val breaths = if (running || done) s.clarity.breaths else 0
  val names = listOf(stringResource(R.string.lime_air), stringResource(R.string.lime_rest), stringResource(R.string.lime_exercise))
  val instruction = stringResource(when {
    done -> R.string.lime_complete_hint
    running -> R.string.lime_observe_hint
    bench.step == LimeBenchStep.POUR -> R.string.lime_pour_hint
    bench.step == LimeBenchStep.TUBE -> R.string.lime_tube_hint
    bench.step == LimeBenchStep.CARD -> R.string.lime_card_hint
    else -> R.string.lime_start_hint
  })
  Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      BackTile { j.stopChemistryTrial(); onClose() }
      Column(Modifier.weight(1f)) {
        Text(stringResource(R.string.lime_title), style = MaterialTheme.typography.titleLarge, color = VlColors.Ink)
        Text(stringResource(R.string.lime_virtual_badge), style = MaterialTheme.typography.labelMedium, color = VlColors.SkyDeep)
      }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      repeat(total) { index ->
        val saved = s.trials.getOrNull(index)
        Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
          .background(if (!done && trial == index) VlColors.Sun else VlColors.Cream)
          .clickable(enabled = saved != null) { j.stopChemistryTrial(); running = false; j.redoTrial(index + 1) }
          .heightIn(min = 64.dp).padding(10.dp), verticalArrangement = Arrangement.Center) {
          Text(stringResource(R.string.lime_trial_name, index + 1, names.getOrElse(index) { s.trialInputLabels[index] }), style = MaterialTheme.typography.labelLarge, color = VlColors.Ink)
          Text(if (saved != null) stringResource(R.string.lime_saved) else stringResource(R.string.lime_not_tested), style = MaterialTheme.typography.labelSmall, color = VlColors.Muted)
        }
      }
    }
    Text(instruction, style = MaterialTheme.typography.bodyLarge, color = VlColors.Ink)
    VlSecondaryButton(stringResource(if (cameraOn) R.string.lime_camera_off else R.string.lime_camera_on), {
      if (cameraOn) cameraOn = false else {
        cameraFailed = false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) cameraOn = true
        else cameraPermission.launch(Manifest.permission.CAMERA)
      }
    }, Modifier.fillMaxWidth())
    if (cameraFailed) Text(stringResource(R.string.lime_camera_failed), style = MaterialTheme.typography.bodySmall, color = VlColors.Muted)
    key(trial, s.redoTrialNo, s.trials.size) {
    LimeWorkbench(if (done) LimeBenchState().prepareNext().prepareNext().prepareNext() else bench, clarity, breaths, running, cameraOn,
      onCameraFailure = { cameraFailed = true; cameraOn = false },
      onPour = { if (!running && !done) bench = bench.pour(it) },
      onGas = {
        if (currentRunning) j.addManualBreath()
        else if (!done && bench.step == LimeBenchStep.READY) running = true
      },
      onPrepare = { if (!running && !done) bench = bench.prepareNext() },
      interactive = !done,
      hands = hands,
    )
    }
    if (!done) {
      Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(VlColors.Cream).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(when {
          running && s.clarity.micActive -> R.string.lime_voice_blow_listening
          running -> R.string.lime_voice_paused
          !ready -> R.string.lime_voice_blow_setup
          else -> R.string.lime_voice_blow_hint
        }), style = MaterialTheme.typography.bodySmall, color = VlColors.SkyDeep)
        if (!running) {
          val action = stringResource(when (bench.step) {
            LimeBenchStep.POUR -> R.string.lime_pour
            LimeBenchStep.TUBE -> R.string.lime_insert_tube
            LimeBenchStep.CARD -> R.string.lime_place_card
            LimeBenchStep.READY -> R.string.lime_start
          })
          VlPrimaryButton(action, { if (ready) running = true else bench = bench.prepareNext() }, Modifier.fillMaxWidth())
        } else {
          VlPrimaryButton(stringResource(if (s.clarity.micActive) R.string.lime_pause_voice else R.string.lime_enable_voice), {
            if (s.clarity.micActive) {
              j.setChemistryMicrophoneEnabled(false)
            } else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
              j.stopSpeaking()
              j.setChemistryMicrophoneEnabled(true)
            } else {
              startWithMicRequested = true
              micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
          }, Modifier.fillMaxWidth())
          if (s.clarity.micActive) {
            LinearProgressIndicator(
              progress = { ((s.clarity.dbLevel + 60f) / 45f).coerceIn(0f, 1f) },
              modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.lime_voice_puffs, breaths), style = MaterialTheme.typography.titleMedium, color = VlColors.SkyDeep)
          }
          VlSecondaryButton(stringResource(R.string.lime_save_clear), { j.finishNoChangeTrial() }, Modifier.fillMaxWidth(), enabled = breaths > 0)
        }
      }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      LimeReading(stringResource(R.string.lime_clarity), stringResource(R.string.lime_percent, clarity.toInt()), Modifier.weight(1f))
      LimeReading(stringResource(if (trial == 0) R.string.lime_pumps else R.string.lime_breaths), breaths.toString(), Modifier.weight(1f))
      LimeReading(stringResource(R.string.lime_solution), stringResource(if (clarity <= 50f) R.string.lime_milky else R.string.lime_clear), Modifier.weight(1f))
    }
    Text(stringResource(R.string.lime_simulation_note), style = MaterialTheme.typography.bodySmall, color = VlColors.Muted)
    if (s.trials.isNotEmpty()) {
      Text(stringResource(R.string.lime_notebook), style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
      s.trials.forEach { Text("${it.inputLabel}: ${it.outputLabel}", style = MaterialTheme.typography.bodyMedium, color = VlColors.Ink) }
    }
    if (done) {
      Text(stringResource(R.string.lime_complete), style = MaterialTheme.typography.titleLarge, color = VlColors.GrassDeep)
      VlPrimaryButton(stringResource(R.string.lime_continue), { j.completeStage(StageKind.MEASURE); onClose() }, Modifier.fillMaxWidth())
    } else {
      VlSecondaryButton(stringResource(R.string.lime_reset), { j.stopChemistryTrial(); running = false; bench = LimeBenchState() }, Modifier.fillMaxWidth())
    }
    Text(stringResource(R.string.lime_equation), style = MaterialTheme.typography.titleMedium, color = VlColors.SkyDeep)
    Text(stringResource(R.string.lime_safety), style = MaterialTheme.typography.bodySmall, color = VlColors.Muted)
  }
}

@Composable
private fun LimeReading(label: String, value: String, modifier: Modifier) {
  Column(modifier.clip(RoundedCornerShape(12.dp)).background(VlColors.Cream).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Text(value, style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
    Text(label, style = MaterialTheme.typography.labelSmall, color = VlColors.Muted)
  }
}