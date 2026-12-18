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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import `in`.synacle.vigyanlens.core.designsystem.api.VlBottomSheet
import `in`.synacle.vigyanlens.core.designsystem.api.VlCard
import `in`.synacle.vigyanlens.core.designsystem.api.VlChoiceRow
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.core.designsystem.api.VlIconButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlPill
import `in`.synacle.vigyanlens.core.designsystem.api.VlPrimaryButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlSecondaryButton
import `in`.synacle.vigyanlens.core.designsystem.api.VlSpacing
import `in`.synacle.vigyanlens.core.perf.api.QualityTier
import `in`.synacle.vigyanlens.feature.home.R
import `in`.synacle.vigyanlens.feature.home.api.HomeSubject
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val YAW_SCALE = 70f
private const val SHELF_SHIFT_FACTOR = 0.34f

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
      val current = ui.focused ?: HomeSubject.BIOLOGY
      val entries = HomeSubject.entries
      val next = entries[(entries.indexOf(current) + delta + entries.size) % entries.size]
      vm.onFocused(next)
      look.setLook(next.yawDeg / YAW_SCALE)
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
  val focusRadiusPx = with(density) { 72.dp.toPx() }
  val labelWidthPx = with(density) { 120.dp.toPx() }
  val labelHalf = labelWidthPx / 2f

  val anim = if (tier != QualityTier.LOW && tier != QualityTier.CRITICAL) {
    val transition = rememberInfiniteTransition(label = "workshop")
    val tick by transition.animateFloat(
      initialValue = 0f,
      targetValue = (2f * PI).toFloat(),
      animationSpec = infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart),
      label = "shelf-motion",
    )
    tick
  } else 0f
  val animateObjects = tier == QualityTier.HIGH || tier == QualityTier.MEDIUM

  BoxWithConstraints(modifier = modifier.fillMaxWidth().background(VlColors.Cream)) {
    val w = constraints.maxWidth.toFloat()
    val h = constraints.maxHeight.toFloat()
    val shelfShift = w * SHELF_SHIFT_FACTOR
    val centerX = w / 2f
    val baseY = h * 0.51f
    val camX = look.yaw * shelfShift
    val camY = look.pitch * 36f

    val focusedByLook = nearestSubject(w, baseY, shelfShift, camX, camY, focusRadiusPx)
    LaunchedEffect(focusedByLook) { onFocused(focusedByLook) }
    val active = ui.focused ?: focusedByLook ?: HomeSubject.BIOLOGY

    Canvas(
      modifier = Modifier
        .matchParentSize()
        .pointerInput(Unit) {
          detectDragGestures { change, drag ->
            change.consume()
            look.nudge(-drag.x / (w * 0.9f), drag.y / (h * 1.2f))
          }
        }
        .pointerInput(w, h, shelfShift, camX, camY) {
          detectTapGestures { offset ->
            subjectAt(offset, w, baseY, shelfShift, camX, camY, focusRadiusPx * 1.5f)?.let(onSubjectSelected)
          }
        },
    ) {
      drawRoom(w, h, camX, camY, anim, animateObjects)
      for (subject in HomeSubject.entries) {
        val p = subjectPosition(subject, w, baseY, shelfShift, camX, camY)
        drawShelf(subject, p.x, p.y, subject == active, anim, animateObjects)
      }
      drawWorkbench(centerX, h * 0.79f, active, anim, animateObjects)
      drawReticle(centerX, h * 0.47f, true)
    }

    for (subject in HomeSubject.entries) {
      val p = subjectPosition(subject, w, baseY, shelfShift, camX, camY)
      val isActive = subject == active
      Box(
        modifier = Modifier
          .offset {
            IntOffset((p.x - labelHalf).roundToInt(), (p.y - 172f - if (isActive) 8f else 0f).roundToInt())
          }
          .width(120.dp),
        contentAlignment = Alignment.Center,
      ) {
        VlPill(
          text = stringResource(subject.labelRes),
          containerColor = if (isActive) VlColors.Sun else VlColors.Paper,
          textStyle = MaterialTheme.typography.labelMedium,
        )
      }
    }

    VlCard(
      modifier = Modifier
        .align(Alignment.TopStart)
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(VlSpacing.screen)
        .width(224.dp),
    ) {
      Column(modifier = Modifier.padding(VlSpacing.md)) {
        Text(
          text = stringResource(R.string.home_title),
          style = MaterialTheme.typography.headlineMedium,
          color = VlColors.Ink,
        )
        Text(
          text = stringResource(R.string.home_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = VlColors.Muted,
        )
      }
    }

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(top = 100.dp),
      contentAlignment = Alignment.Center,
    ) {
      VlPill(
        text = stringResource(R.string.home_now_looking, stringResource(active.labelRes)),
        containerColor = VlColors.Cream,
        textStyle = MaterialTheme.typography.labelMedium,
      )
    }

    VlSecondaryButton(
      text = stringResource(if (look.motionEnabled && look.hasSensor) R.string.home_motion_on else R.string.home_motion_off),
      onClick = onToggleMotion,
      modifier = Modifier
        .align(Alignment.TopEnd)
        .windowInsetsPadding(WindowInsets.statusBars)
        .padding(VlSpacing.screen),
      containerColor = VlColors.Paper,
      textStyle = MaterialTheme.typography.labelMedium,
    )

    Column(
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(horizontal = VlSpacing.screen, vertical = VlSpacing.md),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(VlSpacing.sm),
    ) {
      VlPill(
        text = stringResource(if (look.motionEnabled && look.hasSensor) R.string.home_motion_hint else R.string.home_drag_hint),
        containerColor = VlColors.Cream,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        VlIconButton(label = stringResource(R.string.home_previous), onClick = { onNavigate(-1) }) {
          Text("←", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.width(VlSpacing.sm))
        VlPrimaryButton(
          text = stringResource(R.string.home_choose_subject),
          onClick = onOpenPicker,
          modifier = Modifier.width(190.dp),
          textStyle = MaterialTheme.typography.labelLarge,
        )
        Spacer(Modifier.width(VlSpacing.sm))
        VlIconButton(label = stringResource(R.string.home_next), onClick = { onNavigate(1) }) {
          Text("→", style = MaterialTheme.typography.titleLarge)
        }
      }
    }

    if (ui.showSubjectPicker) {
      VlBottomSheet(
        title = stringResource(R.string.home_choose_subject),
        closeLabel = stringResource(R.string.home_close),
        onDismiss = onClosePicker,
      ) {
        Text(
          text = stringResource(R.string.home_tap_hint),
          style = MaterialTheme.typography.bodyLarge,
          color = VlColors.Muted,
        )
        for (subject in HomeSubject.entries) {
          VlChoiceRow(
            title = stringResource(subject.labelRes),
            subtitle = stringResource(subject.hintRes),
            color = subjectColor(subject),
            onClick = {
              onClosePicker()
              onSubjectSelected(subject)
            },
          )
        }
      }
    }
  }
}

