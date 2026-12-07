package com.example.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.example.data.model.DrxThemePreset

data class DrxExtendedColors(
  val isDark: Boolean,
  val secondaryBg: Color,
  val neonCyan: Color,
  val iceBlue: Color,
  val electricBlue: Color,
  val electricBlueDeep: Color,
  val silver: Color,
  val mutedText: Color,
  val cardSurface: Color,
  val elevatedSurface: Color,
  val glassBorder: Color,
  val glassBorderBright: Color,
  val optimalGreen: Color,
  val warningAmber: Color,
  val alertCrimson: Color,
  val themePreset: DrxThemePreset = DrxThemePreset.DRX_DEFAULT,
)

val LocalDrxColors = staticCompositionLocalOf {
  DrxExtendedColors(
    isDark = true,
    secondaryBg = GraphiteSecondary,
    neonCyan = AccentCyan,
    iceBlue = IceBlue,
    electricBlue = AccentBlue,
    electricBlueDeep = AccentBlueDeep,
    silver = MetallicSilver,
    mutedText = TextMuted,
    cardSurface = SurfacePrimary,
    elevatedSurface = SurfaceElevated,
    glassBorder = BorderHairline,
    glassBorderBright = BorderGlow,
    optimalGreen = SuccessMint,
    warningAmber = WarningAmber,
    alertCrimson = ErrorCoral,
    themePreset = DrxThemePreset.DRX_DEFAULT,
  )
}

