package `in`.synacle.vigyanlens.feature.home.impl

import android.util.Log
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.synacle.vigyanlens.core.designsystem.api.VlBottomSheet
import `in`.synacle.vigyanlens.core.designsystem.api.VlChoiceRow
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.core.designsystem.api.VlShadow
import `in`.synacle.vigyanlens.core.designsystem.api.VlShapes
import `in`.synacle.vigyanlens.core.designsystem.api.VlSpacing
import `in`.synacle.vigyanlens.core.designsystem.api.VlStroke
import `in`.synacle.vigyanlens.core.designsystem.api.vlHardShadow
import `in`.synacle.vigyanlens.core.perf.api.QualityTier
import `in`.synacle.vigyanlens.feature.home.R
import `in`.synacle.vigyanlens.feature.home.api.HomeChapter
import `in`.synacle.vigyanlens.feature.home.api.HomeSubject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val PAN_DEG = 180f
private const val WORLD_HALF_FACTOR = 1.95f

// Workshop room palette matching the reference style.
private val SkyTop = Color(0xFFAADDFB)
private val SkyMid = Color(0xFFD9F2FF)
private val WallCream = Color(0xFFFFF8E6)
private val WoodFrame = Color(0xFFC87933)
private val WoodDark = Color(0xFF9F581C)
private val WoodBack = Color(0xFFEBD0A8)
private val WoodBoard = Color(0xFFD7924F)
private val FloorLight = Color(0xFFEBC995)
private val FloorStripe = Color(0xFFD5A86E)
private val RugOuter = Color(0xFFEC6A4A)
private val RugInner = Color(0xFFFFCC33)
private val WindowSky = Color(0xFF8ED6FF)

@Composable
fun HomeScreen(
  onSubjectSelected: (HomeSubject) -> Unit,
  modifier: Modifier = Modifier,
  vm: HomeViewModel = hiltViewModel(),
) {
  val tier by vm.qualityTier.collectAsStateWithLifecycle()
  val ui by vm.ui.collectAsStateWithLifecycle()
  val look = rememberLookController()

  LaunchedEffect(ui.motionEnabled, look.hasSensor) {
    look.setMotionEnabled(ui.motionEnabled && look.hasSensor)
  }
  LaunchedEffect(Unit) { look.recenter() }

  HomeScreenContent(
    tier = tier,
    ui = ui,
    look = look,
    onSubjectSelected = { subject ->
      Log.i("VL_Home", "open ${subject.name}")
      onSubjectSelected(subject)
    },
    onToggleMotion = {
      val next = !ui.motionEnabled
      vm.setMotionEnabled(next)
      look.setMotionEnabled(next && look.hasSensor)
      if (next) look.recenter()
    },
    onOpenPicker = vm::openPicker,
    onClosePicker = vm::closePicker,
    onFocused = vm::onFocused,
    onNavigate = { delta ->
      val current = ui.focused ?: HomeSubject.PHYSICS
      val entries = HomeSubject.entries
      val next = entries[(entries.indexOf(current) + delta + entries.size) % entries.size]
      vm.onFocused(next)
      look.setLook(next.yawDeg / PAN_DEG)
    },
    modifier = modifier,
  )
}

