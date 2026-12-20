package `in`.synacle.vigyanlens.feature.lab.impl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.synacle.vigyanlens.core.designsystem.api.VlColors
import `in`.synacle.vigyanlens.core.designsystem.api.VlSecondaryButton
import kotlin.math.sin

/**
 * Interactive vector simulations for the Chemistry Learn, Predict, Ghost, Setup and Explore pages.
 * All particle arrays are pre-allocated once per composable instance (no per-frame allocation).
 */
@Composable
internal fun LimeGlassView(
  milkiness: Float,
  settled: Float = 0f,
  bubbling: Boolean = false,
  stirring: Boolean = false,
  height: Dp = 180.dp,
  showCross: Boolean = false,
) {
  val haptics = LocalHapticFeedback.current
  var tapBoost by remember { mutableFloatStateOf(0f) }
  var phase by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(bubbling, stirring, tapBoost > 0f) {
    if (!bubbling && !stirring && tapBoost <= 0f) return@LaunchedEffect
    var last = 0L
    while (true) {
      withFrameNanos { ns ->
        val dt = if (last == 0L) 0.016f else ((ns - last) / 1e9f).coerceIn(0f, 0.08f)
        last = ns
        phase += dt
        if (tapBoost > 0f) tapBoost = (tapBoost - dt * 0.9f).coerceAtLeast(0f)
      }
    }
  }
  val specksX = remember { FloatArray(42) { ((it * 37) % 100) / 100f } }
  val specksY = remember { FloatArray(42) { ((it * 53) % 100) / 100f } }
  Canvas(
    Modifier
      .fillMaxWidth()
      .height(height)
      .clip(RoundedCornerShape(16.dp))
      .background(VlColors.Cream)
      .clickable {
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        tapBoost = 1f
      },
  ) {
    val cx = size.width / 2f
    val gw = size.width * 0.34f
    val gh = size.height * 0.72f
    val gx = cx - gw / 2f
    val gy = size.height * 0.14f

    // Cross card behind the glass
    if (showCross) {
      val cw = gw * 1.18f
      val ch = gh * 0.86f
      drawRoundRect(Color.White, Offset(cx - cw / 2f, gy - 8f), Size(cw, ch), CornerRadius(8f))
      drawRoundRect(VlColors.Ink.copy(alpha = 0.25f), Offset(cx - cw / 2f, gy - 8f), Size(cw, ch), CornerRadius(8f), style = Stroke(2f))
      val crossAlpha = (1f - milkiness * 0.92f).coerceIn(0.08f, 1f)
      val cr = gw * 0.20f
      val ccy = gy + gh * 0.50f
      drawLine(Color.Black.copy(alpha = crossAlpha), Offset(cx - cr, ccy - cr), Offset(cx + cr, ccy + cr), 12f, StrokeCap.Round)
      drawLine(Color.Black.copy(alpha = crossAlpha), Offset(cx + cr, ccy - cr), Offset(cx - cr, ccy + cr), 12f, StrokeCap.Round)
    }

    // Water fill
    val liquidTop = gy + gh * 0.22f
    val liquidH = gh * 0.75f
    drawRoundRect(
      color = Color(0xFFD5EFFF).copy(alpha = 0.72f),
      topLeft = Offset(gx + 6f, liquidTop),
      size = Size(gw - 12f, liquidH),
      cornerRadius = CornerRadius(12f),
    )

    // Rising milkiness overlay
    val m = milkiness.coerceIn(0f, 1f)
    if (m > 0.01f) {
      drawRoundRect(
        color = Color.White.copy(alpha = m * 0.82f * (1f - settled * 0.55f)),
        topLeft = Offset(gx + 6f, liquidTop),
        size = Size(gw - 12f, liquidH),
        cornerRadius = CornerRadius(12f),
      )
    }

    // Settled white chalk layer
    if (settled > 0.02f) {
      val layerH = liquidH * 0.26f * settled.coerceIn(0f, 1f)
      drawRoundRect(
        color = Color(0xFFF7F7F5),
        topLeft = Offset(gx + 6f, liquidTop + liquidH - layerH),
        size = Size(gw - 12f, layerH),
        cornerRadius = CornerRadius(8f),
      )
    }

    // Pre-allocated precipitate specks
    val speckCount = (m * specksX.size).toInt()
    for (i in 0 until speckCount) {
      val swirl = if (stirring) sin(phase * 4f + i) * 10f else 0f
      val sx = (gx + 14f + specksX[i] * (gw - 28f) + swirl).coerceIn(gx + 10f, gx + gw - 10f)
      val baseY = liquidTop + 8f + specksY[i] * (liquidH - 18f)
      val sy = baseY + (liquidTop + liquidH - 8f - baseY) * (settled * 0.9f)
      drawCircle(Color.White.copy(alpha = 0.9f), radius = 3.5f, center = Offset(sx, sy))
      drawCircle(VlColors.Muted.copy(alpha = 0.22f), radius = 3.5f, center = Offset(sx, sy), style = Stroke(0.8f))
    }

    // Straw + bubbles (tap the glass for an instant bubble burst!)
    if (bubbling || tapBoost > 0.05f) {
      drawLine(VlColors.Coral, Offset(gx + gw * 0.30f, gy - 16f), Offset(gx + gw * 0.42f, liquidTop + liquidH - 18f), 8f, StrokeCap.Round)
      for (b in 0..4) {
        val progress = ((phase * (0.9f + tapBoost) + b * 0.21f) % 1f)
        val bx = gx + gw * 0.42f + sin(progress * 8f + b) * 12f
        val by = liquidTop + liquidH - 18f - progress * (liquidH - 22f)
        drawCircle(Color.White.copy(alpha = 0.85f), 5f + b + tapBoost * 3f, Offset(bx, by), style = Stroke(2f))
      }
    }

    // Glass outline & highlight
    drawRoundRect(VlColors.Ink, Offset(gx, gy), Size(gw, gh), CornerRadius(14f), style = Stroke(5f))
    drawLine(Color.White.copy(alpha = 0.7f), Offset(gx + 12f, gy + 16f), Offset(gx + 12f, gy + gh - 20f), 6f, StrokeCap.Round)
  }
}