private data class PlacePos(val x: Float, val y: Float)

private fun subjectPosition(subject: HomeSubject, w: Float, baseY: Float, shelfShift: Float, camX: Float, camY: Float): PlacePos {
  val yaw = subject.yawDeg / YAW_SCALE
  val stagger = when (subject) {
    HomeSubject.PHYSICS -> -10f
    HomeSubject.CHEMISTRY -> 12f
    HomeSubject.BIOLOGY -> -16f
    HomeSubject.MATHS -> 12f
    HomeSubject.SHOW_LEARN -> -10f
  }
  return PlacePos(w / 2f + yaw * shelfShift - camX, baseY + stagger - camY * 0.25f)
}

private fun subjectAt(
  offset: Offset,
  w: Float,
  baseY: Float,
  shelfShift: Float,
  camX: Float,
  camY: Float,
  radiusPx: Float,
): HomeSubject? {
  var best: HomeSubject? = null
  var bestDistance = radiusPx * radiusPx
  for (subject in HomeSubject.entries) {
    val p = subjectPosition(subject, w, baseY, shelfShift, camX, camY)
    val dx = offset.x - p.x
    val dy = offset.y - (p.y - 64f)
    val distance = dx * dx + dy * dy
    if (distance < bestDistance) {
      bestDistance = distance
      best = subject
    }
  }
  return best
}

