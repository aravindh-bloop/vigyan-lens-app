package `in`.synacle.vigyanlens.feature.lab.impl

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import `in`.synacle.vigyanlens.feature.lab.R
import `in`.synacle.vigyanlens.domain.experiments.api.JourneyController

/** Use the existing per-experiment reset contract, with all active inputs stopped first. */
internal fun resetJourneySession(journey: JourneyController) {
  journey.stopTrial()
  journey.stopChemistryTrial()
  journey.stopTilt()
  journey.stopSpeaking()
  journey.startAgain()
}

/** Shared destructive action; no controller mutation happens before confirmation. */
@Composable
internal fun ResetLabSessionButton(
  experimentId: String,
  onReset: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var confirming by rememberSaveable(experimentId) { mutableStateOf(false) }
  TextButton(onClick = { confirming = true }, modifier = modifier) {
    Text(stringResource(R.string.lab_reset_session))
  }
  if (confirming) {
    AlertDialog(
      onDismissRequest = { confirming = false },
      title = { Text(stringResource(R.string.lab_reset_title)) },
      text = { Text(stringResource(R.string.lab_reset_message)) },
      confirmButton = {
        TextButton(onClick = { confirming = false; onReset() }) {
          Text(stringResource(R.string.lab_reset_confirm))
        }
      },
      dismissButton = {
        TextButton(onClick = { confirming = false }) {
          Text(stringResource(R.string.lab_reset_cancel))
        }
      },
    )
  }
}