@Composable
internal fun LimeConceptSim(id: String) {
  var co2 by remember(id) { mutableFloatStateOf(0.6f) }
  var settled by remember(id) { mutableFloatStateOf(0f) }
  var stirring by remember(id) { mutableStateOf(false) }
  when (id) {
    "co2_test", "reaction_precipitate" -> {
      LimeGlassView(milkiness = co2, bubbling = true, showCross = true)
      Text("Add CO₂: ${(co2 * 100).toInt()}% cloudy — watch the black cross fade.", style = MaterialTheme.typography.labelLarge, color = VlColors.Ink)
      Slider(co2, { co2 = it }, valueRange = 0f..1f)
    }
    "settling" -> {
      LimeGlassView(milkiness = 0.85f, settled = settled, showCross = false)
      Text("Time standing still: ${(settled * 100).toInt()}% settled to the bottom.", style = MaterialTheme.typography.labelLarge, color = VlColors.Ink)
      Slider(settled, { settled = it }, valueRange = 0f..1f)
    }
    "stirring" -> {
      LimeGlassView(milkiness = 0.85f, settled = if (stirring) 0.1f else 0.9f, stirring = stirring)
      VlSecondaryButton(if (stirring) "Stop stirring" else "Stir the settled specs", { stirring = !stirring }, Modifier.fillMaxWidth())
    }
    "clearing" -> {
      var excess by remember { mutableFloatStateOf(0.5f) }
      // Peaks milky in the middle, clears again at high excess CO2
      val milk = if (excess < 0.5f) excess * 2f else (1f - (excess - 0.5f) * 2f)
      LimeGlassView(milkiness = milk.coerceIn(0f, 1f), bubbling = true, showCross = true)
      Text(
        if (excess < 0.5f) "CO₂ forming calcium carbonate (turns milky)." else "Extra CO₂ dissolving the solid into calcium hydrogencarbonate (clears again).",
        style = MaterialTheme.typography.labelLarge,
        color = VlColors.Ink,
      )
      Slider(excess, { excess = it }, valueRange = 0f..1f)
    }
    "eggshell", "baking_soda_vinegar" -> {
      LimeGlassView(milkiness = 0.9f, bubbling = true, showCross = false)
      Text("Rapid CO₂ bubbles cloud fresh lime water quickly.", style = MaterialTheme.typography.labelMedium, color = VlColors.Muted)
    }
    else -> {
      LimeGlassView(milkiness = 0.45f, bubbling = true, showCross = true)
    }
  }
}