private fun nearestSubject(
  w: Float,
  baseY: Float,
  shelfShift: Float,
  camX: Float,
  camY: Float,
  radiusPx: Float,
): HomeSubject? {
  var best: HomeSubject? = null
  var bestDx = radiusPx
  for (subject in HomeSubject.entries) {
    val p = subjectPosition(subject, w, baseY, shelfShift, camX, camY)
    val dx = abs(p.x - w / 2f)
    if (dx < bestDx) {
      bestDx = dx
      best = subject
    }
  }
  return best
}

private fun DrawScope.drawRoom(w: Float, h: Float, camX: Float, camY: Float, t: Float, animate: Boolean) {
  drawRect(VlColors.Cream, size = Size(w, h))
  val windowW = w * 0.23f
  val windowH = h * 0.18f
  drawWindow(w * 0.10f + camX * 0.04f, h * 0.17f + camY * 0.03f, windowW, windowH, t, animate)
  drawWindow(w * 0.67f + camX * 0.04f, h * 0.14f + camY * 0.03f, windowW, windowH, t + 1.8f, animate)

  val floorTop = h * 0.70f
  drawRect(VlColors.Sun.copy(alpha = 0.10f), topLeft = Offset(0f, floorTop), size = Size(w, h - floorTop))
  drawLine(VlColors.Ink.copy(alpha = 0.22f), Offset(0f, floorTop), Offset(w, floorTop), strokeWidth = 3f)
  for (i in 1..5) {
    val y = floorTop + i * (h - floorTop) / 6f
    drawLine(VlColors.Muted.copy(alpha = 0.16f), Offset(0f, y), Offset(w, y), strokeWidth = 2f)
  }
  drawOval(
    VlColors.Sky.copy(alpha = 0.22f),
    topLeft = Offset(w * 0.05f, h * 0.73f),
    size = Size(w * 0.90f, h * 0.22f),
  )
  drawOval(
    VlColors.Ink.copy(alpha = 0.32f),
    topLeft = Offset(w * 0.05f, h * 0.73f),
    size = Size(w * 0.90f, h * 0.22f),
    style = Stroke(3f),
  )

  val plankY = h * 0.63f + camY * 0.04f
  drawRoundRect(VlColors.Sun.copy(alpha = 0.30f), topLeft = Offset(-20f, plankY), size = Size(w + 40f, 16f), cornerRadius = CornerRadius(8f))
  drawRoundRect(VlColors.Ink.copy(alpha = 0.45f), topLeft = Offset(-20f, plankY), size = Size(w + 40f, 16f), cornerRadius = CornerRadius(8f), style = Stroke(2.5f))
}

