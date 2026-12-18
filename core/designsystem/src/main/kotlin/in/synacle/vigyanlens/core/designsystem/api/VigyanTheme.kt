package `in`.synacle.vigyanlens.core.designsystem.api

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import `in`.synacle.vigyanlens.core.designsystem.R

object VlColors {
  val Ink = Color(0xFF1E2A3A)
  val Muted = Color(0xFF5B6B80)
  val Paper = Color(0xFFFFFFFF)
  val Cream = Color(0xFFFFF8E6)
  val Sky = Color(0xFF4FC3F7)
  val SkyDeep = Color(0xFF1E88E5)
  val Sun = Color(0xFFFFCC33)
  val Grass = Color(0xFF58CC02)
  val GrassDeep = Color(0xFF3F9A00)
  val Coral = Color(0xFFFF7A59)
  val Violet = Color(0xFF9B7BFF)
  val Berry = Color(0xFFFF5D8F)
  val White = Color(0xFFFFFFFF)
  val Black = Color(0xFF000000)

  val Physics = Sky
  val PhysicsDark = SkyDeep
  val Chemistry = Grass
  val ChemistryDark = GrassDeep
  val Biology = Sun
  val BiologyDark = Color(0xFFD99E00)
  val Maths = Violet
  val MathsDark = Color(0xFF6F4FCC)
  val ShowLearn = Berry
  val ShowLearnDark = Color(0xFFD63E71)
}

@Immutable
data class VlPalette(
  val ink: Color = VlColors.Ink,
  val muted: Color = VlColors.Muted,
  val paper: Color = VlColors.Paper,
  val cream: Color = VlColors.Cream,
  val sky: Color = VlColors.Sky,
  val skyDeep: Color = VlColors.SkyDeep,
  val sun: Color = VlColors.Sun,
  val grass: Color = VlColors.Grass,
  val grassDeep: Color = VlColors.GrassDeep,
  val coral: Color = VlColors.Coral,
  val violet: Color = VlColors.Violet,
  val berry: Color = VlColors.Berry,
)

val LocalVlPalette = staticCompositionLocalOf { VlPalette() }

object VlSpacing {
  val xs: Dp = 4.dp
  val sm: Dp = 8.dp
  val md: Dp = 14.dp
  val lg: Dp = 22.dp
  val xl: Dp = 32.dp
  val screen: Dp = 14.dp
  val touch: Dp = 56.dp
  val button: Dp = 60.dp
}

object VlStroke {
  val card: Dp = 3.dp
  val control: Dp = 2.dp
}

object VlShadow {
  val card: Dp = 5.dp
  val control: Dp = 3.dp
  val pressed: Dp = 1.dp
}

object VlShapes {
  val small = RoundedCornerShape(16.dp)
  val medium = RoundedCornerShape(22.dp)
  val large = RoundedCornerShape(28.dp)
  val pill = RoundedCornerShape(999.dp)
}

private val VlDisplayFont = FontFamily(Font(R.font.fredoka_variable))
private val VlBodyFont = FontFamily.SansSerif

val VlTypography = Typography(
  displayLarge = TextStyle(fontFamily = VlDisplayFont, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp),
  headlineLarge = TextStyle(fontFamily = VlDisplayFont, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
  headlineMedium = TextStyle(fontFamily = VlDisplayFont, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 27.sp),
  titleLarge = TextStyle(fontFamily = VlDisplayFont, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 27.sp),
  titleMedium = TextStyle(fontFamily = VlDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 23.sp),
  bodyLarge = TextStyle(fontFamily = VlBodyFont, fontWeight = FontWeight.Medium, fontSize = 17.sp, lineHeight = 24.sp),
  bodyMedium = TextStyle(fontFamily = VlBodyFont, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
  labelLarge = TextStyle(fontFamily = VlDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, lineHeight = 22.sp),
  labelMedium = TextStyle(fontFamily = VlDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
)

private val VlColorScheme: ColorScheme = lightColorScheme(
  primary = VlColors.Grass,
  onPrimary = VlColors.White,
  secondary = VlColors.SkyDeep,
  onSecondary = VlColors.White,
  tertiary = VlColors.Coral,
  onTertiary = VlColors.White,
  background = VlColors.Cream,
  onBackground = VlColors.Ink,
  surface = VlColors.Paper,
  onSurface = VlColors.Ink,
  surfaceVariant = VlColors.Cream,
  onSurfaceVariant = VlColors.Muted,
  outline = VlColors.Ink,
  error = VlColors.Berry,
  onError = VlColors.White,
)

@Composable
fun VigyanTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = VlColorScheme,
    typography = VlTypography,
    shapes = Shapes(small = VlShapes.small, medium = VlShapes.medium, large = VlShapes.large),
  ) {
    androidx.compose.runtime.CompositionLocalProvider(LocalVlPalette provides VlPalette()) {
      content()
    }
  }
}