/** Interactive balanced equation card: tap Ca, C, O, or H to inspect exact counts on both sides. */
@Composable
internal fun AtomBalanceCard() {
  val haptics = LocalHapticFeedback.current
  var selected by remember { mutableStateOf("O") }
  val explain = when (selected) {
    "Ca" -> "Calcium (Ca): 1 in Ca(OH)₂ = 1 in CaCO₃. Balanced!"
    "C" -> "Carbon (C): 1 in CO₂ = 1 in CaCO₃. Balanced!"
    "O" -> "Oxygen (O): 2 in Ca(OH)₂ + 2 in CO₂ = 4 left; 3 in CaCO₃ + 1 in H₂O = 4 right!"
    else -> "Hydrogen (H): 2 in Ca(OH)₂ = 2 in H₂O. Balanced!"
  }
  Column(
    Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
      .background(VlColors.Cream)
      .border(2.dp, VlColors.Ink, RoundedCornerShape(16.dp))
      .padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text("Ca(OH)₂ + CO₂ → CaCO₃ + H₂O", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold), color = VlColors.SkyDeep)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      AtomChip("Ca", "1 = 1", selected == "Ca") { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); selected = "Ca" }
      AtomChip("C", "1 = 1", selected == "C") { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); selected = "C" }
      AtomChip("O", "4 = 4", selected == "O") { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); selected = "O" }
      AtomChip("H", "2 = 2", selected == "H") { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); selected = "H" }
    }
    Text(explain, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = VlColors.GrassDeep)
    Text("Tap any atom chip above to check both sides.", style = MaterialTheme.typography.labelSmall, color = VlColors.Muted)
  }
}

@Composable
private fun AtomChip(sym: String, counts: String, active: Boolean, onClick: () -> Unit) {
  Column(
    Modifier
      .clip(RoundedCornerShape(12.dp))
      .background(if (active) VlColors.Sun else Color.White)
      .border(if (active) 3.dp else 2.dp, if (active) VlColors.Ink else VlColors.GrassDeep, RoundedCornerShape(12.dp))
      .clickable(onClick = onClick)
      .padding(horizontal = 12.dp, vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(sym, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = VlColors.Ink)
    Text(counts, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = VlColors.GrassDeep)
  }
}

/** Two animated side-by-side glass tubes comparing measured pace (copper) vs guessed pace (blue). */
@Composable
internal fun DualTubeGhostView(measuredBreaths: Float, guessBreaths: Float, height: Dp = 220.dp) {
  var t by remember { mutableFloatStateOf(0f) }
  LaunchedEffect(measuredBreaths, guessBreaths) {
    var last = 0L
    while (true) {
      withFrameNanos { ns ->
        if (last != 0L) t = (t + (ns - last) / 1e9f) % 6f
        last = ns
      }
    }
  }
  val mSafe = measuredBreaths.coerceAtLeast(1f)
  val gSafe = guessBreaths.coerceAtLeast(1f)
  val maxB = maxOf(mSafe, gSafe) * 1.15f
  val currentBreath = (t / 6f) * maxB
  val mMilk = (currentBreath / mSafe).coerceIn(0f, 1f)
  val gMilk = (currentBreath / gSafe).coerceIn(0f, 1f)
  Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFFFF7A2F)).padding(horizontal = 10.dp, vertical = 2.dp)) {
        Text("Measured: ${measuredBreaths.toInt()}", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
      }
      LimeGlassView(milkiness = mMilk, bubbling = mMilk < 1f, height = height - 28.dp, showCross = true)
    }
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF1B4FBF)).padding(horizontal = 10.dp, vertical = 2.dp)) {
        Text("Your guess: ${guessBreaths.toInt()}", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
      }
      LimeGlassView(milkiness = gMilk, bubbling = gMilk < 1f, height = height - 28.dp, showCross = true)
    }
  }
}