private fun DrawScope.drawWindow(x: Float, y: Float, w: Float, h: Float, t: Float, animate: Boolean) {
  drawRoundRect(VlColors.Ink.copy(alpha = 0.20f), topLeft = Offset(x + 5f, y + 5f), size = Size(w, h), cornerRadius = CornerRadius(18f))
  drawRoundRect(VlColors.Sky, topLeft = Offset(x, y), size = Size(w, h), cornerRadius = CornerRadius(18f))
  drawRoundRect(VlColors.Ink, topLeft = Offset(x, y), size = Size(w, h), cornerRadius = CornerRadius(18f), style = Stroke(3f))
  drawLine(VlColors.Ink, Offset(x + w / 2f, y), Offset(x + w / 2f, y + h), strokeWidth = 3f)
  drawLine(VlColors.Ink, Offset(x, y + h / 2f), Offset(x + w, y + h / 2f), strokeWidth = 3f)
  val drift = if (animate) sin(t) * w * 0.04f else 0f
  drawCircle(VlColors.Sun, radius = h * 0.13f, center = Offset(x + w * 0.74f + drift, y + h * 0.26f))
  drawCircle(VlColors.Paper, radius = h * 0.10f, center = Offset(x + w * 0.28f - drift, y + h * 0.34f))
  drawCircle(VlColors.Paper, radius = h * 0.13f, center = Offset(x + w * 0.39f - drift, y + h * 0.31f))
  drawRoundRect(VlColors.Paper, topLeft = Offset(x + w * 0.18f - drift, y + h * 0.34f), size = Size(w * 0.36f, h * 0.11f), cornerRadius = CornerRadius(h * 0.06f))
  drawRoundRect(VlColors.Cream, topLeft = Offset(x - 8f, y + h - 4f), size = Size(w + 16f, 14f), cornerRadius = CornerRadius(7f))
  drawRoundRect(VlColors.Ink, topLeft = Offset(x - 8f, y + h - 4f), size = Size(w + 16f, 14f), cornerRadius = CornerRadius(7f), style = Stroke(2.5f))
}

private fun DrawScope.drawShelf(subject: HomeSubject, x: Float, y: Float, active: Boolean, t: Float, animate: Boolean) {
  val scale = if (active) 1.06f else 1f
  val cardW = 100f * scale
  val cardH = 128f * scale
  val left = x - cardW / 2f
  val top = y - cardH
  val color = subjectColor(subject)

  if (active) {
    drawCircle(VlColors.Sun.copy(alpha = 0.28f), radius = 78f * scale, center = Offset(x, y - cardH * 0.52f))
    drawRoundRect(
      VlColors.Sun,
      topLeft = Offset(left + cardW + 4f, top + 24f),
      size = Size(30f, 78f),
      cornerRadius = CornerRadius(8f),
    )
    drawRoundRect(
      VlColors.Ink,
      topLeft = Offset(left + cardW + 4f, top + 24f),
      size = Size(30f, 78f),
      cornerRadius = CornerRadius(8f),
      style = Stroke(3f),
    )
  }

  drawRoundRect(VlColors.Ink.copy(alpha = 0.22f), topLeft = Offset(left + 5f, top + 5f), size = Size(cardW, cardH), cornerRadius = CornerRadius(18f))
  drawRoundRect(color, topLeft = Offset(left, top), size = Size(cardW, cardH), cornerRadius = CornerRadius(18f))
  drawRoundRect(VlColors.Ink, topLeft = Offset(left, top), size = Size(cardW, cardH), cornerRadius = CornerRadius(18f), style = Stroke(3f))
  drawRoundRect(VlColors.Paper, topLeft = Offset(left + 8f, top + 8f), size = Size(cardW - 16f, 24f), cornerRadius = CornerRadius(10f))
  drawRoundRect(VlColors.Ink, topLeft = Offset(left + 8f, top + 8f), size = Size(cardW - 16f, 24f), cornerRadius = CornerRadius(10f), style = Stroke(2f))
  drawRoundRect(VlColors.Cream, topLeft = Offset(left + 12f, y - 20f), size = Size(cardW - 24f, 16f), cornerRadius = CornerRadius(8f))
  drawRoundRect(VlColors.Ink, topLeft = Offset(left + 12f, y - 20f), size = Size(cardW - 24f, 16f), cornerRadius = CornerRadius(8f), style = Stroke(2.5f))

  drawShelfIcon(subject, x, top + 70f * scale, t, animate, scale)
}

