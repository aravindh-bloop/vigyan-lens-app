package `in`.synacle.vigyanlens.feature.home.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.core.designsystem.api.VlProgressBar
import `in`.synacle.vigyanlens.core.designsystem.api.VlShapes
import `in`.synacle.vigyanlens.core.designsystem.api.VlShadow
import `in`.synacle.vigyanlens.core.designsystem.api.VlStroke
import `in`.synacle.vigyanlens.core.designsystem.api.vlHardShadow
import `in`.synacle.vigyanlens.feature.home.R
import `in`.synacle.vigyanlens.feature.home.api.HomeChapter
import `in`.synacle.vigyanlens.feature.home.api.HomeSubject

/**
 * The lessons of one subject, in the same chunky paper style as Home but flat (no 3D). Ready labs come
 * first (the Pendulum is the first Physics lesson); chapters without a lab yet are dimmed. No logic
 * beyond layout: tapping a ready chapter calls [onOpenChapter].
 */
@Composable
fun SubjectLessonsScreen(
  subject: HomeSubject,
  onBack: () -> Unit,
  onOpenChapter: (HomeChapter) -> Unit,
  modifier: Modifier = Modifier,
) {
  val accent = subjectColor(subject)
  val chapters = subject.chapters.sortedByDescending { it.ready } // stable: keeps the given order within each group
  Column(
    modifier = modifier.fillMaxSize().background(VlColors.Cream).safeDrawingPadding().padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      SquareIconTile(label = stringResource(R.string.lessons_back), onClick = onBack, size = 48.dp) {
        Text("‹", style = MaterialTheme.typography.headlineLarge, color = VlColors.Ink)
      }
      Column(Modifier.weight(1f)) {
        Text(
          text = stringResource(subject.labelRes),
          style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
          color = VlColors.Ink,
          maxLines = 1,
        )
        Text(text = stringResource(subject.hintRes), style = MaterialTheme.typography.bodyMedium, color = VlColors.Muted, maxLines = 2)
      }
    }
    Box(Modifier.fillMaxWidth().height(9.dp).clip(VlShapes.pill).background(accent).border(2.dp, VlColors.Ink, VlShapes.pill))
    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp, top = 4.dp)) {
      items(chapters, key = { it.title }) { chapter -> LessonCard(chapter, accent) { onOpenChapter(chapter) } }
    }
  }
}

@Composable
private fun LessonCard(chapter: HomeChapter, accent: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
  val shape = RoundedCornerShape(22.dp)
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .alpha(if (chapter.ready) 1f else 0.62f)
      .vlHardShadow(offset = VlShadow.card, radius = 22.dp)
      .clip(shape)
      .background(VlColors.Paper)
      .border(VlStroke.card, VlColors.Ink, shape)
      .clickable(enabled = chapter.ready, role = Role.Button, onClick = onClick)
      .padding(12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    // The book spine
    Box(
      modifier = Modifier
        .size(width = 54.dp, height = 72.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(if (chapter.ready) VlColors.Sun else accent.copy(alpha = 0.5f))
        .border(2.5.dp, VlColors.Ink, RoundedCornerShape(8.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = chapter.title.take(1),
        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
        color = VlColors.Ink,
      )
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(chapter.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.Ink, maxLines = 2)
      Text(
        text = stringResource(if (chapter.ready) R.string.lessons_ready_sub else R.string.lessons_soon_sub),
        style = MaterialTheme.typography.bodyMedium,
        color = VlColors.Muted,
      )
      if (chapter.ready && chapter.progress > 0f) {
        VlProgressBar(progress = chapter.progress, modifier = Modifier.fillMaxWidth(), height = 12.dp)
        Text(
          text = stringResource(R.string.lessons_progress, (chapter.progress * 100).toInt()),
          style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
          color = VlColors.Muted,
        )
      }
    }
    Box(
      modifier = Modifier
        .clip(VlShapes.pill)
        .background(if (chapter.ready) VlColors.Grass else VlColors.Cream)
        .border(2.dp, VlColors.Ink, VlShapes.pill)
        .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
      Text(
        text = stringResource(if (chapter.ready) R.string.lessons_start else R.string.lessons_soon),
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
        color = if (chapter.ready) VlColors.White else VlColors.Ink,
        maxLines = 1,
      )
    }
  }
}