/** Simple clean vector diagram for each setup_guide[].picture key. */
@Composable
internal fun SetupPicture(key: String, modifier: Modifier = Modifier) {
  Canvas(
    modifier
      .fillMaxWidth()
      .height(110.dp)
      .clip(RoundedCornerShape(14.dp))
      .background(VlColors.Cream)
      .border(2.dp, VlColors.Ink.copy(alpha = 0.25f), RoundedCornerShape(14.dp)),
  ) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    when (key) {
      "glass_limewater" -> {
        drawRoundRect(Color(0xFFD5EFFF), Offset(cx - 28f, cy - 10f), Size(56f, 44f), CornerRadius(8f))
        drawRoundRect(VlColors.Ink, Offset(cx - 30f, cy - 28f), Size(60f, 64f), CornerRadius(10f), style = Stroke(4f))
      }
      "cross_card" -> {
        drawRoundRect(Color.White, Offset(cx - 40f, cy - 32f), Size(80f, 64f), CornerRadius(6f))
        drawRoundRect(VlColors.Ink, Offset(cx - 40f, cy - 32f), Size(80f, 64f), CornerRadius(6f), style = Stroke(3f))
        drawLine(Color.Black, Offset(cx - 18f, cy - 18f), Offset(cx + 18f, cy + 18f), 10f, StrokeCap.Round)
        drawLine(Color.Black, Offset(cx + 18f, cy - 18f), Offset(cx - 18f, cy + 18f), 10f, StrokeCap.Round)
      }
      "straw_blow" -> {
        drawRoundRect(Color(0xFFD5EFFF), Offset(cx - 24f, cy - 4f), Size(48f, 38f), CornerRadius(8f))
        drawRoundRect(VlColors.Ink, Offset(cx - 26f, cy - 20f), Size(52f, 56f), CornerRadius(8f), style = Stroke(4f))
        drawLine(VlColors.Coral, Offset(cx - 20f, cy - 44f), Offset(cx + 4f, cy + 20f), 8f, StrokeCap.Round)
        val arrow = Path().apply { moveTo(cx - 24f, cy - 40f); lineTo(cx - 10f, cy - 44f) }
        drawPath(arrow, VlColors.GrassDeep, style = Stroke(5f, cap = StrokeCap.Round))
      }
      "phone_stand" -> {
        drawRoundRect(VlColors.Ink, Offset(cx - 72f, cy - 28f), Size(32f, 56f), CornerRadius(6f), style = Stroke(4f))
        drawLine(VlColors.SkyDeep, Offset(cx - 34f, cy), Offset(cx + 34f, cy), 4f, StrokeCap.Round)
        drawRoundRect(Color(0xFFD5EFFF), Offset(cx + 38f, cy - 10f), Size(38f, 38f), CornerRadius(6f))
        drawRoundRect(VlColors.Ink, Offset(cx + 36f, cy - 26f), Size(42f, 56f), CornerRadius(8f), style = Stroke(4f))
      }
      "lighting_privacy" -> {
        drawCircle(VlColors.Sun, 22f, Offset(cx - 42f, cy))
        drawCircle(VlColors.Grass, 22f, Offset(cx + 42f, cy))
        drawCircle(Color.White, 8f, Offset(cx + 42f, cy))
      }
      "align_box" -> {
        drawRoundRect(Color.White, Offset(cx - 40f, cy - 30f), Size(80f, 60f), CornerRadius(6f))
        drawLine(Color.Black, Offset(cx - 14f, cy - 14f), Offset(cx + 14f, cy + 14f), 8f, StrokeCap.Round)
        drawLine(Color.Black, Offset(cx + 14f, cy - 14f), Offset(cx - 14f, cy + 14f), 8f, StrokeCap.Round)
        drawRoundRect(VlColors.GrassDeep, Offset(cx - 26f, cy - 26f), Size(52f, 52f), CornerRadius(6f), style = Stroke(4f))
      }
    }
  }
}