private fun DrawScope.drawShelfIcon(subject: HomeSubject, x: Float, y: Float, t: Float, animate: Boolean, scale: Float) {
  when (subject) {
    HomeSubject.PHYSICS -> {
      val pivot = y - 30f * scale
      val angle = if (animate) sin(t * 1.4f) * 0.55f else 0.25f
      val length = 44f * scale
      drawLine(VlColors.Ink, Offset(x - 26f * scale, pivot), Offset(x + 26f * scale, pivot), strokeWidth = 4f, cap = StrokeCap.Round)
      drawLine(VlColors.Ink, Offset(x, pivot), Offset(x + sin(angle) * length, pivot + cos(angle) * length), strokeWidth = 3f, cap = StrokeCap.Round)
      drawCircle(VlColors.Sun, radius = 11f * scale, center = Offset(x + sin(angle) * length, pivot + cos(angle) * length))
      drawCircle(VlColors.Ink, radius = 11f * scale, center = Offset(x + sin(angle) * length, pivot + cos(angle) * length), style = Stroke(2.5f))
    }
    HomeSubject.CHEMISTRY -> {
      drawRoundRect(VlColors.Paper, topLeft = Offset(x - 22f * scale, y - 30f * scale), size = Size(44f * scale, 56f * scale), cornerRadius = CornerRadius(8f))
      drawRoundRect(VlColors.Grass, topLeft = Offset(x - 18f * scale, y), size = Size(36f * scale, 22f * scale), cornerRadius = CornerRadius(6f))
      drawRoundRect(VlColors.Ink, topLeft = Offset(x - 22f * scale, y - 30f * scale), size = Size(44f * scale, 56f * scale), cornerRadius = CornerRadius(8f), style = Stroke(3f))
      val bubbles = if (animate) 3 else 1
      for (i in 0 until bubbles) {
        val bubbleY = y - ((t * 18f + i * 14f) % 38f)
        drawCircle(VlColors.Paper, radius = 3f * scale, center = Offset(x - 8f * scale + i * 8f * scale, bubbleY))
      }
    }
    HomeSubject.BIOLOGY -> {
      drawLine(VlColors.GrassDeep, Offset(x, y + 26f * scale), Offset(x, y - 34f * scale), strokeWidth = 6f, cap = StrokeCap.Round)
      drawLeafShape(x - 16f * scale, y - 4f * scale, 22f * scale, -0.5f)
      drawLeafShape(x + 16f * scale, y - 16f * scale, 22f * scale, 0.5f)
      drawCircle(VlColors.Berry, radius = 13f * scale, center = Offset(x, y - 34f * scale))
      drawCircle(VlColors.Sun, radius = 5f * scale, center = Offset(x, y - 34f * scale))
    }
    HomeSubject.MATHS -> {
      drawRoundRect(VlColors.Violet, topLeft = Offset(x - 34f * scale, y - 30f * scale), size = Size(32f * scale, 32f * scale), cornerRadius = CornerRadius(7f))
      drawRoundRect(VlColors.Violet, topLeft = Offset(x + 2f * scale, y - 30f * scale), size = Size(32f * scale, 32f * scale), cornerRadius = CornerRadius(7f))
      drawLine(VlColors.Paper, Offset(x - 26f * scale, y - 14f * scale), Offset(x - 10f * scale, y - 14f * scale), strokeWidth = 3f, cap = StrokeCap.Round)
      drawCircle(VlColors.Paper, radius = 7f * scale, center = Offset(x + 18f * scale, y - 14f * scale))
      drawRoundRect(VlColors.Violet, topLeft = Offset(x - 16f * scale, y + 8f * scale), size = Size(32f * scale, 30f * scale), cornerRadius = CornerRadius(7f))
      drawLine(VlColors.Paper, Offset(x - 24f * scale, y + 23f * scale), Offset(x - 8f * scale, y + 23f * scale), strokeWidth = 3f, cap = StrokeCap.Round)
      drawLine(VlColors.Paper, Offset(x - 16f * scale, y + 15f * scale), Offset(x - 16f * scale, y + 31f * scale), strokeWidth = 3f, cap = StrokeCap.Round)
    }
    HomeSubject.SHOW_LEARN -> {
      drawRoundRect(VlColors.Berry, topLeft = Offset(x - 32f * scale, y - 22f * scale), size = Size(64f * scale, 46f * scale), cornerRadius = CornerRadius(10f))
      drawRoundRect(VlColors.Ink, topLeft = Offset(x - 32f * scale, y - 22f * scale), size = Size(64f * scale, 46f * scale), cornerRadius = CornerRadius(10f), style = Stroke(3f))
      drawCircle(VlColors.Paper, radius = 15f * scale, center = Offset(x, y))
      drawCircle(VlColors.SkyDeep, radius = 8f * scale, center = Offset(x, y))
      drawCircle(VlColors.Sun, radius = 4f * scale, center = Offset(x + 20f * scale, y - 12f * scale))
    }
  }
}

