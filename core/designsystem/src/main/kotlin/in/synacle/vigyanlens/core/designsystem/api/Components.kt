package `in`.synacle.vigyanlens.core.designsystem.api

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

fun Modifier.vlHardShadow(
  color: Color = VlColors.Ink,
  offset: Dp = VlShadow.card,
  radius: Dp = 22.dp,
): Modifier = drawBehind {
  val dy = offset.toPx()
  val corner = radius.toPx()
  drawRoundRect(
    color = color,
    topLeft = Offset(0f, dy),
    size = Size(size.width, (size.height - dy).coerceAtLeast(0f)),
    cornerRadius = CornerRadius(corner),
  )
}

@Composable
fun VlPrimaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  containerColor: Color = VlColors.Grass,
  contentColor: Color = VlColors.White,
  minHeight: Dp = VlSpacing.button,
  textStyle: TextStyle = MaterialTheme.typography.labelLarge,
  shape: Shape = VlShapes.pill,
  shadowRadius: Dp = 999.dp,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Button(
    onClick = onClick,
    modifier = modifier
      .height(minHeight)
      .vlHardShadow(offset = if (pressed) VlShadow.pressed else VlShadow.control, radius = shadowRadius),
    enabled = enabled,
    interactionSource = interaction,
    shape = shape,
    colors = ButtonDefaults.buttonColors(
      containerColor = containerColor,
      contentColor = contentColor,
      disabledContainerColor = VlColors.Muted,
      disabledContentColor = VlColors.Paper,
    ),
    border = androidx.compose.foundation.BorderStroke(VlStroke.control, VlColors.Ink),
    elevation = null,
    contentPadding = PaddingValues(horizontal = VlSpacing.lg),
  ) {
    Text(text, style = textStyle, textAlign = TextAlign.Center)
  }
}

@Composable
fun VlSecondaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  containerColor: Color = VlColors.Paper,
  contentColor: Color = VlColors.Ink,
  minHeight: Dp = VlSpacing.button,
  textStyle: TextStyle = MaterialTheme.typography.labelLarge,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Button(
    onClick = onClick,
    modifier = modifier
      .height(minHeight)
      .vlHardShadow(offset = if (pressed) VlShadow.pressed else VlShadow.control, radius = 999.dp),
    enabled = enabled,
    interactionSource = interaction,
    shape = VlShapes.pill,
    colors = ButtonDefaults.buttonColors(
      containerColor = containerColor,
      contentColor = contentColor,
      disabledContainerColor = VlColors.Cream,
      disabledContentColor = VlColors.Muted,
    ),
    border = androidx.compose.foundation.BorderStroke(VlStroke.control, VlColors.Ink),
    elevation = null,
    contentPadding = PaddingValues(horizontal = VlSpacing.lg),
  ) {
    Text(text, style = textStyle, textAlign = TextAlign.Center)
  }
}

@Composable
fun VlIconButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  containerColor: Color = VlColors.Paper,
  contentColor: Color = VlColors.Ink,
  content: @Composable () -> Unit,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Box(
    modifier = modifier
      .size(VlSpacing.touch)
      .vlHardShadow(offset = if (pressed) VlShadow.pressed else VlShadow.control, radius = 999.dp)
      .clip(VlShapes.pill)
      .background(if (enabled) containerColor else VlColors.Cream)
      .border(VlStroke.control, VlColors.Ink, VlShapes.pill)
      .clickable(
        interactionSource = interaction,
        indication = null,
        enabled = enabled,
        role = Role.Button,
        onClick = onClick,
      )
      .semantics(mergeDescendants = true) {
        role = Role.Button
        contentDescription = label
      },
    contentAlignment = Alignment.Center,
  ) {
    androidx.compose.material3.ProvideTextStyle(
      MaterialTheme.typography.titleLarge.copy(color = if (enabled) contentColor else VlColors.Muted),
    ) { content() }
  }
}

@Composable
fun VlPill(
  text: String,
  modifier: Modifier = Modifier,
  containerColor: Color = VlColors.Cream,
  contentColor: Color = VlColors.Ink,
  textStyle: TextStyle = MaterialTheme.typography.labelMedium,
) {
  Box(
    modifier = modifier
      .clip(VlShapes.pill)
      .background(containerColor)
      .border(VlStroke.control, VlColors.Ink, VlShapes.pill)
      .padding(horizontal = VlSpacing.md, vertical = VlSpacing.sm),
    contentAlignment = Alignment.Center,
  ) {
    Text(text, style = textStyle, color = contentColor, textAlign = TextAlign.Center, maxLines = 2)
  }
}