@Composable
fun DrxGameTurboTheme(
  darkTheme: Boolean = true,
  themePreset: DrxThemePreset = DrxThemePreset.DRX_DEFAULT,
  customAccentArgb: Long = 0L,
  content: @Composable () -> Unit,
) {
  val effectiveDark = if (themePreset.isLightPaperStyle) false else darkTheme
  val customPrimary = if (customAccentArgb != 0L) Color(customAccentArgb.toInt()) else null
  val presetPrimary = customPrimary ?: Color(themePreset.primaryHex.toInt())
  val presetSecondary =
    customPrimary?.let {
      Color(
        red = (it.red * 0.75f + 0.25f).coerceIn(0f, 1f),
        green = (it.green * 0.85f + 0.15f).coerceIn(0f, 1f),
        blue = (it.blue * 0.90f + 0.10f).coerceIn(0f, 1f),
        alpha = 1f,
      )
    } ?: Color(themePreset.secondaryHex.toInt())

  val colorScheme =
    if (effectiveDark) {
      val bg = Color(themePreset.bgHex.toInt())
      val card = Color(themePreset.cardHex.toInt())
      val elevated =
        when (themePreset) {
          DrxThemePreset.DRX_DEFAULT -> SurfaceElevated
          DrxThemePreset.AMOLED_BLACK -> Color(0xFF141923)
          DrxThemePreset.PURPLE_NEON -> Color(0xFF1F1938)
          DrxThemePreset.RED_INFERNO -> Color(0xFF28151B)
          DrxThemePreset.MINIMAL_DARK -> Color(0xFF1E2430)
          DrxThemePreset.MANGA_DARK -> Color(0xFF20232C)
          DrxThemePreset.ANIME_NEON -> Color(0xFF1E143D)
          else -> SurfaceElevated
        }
      val secondaryBg =
        when (themePreset) {
          DrxThemePreset.DRX_DEFAULT -> GraphiteSecondary
          DrxThemePreset.AMOLED_BLACK -> Color(0xFF06080D)
          DrxThemePreset.MANGA_DARK -> Color(0xFF12141A)
          DrxThemePreset.ANIME_NEON -> Color(0xFF0E0922)
          else -> card.copy(alpha = 0.88f)
        }
      darkColorScheme(
        primary = presetPrimary,
        onPrimary = Color.White,
        primaryContainer = elevated,
        onPrimaryContainer = TextMain,
        secondary = presetSecondary,
        onSecondary = bg,
        secondaryContainer = elevated,
        onSecondaryContainer = presetSecondary,
        tertiary = SuccessMint,
        background = bg,
        onBackground = TextMain,
        surface = secondaryBg,
        onSurface = TextMain,
        surfaceVariant = card,
        onSurfaceVariant = TextSecondary,
        outline = if (themePreset == DrxThemePreset.MANGA_DARK) Color(0x38FFFFFF) else BorderHairline,
        error = ErrorCoral,
      )
    } else {
      val paperBg =
        if (themePreset.isLightPaperStyle) Color(themePreset.bgHex.toInt()) else LightCyberBg
      val paperCard =
        if (themePreset.isLightPaperStyle) Color(themePreset.cardHex.toInt()) else LightCyberSurface
      val paperElevated =
        when (themePreset) {
          DrxThemePreset.ANIME_SKETCH -> Color(0xFFEDE8DA)
          DrxThemePreset.HAND_DRAWN_CARTOON -> Color(0xFFFFF0D4)
          DrxThemePreset.MINIMAL_PAPER -> Color(0xFFE7EAE4)
          else -> LightCyberCard
        }
      val inkPrimary =
        when (themePreset) {
          DrxThemePreset.ANIME_SKETCH -> Color(0xFF1B1F2B)
          DrxThemePreset.HAND_DRAWN_CARTOON -> Color(0xFF1E1A16)
          DrxThemePreset.MINIMAL_PAPER -> Color(0xFF181C24)
          else -> TextPrimaryLight
        }
      val inkSecondary =
        when (themePreset) {
          DrxThemePreset.ANIME_SKETCH -> Color(0xFF4A5368)
          DrxThemePreset.HAND_DRAWN_CARTOON -> Color(0xFF5A4E44)
          else -> TextSecondaryLight
        }
      val paperBorder =
        if (themePreset.isSketchOutline) inkPrimary.copy(alpha = 0.28f) else LightCyberBorder

      lightColorScheme(
        primary = presetPrimary,
        onPrimary = Color.White,
        primaryContainer = paperElevated,
        onPrimaryContainer = inkPrimary,
        secondary = presetSecondary,
        onSecondary = Color.White,
        secondaryContainer = paperElevated,
        onSecondaryContainer = inkPrimary,
        tertiary = Color(0xFF1F9D68),
        background = paperBg,
        onBackground = inkPrimary,
        surface = paperCard,
        onSurface = inkPrimary,
        surfaceVariant = paperCard,
        onSurfaceVariant = inkSecondary,
        outline = paperBorder,
        error = Color(0xFFD64545),
      )
    }

  val extended =
    if (effectiveDark) {
      val card = Color(themePreset.cardHex.toInt())
      val secondaryBg =
        when (themePreset) {
          DrxThemePreset.DRX_DEFAULT -> GraphiteSecondary
          DrxThemePreset.AMOLED_BLACK -> Color(0xFF06080D)
          DrxThemePreset.MANGA_DARK -> Color(0xFF12141A)
          DrxThemePreset.ANIME_NEON -> Color(0xFF0E0922)
          else -> GraphiteSecondary
        }
      val elevated =
        when (themePreset) {
          DrxThemePreset.DRX_DEFAULT -> SurfaceElevated
          DrxThemePreset.AMOLED_BLACK -> Color(0xFF141923)
          DrxThemePreset.PURPLE_NEON -> Color(0xFF1F1938)
          DrxThemePreset.RED_INFERNO -> Color(0xFF28151B)
          DrxThemePreset.MINIMAL_DARK -> Color(0xFF1E2430)
          DrxThemePreset.MANGA_DARK -> Color(0xFF20232C)
          DrxThemePreset.ANIME_NEON -> Color(0xFF1E143D)
          else -> SurfaceElevated
        }
      val deepPrimary =
        Color(
          red = (presetPrimary.red * 0.70f).coerceIn(0f, 1f),
          green = (presetPrimary.green * 0.72f).coerceIn(0f, 1f),
          blue = (presetPrimary.blue * 0.85f).coerceIn(0f, 1f),
          alpha = 1f,
        )
      val iceAccent =
        if (themePreset == DrxThemePreset.DRX_DEFAULT && customPrimary == null) IceBlue
        else Color(
          red = (presetSecondary.red * 0.55f + 0.45f).coerceIn(0f, 1f),
          green = (presetSecondary.green * 0.55f + 0.45f).coerceIn(0f, 1f),
          blue = (presetSecondary.blue * 0.55f + 0.45f).coerceIn(0f, 1f),
          alpha = 1f,
        )
      DrxExtendedColors(
        isDark = true,
        secondaryBg = secondaryBg,
        neonCyan = presetSecondary,
        iceBlue = iceAccent,
        electricBlue = presetPrimary,
        electricBlueDeep = deepPrimary,
        silver = MetallicSilver,
        mutedText = TextMuted,
        cardSurface = card,
        elevatedSurface = elevated,
        glassBorder = if (themePreset == DrxThemePreset.MANGA_DARK) Color(0x36FFFFFF) else BorderHairline,
        glassBorderBright = presetSecondary.copy(alpha = 0.34f),
        optimalGreen = SuccessMint,
        warningAmber = WarningAmber,
        alertCrimson = ErrorCoral,
        themePreset = themePreset,
      )
    } else {
      val paperSurface =
        if (themePreset.isLightPaperStyle) Color(themePreset.cardHex.toInt()) else LightCyberSurface
      val paperSecondaryBg =
        when (themePreset) {
          DrxThemePreset.ANIME_SKETCH -> Color(0xFFEDE8DA)
          DrxThemePreset.HAND_DRAWN_CARTOON -> Color(0xFFFFF0D4)
          DrxThemePreset.MINIMAL_PAPER -> Color(0xFFE7EAE4)
          else -> LightCyberCard
        }
      val paperBorder =
        if (themePreset.isSketchOutline) Color(0x3D1B1F2B) else LightCyberBorder
      DrxExtendedColors(
        isDark = false,
        secondaryBg = paperSecondaryBg,
        neonCyan = presetSecondary,
        iceBlue = presetPrimary,
        electricBlue = presetPrimary,
        electricBlueDeep = Color(
          red = (presetPrimary.red * 0.78f).coerceIn(0f, 1f),
          green = (presetPrimary.green * 0.78f).coerceIn(0f, 1f),
          blue = (presetPrimary.blue * 0.78f).coerceIn(0f, 1f),
          alpha = 1f,
        ),
        silver = Color(0xFF2B3445),
        mutedText = Color(0xFF6B7280),
        cardSurface = paperSurface,
        elevatedSurface = paperSecondaryBg,
        glassBorder = paperBorder,
        glassBorderBright = presetPrimary.copy(alpha = 0.42f),
        optimalGreen = Color(0xFF1B8E5C),
        warningAmber = Color(0xFFC97B14),
        alertCrimson = Color(0xFFD63B4B),
        themePreset = themePreset,
      )
    }

  CompositionLocalProvider(LocalDrxColors provides extended) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = DrxTypography,
    ) {
      CompositionLocalProvider(
        LocalContentColor provides colorScheme.onBackground,
        content = content,
      )
    }
  }
}
