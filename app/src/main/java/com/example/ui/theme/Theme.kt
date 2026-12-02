package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.model.ReaderFontFamily
import com.example.model.ReaderThemeMode

@Immutable
data class ReaderPalette(
  val mode: ReaderThemeMode,
  val isDark: Boolean,
  val background: Color,
  val surface: Color,
  val surfaceHigh: Color,
  val textPrimary: Color,
  val textSecondary: Color,
  val accent: Color,
  val secondaryAccent: Color,
  val border: Color,
  val amberFilterTint: Color,
  val success: Color,
  val warmGlow: Color,
)

val LocalReaderPalette = staticCompositionLocalOf {
  ReaderThemeMode.WARM_PAPER.toPalette()
}

fun ReaderThemeMode.toPalette(): ReaderPalette =
  when (this) {
    ReaderThemeMode.WARM_PAPER ->
      ReaderPalette(
        mode = this,
        isDark = false,
        background = WarmPaperBg,
        surface = WarmPaperSurface,
        surfaceHigh = WarmPaperSurfaceHigh,
        textPrimary = WarmPaperText,
        textSecondary = WarmPaperTextSecondary,
        accent = WarmPaperPrimary,
        secondaryAccent = WarmPaperSecondary,
        border = WarmPaperBorder,
        amberFilterTint = WarmAmberFilterOverlay,
        success = SuccessSageLight,
        warmGlow = WarmPaperSecondary.copy(alpha = 0.14f),
      )
    ReaderThemeMode.SEPIA ->
      ReaderPalette(
        mode = this,
        isDark = false,
        background = SepiaBg,
        surface = SepiaSurface,
        surfaceHigh = SepiaSurfaceHigh,
        textPrimary = SepiaText,
        textSecondary = SepiaTextSecondary,
        accent = SepiaPrimary,
        secondaryAccent = SepiaSecondary,
        border = SepiaBorder,
        amberFilterTint = WarmAmberFilterOverlay,
        success = SuccessSageLight,
        warmGlow = SepiaSecondary.copy(alpha = 0.14f),
      )
    ReaderThemeMode.NIGHT ->
      ReaderPalette(
        mode = this,
        isDark = true,
        background = NightBg,
        surface = NightSurface,
        surfaceHigh = NightSurfaceHigh,
        textPrimary = NightText,
        textSecondary = NightTextSecondary,
        accent = NightPrimary,
        secondaryAccent = NightSecondary,
        border = NightBorder,
        amberFilterTint = WarmAmberFilterOverlay,
        success = SuccessSageDark,
        warmGlow = NightPrimary.copy(alpha = 0.12f),
      )
    ReaderThemeMode.OLED ->
      ReaderPalette(
        mode = this,
        isDark = true,
        background = OledBg,
        surface = OledSurface,
        surfaceHigh = OledSurfaceHigh,
        textPrimary = OledText,
        textSecondary = OledTextSecondary,
        accent = OledPrimary,
        secondaryAccent = OledSecondary,
        border = OledBorder,
        amberFilterTint = WarmAmberFilterOverlay,
        success = SuccessSageDark,
        warmGlow = OledPrimary.copy(alpha = 0.10f),
      )
  }

fun ReaderFontFamily.toComposeFontFamily(): FontFamily =
  when (this) {
    ReaderFontFamily.LITERATA -> LiterataFontFamily
    ReaderFontFamily.LORA -> LoraFontFamily
    ReaderFontFamily.BE_VIETNAM_PRO -> BeVietnamProFontFamily
    ReaderFontFamily.PLAYFAIR -> PlayfairFontFamily
  }

private fun ReaderPalette.toMaterialColorScheme(): ColorScheme =
  if (isDark) {
    darkColorScheme(
      primary = accent,
      onPrimary = if (mode == ReaderThemeMode.OLED) OledOnPrimary else NightOnPrimary,
      primaryContainer = surfaceHigh,
      onPrimaryContainer = textPrimary,
      secondary = secondaryAccent,
      onSecondary = background,
      secondaryContainer = surfaceHigh,
      onSecondaryContainer = textPrimary,
      background = background,
      onBackground = textPrimary,
      surface = surface,
      onSurface = textPrimary,
      surfaceVariant = surfaceHigh,
      onSurfaceVariant = textSecondary,
      outline = border,
      outlineVariant = border.copy(alpha = 0.6f),
    )
  } else {
    lightColorScheme(
      primary = accent,
      onPrimary = if (mode == ReaderThemeMode.SEPIA) SepiaOnPrimary else WarmPaperOnPrimary,
      primaryContainer = surfaceHigh,
      onPrimaryContainer = textPrimary,
      secondary = secondaryAccent,
      onSecondary = Color.White,
      secondaryContainer = surfaceHigh,
      onSecondaryContainer = textPrimary,
      background = background,
      onBackground = textPrimary,
      surface = surface,
      onSurface = textPrimary,
      surfaceVariant = surfaceHigh,
      onSurfaceVariant = textSecondary,
      outline = border,
      outlineVariant = border.copy(alpha = 0.6f),
    )
  }

private val AppShapes =
  Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
  )

@Composable
fun MucGiayTheme(
  themeMode: ReaderThemeMode = ReaderThemeMode.WARM_PAPER,
  content: @Composable () -> Unit,
) {
  val palette = themeMode.toPalette()
  CompositionLocalProvider(LocalReaderPalette provides palette) {
    MaterialTheme(
      colorScheme = palette.toMaterialColorScheme(),
      typography = AppTypography,
      shapes = AppShapes,
      content = content,
    )
  }
}