@Composable
internal fun HomeScreenContent(
  tier: QualityTier,
  ui: HomeUiState,
  look: LookController,
  onSubjectSelected: (HomeSubject) -> Unit,
  onToggleMotion: () -> Unit,
  onOpenPicker: () -> Unit,
  onClosePicker: () -> Unit,
  onFocused: (HomeSubject?) -> Unit,
  onNavigate: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val k = with(density) { 1.dp.toPx() }
  val focusRadiusPx = with(density) { 120.dp.toPx() }
  var chaptersSheetSubject by remember { mutableStateOf<HomeSubject?>(null) }

  val anim = if (tier != QualityTier.LOW && tier != QualityTier.CRITICAL) {
    val transition = rememberInfiniteTransition(label = "workshop")
    val tick by transition.animateFloat(
      initialValue = 0f,
      targetValue = (2f * PI).toFloat(),
      animationSpec = infiniteRepeatable(tween(7000, easing = LinearEasing), RepeatMode.Restart),
      label = "shelf-motion",
    )
    tick
  } else 0f
  val animateObjects = tier == QualityTier.HIGH || tier == QualityTier.MEDIUM

  BoxWithConstraints(modifier = modifier.fillMaxSize().background(WallCream)) {
    val w = constraints.maxWidth.toFloat()
    val h = constraints.maxHeight.toFloat()
    val lookDeg = look.yaw * PAN_DEG
    val camY = look.pitch * 26f
    val shelfBaseY = h * 0.695f
    val shelfW = (w * 0.72f).coerceIn(220f * k, 320f * k)
    val shelfH = (h * 0.34f).coerceIn(210f * k, 300f * k)

    val focusedByLook = nearestSubject(w, shelfBaseY, lookDeg, camY, focusRadiusPx)
    LaunchedEffect(focusedByLook) { onFocused(focusedByLook) }
    val active = ui.focused ?: focusedByLook ?: HomeSubject.PHYSICS

    // Full-screen 360-degree room & wooden bookshelves
    Canvas(
      modifier = Modifier
        .matchParentSize()
        .pointerInput(w) {
          detectDragGestures { change, drag ->
            change.consume()
            look.nudge(-drag.x / (w * 0.75f), drag.y / (h * 1.4f))
          }
        }
        .pointerInput(w, h, lookDeg, camY, shelfW, shelfH) {
          detectTapGestures { offset ->
            val hit = shelfAt(offset, w, shelfBaseY, lookDeg, camY, shelfW, shelfH)
            if (hit != null) {
              if (hit.readyLabCount > 0) {
                onSubjectSelected(hit)
              } else {
                chaptersSheetSubject = hit
              }
            }
          }
        },
    ) {
      drawWorkshopRoom(w, h, lookDeg, camY, anim, animateObjects, k)

      // Draw far shelves first, focused shelf last so it sits cleanly on top
      val ordered = HomeSubject.entries.sortedByDescending { abs(wrapDeg(it.yawDeg - lookDeg)) }
      for (subject in ordered) {
        val delta = wrapDeg(subject.yawDeg - lookDeg)
        val x = w / 2f + (delta / 180f) * (w * WORLD_HALF_FACTOR)
        if (x < -shelfW || x > w + shelfW) continue
        val focusFactor = (1f - abs(delta) / 90f).coerceIn(0f, 1f)
        val scale = 0.86f + 0.14f * focusFactor
        val y = shelfBaseY - camY * 0.22f
        val isActive = subject == active

        if (isActive && focusFactor > 0.35f) {
          drawShelfSpotlight(x, y - shelfH * scale, shelfW * scale, shelfH * scale, focusFactor)
        }
        drawBookshelf(
          subject = subject,
          centerX = x,
          bottomY = y,
          width = shelfW * scale,
          height = shelfH * scale,
          active = isActive,
          k = k * scale,
        )
      }
    }

    // Floating chapter spine label + play pill on the active shelf
    val activeDelta = wrapDeg(active.yawDeg - lookDeg)
    val activeCenterX = w / 2f + (activeDelta / 180f) * (w * WORLD_HALF_FACTOR)
    val activeFocus = (1f - abs(activeDelta) / 90f).coerceIn(0f, 1f)
    val activeScale = 0.86f + 0.14f * activeFocus
    val activeTopY = (shelfBaseY - camY * 0.22f) - shelfH * activeScale
    val featured = active.featuredChapter
    val accent = subjectColor(active)

    if (activeFocus > 0.3f && featured != null) {
      // Top floating badge above shelf ("★ 1 lab ready ★" or chapter count)
      val topBadgeText = if (active.readyLabCount > 0) {
        stringResource(R.string.home_lab_ready_top, active.readyLabCount)
      } else {
        stringResource(R.string.home_chapters_count, active.chapters.size)
      }
      Box(
        modifier = Modifier
          .offset {
            IntOffset(
              (activeCenterX - 96f * k).roundToInt(),
              (activeTopY - 36f * k).roundToInt(),
            )
          }
          .width(192.dp),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier = Modifier
            .vlHardShadow(offset = 3.dp, radius = 999.dp)
            .clip(VlShapes.pill)
            .background(accent)
            .border(2.5.dp, VlColors.Ink, VlShapes.pill)
            .padding(horizontal = 14.dp, vertical = 5.dp),
        ) {
          Text(
            text = topBadgeText,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = VlColors.White,
            maxLines = 1,
          )
        }
      }

      // Highlighted yellow vertical book spine text on the middle shelf
      val spineW = 28.dp * activeScale
      val spineH = 88.dp * activeScale
      val spineCenterY = activeTopY + shelfH * activeScale * 0.56f
      Box(
        modifier = Modifier
          .offset {
            IntOffset(
              (activeCenterX - (spineW.toPx() / 2f)).roundToInt(),
              (spineCenterY - (spineH.toPx() / 2f)).roundToInt(),
            )
          }
          .size(width = spineW, height = spineH)
          .clip(RoundedCornerShape(4.dp))
          .background(VlColors.Sun)
          .border(2.5.dp, VlColors.Ink, RoundedCornerShape(4.dp))
          .clickable {
            if (active.readyLabCount > 0) onSubjectSelected(active) else chaptersSheetSubject = active
          },
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = featured.spineLabel,
          modifier = Modifier.rotate(-90f).width(spineH - 6.dp),
          style = MaterialTheme.typography.labelMedium.copy(
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp,
          ),
          color = VlColors.Ink,
          textAlign = TextAlign.Center,
          maxLines = 1,
          overflow = TextOverflow.Clip,
        )
      }

      // Floating "▶ Simple Pendulum" pill above the highlighted book
      val pillY = activeTopY + shelfH * activeScale * 0.25f
      Box(
        modifier = Modifier
          .offset {
            IntOffset(
              (activeCenterX - 92f * k).roundToInt(),
              pillY.roundToInt(),
            )
          }
          .width(184.dp),
        contentAlignment = Alignment.Center,
      ) {
        val pillInteraction = remember { MutableInteractionSource() }
        val pillPressed by pillInteraction.collectIsPressedAsState()
        Box(
          modifier = Modifier
            .vlHardShadow(offset = if (pillPressed) 1.dp else 3.dp, radius = 999.dp)
            .clip(VlShapes.pill)
            .background(accent)
            .border(2.5.dp, VlColors.Ink, VlShapes.pill)
            .clickable(
              interactionSource = pillInteraction,
              indication = null,
              role = Role.Button,
              onClick = {
                if (active.readyLabCount > 0) onSubjectSelected(active) else chaptersSheetSubject = active
              },
            )
            .padding(horizontal = 14.dp, vertical = 7.dp),
        ) {
          Text(
            text = stringResource(R.string.home_featured_play, featured.title),
            style = MaterialTheme.typography.labelMedium.copy(
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp,
            ),
            color = VlColors.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    // Foreground top header + quick action banners
    Column(
      modifier = Modifier
        .align(Alignment.TopCenter)
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(horizontal = VlSpacing.screen, vertical = VlSpacing.sm),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      TopBrandRow(onOpenSettings = onOpenPicker)
      ActionBannerCard(
        title = stringResource(R.string.home_scan_title),
        subtitle = stringResource(R.string.home_scan_subtitle),
        containerColor = VlColors.Paper,
        titleColor = VlColors.Ink,
        subtitleColor = VlColors.Muted,
        iconBadgeColor = VlColors.Sun,
        onClick = { chaptersSheetSubject = active },
        iconContent = { CameraGlyph() },
        trailing = {
          Text(
            text = "›",
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = VlColors.Ink,
          )
        },
      )
      ActionBannerCard(
        title = stringResource(R.string.home_show_learn_title),
        subtitle = stringResource(R.string.home_show_learn_subtitle),
        containerColor = VlColors.Grass,
        titleColor = VlColors.White,
        subtitleColor = VlColors.White.copy(alpha = 0.92f),
        iconBadgeColor = VlColors.Sun,
        onClick = { onSubjectSelected(HomeSubject.SHOW_LEARN) },
        iconContent = { EyeGlyph() },
        trailing = {
          Box(
            modifier = Modifier
              .clip(VlShapes.pill)
              .background(VlColors.Coral)
              .border(2.dp, VlColors.Ink, VlShapes.pill)
              .padding(horizontal = 10.dp, vertical = 3.dp),
          ) {
            Text(
              text = stringResource(R.string.home_badge_new),
              style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
              ),
              color = VlColors.White,
            )
          }
        },
      )
    }

    // Foreground bottom stack: Continue card + subject carousel + look hint pill
    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(horizontal = VlSpacing.screen, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      ContinueJourneyCard(
        progress = 0.8f,
        onClick = { onSubjectSelected(HomeSubject.PHYSICS) },
      )
      SubjectSwitcherRow(
        subject = active,
        accentColor = accent,
        onPrevious = { onNavigate(-1) },
        onNext = { onNavigate(1) },
        onOpen = {
          if (active.readyLabCount > 0) onSubjectSelected(active) else chaptersSheetSubject = active
        },
      )
      HintPill(
        text = stringResource(
          if (look.motionEnabled && look.hasSensor) R.string.home_motion_hint else R.string.home_drag_hint,
        ),
        onClick = {
          if (look.hasSensor) onToggleMotion() else look.recenter()
        },
      )
    }

    // Chapters sheet when tapping a shelf that has chapters to browse
    chaptersSheetSubject?.let { subject ->
      ChaptersBottomSheet(
        subject = subject,
        onDismiss = { chaptersSheetSubject = null },
        onOpenChapter = {
          chaptersSheetSubject = null
          if (subject.readyLabCount > 0) onSubjectSelected(subject)
        },
      )
    }

    // Workshop settings & subject picker sheet
    if (ui.showSubjectPicker) {
      VlBottomSheet(
        title = stringResource(R.string.home_choose_subject),
        closeLabel = stringResource(R.string.home_close),
        onDismiss = onClosePicker,
      ) {
        if (look.hasSensor) {
          VlChoiceRow(
            title = stringResource(if (ui.motionEnabled) R.string.home_motion_on else R.string.home_motion_off),
            subtitle = stringResource(if (ui.motionEnabled) R.string.home_motion_hint else R.string.home_drag_hint),
            color = VlColors.Sun,
            onClick = onToggleMotion,
          )
        }
        Text(
          text = stringResource(R.string.home_tap_hint),
          style = MaterialTheme.typography.bodyMedium,
          color = VlColors.Muted,
        )
        for (subject in HomeSubject.entries) {
          VlChoiceRow(
            title = stringResource(subject.labelRes),
            subtitle = stringResource(subject.hintRes),
            color = subjectColor(subject),
            onClick = {
              onClosePicker()
              if (subject.readyLabCount > 0) onSubjectSelected(subject) else chaptersSheetSubject = subject
            },
          )
        }
      }
    }
  }
}

@Composable
private fun TopBrandRow(onOpenSettings: () -> Unit) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier
        .vlHardShadow(offset = 3.dp, radius = 999.dp)
        .clip(VlShapes.pill)
        .background(VlColors.Paper)
        .border(VlStroke.card, VlColors.Ink, VlShapes.pill)
        .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(
          modifier = Modifier
            .size(16.dp)
            .clip(CircleShape)
            .background(VlColors.Sun)
            .border(2.5.dp, VlColors.Ink, CircleShape),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
          Text(
            text = stringResource(R.string.home_brand_vigyan),
            style = MaterialTheme.typography.titleMedium.copy(
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 0.4.sp,
            ),
            color = VlColors.Ink,
            maxLines = 1,
          )
          Text(
            text = stringResource(R.string.home_brand_lens),
            style = MaterialTheme.typography.titleMedium.copy(
              fontWeight = FontWeight.ExtraBold,
              letterSpacing = 0.4.sp,
            ),
            color = VlColors.Grass,
            maxLines = 1,
          )
        }
      }
    }

    SquareIconTile(
      label = stringResource(R.string.home_settings),
      onClick = onOpenSettings,
      size = 48.dp,
    ) {
      SlidersGlyph()
    }
  }
}