@Composable
fun VlCard(
  modifier: Modifier = Modifier,
  color: Color = VlColors.Paper,
  content: @Composable () -> Unit,
) {
  Box(
    modifier = modifier
      .vlHardShadow()
      .clip(VlShapes.medium)
      .background(color)
      .border(VlStroke.card, VlColors.Ink, VlShapes.medium),
  ) { content() }
}

@Composable
fun VlChoiceRow(
  title: String,
  subtitle: String,
  color: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val interaction = remember { MutableInteractionSource() }
  val pressed by interaction.collectIsPressedAsState()
  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(VlSpacing.button)
      .vlHardShadow(offset = if (pressed) VlShadow.pressed else VlShadow.control, radius = 22.dp)
      .clip(VlShapes.medium)
      .background(color)
      .border(VlStroke.control, VlColors.Ink, VlShapes.medium)
      .clickable(
        interactionSource = interaction,
        indication = null,
        role = Role.Button,
        onClick = onClick,
      )
      .semantics(mergeDescendants = true) {
        role = Role.Button
        contentDescription = "$title. $subtitle"
      }
      .padding(horizontal = VlSpacing.md),
    contentAlignment = Alignment.CenterStart,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(modifier = Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = VlColors.Ink, maxLines = 1)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = VlColors.Ink, maxLines = 1)
      }
      Spacer(Modifier.width(VlSpacing.sm))
      Box(
        modifier = Modifier
          .size(VlSpacing.touch)
          .clip(CircleShape)
          .background(VlColors.Paper.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
      ) {
        Text("→", style = MaterialTheme.typography.titleLarge, color = VlColors.Ink)
      }
    }
  }
}

@Composable
fun VlBottomSheet(
  title: String,
  closeLabel: String,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(VlColors.Ink.copy(alpha = 0.45f))
        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onDismiss),
      contentAlignment = Alignment.BottomCenter,
    ) {
      Surface(
        modifier = modifier
          .fillMaxWidth()
          .navigationBarsPadding(),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        color = VlColors.Cream,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
      ) {
        Column(modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = VlSpacing.sm),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              Modifier
                .size(width = 48.dp, height = 4.dp)
                .clip(VlShapes.pill)
                .background(VlColors.Muted),
            )
          }
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = VlSpacing.screen, vertical = VlSpacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = VlColors.Ink, maxLines = 1)
            VlIconButton(label = closeLabel, onClick = onDismiss, containerColor = VlColors.Paper) {
              Text("×", style = MaterialTheme.typography.titleLarge, color = VlColors.Ink)
            }
          }
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .verticalScroll(rememberScrollState())
              .padding(horizontal = VlSpacing.screen, vertical = VlSpacing.md),
            verticalArrangement = Arrangement.spacedBy(VlSpacing.md),
            content = content,
          )
        }
      }
    }
  }
}

@Composable
fun VlProgressBar(
  progress: Float,
  modifier: Modifier = Modifier,
  height: Dp = 14.dp,
  fill: Color = VlColors.Sun,
  track: Color = VlColors.Paper,
) {
  val fraction = progress.coerceIn(0f, 1f)
  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(height)
      .clip(VlShapes.pill)
      .background(track)
      .border(VlStroke.control, VlColors.Ink, VlShapes.pill),
  ) {
    Box(
      Modifier
        .fillMaxWidth(fraction)
        .height(height)
        .clip(VlShapes.pill)
        .background(fill),
    )
  }
}

@Composable
fun VlBanner(
  text: String,
  modifier: Modifier = Modifier,
  color: Color = VlColors.Coral,
  icon: String = "!",
  trailing: (@Composable () -> Unit)? = null,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .vlHardShadow(offset = VlShadow.control, radius = 22.dp)
      .clip(VlShapes.medium)
      .background(color)
      .border(VlStroke.control, VlColors.Ink, VlShapes.medium)
      .padding(VlSpacing.md),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(VlSpacing.sm)) {
      Box(
        Modifier
          .size(VlSpacing.touch)
          .clip(CircleShape)
          .background(VlColors.Paper.copy(alpha = 0.7f)),
        contentAlignment = Alignment.Center,
      ) {
        Text(icon, style = MaterialTheme.typography.titleMedium, color = VlColors.Ink)
      }
      Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        color = VlColors.Ink,
        modifier = Modifier.weight(1f),
      )
      trailing?.invoke()
    }
  }
}