private fun DrawScope.drawLeafShape(x: Float, y: Float, size: Float, angle: Float) {
  rotate((angle * 180f / PI).toFloat(), Offset(x, y)) {
    drawOval(VlColors.Grass, topLeft = Offset(x - size * 0.45f, y - size), size = Size(size * 0.9f, size * 1.8f))
    drawLine(VlColors.GrassDeep, Offset(x, y - size * 0.7f), Offset(x, y + size * 0.6f), strokeWidth = 2f)
  }
}

private fun DrawScope.drawWorkbench(x: Float, y: Float, subject: HomeSubject, t: Float, animate: Boolean) {
  val color = subjectColor(subject)
  drawLine(VlColors.Ink, Offset(x - 52f, y + 24f), Offset(x - 52f, y + 78f), strokeWidth = 6f, cap = StrokeCap.Round)
  drawLine(VlColors.Ink, Offset(x + 52f, y + 24f), Offset(x + 52f, y + 78f), strokeWidth = 6f, cap = StrokeCap.Round)
  drawRoundRect(VlColors.Ink.copy(alpha = 0.20f), topLeft = Offset(x - 82f + 5f, y - 4f + 5f), size = Size(164f, 30f), cornerRadius = CornerRadius(12f))
  drawRoundRect(VlColors.Paper, topLeft = Offset(x - 82f, y - 4f), size = Size(164f, 30f), cornerRadius = CornerRadius(12f))
  drawRoundRect(VlColors.Ink, topLeft = Offset(x - 82f, y - 4f), size = Size(164f, 30f), cornerRadius = CornerRadius(12f), style = Stroke(3f))

  val pivotY = y - 116f
  drawLine(VlColors.Ink, Offset(x - 28f, pivotY), Offset(x + 28f, pivotY), strokeWidth = 5f, cap = StrokeCap.Round)
  val angle = if (animate) sin(t * 1.1f) * 0.6f else 0.35f
  val length = 78f
  val bobX = x + sin(angle) * length
  val bobY = pivotY + cos(angle) * length
  drawLine(VlColors.Ink, Offset(x, pivotY), Offset(bobX, bobY), strokeWidth = 4f, cap = StrokeCap.Round)
  drawCircle(color, radius = 18f, center = Offset(bobX, bobY))
  drawCircle(VlColors.Ink, radius = 18f, center = Offset(bobX, bobY), style = Stroke(3f))
}

private fun DrawScope.drawReticle(x: Float, y: Float, active: Boolean) {
  val color = if (active) VlColors.Coral else VlColors.Ink
  drawCircle(VlColors.Paper.copy(alpha = 0.80f), radius = 30f, center = Offset(x, y))
  drawCircle(color, radius = 26f, center = Offset(x, y), style = Stroke(4f))
  drawLine(color, Offset(x - 12f, y), Offset(x + 12f, y), strokeWidth = 3f, cap = StrokeCap.Round)
  drawLine(color, Offset(x, y - 12f), Offset(x, y + 12f), strokeWidth = 3f, cap = StrokeCap.Round)
}

private fun subjectColor(subject: HomeSubject): Color = when (subject) {
  HomeSubject.PHYSICS -> VlColors.Physics
  HomeSubject.CHEMISTRY -> VlColors.Chemistry
  HomeSubject.BIOLOGY -> VlColors.Biology
  HomeSubject.MATHS -> VlColors.Maths
  HomeSubject.SHOW_LEARN -> VlColors.ShowLearn
}