@Composable
private fun ActionBannerCard(
  title: String,
  subtitle: String,
  containerColor: Color,
  titleColor: Color,
  subtitleColor: Color,
  iconBadgeColor: Color,
  onClick: () -> Unit,
  iconContent: @Composable () -> Unit,
  trailing: @Composable () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .vlHardShadow(offset = if (pressed) VlShadow.pressed else VlShadow.card, radius = 22.dp)
      .clip(VlShapes.medium)
      .background(containerColor)
      .border(VlStroke.card, VlColors.Ink, VlShapes.medium)
      .clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClick = onClick,
      )
      .padding(horizontal = 14.dp, vertical = 11.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier = Modifier
          .size(44.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(iconBadgeColor)
          .border(2.5.dp, VlColors.Ink, RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center,
      ) {
        iconContent()
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
          color = titleColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
          color = subtitleColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
      trailing()
    }
  }
}

@Composable
private fun ContinueJourneyCard(progress: Float, onClick: () -> Unit) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  val percent = (progress * 100).roundToInt()

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .vlHardShadow(offset = if (pressed) VlShadow.pressed else VlShadow.card, radius = 22.dp)
      .clip(VlShapes.medium)
      .background(VlColors.Paper)
      .border(VlStroke.card, VlColors.Ink, VlShapes.medium)
      .clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClick = onClick,
      )
      .padding(horizontal = 14.dp, vertical = 12.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Box(modifier = Modifier.size(54.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          val stroke = 7.dp.toPx()
          val inset = stroke / 2f + 2.dp.toPx()
          val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
          drawOval(VlColors.Ink, Offset(inset - 2.dp.toPx(), inset - 2.dp.toPx()), Size(arcSize.width + 4.dp.toPx(), arcSize.height + 4.dp.toPx()), style = Stroke(2.dp.toPx()))
          drawArc(Color(0xFFE7ECF2), -90f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
          drawArc(VlColors.Grass, -90f, 360f * progress.coerceIn(0f, 1f), false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
          drawOval(VlColors.Ink, Offset(inset + 5.dp.toPx(), inset + 5.dp.toPx()), Size(arcSize.width - 10.dp.toPx(), arcSize.height - 10.dp.toPx()), style = Stroke(1.5.dp.toPx()))
        }
        Text(
          text = "$percent%",
          style = MaterialTheme.typography.labelMedium.copy(
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
          ),
          color = VlColors.Ink,
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.home_continue_label),
          style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
          color = VlColors.Muted,
          maxLines = 1,
        )
        Text(
          text = stringResource(R.string.home_continue_title),
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
          color = VlColors.Ink,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stringResource(R.string.home_continue_next),
          style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
          color = VlColors.Muted,
          maxLines = 1,
        )
      }
      Text(
        text = "▶",
        style = MaterialTheme.typography.titleMedium,
        color = VlColors.Ink,
      )
    }
  }
}

