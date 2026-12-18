package `in`.synacle.vigyanlens.feature.home.impl

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.core.designsystem.api.VlPrimaryButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlProgressBar
import `in`.synacle.vigyanlens.core.designsystem.api.VlShadow
import `in`.synacle.vigyanlens.core.designsystem.api.VlShapes
import `in`.synacle.vigyanlens.core.designsystem.api.VlSpacing
import `in`.synacle.vigyanlens.core.designsystem.api.VlStroke
import `in`.synacle.vigyanlens.core.designsystem.api.vlHardShadow
import `in`.synacle.vigyanlens.feature.home.R
import `in`.synacle.vigyanlens.feature.home.api.HomeChapter
import `in`.synacle.vigyanlens.feature.home.api.HomeSubject

/**
 * The lessons of one subject, in the same chunky paper style as Home but flat (no 3D). Ready labs
 * stand out as hero cards first (the Pendulum is the first Physics lesson); chapters without a lab
 * yet are shown calmly below. No logic beyond layout: tapping a ready chapter calls [onOpenChapter].
 */
@Composable
fun SubjectLessonsScreen(
  subject: HomeSubject,
  onBack: () -> Unit,
  onOpenChapter: (HomeChapter) -> Unit,
  modifier: Modifier = Modifier,
) {
  val accent = subjectColor(subject)
  val readyChapters = remember(subject) { subject.chapters.filter { it.ready } }
  val upcomingChapters = remember(subject) { subject.chapters.filterNot { it.ready } }

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(VlColors.Cream)
      .safeDrawingPadding()
      .padding(horizontal = VlSpacing.screen),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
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
        Text(
          text = stringResource(subject.hintRes),
          style = MaterialTheme.typography.bodyMedium,
          color = VlColors.Muted,
          maxLines = 2,
        )
      }
      Box(
        modifier = Modifier
          .clip(VlShapes.pill)
          .background(if (readyChapters.isNotEmpty()) accent else VlColors.Paper)
          .border(2.dp, VlColors.Ink, VlShapes.pill)
          .padding(horizontal = 12.dp, vertical = 5.dp),
      ) {
        Text(
          text = if (readyChapters.isNotEmpty()) {
            stringResource(R.string.home_lab_ready_top, readyChapters.size)
          } else {
            stringResource(R.string.home_chapters_count, subject.chapters.size)
          },
          style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
          color = if (readyChapters.isNotEmpty()) VlColors.White else VlColors.Ink,
          maxLines = 1,
        )
      }
    }

    Box(
      Modifier
        .fillMaxWidth()
        .height(9.dp)
        .clip(VlShapes.pill)
        .background(accent)
        .border(2.dp, VlColors.Ink, VlShapes.pill),
    )

    LazyColumn(
      modifier = Modifier.fillMaxSize(),
      verticalArrangement = Arrangement.spacedBy(14.dp),
      contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
    ) {
      items(readyChapters, key = { "hero-${it.title}" }) { chapter ->
        HeroLessonCard(
          chapter = chapter,
          accent = accent,
          onClick = { onOpenChapter(chapter) },
        )
      }

      if (readyChapters.isNotEmpty() && upcomingChapters.isNotEmpty()) {
        item(key = "upcoming-header") {
          Text(
            text = stringResource(R.string.lessons_other_chapters),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = VlColors.Muted,
            modifier = Modifier.padding(top = 6.dp, start = 4.dp),
          )
        }
      }

      items(upcomingChapters, key = { "soon-${it.title}" }) { chapter ->
        UpcomingLessonCard(chapter = chapter, accent = accent)
      }
    }
  }
}

@Composable
private fun HeroLessonCard(
  chapter: HomeChapter,
  accent: Color,
  onClick: () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val shape = RoundedCornerShape(26.dp)
  val shadowOffset = if (pressed) VlShadow.pressed else 6.dp
  val pressShift = if (pressed) 3.dp else 0.dp

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .offset(y = pressShift)
      .vlHardShadow(offset = shadowOffset, radius = 26.dp)
      .clip(shape)
      .background(VlColors.Paper)
      .border(VlStroke.card, VlColors.Ink, shape)
      .clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClick = onClick,
      )
      .padding(16.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        // Tall yellow book spine matching the featured book on the bookshelf
        Box(
          modifier = Modifier
            .size(width = 58.dp, height = 104.dp)
            .vlHardShadow(offset = 3.dp, radius = 10.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(VlColors.Sun)
            .border(VlStroke.card, VlColors.Ink, RoundedCornerShape(10.dp)),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = chapter.spineLabel,
            modifier = Modifier
              .rotate(-90f)
              .width(92.dp),
            style = MaterialTheme.typography.labelMedium.copy(
              fontSize = 11.sp,
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 0.8.sp,
            ),
            color = VlColors.Ink,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Clip,
          )
        }

        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Box(
            modifier = Modifier
              .clip(VlShapes.pill)
              .background(accent)
              .border(2.dp, VlColors.Ink, VlShapes.pill)
              .padding(horizontal = 10.dp, vertical = 3.dp),
          ) {
            Text(
              text = stringResource(R.string.lessons_hero_badge),
              style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
              ),
              color = VlColors.White,
            )
          }

          Text(
            text = chapter.title,
            style = MaterialTheme.typography.headlineMedium.copy(
              fontWeight = FontWeight.ExtraBold,
              fontSize = 23.sp,
            ),
            color = VlColors.Ink,
            maxLines = 2,
          )

          Text(
            text = stringResource(R.string.lessons_ready_sub),
            style = MaterialTheme.typography.bodyMedium,
            color = VlColors.Muted,
          )

          if (chapter.progress > 0f) {
            Spacer(Modifier.height(2.dp))
            VlProgressBar(
              progress = chapter.progress,
              modifier = Modifier.fillMaxWidth(),
              height = 14.dp,
              fill = VlColors.Grass,
            )
            Text(
              text = stringResource(R.string.lessons_progress, (chapter.progress * 100).toInt()),
              style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
              ),
              color = VlColors.Muted,
            )
          }
        }
      }

      VlPrimaryButton(
        text = stringResource(R.string.lessons_start),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        containerColor = VlColors.Grass,
        minHeight = 56.dp,
      )
    }
  }
}

@Composable
private fun UpcomingLessonCard(chapter: HomeChapter, accent: Color) {
  val shape = RoundedCornerShape(20.dp)
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .alpha(0.72f)
      .vlHardShadow(offset = 3.dp, radius = 20.dp)
      .clip(shape)
      .background(VlColors.Paper)
      .border(VlStroke.control, VlColors.Ink, shape)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .size(width = 44.dp, height = 60.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(accent.copy(alpha = 0.42f))
        .border(2.dp, VlColors.Ink, RoundedCornerShape(8.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = chapter.title.take(1),
        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
        color = VlColors.Ink,
      )
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = chapter.title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = VlColors.Ink,
        maxLines = 2,
      )
      Text(
        text = stringResource(R.string.lessons_soon_sub),
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
        color = VlColors.Muted,
      )
    }
    Box(
      modifier = Modifier
        .clip(VlShapes.pill)
        .background(VlColors.Cream)
        .border(2.dp, VlColors.Ink, VlShapes.pill)
        .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
      Text(
        text = stringResource(R.string.lessons_soon),
        style = MaterialTheme.typography.labelMedium.copy(
          fontSize = 12.sp,
          fontWeight = FontWeight.Bold,
        ),
        color = VlColors.Ink,
        maxLines = 1,
      )
    }
  }
}
