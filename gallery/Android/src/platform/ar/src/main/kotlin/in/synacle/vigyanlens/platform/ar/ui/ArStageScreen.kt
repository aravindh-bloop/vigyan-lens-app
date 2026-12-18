package `in`.synacle.vigyanlens.platform.ar.ui

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.ar.core.ArCoreApk
import `in`.synacle.vigyanlens.platform.ar.R
import `in`.synacle.vigyanlens.platform.ar.api.*
import `in`.synacle.vigyanlens.platform.ar.impl.ArRenderHost
import `in`.synacle.vigyanlens.platform.ar.impl.StageController
import `in`.synacle.vigyanlens.platform.ar.impl.ObjectController

/** Composes a reusable camera stage. Its caller owns navigation and the debug toggle policy. */
@Composable
fun ArStageScreen(
  onClose: () -> Unit,
  allowDebugOverlay: Boolean = false,
  frameConsumer: `in`.synacle.vigyanlens.core.common.api.CameraFrameConsumer? = null,
  interaction: HandInteraction? = null,
  developmentOverlay: @Composable () -> Unit = {},
) {
  val context = LocalContext.current
  val activity = context.findActivity()
  val lifecycle = LocalLifecycleOwner.current.lifecycle
  val stage = remember { StageController() }
  var controlsExpanded by remember { mutableStateOf(false) }
  val lab = remember { `in`.synacle.vigyanlens.platform.ar.impl.LabScene() }
  val selectedVessel by lab.selected.collectAsStateWithLifecycle()
  SideEffect { lab.allowHoverSelection=!controlsExpanded }
  val objects = lab.controllers[selectedVessel]
  val simulation by lab.simulation.state.collectAsStateWithLifecycle()
  val sceneState by objects.objects.collectAsStateWithLifecycle()
  val manager = remember(context.applicationContext) { ArPlatform.capabilityManager(context) }
  var resumed by remember(lifecycle) { mutableStateOf(lifecycle.currentState == Lifecycle.State.RESUMED) }
  var requestedPermission by rememberSaveable { mutableStateOf(false) }
  var requestInProgress by remember { mutableStateOf(false) }
  var forceOverlay by rememberSaveable { mutableStateOf(false) }
  var installPending by rememberSaveable { mutableStateOf(false) }
  var installRequested by remember { mutableStateOf(false) }
  var offerInstall by remember { mutableStateOf(false) }
  var attempt by remember { mutableIntStateOf(0) }
  val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
    requestInProgress = false
    attempt++
  }

  DisposableEffect(lifecycle) {
    val observer = LifecycleEventObserver { _, _ ->
      resumed = lifecycle.currentState == Lifecycle.State.RESUMED
      stage.setResumed(resumed)
    }
    lifecycle.addObserver(observer)
    stage.setResumed(resumed)
    onDispose {
      lifecycle.removeObserver(observer)
      stage.setResumed(false)
    }
  }

  LaunchedEffect(resumed, attempt, forceOverlay, requestInProgress) {
    if (!resumed || requestInProgress) return@LaunchedEffect
    offerInstall = false
    stage.waiting(ArPhase.CHECKING)
    var capability = if (forceOverlay) ArCapability(ArSupport.UNKNOWN) else manager.check()
    val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
      PackageManager.PERMISSION_GRANTED
    if (!allowed && !requestedPermission) {
      requestedPermission = true
      stage.waiting(ArPhase.PERMISSION)
      requestInProgress = true
      permission.launch(Manifest.permission.CAMERA)
      return@LaunchedEffect
    }

    val gles3 = (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager)
      .deviceConfigurationInfo.reqGlEsVersion >= 0x00030000
    val canUseAr = allowed && !forceOverlay && gles3 && activity != null
    if (canUseAr && (capability.arReady || (capability.support == ArSupport.SUPPORTED &&
        (installRequested || installPending)))) {
      val userInitiated = installRequested || !installPending
      installRequested = false
      try {
        if (ArCoreApk.getInstance().requestInstall(checkNotNull(activity), userInitiated) ==
          ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
          installPending = true
          stage.waiting(ArPhase.INITIALIZING)
          return@LaunchedEffect
        }
        installPending = false
        capability = ArCapability(ArSupport.SUPPORTED, ArServiceStatus.INSTALLED)
      } catch (error: Exception) {
        installPending = false
        Log.w("VigyanArStage", "AR service or profile unavailable", error)
        // Preserve known install/update status so the explicit retry remains available.
        if (capability.arReady) capability = ArCapability(ArSupport.UNKNOWN)
      }
    }
    offerInstall = canUseAr && (capability.service == ArServiceStatus.INSTALL_REQUIRED ||
      capability.service == ArServiceStatus.UPDATE_REQUIRED)
    stage.start(capability, allowed, forceOverlay, gles3 && activity != null)
  }

  val state by stage.state.collectAsStateWithLifecycle()
  val revision = state.revision
  Box(Modifier.fillMaxSize().background(Color(0xFF142025))) {
    AndroidView(
      factory = { ArRenderHost(it, stage, lifecycle, lab, frameConsumer, interaction) },
      modifier = Modifier.fillMaxSize(),
      onRelease = { it.dispose() },
      update = { it.render(state, revision) },
    )
    developmentOverlay()
    if (state.mode == ArMode.OVERLAY) {
      Canvas(Modifier.fillMaxSize().padding(48.dp)) {
        val width = size.width * .7f
        val height = width * .65f
        val x = (size.width - width) / 2f
        val y = (size.height - height) / 2f
        val tint = Color(0xFF7DE8D4).copy(alpha = .75f)
        for (i in 0..4) {
          val dx = x + width * i / 4f
          val dy = y + height * i / 4f
          drawLine(tint, Offset(dx, y), Offset(dx, y + height), 1.dp.toPx())
          drawLine(tint, Offset(x, dy), Offset(x + width, dy), 1.dp.toPx())
        }
      }
    }
    Row(
      Modifier.align(Alignment.TopCenter).fillMaxWidth().statusBarsPadding().padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FilledTonalButton(onClick = onClose) { Text(stringResource(R.string.ar_stage_close)) }
      if (allowDebugOverlay) {
        FilledTonalButton(onClick = { forceOverlay = !forceOverlay }) {
          Text(stringResource(if (forceOverlay) R.string.ar_stage_try_ar else R.string.ar_stage_force_overlay))
        }
      }
    }

    Surface(
      Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(12.dp),
      color = MaterialTheme.colorScheme.surface.copy(alpha = .93f),
      shape = MaterialTheme.shapes.medium,
    ) {
      Column(Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(onClick = { controlsExpanded=!controlsExpanded }) {
            Text(stringResource(if(controlsExpanded) R.string.ar_hide_controls else R.string.ar_show_controls))
          }
          if(!controlsExpanded && (sceneState.objectState==null || sceneState.status==PlacementStatus.PLACING)) {
            TextButton(onClick = { objects.dispatch(ObjectAction.Place) }) { Text(stringResource(R.string.ar_object_place)) }
          }
        }
        if(!controlsExpanded) {
          Text(stringResource(if(sceneState.objectState==null) state.statusText() else R.string.ar_object_placed), maxLines=2)
        }
        if(controlsExpanded) {
        val selectedName=stringResource(when(selectedVessel) { 0 -> R.string.lab_beaker;1 -> R.string.lab_test_tube;2 -> R.string.lab_flask;else -> R.string.lab_gas_tube })
        val selectedLiquid=simulation.vessels[selectedVessel.toString()]?.liquid
        val canFill=selectedVessel<3 && sceneState.objectState!=null && sceneState.status==PlacementStatus.PLACED
        Text(stringResource(R.string.lab_target,selectedName),style=MaterialTheme.typography.titleSmall)
        if(!canFill) Text(stringResource(if(selectedVessel==3) R.string.lab_accessory else R.string.lab_place_first))
        selectedLiquid?.let { v -> Text(stringResource(R.string.lab_readings,v.volumeMl.toFloat(),v.turbidity.toFloat(),simulation.spilled.volumeMl.toFloat())) }
        Row {
          lab.controllers.forEachIndexed { i, _ ->
            TextButton(onClick={ interaction?.cancel();lab.select(i) }) { Text(stringResource(when(i) { 0 -> R.string.lab_beaker;1 -> R.string.lab_test_tube;2 -> R.string.lab_flask;else -> R.string.lab_gas_tube })) }
          }
        }
        Row {
          TextButton(enabled=canFill,onClick={ lab.sync(); lab.simulation.dispatch(`in`.synacle.vigyanlens.domain.laboratory.api.LabCommand.Fill(selectedVessel.toString(),10.0)) }) { Text(stringResource(R.string.lab_fill)) }
          TextButton(enabled=canFill && (selectedLiquid?.volumeMl ?: 0.0)>0,onClick={ lab.sync(); lab.simulation.dispatch(`in`.synacle.vigyanlens.domain.laboratory.api.LabCommand.Gas(selectedVessel.toString(),.05)) }) { Text(stringResource(R.string.lab_gas)) }
          TextButton(onClick={ objects.toggleTilt() }) { Text(stringResource(R.string.lab_tilt)) }
        }
        Row {
          TextButton(onClick={objects.elevate(.1f)}) { Text(stringResource(R.string.lab_raise)) }
          TextButton(onClick={objects.elevate(-.1f)}) { Text(stringResource(R.string.lab_lower)) }
        }
        Text(stringResource(R.string.lab_simulated))
        if(canFill && (selectedLiquid?.volumeMl ?: 0.0)==0.0) Text(stringResource(R.string.lab_fill_first))
        TextButton(onClick={interaction?.cancel();lab.reset()}) { Text(stringResource(R.string.lab_reset)) }
        Text(
          stringResource(when (state.mode) {
            ArMode.ARCORE -> R.string.ar_stage_native
            ArMode.OVERLAY -> R.string.ar_stage_overlay
            null -> R.string.ar_stage_title
          }),
          style = MaterialTheme.typography.titleMedium,
        )
        Text(stringResource(state.statusText()))
        Text(stringResource(when (sceneState.status) {
          PlacementStatus.LOADING -> R.string.ar_object_loading
          PlacementStatus.LOAD_FAILED -> R.string.ar_object_load_failed
          PlacementStatus.PLACING -> R.string.ar_object_tap
          PlacementStatus.INVALID_SURFACE -> R.string.ar_object_invalid
          PlacementStatus.FAILED -> R.string.ar_object_failed
          else -> R.string.ar_object_placed
        }))
        sceneState.objectState?.let { obj ->
          Text(stringResource(if (obj.selected) R.string.ar_object_selected else R.string.ar_object_select),
            color = if (obj.selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          TextButton(onClick = { objects.dispatch(ObjectAction.Place) }) { Text(stringResource(R.string.ar_object_place)) }
          if (sceneState.objectState != null) {
            TextButton(onClick = { objects.dispatch(ObjectAction.Reposition) }) { Text(stringResource(R.string.ar_object_move)) }
            TextButton(onClick = { objects.dispatch(ObjectAction.Rotate(30f)) }) { Text(stringResource(R.string.ar_object_rotate)) }
            TextButton(onClick = { objects.dispatch(ObjectAction.Remove) }) { Text(stringResource(R.string.ar_object_remove)) }
          }
        }
        if (sceneState.objectState != null) {
          TextButton(onClick = { objects.dispatch(ObjectAction.Reset) }) { Text(stringResource(R.string.ar_object_reset)) }
        }
        state.guidance?.let {
          Text(stringResource(when (it) {
            ArGuidance.MOVE_SLOWLY -> R.string.ar_stage_motion
            ArGuidance.MORE_LIGHT -> R.string.ar_stage_light
            ArGuidance.TEXTURED_SURFACE -> R.string.ar_stage_texture
            ArGuidance.CAMERA_UNAVAILABLE -> R.string.ar_stage_camera_busy
          }))
        }
        if (state.mode == ArMode.ARCORE) {
          Text(stringResource(R.string.ar_stage_planes, state.planes))
          Text(stringResource(when (state.depthSupported) {
            true -> R.string.ar_stage_depth_supported
            false -> R.string.ar_stage_depth_unsupported
            null -> R.string.ar_stage_depth_pending
          }))
          TextButton(onClick = stage::rescan) { Text(stringResource(R.string.ar_stage_rescan)) }
        }
        if (state.mode == ArMode.OVERLAY) {
          Text(stringResource(R.string.ar_stage_screen_space))
          if (state.preview == PreviewStatus.UNAVAILABLE || state.preview == PreviewStatus.STARTING) {
            Text(stringResource(if (state.preview == PreviewStatus.UNAVAILABLE) R.string.ar_stage_preview_error else R.string.ar_stage_preview_start))
          }
          if (state.fallback == ArFallback.CAMERA_DENIED) {
            TextButton(onClick = {
              context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            }) { Text(stringResource(R.string.ar_stage_settings)) }
          } else if (offerInstall) {
            TextButton(onClick = { installRequested = true; attempt++ }) {
              Text(stringResource(R.string.ar_stage_install))
            }
          } else {
            TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.ar_stage_retry)) }
          }
        }
        }
      }
    }
  }
}

private fun ArSessionState.statusText(): Int = when (phase) {
  ArPhase.CHECKING -> R.string.ar_stage_checking
  ArPhase.PERMISSION -> R.string.ar_stage_permission
  ArPhase.INITIALIZING -> R.string.ar_stage_initializing
  ArPhase.SEARCHING -> R.string.ar_stage_searching
  ArPhase.SURFACE_DETECTED -> R.string.ar_stage_detected
  ArPhase.TRACKING_LOST -> R.string.ar_stage_lost
  ArPhase.UNSUPPORTED -> R.string.ar_stage_unsupported
  ArPhase.SESSION_ERROR -> R.string.ar_stage_error
  ArPhase.PAUSED -> R.string.ar_stage_paused
  ArPhase.OVERLAY -> when (fallback) {
    ArFallback.CAMERA_DENIED -> R.string.ar_stage_denied
    ArFallback.SERVICE_REQUIRED -> R.string.ar_stage_service
    else -> R.string.ar_stage_overlay_active
  }
}

private tailrec fun Context.findActivity(): ComponentActivity? = when (this) {
  is ComponentActivity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}