@Composable
private fun SubjectSwitcherRow(
  subject: HomeSubject,
  accentColor: Color,
  onPrevious: () -> Unit,
  onNext: () -> Unit,
  onOpen: () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    SquareIconTile(
      label = stringResource(R.string.home_previous),
      onClick = onPrevious,
      size = 56.dp,
    ) {
      Text("‹", style = MaterialTheme.typography.headlineLarge, color = VlColors.Ink)
    }

    Box(
      modifier = Modifier
        .weight(1f)
        .vlHardShadow(offset = if (pressed) VlShadow.pressed else VlShadow.card, radius = 24.dp)
        .clip(RoundedCornerShape(24.dp))
        .background(VlColors.Paper)
        .border(VlStroke.card, VlColors.Ink, RoundedCornerShape(24.dp))
        .clickable(
          interactionSource = interaction,
          indication = null,
          role = Role.Button,
          onClick = onOpen,
        )
        .padding(horizontal = 14.dp, vertical = 12.dp),
      contentAlignment = Alignment.Center,
    ) {
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Box(
          modifier = Modifier
            .size(width = 44.dp, height = 9.dp)
            .clip(VlShapes.pill)
            .background(accentColor)
            .border(2.dp, VlColors.Ink, VlShapes.pill),
        )
        Text(
          text = stringResource(subject.labelRes),
          style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
          color = VlColors.Ink,
          maxLines = 1,
        )
        val badgeText = if (subject.readyLabCount > 0) {
          stringResource(R.string.home_lab_ready_pill)
        } else {
          stringResource(R.string.home_chapters_count, subject.chapters.size)
        }
        Box(
          modifier = Modifier
            .clip(VlShapes.pill)
            .background(if (subject.readyLabCount > 0) VlColors.Grass else VlColors.Cream)
            .border(2.dp, VlColors.Ink, VlShapes.pill)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
          Text(
            text = badgeText,
            style = MaterialTheme.typography.labelMedium.copy(
              fontSize = 12.sp,
              fontWeight = FontWeight.Bold,
            ),
            color = if (subject.readyLabCount > 0) VlColors.White else VlColors.Ink,
            maxLines = 1,
          )
        }
      }
    }

    SquareIconTile(
      label = stringResource(R.string.home_next),
      onClick = onNext,
      size = 56.dp,
    ) {
      Text("›", style = MaterialTheme.typography.headlineLarge, color = VlColors.Ink)
    }
  }
}

