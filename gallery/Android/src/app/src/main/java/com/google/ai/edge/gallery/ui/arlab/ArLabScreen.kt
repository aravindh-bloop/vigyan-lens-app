package com.google.ai.edge.gallery.ui.arlab

import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.ai.edge.gallery.R
import `in`.synacle.vigyanlens.platform.ar.api.ArCheckIssue
import `in`.synacle.vigyanlens.platform.ar.api.ArServiceStatus
import `in`.synacle.vigyanlens.platform.ar.api.ArSupport

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ArLabScreen(
  onBack: () -> Unit,
  onStart: () -> Unit,
  viewModel: ArLabViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val capability = state.capability
  val support = when (capability?.support) {
    ArSupport.SUPPORTED -> R.string.ar_lab_supported
    ArSupport.UNSUPPORTED -> R.string.ar_lab_unsupported
    ArSupport.UNKNOWN -> R.string.ar_lab_unknown
    null -> R.string.ar_lab_checking
  }
  val service = when (capability?.service) {
    ArServiceStatus.INSTALLED -> R.string.ar_lab_installed
    ArServiceStatus.INSTALL_REQUIRED -> R.string.ar_lab_install_required
    ArServiceStatus.UPDATE_REQUIRED -> R.string.ar_lab_update_required
    ArServiceStatus.UNKNOWN, null -> R.string.ar_lab_unknown
  }
  val mode = when {
    state.checking -> R.string.ar_lab_checking
    capability?.arReady == true -> R.string.ar_lab_ar_ready
    capability?.support == ArSupport.UNSUPPORTED -> R.string.ar_lab_overlay_planned
    else -> R.string.ar_lab_modes_unavailable
  }
  val issue = when (capability?.issue) {
    ArCheckIssue.CHECKING -> R.string.ar_lab_checking
    ArCheckIssue.TIMED_OUT -> R.string.ar_lab_timeout
    ArCheckIssue.CHECK_FAILED -> R.string.ar_lab_failed
    null -> null
  }

  Scaffold(topBar = {
    TopAppBar(
      title = { Text(stringResource(R.string.ar_lab_title)) },
      navigationIcon = {
        TextButton(onClick = onBack) { Text(stringResource(R.string.ar_lab_back)) }
      },
    )
  }) { padding ->
    Column(
      Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(stringResource(R.string.ar_lab_device, Build.MODEL))
      Text(stringResource(R.string.ar_lab_android, Build.VERSION.RELEASE, Build.VERSION.SDK_INT))
      Text(stringResource(R.string.ar_lab_support, stringResource(support)))
      Text(stringResource(R.string.ar_lab_service, stringResource(service)))
      Text(stringResource(R.string.ar_lab_mode, stringResource(mode)))
      if (issue != null) Text(stringResource(issue))
      Button(onClick = onStart) { Text(stringResource(R.string.ar_lab_start_session)) }
      TextButton(onClick = { viewModel.onEvent(ArLabEvent.Retry) }, enabled = !state.checking) {
        Text(stringResource(R.string.ar_lab_retry))
      }
    }
  }
}
