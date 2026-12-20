package `in`.synacle.vigyanlens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.synacle.vigyanlens.R
import `in`.synacle.vigyanlens.ai.llm.api.ModelInstallState

private val Ink = Color(0xFF1E2A3A)
private val Green = Color(0xFF58CC02)

/** "Offline AI tutor": download, resume, cancel or remove the on-device model. Student-visible text is in strings.xml. */
@Composable
fun AiTutorScreen(onClose: () -> Unit, vm: AiTutorViewModel = hiltViewModel()) {
  val s by vm.ui.collectAsStateWithLifecycle()
  Column(Modifier.fillMaxSize().background(Color(0xFFFFF8E7)).safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
    Pill(stringResource(R.string.ai_back), false, onClose)
    Text(stringResource(R.string.ai_title), fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
    Text(stringResource(R.string.ai_intro), fontSize = 15.sp, color = Ink)
    Card {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
          Text(stringResource(R.string.ai_online_title), fontWeight = FontWeight.ExtraBold, color = Ink)
          Text(stringResource(if (s.preferOnline) R.string.ai_online_on else R.string.ai_online_off), fontSize = 13.sp, color = Ink)
        }
        Switch(s.preferOnline, { vm.setPreferOnline(it) })
      }
    }
    if (!s.supported) {
      Text(stringResource(R.string.ai_unsupported), fontSize = 15.sp, color = Ink, fontWeight = FontWeight.SemiBold)
      return@Column
    }
    Card {
      Text(s.modelName, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Ink)
      Text(stringResource(R.string.ai_size, s.sizeText), fontSize = 14.sp, color = Ink)
      when (s.state) {
        ModelInstallState.READY -> {
          Text(stringResource(if (s.sideloaded) R.string.ai_ready_sideloaded else R.string.ai_ready), fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF2E7D00))
          Pill(stringResource(R.string.ai_remove), false) { vm.delete() }
        }
        ModelInstallState.DOWNLOADING, ModelInstallState.QUEUED, ModelInstallState.VERIFYING -> {
          Text(
            when (s.state) {
              ModelInstallState.QUEUED -> stringResource(R.string.ai_waiting_wifi)
              ModelInstallState.VERIFYING -> stringResource(R.string.ai_verifying)
              else -> stringResource(R.string.ai_downloading, s.percent)
            },
            fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink,
          )
          LinearProgressIndicator(progress = { s.percent / 100f }, modifier = Modifier.fillMaxWidth(), color = Green)
          Text(listOf(s.receivedText, s.speedText).filter { it.isNotEmpty() }.joinToString("  ·  "), fontSize = 13.sp, color = Ink)
          Pill(stringResource(R.string.ai_cancel), false) { vm.cancel() }
        }
        else -> {
          Text(stringResource(if (s.state == ModelInstallState.PAUSED) R.string.ai_paused else R.string.ai_not_downloaded), fontSize = 15.sp, color = Ink)
          Pill(stringResource(if (s.state == ModelInstallState.PAUSED) R.string.ai_resume else R.string.ai_download, s.sizeText), true) { vm.download() }
        }
      }
      s.message?.let { Text(it, fontSize = 14.sp, color = Color(0xFFB3261E), fontWeight = FontWeight.SemiBold) }
    }
    Card {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
          Text(stringResource(R.string.ai_mobile_title), fontWeight = FontWeight.ExtraBold, color = Ink)
          Text(stringResource(R.string.ai_mobile_body), fontSize = 13.sp, color = Ink)
        }
        Switch(s.allowMobileData, { vm.setAllowMobileData(it) })
      }
    }
    Text(stringResource(R.string.ai_privacy), fontSize = 13.sp, color = Ink.copy(alpha = 0.75f))
  }
}

@Composable
private fun Card(content: @Composable () -> Unit) {
  Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.White).border(3.dp, Ink, RoundedCornerShape(20.dp)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
private fun Pill(text: String, primary: Boolean, onClick: () -> Unit) {
  val shape = RoundedCornerShape(50)
  Box(Modifier.clip(shape).background(if (primary) Green else Color.White).border(3.dp, Ink, shape).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
    Text(text, fontWeight = FontWeight.ExtraBold, color = if (primary) Color.White else Ink, fontSize = 15.sp)
  }
}