@Composable
private fun SquareIconTile(
  label: String,
  onClick: () -> Unit,
  size: Dp,
  content: @Composable () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Box(
    modifier = Modifier
      .size(size)
      .vlHardShadow(offset = if (pressed) VlShadow.pressed else VlShadow.control, radius = 16.dp)
      .clip(VlShapes.small)
      .background(VlColors.Paper)
      .border(VlStroke.card, VlColors.Ink, VlShapes.small)
      .clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClick = onClick,
      )
      .semantics(mergeDescendants = true) {
        role = Role.Button
        contentDescription = label
      },
    contentAlignment = Alignment.Center,
  ) {
    content()
  }
}

@Composable
private fun HintPill(text: String, onClick: () -> Unit) {
  Box(
    modifier = Modifier
      .vlHardShadow(offset = 3.dp, radius = 999.dp)
      .clip(VlShapes.pill)
      .background(VlColors.Paper)
      .border(VlStroke.card, VlColors.Ink, VlShapes.pill)
      .clickable(onClick = onClick)
      .padding(horizontal = 18.dp, vertical = 7.dp),
  ) {
    Text(
      text = "⇄  $text",
      style = MaterialTheme.typography.labelMedium.copy(
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
      ),
      color = VlColors.Ink,
      maxLines = 1,
    )
  }
}

@Composable
private fun ChaptersBottomSheet(
  subject: HomeSubject,
  onDismiss: () -> Unit,
  onOpenChapter: (HomeChapter) -> Unit,
) {
  val color = subjectColor(subject)
  VlBottomSheet(
    title = stringResource(subject.labelRes),
    closeLabel = stringResource(R.string.home_close),
    onDismiss = onDismiss,
  ) {
    Text(
      text = stringResource(subject.hintRes),
      style = MaterialTheme.typography.bodyLarge,
      color = VlColors.Muted,
    )
    for (chapter in subject.chapters) {
      VlChoiceRow(
        title = chapter.title,
        subtitle = if (chapter.ready) "Ready lab · tap to start" else "Chapter book · coming soon",
        color = if (chapter.ready) VlColors.Sun else color.copy(alpha = 0.35f),
        onClick = { onOpenChapter(chapter) },
      )
    }
  }
}

// --- Minimal crisp vector glyphs drawn in Canvas ---

@Composable
private fun CameraGlyph() {
  Canvas(modifier = Modifier.size(22.dp)) {
    val w = size.width
    val h = size.height
    drawRoundRect(VlColors.Ink, Offset(w * 0.08f, h * 0.24f), Size(w * 0.84f, h * 0.62f), CornerRadius(3.dp.toPx()), style = Stroke(2.2.dp.toPx()))
    drawRoundRect(VlColors.Ink, Offset(w * 0.32f, h * 0.12f), Size(w * 0.36f, h * 0.14f), CornerRadius(2.dp.toPx()), style = Stroke(2.dp.toPx()))
    drawCircle(VlColors.Ink, radius = w * 0.16f, center = Offset(w * 0.5f, h * 0.55f), style = Stroke(2.2.dp.toPx()))
  }
}

