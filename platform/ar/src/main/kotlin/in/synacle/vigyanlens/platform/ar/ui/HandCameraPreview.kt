package `in`.synacle.vigyanlens.platform.ar.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import `in`.synacle.vigyanlens.platform.ar.api.HandsPort
import `in`.synacle.vigyanlens.platform.ar.api.PreviewStatus
import `in`.synacle.vigyanlens.platform.ar.impl.OverlayPreview

/** One CameraX preview + analysis binding, mapped into this view's own viewport. */
@Composable
fun HandCameraPreview(hands: HandsPort?, modifier: Modifier = Modifier, trackingEnabled: Boolean = true, onFailure: () -> Unit) {
  val context = LocalContext.current
  val owner = LocalLifecycleOwner.current
  val failure by rememberUpdatedState(onFailure)
  val preview = remember(context, owner, hands) {
    OverlayPreview(context, owner, hands?.frames) { if (it == PreviewStatus.UNAVAILABLE) failure() }
  }
  DisposableEffect(preview) {
    preview.start()
    onDispose { preview.close() }
  }
  DisposableEffect(owner, hands, trackingEnabled) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_RESUME -> hands?.setEnabled(trackingEnabled)
        Lifecycle.Event.ON_PAUSE -> { hands?.setEnabled(false); hands?.interaction?.cancel() }
        else -> Unit
      }
    }
    owner.lifecycle.addObserver(observer)
    hands?.setEnabled(trackingEnabled && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    onDispose {
      owner.lifecycle.removeObserver(observer)
      hands?.setEnabled(false)
    }
  }
  AndroidView(factory = { preview.view }, modifier = modifier)
}