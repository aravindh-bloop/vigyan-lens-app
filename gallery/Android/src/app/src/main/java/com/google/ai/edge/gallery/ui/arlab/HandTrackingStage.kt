package com.google.ai.edge.gallery.ui.arlab

import android.os.SystemClock
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.delay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.ai.edge.gallery.R
import `in`.synacle.vigyanlens.ai.vision.api.*
import `in`.synacle.vigyanlens.platform.ar.ui.ArStageScreen
import `in`.synacle.vigyanlens.platform.ar.api.*

/** Composition-root wiring: the AR platform never depends on the vision implementation. */
@Composable
internal fun HandTrackingStage(onClose: () -> Unit) {
  val context = LocalContext.current
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val tracker = remember { VisionPlatform.handTracker(context) }
  val state by tracker.state.collectAsStateWithLifecycle()
  val gestures = remember { GestureRecognizer() }
  val interaction = remember { HandInteraction() }
  val interactionState by interaction.state.collectAsStateWithLifecycle()
  var details by remember { mutableStateOf(false) }
  var interact by remember { mutableStateOf(false) }
  var rotate by remember { mutableStateOf(false) }
  var enabled by remember { mutableStateOf(false) }
  var visualize by remember { mutableStateOf(true) }
  var gpu by remember { mutableStateOf(true) }
  var twoHands by remember { mutableStateOf(false) }
  var resumed by remember { mutableStateOf(lifecycle.currentState == Lifecycle.State.RESUMED) }
  val held = enabled && interact && resumed && interactionState.objectId != null &&
    interactionState.phase in listOf(InteractionPhase.GRABBED, InteractionPhase.MANIPULATING)
  val haptic = LocalHapticFeedback.current
  var released by remember { mutableStateOf(false) }
  val gripRadius by animateFloatAsState(if(held) 24f else 12f, tween(180), label="grip confirmation")
  LaunchedEffect(held) {
    if(held) { released=false; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
  }
  LaunchedEffect(interactionState.phase, enabled, interact, resumed) {
    released=false
    if(enabled && interact && resumed && interactionState.phase==InteractionPhase.RELEASED) {
      released=true; delay(1000); released=false
    }
  }
  var renderingHz by remember { mutableFloatStateOf(0f) }
  DisposableEffect(lifecycle) {
    val observer = LifecycleEventObserver { _, _ -> resumed = lifecycle.currentState == Lifecycle.State.RESUMED }
    lifecycle.addObserver(observer)
    onDispose { lifecycle.removeObserver(observer); tracker.close() }
  }
  LaunchedEffect(enabled, resumed, gpu, twoHands) {
    if (enabled && resumed) tracker.start(HandTrackingConfig(maxHands = if (twoHands) 2 else 1,
      delegate = if (gpu) HandDelegate.GPU else HandDelegate.CPU)) else tracker.stop()
  }
  LaunchedEffect(state, interact, enabled, resumed, rotate) {
    interaction.mode=if(rotate) InteractionMode.ROTATE else InteractionMode.MOVE
    if(!interact || !enabled || !resumed) { gestures.reset(); interaction.cancel() }
    else gestures.process(state)?.let { sample ->
      interaction.submit(ManipulationCommand(sample.timestampMs, when(sample.phase) {
        GesturePhase.OPEN -> PinchPhase.OPEN
        GesturePhase.PINCH_START -> PinchPhase.START
        GesturePhase.PINCH_HOLD -> PinchPhase.HOLD
        GesturePhase.PINCH_RELEASE -> PinchPhase.RELEASE
        GesturePhase.CANCELLED -> PinchPhase.CANCEL
      },sample.x,sample.y,sample.roll,sample.tilt))
    }
  }
  // This measures Compose/Choreographer callback cadence, NOT Filament rendering FPS.
  LaunchedEffect(resumed) {
    if (resumed) {
      var count = 0; var last = SystemClock.uptimeMillis()
      while (true) {
        withFrameNanos { }
        count++
        val now = SystemClock.uptimeMillis()
        if (now - last >= 1000) { renderingHz = count * 1000f / (now - last); count = 0; last = now }
      }
    }
  }
  ArStageScreen(onClose = onClose, allowDebugOverlay = true, frameConsumer = tracker.frames, interaction = interaction,
    developmentOverlay = {
      if (visualize && enabled) Canvas(Modifier.fillMaxSize()) {
        for (hand in state.hands) {
          val points = hand.smoothed
          for (edge in HAND_EDGES) {
            val a = points[edge.first]; val b = points[edge.second]
            drawLine(Color.Green, Offset(a.x * size.width, a.y * size.height),
              Offset(b.x * size.width, b.y * size.height), 2.dp.toPx())
          }
          for (p in points) drawCircle(Color.Yellow, 3.dp.toPx(), Offset(p.x * size.width, p.y * size.height))
        }
      }
      if(enabled && interact && !held) Canvas(Modifier.fillMaxSize()) {
        state.hands.singleOrNull()?.smoothed?.takeIf { it.size==21 }?.let { p ->
          val center=Offset((p[4].x+p[8].x)*.5f*size.width,(p[4].y+p[8].y)*.5f*size.height)
          drawCircle(Color.White,7.dp.toPx(),center,style=Stroke(2.dp.toPx()))
        }
      }
      if(held) Canvas(Modifier.fillMaxSize()) {
        state.hands.singleOrNull()?.smoothed?.takeIf { it.size==21 }?.let { p ->
          val center=Offset((p[4].x+p[8].x)*.5f*size.width,(p[4].y+p[8].y)*.5f*size.height)
          drawCircle(Color(0xFFFFCF4A),gripRadius.dp.toPx(),center,style=Stroke(3.dp.toPx()))
        }
      }
      Surface(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 66.dp, start = 12.dp, end = 12.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = .9f)) {
        Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()).padding(6.dp)) {
          Row {
            TextButton(onClick = { enabled=!enabled }) { Text(stringResource(R.string.hands_compact, if(enabled) "ON" else "OFF")) }
            TextButton(onClick = { details=!details }) { Text(stringResource(if(details) R.string.hands_hide_details else R.string.hands_show_details)) }
          }
          if(held || released) {
            Text(stringResource(if(released) R.string.hands_grip_released else if(rotate)
              R.string.hands_grip_rotate else R.string.hands_grip_move),
              color=MaterialTheme.colorScheme.primary, style=MaterialTheme.typography.labelLarge)
          }
          if (!details) {
            Row {
              TextButton(onClick = { interact=!interact }) { Text(stringResource(R.string.hands_gestures_compact, if(interact) "ON" else "OFF")) }
              TextButton(onClick = { interaction.cancel(); gestures.reset(); rotate=!rotate }) {
                Text(stringResource(if(rotate) R.string.hands_rotate_mode else R.string.hands_move_mode))
              }
            }
            if(enabled && state.error?.contains("THERMAL_PAUSED")==true) Text(stringResource(R.string.hands_cooling))
          }
          if (details) {
          Row {
            TextButton(onClick = { enabled = !enabled }) {
              Text(stringResource(if (enabled) R.string.hands_disable else R.string.hands_enable))
            }
            TextButton(onClick = { visualize = !visualize }) { Text(stringResource(R.string.hands_skeleton, visualize)) }
          }
          Row {
            TextButton(onClick = { interact=!interact }) { Text(stringResource(R.string.hands_interaction, interact)) }
            TextButton(onClick = { interaction.cancel(); gestures.reset(); rotate=!rotate }) {
              Text(stringResource(if(rotate) R.string.hands_rotate_mode else R.string.hands_move_mode))
            }
          }
          if(interact) {
            Text(stringResource(R.string.hands_interaction_state, interactionState.gesture.name,
              interactionState.phase.name, interactionState.objectId ?: "-"))
            if(interactionState.phase==InteractionPhase.CANCELLED) Text(stringResource(R.string.hands_interaction_lost))
          }
          if (enabled) {
            Row {
              TextButton(onClick = { gpu = !gpu }) { Text(stringResource(R.string.hands_delegate_option, if (gpu) "GPU" else "CPU")) }
              TextButton(onClick = { twoHands = !twoHands }) { Text(stringResource(R.string.hands_maximum, if (twoHands) 2 else 1)) }
            }
            Text(stringResource(R.string.hands_status, state.status.name, state.hands.size,
              state.hands.joinToString { "${it.handedness} ${"%.2f".format(it.handednessConfidence)}" }))
            Text(stringResource(R.string.hands_metrics, state.delegate?.name ?: "—", state.inferenceMs,
              state.conversionMs, state.effectiveHz, state.skippedFrames))
            Text(stringResource(R.string.hands_vsync, renderingHz))
            state.error?.let { Text(stringResource(R.string.hands_error, it)) }
          }
        }
        }
      }
    })
}

private val HAND_EDGES = listOf(0 to 1, 1 to 2, 2 to 3, 3 to 4, 0 to 5, 5 to 6, 6 to 7, 7 to 8,
  5 to 9, 9 to 10, 10 to 11, 11 to 12, 9 to 13, 13 to 14, 14 to 15, 15 to 16,
  13 to 17, 0 to 17, 17 to 18, 18 to 19, 19 to 20)