@Composable
private fun EyeGlyph() {
  Canvas(modifier = Modifier.size(24.dp)) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
      moveTo(w * 0.06f, h * 0.5f)
      quadraticTo(w * 0.5f, h * 0.08f, w * 0.94f, h * 0.5f)
      quadraticTo(w * 0.5f, h * 0.92f, w * 0.06f, h * 0.5f)
      close()
    }
    drawPath(path, VlColors.Ink, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
    drawCircle(VlColors.Ink, radius = w * 0.18f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(2.2.dp.toPx()))
    drawCircle(VlColors.Ink, radius = w * 0.08f, center = Offset(w * 0.5f, h * 0.5f))
  }
}

@Composable
private fun SlidersGlyph() {
  Canvas(modifier = Modifier.size(20.dp)) {
    val w = size.width
    val h = size.height
    val stroke = 2.2.dp.toPx()
    drawLine(VlColors.Ink, Offset(0f, h * 0.30f), Offset(w, h * 0.30f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawLine(VlColors.Ink, Offset(0f, h * 0.70f), Offset(w, h * 0.70f), strokeWidth = stroke, cap = StrokeCap.Round)
    drawCircle(VlColors.Ink, radius = 3.2.dp.toPx(), center = Offset(w * 0.68f, h * 0.30f))
    drawCircle(VlColors.Ink, radius = 3.2.dp.toPx(), center = Offset(w * 0.32f, h * 0.70f))
  }
}

// --- 360-degree geometry helpers ---

private fun wrapDeg(value: Float): Float {
  var v = (value + 540f) % 360f
  if (v < 0f) v += 360f
  return v - 180f
}

private fun nearestSubject(
  w: Float,
  baseY: Float,
  lookDeg: Float,
  camY: Float,
  radiusPx: Float,
): HomeSubject? {
  var best: HomeSubject? = null
  var bestDx = radiusPx
  for (subject in HomeSubject.entries) {
    val delta = wrapDeg(subject.yawDeg - lookDeg)
    val x = w / 2f + (delta / 180f) * (w * WORLD_HALF_FACTOR)
    val dx = abs(x - w / 2f)
    if (dx < bestDx) {
      bestDx = dx
      best = subject
    }
  }
  return best
}

private fun shelfAt(
  offset: Offset,
  w: Float,
  baseY: Float,
  lookDeg: Float,
  camY: Float,
  shelfW: Float,
  shelfH: Float,
): HomeSubject? {
  val y = baseY - camY * 0.22f
  for (subject in HomeSubject.entries) {
    val delta = wrapDeg(subject.yawDeg - lookDeg)
    val x = w / 2f + (delta / 180f) * (w * WORLD_HALF_FACTOR)
    val focusFactor = (1f - abs(delta) / 90f).coerceIn(0f, 1f)
    val scale = 0.86f + 0.14f * focusFactor
    val halfW = shelfW * scale * 0.52f
    val top = y - shelfH * scale
    if (offset.x in (x - halfW)..(x + halfW) && offset.y in top..y) return subject
  }
  return null
}

// --- Workshop Room & Bookshelf Canvas Drawing ---

private fun DrawScope.drawWorkshopRoom(
  w: Float,
  h: Float,
  lookDeg: Float,
  camY: Float,
  t: Float,
  animate: Boolean,
  k: Float,
) {
  // Upper sky-blue glow blending into warm cream wall
  drawRect(
    brush = Brush.verticalGradient(
      colors = listOf(SkyTop, SkyMid, WallCream, WallCream),
      startY = 0f,
      endY = h * 0.72f,
    ),
    size = Size(w, h),
  )

  // Wall windows panning smoothly around the 360-degree panorama
  val windowAngles = floatArrayOf(-110f, -35f, 38f, 112f)
  val winW = 148f * k
  val winH = 190f * k
  val winTop = h * 0.24f - camY * 0.18f
  for (ang in windowAngles) {
    val delta = wrapDeg(ang - lookDeg)
    val wx = w / 2f + (delta / 180f) * (w * WORLD_HALF_FACTOR) - winW / 2f
    if (wx > w + 20f * k || wx + winW < -20f * k) continue
    drawRoundRect(WindowSky, Offset(wx, winTop), Size(winW, winH), CornerRadius(12f * k))
    // Fluffy white clouds
    val drift = if (animate) sin(t + ang) * 5f * k else 0f
    drawCircle(VlColors.White, 22f * k, Offset(wx + winW * 0.30f + drift, winTop + winH * 0.34f))
    drawCircle(VlColors.White, 28f * k, Offset(wx + winW * 0.56f + drift, winTop + winH * 0.30f))
    drawCircle(VlColors.White, 20f * k, Offset(wx + winW * 0.78f + drift, winTop + winH * 0.36f))
    // Window frame & mullions
    drawRoundRect(VlColors.Ink, Offset(wx, winTop), Size(winW, winH), CornerRadius(12f * k), style = Stroke(5f * k))
    drawLine(VlColors.Ink, Offset(wx + winW / 2f, winTop), Offset(wx + winW / 2f, winTop + winH), strokeWidth = 4f * k)
    drawLine(VlColors.Ink, Offset(wx, winTop + winH * 0.52f), Offset(wx + winW, winTop + winH * 0.52f), strokeWidth = 4f * k)
  }

  // Soft twinkling sparkles on upper wall
  if (animate) {
    for (i in 0 until 8) {
      val sx = (w * (0.1f + (i * 0.11f)))
      val sy = h * (0.08f + ((i * 37) % 100) / 500f)
      val alpha = 0.25f + 0.35f * (0.5f + 0.5f * sin(t * 1.3f + i))
      drawCircle(VlColors.White.copy(alpha = alpha), 2.5f * k, Offset(sx, sy))
    }
  }

  // Baseboard
  val floorTop = h * 0.695f - camY * 0.22f
  drawRect(WoodBack, Offset(0f, floorTop - 16f * k), Size(w, 16f * k))
  drawLine(VlColors.Ink, Offset(0f, floorTop - 16f * k), Offset(w, floorTop - 16f * k), strokeWidth = 2.5f * k)

  // Wooden plank floor
  drawRect(FloorLight, Offset(0f, floorTop), Size(w, h - floorTop))
  drawLine(VlColors.Ink, Offset(0f, floorTop), Offset(w, floorTop), strokeWidth = 3f * k)
  for (i in 1..6) {
    val y = floorTop + i * (h - floorTop) / 6f
    drawLine(FloorStripe, Offset(0f, y), Offset(w, y), strokeWidth = 2.2f * k)
    val offsetShift = ((i % 2) * 54f - (lookDeg * 1.6f)) % 120f
    var x = offsetShift * k
    while (x < w) {
      drawLine(FloorStripe.copy(alpha = 0.65f), Offset(x, y - (h - floorTop) / 6f), Offset(x, y), strokeWidth = 2f * k)
      x += 116f * k
    }
  }

  // Curved coral + yellow foreground rug matching reference bottom accent
  val rugW = w * 1.35f
  val rugH = h * 0.25f
  val rugLeft = (w - rugW) / 2f
  val rugTop = h * 0.875f
  drawOval(RugOuter, Offset(rugLeft, rugTop), Size(rugW, rugH))
  drawOval(VlColors.Ink, Offset(rugLeft, rugTop), Size(rugW, rugH), style = Stroke(3.5f * k))
  drawOval(RugInner, Offset(rugLeft + rugW * 0.10f, rugTop + 22f * k), Size(rugW * 0.80f, rugH * 0.78f))
  drawOval(RugOuter, Offset(rugLeft + rugW * 0.24f, rugTop + 44f * k), Size(rugW * 0.52f, rugH * 0.58f))
}

private fun DrawScope.drawShelfSpotlight(
  centerX: Float,
  shelfTopY: Float,
  shelfW: Float,
  shelfH: Float,
  alpha: Float,
) {
  val cone = Path().apply {
    moveTo(centerX - shelfW * 0.28f, shelfTopY - shelfH * 0.22f)
    lineTo(centerX + shelfW * 0.28f, shelfTopY - shelfH * 0.22f)
    lineTo(centerX + shelfW * 0.58f, shelfTopY + shelfH * 0.92f)
    lineTo(centerX - shelfW * 0.58f, shelfTopY + shelfH * 0.92f)
    close()
  }
  drawPath(
    path = cone,
    brush = Brush.verticalGradient(
      colors = listOf(VlColors.White.copy(alpha = 0.42f * alpha), Color.Transparent),
      startY = shelfTopY - shelfH * 0.2f,
      endY = shelfTopY + shelfH * 0.9f,
    ),
  )
}

private fun DrawScope.drawBookshelf(
  subject: HomeSubject,
  centerX: Float,
  bottomY: Float,
  width: Float,
  height: Float,
  active: Boolean,
  k: Float,
) {
  val left = centerX - width / 2f
  val top = bottomY - height
  val frameThick = 11f * k
  val corner = 6f * k
  val bookPalette = subjectBookPalette(subject)

  // Soft floor contact shadow
  drawRoundRect(
    VlColors.Ink.copy(alpha = 0.16f),
    topLeft = Offset(left + 6f * k, bottomY - 4f * k),
    size = Size(width, 10f * k),
    cornerRadius = CornerRadius(5f * k),
  )

  // Small decorative object on top right of shelf
  drawCircle(VlColors.Coral, radius = 9f * k, center = Offset(left + width * 0.80f, top - 11f * k))
  drawCircle(VlColors.Ink, radius = 9f * k, center = Offset(left + width * 0.80f, top - 11f * k), style = Stroke(2f * k))
  drawLine(VlColors.Ink, Offset(left + width * 0.80f, top - 2f * k), Offset(left + width * 0.80f, top), strokeWidth = 2.5f * k)

  // Cabinet wood body & inner cream backboard
  drawRoundRect(WoodFrame, Offset(left, top), Size(width, height), CornerRadius(corner))
  drawRoundRect(VlColors.Ink, Offset(left, top), Size(width, height), CornerRadius(corner), style = Stroke(3.2f * k))

  val innerLeft = left + frameThick
  val innerTop = top + frameThick
  val innerW = width - frameThick * 2f
  val innerH = height - frameThick * 2f
  drawRect(WoodBack, Offset(innerLeft, innerTop), Size(innerW, innerH))
  drawRect(WoodDark, Offset(innerLeft, innerTop), Size(innerW, innerH), style = Stroke(1.8f * k))

  // Top wood crown highlight
  drawRoundRect(WoodBoard, Offset(left - 5f * k, top - 6f * k), Size(width + 10f * k, 11f * k), CornerRadius(4f * k))
  drawRoundRect(VlColors.Ink, Offset(left - 5f * k, top - 6f * k), Size(width + 10f * k, 11f * k), CornerRadius(4f * k), style = Stroke(2.6f * k))

  // Three shelves filled with chapter books
  val rows = 3
  val rowH = innerH / rows
  val plankH = 7f * k
  val featuredCol = 5 // middle column

  for (row in 0 until rows) {
    val shelfY = innerTop + (row + 1) * rowH - plankH
    val booksAreaW = innerW - 8f * k
    val bookCount = 11
    val slotW = booksAreaW / bookCount
    val maxBookH = rowH - plankH - 4f * k

    for (i in 0 until bookCount) {
      val isFeatured = active && row == 1 && i == featuredCol
      val seed = (i * 29 + row * 17 + subject.ordinal * 13) % 100
      val bw = slotW * (if (isFeatured) 0.96f else (0.76f + (seed % 18) / 100f))
      val bh = maxBookH * (if (isFeatured) 0.94f else (0.62f + (seed % 34) / 100f))
      val bx = innerLeft + 4f * k + i * slotW + (slotW - bw) / 2f
      val by = shelfY - bh

      val fillColor = if (isFeatured) VlColors.Sun else bookPalette[(i + row * 2) % bookPalette.size]
      drawRoundRect(fillColor, Offset(bx, by), Size(bw, bh), CornerRadius(2.5f * k))
      drawRoundRect(VlColors.Ink.copy(alpha = 0.72f), Offset(bx, by), Size(bw, bh), CornerRadius(2.5f * k), style = Stroke(if (isFeatured) 2.2f * k else 1.5f * k))

      // Spine highlight strip
      drawLine(
        color = VlColors.White.copy(alpha = 0.35f),
        start = Offset(bx + bw * 0.28f, by + 4f * k),
        end = Offset(bx + bw * 0.28f, by + bh - 4f * k),
        strokeWidth = 2f * k,
      )
      // Tiny spine label dot
      if (!isFeatured && i % 2 == 0) {
        drawRect(
          color = VlColors.White.copy(alpha = 0.6f),
          topLeft = Offset(bx + bw * 0.35f, by + bh * 0.72f),
          size = Size(bw * 0.3f, 3.5f * k),
        )
      }
    }

    // Wooden shelf plank
    drawRect(WoodBoard, Offset(innerLeft, shelfY), Size(innerW, plankH))
    drawLine(VlColors.Ink.copy(alpha = 0.55f), Offset(innerLeft, shelfY), Offset(innerLeft + innerW, shelfY), strokeWidth = 1.6f * k)
    drawLine(VlColors.Ink.copy(alpha = 0.45f), Offset(innerLeft, shelfY + plankH), Offset(innerLeft + innerW, shelfY + plankH), strokeWidth = 1.4f * k)
  }
}

private fun subjectColor(subject: HomeSubject): Color = when (subject) {
  HomeSubject.PHYSICS -> VlColors.Grass
  HomeSubject.CHEMISTRY -> VlColors.SkyDeep
  HomeSubject.BIOLOGY -> VlColors.Berry
  HomeSubject.MATHS -> VlColors.Violet
  HomeSubject.SHOW_LEARN -> VlColors.Coral
}

private fun subjectBookPalette(subject: HomeSubject): List<Color> = when (subject) {
  HomeSubject.PHYSICS -> listOf(Color(0xFF4BB543), Color(0xFF58CC02), Color(0xFF7BE04D), Color(0xFF3FA037), Color(0xFF63D43A))
  HomeSubject.CHEMISTRY -> listOf(Color(0xFF2196F3), Color(0xFF4FC3F7), Color(0xFF1E88E5), Color(0xFF64B5F6), Color(0xFF03A9F4))
  HomeSubject.BIOLOGY -> listOf(Color(0xFFFF5D8F), Color(0xFFFF85A8), Color(0xFFE94B7A), Color(0xFFFFA3BC), Color(0xFFD63E71))
  HomeSubject.MATHS -> listOf(Color(0xFF9B7BFF), Color(0xFF7E57C2), Color(0xFFB39DDB), Color(0xFF6F4FCC), Color(0xFF8C6CE8))
  HomeSubject.SHOW_LEARN -> listOf(Color(0xFFFF7A59), Color(0xFFFFA07A), Color(0xFFEC6A4A), Color(0xFFFFB74D), Color(0xFFFF8A65))
}
