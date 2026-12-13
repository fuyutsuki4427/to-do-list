package com.fuyutsuki.todolist.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Immutable
data class LiubaiColors(
  val background: Color,
  val surface: Color,
  val surfaceSubtle: Color,
  val inkPrimary: Color,
  val inkSecondary: Color,
  val inkTertiary: Color,
  val hairline: Color,
  val pinnedIndicator: Color,
  val strikeLine: Color,
  val accentFill: Color,
  val accentOnFill: Color,
  val swipeWash: Color,
  val highlightTint: Color,
  val isDark: Boolean,
)

private val LightLiubaiColors = LiubaiColors(
  background = Color(0xFFF7F7F5),
  surface = Color(0xFFFFFFFF),
  surfaceSubtle = Color(0xFFEEEEEC),
  inkPrimary = Color(0xFF161618),
  inkSecondary = Color(0xFF6B6B70),
  inkTertiary = Color(0xFFA3A3A8),
  hairline = Color(0xFFE5E5E0),
  pinnedIndicator = Color(0xFF161618),
  strikeLine = Color(0xFF8C8C91),
  accentFill = Color(0xFF1A1A1C),
  accentOnFill = Color(0xFFF7F7F5),
  swipeWash = Color(0xFFEBEBE7),
  highlightTint = Color(0x18161618),
  isDark = false,
)

private val DarkLiubaiColors = LiubaiColors(
  background = Color(0xFF0F0F10),
  surface = Color(0xFF171719),
  surfaceSubtle = Color(0xFF212124),
  inkPrimary = Color(0xFFECECEA),
  inkSecondary = Color(0xFF8D8D93),
  inkTertiary = Color(0xFF545459),
  hairline = Color(0xFF252529),
  pinnedIndicator = Color(0xFFECECEA),
  strikeLine = Color(0xFF6E6E73),
  accentFill = Color(0xFFECECEA),
  accentOnFill = Color(0xFF0F0F10),
  swipeWash = Color(0xFF1E1E21),
  highlightTint = Color(0x24ECECEA),
  isDark = true,
)

val LocalLiubaiColors = staticCompositionLocalOf { LightLiubaiColors }

object LiubaiThemeTokens {
  val colors: LiubaiColors
    @Composable get() = LocalLiubaiColors.current
}

private val LightMaterialColors = lightColorScheme(
  primary = LightLiubaiColors.accentFill,
  onPrimary = LightLiubaiColors.accentOnFill,
  secondary = LightLiubaiColors.inkSecondary,
  onSecondary = LightLiubaiColors.surface,
  background = LightLiubaiColors.background,
  onBackground = LightLiubaiColors.inkPrimary,
  surface = LightLiubaiColors.surface,
  onSurface = LightLiubaiColors.inkPrimary,
  surfaceVariant = LightLiubaiColors.surfaceSubtle,
  onSurfaceVariant = LightLiubaiColors.inkSecondary,
  outline = LightLiubaiColors.hairline,
  outlineVariant = LightLiubaiColors.hairline,
)

private val DarkMaterialColors = darkColorScheme(
  primary = DarkLiubaiColors.accentFill,
  onPrimary = DarkLiubaiColors.accentOnFill,
  secondary = DarkLiubaiColors.inkSecondary,
  onSecondary = DarkLiubaiColors.surface,
  background = DarkLiubaiColors.background,
  onBackground = DarkLiubaiColors.inkPrimary,
  surface = DarkLiubaiColors.surface,
  onSurface = DarkLiubaiColors.inkPrimary,
  surfaceVariant = DarkLiubaiColors.surfaceSubtle,
  onSurfaceVariant = DarkLiubaiColors.inkSecondary,
  outline = DarkLiubaiColors.hairline,
  outlineVariant = DarkLiubaiColors.hairline,
)

private val LiubaiTypography = Typography(
  headlineMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Light,
    fontSize = 26.sp,
    lineHeight = 32.sp,
    letterSpacing = (-0.4).sp,
  ),
  titleMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 17.sp,
    lineHeight = 24.sp,
    letterSpacing = 0.sp,
  ),
  bodyLarge = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 16.sp,
    lineHeight = 24.sp,
    letterSpacing = 0.1.sp,
  ),
  bodyMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.1.sp,
  ),
  labelMedium = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.8.sp,
  ),
  labelSmall = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontWeight = FontWeight.Normal,
    fontSize = 11.sp,
    lineHeight = 14.sp,
    letterSpacing = 0.6.sp,
  ),
)

@Composable
fun LiubaiTheme(
  darkTheme: Boolean = isSystemInDarkTheme(),
  content: @Composable () -> Unit,
) {
  val palette = if (darkTheme) DarkLiubaiColors else LightLiubaiColors
  val materialScheme = if (darkTheme) DarkMaterialColors else LightMaterialColors

  CompositionLocalProvider(LocalLiubaiColors provides palette) {
    MaterialTheme(
      colorScheme = materialScheme,
      typography = LiubaiTypography,
      content = content,
    )
  }
}
