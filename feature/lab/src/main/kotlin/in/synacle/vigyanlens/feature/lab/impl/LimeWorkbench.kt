package `in`.synacle.vigyanlens.feature.lab.impl

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import android.os.SystemClock
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.synacle.vigyanlens.platform.ar.api.HandsPort
import `in`.synacle.vigyanlens.platform.ar.api.HandsStatus
import `in`.synacle.vigyanlens.platform.ar.ui.HandCameraPreview
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.feature.lab.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

private const val HAND_TRAIL_POINTS = 18

@Composable
internal fun LimeWorkbench(
  bench: LimeBenchState, clarity: Float, breaths: Int, running: Boolean, cameraOn: Boolean,
  onCameraFailure: () -> Unit, onPour: (Float) -> Unit, onGas: () -> Unit,
  onPrepare: () -> Unit, interactive: Boolean,
  hands: HandsPort? = null,
) {
  var touch by remember { mutableStateOf(LimeTouchState()) }
  var accessory by remember { mutableStateOf(Offset.Zero) }
  var touchActive by remember { mutableStateOf(false) }
  var demo by remember { mutableStateOf(false) }
  var handsOn by remember { mutableStateOf(hands != null) }
  val handStatus = hands?.status?.collectAsStateWithLifecycle()?.value ?: HandsStatus.OFF
  val handControl = remember { LimeHandControl() }
  var handVisible by remember { mutableStateOf(false) }
  var handPosition by remember { mutableStateOf(Offset.Zero) }
  var handTilt by remember { mutableFloatStateOf(0f) }
  // Recent hand positions (0..1 of the bench), newest last, drawn as a fading trail.
  var handTrail by remember { mutableStateOf(emptyList<Offset>()) }
  val handActive = handsOn && cameraOn && hands != null && !demo && interactive
  val currentBench by rememberUpdatedState(bench)
  val currentRunning by rememberUpdatedState(running)
  val currentPour by rememberUpdatedState(onPour)
  val currentGas by rememberUpdatedState(onGas)
  val currentPrepare by rememberUpdatedState(onPrepare)
  val owner = LocalLifecycleOwner.current
  val haptics = LocalHapticFeedback.current
  val pulse = remember { mutableFloatStateOf(0f) }
  val time = remember { mutableFloatStateOf(0f) }
  val settled = remember { mutableFloatStateOf(0f) }
  val ghostT = remember { mutableFloatStateOf(0f) }
  val fill = animateFloatAsState(bench.fill, tween(220), label = "solution level")
  val pouring = touch.canPour(bench, running) && interactive && (!handActive || touchActive || handTilt >= 18f)
  val tilt = animateFloatAsState(if (handActive && !touchActive && touch.held == LimeTool.FLASK) -handTilt else if (pouring) -65f else 0f, tween(180), label = "flask tilt")
  val milk = ((100f - clarity) / 100f).coerceIn(0f, 1f)
  val art = remember { LimeBenchArt() }
  val ghost = if (interactive && !demo && touch.held == LimeTool.NONE) ghostMoveFor(bench, touch, running, bench.step == LimeBenchStep.READY) else null
  val description = stringResource(R.string.lime_bench_description)
  DisposableEffect(hands) { onDispose { hands?.setEnabled(false) } }
  LaunchedEffect(handActive, hands) {
    if (!handActive) {
      handControl.cancel(); handVisible = false; handTilt = 0f; handTrail = emptyList()
      touch = touch.copy(held = LimeTool.NONE)
      return@LaunchedEffect
    }
    owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      try {
        while (true) {
          // A screen drag owns the apparatus until the finger lifts, including in AR hand mode.
          if (touchActive) {
            handControl.cancel(); handVisible = false; handTilt = 0f; handTrail = emptyList()
            delay(33)
            continue
          }
          touch = handControl.update(hands.interaction.command, hands.status.value == HandsStatus.TRACKING, SystemClock.uptimeMillis(), touch, currentBench)
          handVisible = handControl.visible
          handPosition = Offset(handControl.x, handControl.y)
          handTilt = handControl.tilt
          handTrail = if (handVisible) (handTrail + handPosition).takeLast(HAND_TRAIL_POINTS) else handTrail.drop(1)
          if (touch.held == LimeTool.TUBE || touch.held == LimeTool.CARD) accessory = handPosition
          if (handControl.prepare) currentPrepare()
          if (handControl.gas) currentGas()
          delay(33)
        }
      } finally {
        handControl.cancel(); handVisible = false; handTilt = 0f; handTrail = emptyList()
        touch = touch.copy(held = LimeTool.NONE)
      }
    }
  }

  LaunchedEffect(breaths, running) { pulse.floatValue = if (running && breaths > 0) 1f else 0f }
  // The see-through hand loops only while it has something to show and the screen is visible.
  LaunchedEffect(ghost?.tool, ghost?.tapOnly, owner) {
    ghostT.floatValue = 0f
    if (ghost != null) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      while (true) { delay(33); ghostT.floatValue = (ghostT.floatValue + 0.033f / 2.8f) % 1f }
    }
  }
  LaunchedEffect(bench.fill == 0f) {
    if (bench.fill == 0f) { touch = LimeTouchState(); settled.floatValue = 0f }
  }
  LaunchedEffect(pouring) {
    if (pouring) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      try {
        while (true) { currentPour(0.012f); delay(33) }
      } finally {
        if (!owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) touch = touch.copy(held = LimeTool.NONE)
      }
    }
  }
  val needsTarget = interactive && (bench.step == LimeBenchStep.TUBE || bench.step == LimeBenchStep.CARD)
  LaunchedEffect(breaths, running, touch.held, milk > 0f, pouring, needsTarget) {
    owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      while (needsTarget || pulse.floatValue > 0f || touch.held != LimeTool.NONE || pouring || (milk > 0f && settled.floatValue < 0.8f)) {
        delay(33)
        time.floatValue = (time.floatValue + 0.033f) % 100f
        pulse.floatValue = (pulse.floatValue - 0.04f).coerceAtLeast(0f)
        settled.floatValue = if (touch.held == LimeTool.STIR || pulse.floatValue > 0f) 0f else (settled.floatValue + 0.002f).coerceAtMost(0.8f)
      }
    }
  }
  // A finite apparatus demonstration, not fabricated recorded experiment results.
  LaunchedEffect(demo) {
    if (!demo) return@LaunchedEffect
    owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
      try {
        withTimeoutOrNull(6_000) {
        touch = touch.copy(held = LimeTool.FLASK)
        val start = touch
        repeat(9) { frame ->
          val p = (frame + 1) / 9f
          touch = touch.copy(flaskX = start.flaskX + (start.pourTargetX - start.flaskX) * p, flaskY = start.flaskY + (start.pourTargetY - start.flaskY) * p)
          delay(33)
        }
        while (currentBench.step == LimeBenchStep.POUR) delay(33)
        touch = touch.copy(held = LimeTool.NONE)
        delay(250)
        if (currentBench.step == LimeBenchStep.TUBE) currentPrepare()
        delay(250)
        if (currentBench.step == LimeBenchStep.CARD) currentPrepare()
        }
      } finally { touch = LimeTouchState(); demo = false }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      Text(stringResource(R.string.lime_touch_lab), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = VlColors.SkyDeep)
      if (hands != null) TextButton(onClick = { handsOn = !handsOn; demo = false }) {
        Text(stringResource(if (handsOn) R.string.lime_use_touch else R.string.lime_use_hands))
      }
      TextButton(enabled = interactive && !running, onClick = { demo = !demo }) {
        Text(stringResource(if (demo) R.string.lime_stop_demo else R.string.lime_show_demo))
      }
    }
    if (handsOn) Text(stringResource(when {
      !cameraOn -> R.string.lime_hand_camera_needed
      handStatus == HandsStatus.UNAVAILABLE -> R.string.lime_hand_unavailable
      handStatus == HandsStatus.PAUSED_HOT -> R.string.lime_hand_hot
      handStatus == HandsStatus.LOADING -> R.string.lime_hand_loading
      handStatus == HandsStatus.TRACKING -> R.string.lime_hand_tracking
      else -> R.string.lime_hand_searching
    }), style = MaterialTheme.typography.bodySmall, color = VlColors.SkyDeep)
    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp)).background(Color(0xFFEAF3F5))) {
      if (cameraOn) {
        HandCameraPreview(hands, Modifier.fillMaxSize(), trackingEnabled = handActive, onFailure = onCameraFailure)
      }
      Canvas(Modifier.fillMaxSize().semantics { contentDescription = description }
        .pointerInput(interactive, demo, handActive) {
          if (!interactive || demo) return@pointerInput
          // Claim touches on apparatus immediately so the enclosing page cannot steal a drag.
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val x = down.position.x / size.width
            val y = down.position.y / size.height
            val tool = touch.hit(x, y, currentBench)
            val gasTap = x in 0.05f..0.24f && y in 0.87f..0.99f
            if (tool == LimeTool.NONE && !gasTap) return@awaitEachGesture
            down.consume()
            touchActive = true
            handControl.cancel()
            touch = touch.copy(held = tool)
            accessory = Offset(x, y)
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            var distance = 0f
            var released = false
            try {
              while (true) {
                val event = awaitPointerEvent()
                val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                val drag = pointer.position - pointer.previousPosition
                distance += drag.getDistance()
                accessory = Offset(pointer.position.x / size.width, pointer.position.y / size.height)
                touch = touch.move(drag.x / size.width, drag.y / size.height)
                pointer.consume()
                if (touch.snapsInto(tool, accessory.x, accessory.y, currentBench)) {
                  currentPrepare()
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  break
                }
                if (!pointer.pressed) { released = true; break }
              }
              if (released) {
                if (gasTap && distance < viewConfiguration.touchSlop && currentRunning) currentGas()
                if (touch.snapsInto(tool, accessory.x, accessory.y, currentBench) || ((tool == LimeTool.TUBE || tool == LimeTool.CARD) && touch.acceptsDrop(accessory.x, accessory.y) &&
                    currentBench.step == (if (tool == LimeTool.TUBE) LimeBenchStep.TUBE else LimeBenchStep.CARD))) currentPrepare()
              }
            } finally {
              handControl.cancel()
              touch = touch.copy(held = LimeTool.NONE)
              touchActive = false
            }
          }
        }) {
        with(art) {
          drawBench(touch, currentBench, fill.value, milk, settled.floatValue, pulse.floatValue, time.floatValue, tilt.value, pouring, accessory)
        }
        if (ghost != null) drawGhostHand(ghost, ghostT.floatValue)
        if (handActive && handTrail.size > 1) {
          // Fading trail: older segments are fainter and thinner; green while a tool is held.
          val base = if (touch.held != LimeTool.NONE) VlColors.GrassDeep else VlColors.SkyDeep
          for (i in 1 until handTrail.size) {
            val f = i / handTrail.size.toFloat()
            drawLine(
              base.copy(alpha = 0.65f * f),
              Offset(handTrail[i - 1].x * size.width, handTrail[i - 1].y * size.height),
              Offset(handTrail[i].x * size.width, handTrail[i].y * size.height),
              strokeWidth = (2f + 6f * f).dp.toPx(),
              cap = StrokeCap.Round,
            )
          }
        }
        if (handActive && handVisible) {
          val p = Offset(handPosition.x * size.width, handPosition.y * size.height)
          drawCircle(Color.White.copy(alpha = 0.7f), 18.dp.toPx(), p)
          drawCircle(if (touch.held != LimeTool.NONE) VlColors.GrassDeep else VlColors.SkyDeep, 18.dp.toPx(), p, style = Stroke(3.dp.toPx()))
          drawCircle(VlColors.SkyDeep, 3.dp.toPx(), p)
        }
      }
      // One short line per step; the ghost hand does the explaining.
      Text(stringResource(when {
        demo -> R.string.lime_demo_playing
        pouring -> R.string.lime_pouring_live
        touch.held == LimeTool.STIR -> R.string.lime_stirring
        touch.held != LimeTool.NONE -> R.string.lime_ghost_carry
        bench.step == LimeBenchStep.POUR -> R.string.lime_ghost_pour
        bench.step == LimeBenchStep.TUBE -> R.string.lime_ghost_tube
        bench.step == LimeBenchStep.CARD -> R.string.lime_ghost_card
        running || bench.step == LimeBenchStep.READY -> R.string.lime_ghost_gas
        else -> R.string.lime_bench_hint
      }), Modifier.align(Alignment.TopCenter).padding(10.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.92f)).padding(horizontal = 14.dp, vertical = 8.dp), style = MaterialTheme.typography.titleSmall, color = VlColors.Ink)
      Text(stringResource(R.string.lime_co2_button), Modifier.align(Alignment.BottomStart).padding(start = 20.dp, bottom = 14.dp), style = MaterialTheme.typography.labelLarge, color = VlColors.SkyDeep)
      Text(stringResource(R.string.lime_flask_label), Modifier.align(Alignment.BottomEnd).padding(14.dp), style = MaterialTheme.typography.labelSmall, color = VlColors.Ink)
    }
  }
}
