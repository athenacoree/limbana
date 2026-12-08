package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemeMode

@Immutable
data class LibiamaExtendedColors(
  val isDark: Boolean,
  val gelSurface: Color,
  val gelSurfaceElevated: Color,
  val gelBorderTop: Color,
  val gelBorderBottom: Color,
  val dockBackground: Color,
  val onlineAccent: Color,
  val warningAccent: Color,
  val recordAccent: Color,
  val gradientStart: Color,
  val gradientEnd: Color
)

val LocalLibiamaColors = staticCompositionLocalOf {
  LibiamaExtendedColors(
    isDark = true,
    gelSurface = GelDarkCard,
    gelSurfaceElevated = GelDarkSurface,
    gelBorderTop = Color.White.copy(alpha = 0.22f),
    gelBorderBottom = GelDarkBorder.copy(alpha = 0.45f),
    dockBackground = GelDarkCard.copy(alpha = 0.88f),
    onlineAccent = MintEmerald,
    warningAccent = SoftAmber,
    recordAccent = SoftCoral,
    gradientStart = SkyAqua,
    gradientEnd = IrisViolet
  )
}

private val LibiamaDarkScheme = darkColorScheme(
  primary = SkyAqua,
  onPrimary = Color(0xFF031926),
  primaryContainer = Color(0xFF15294A),
  onPrimaryContainer = Color(0xFFBAE6FD),
  secondary = IrisViolet,
  onSecondary = Color(0xFF0F1035),
  secondaryContainer = Color(0xFF1F234A),
  onSecondaryContainer = Color(0xFFE0E7FF),
  tertiary = MintEmerald,
  onTertiary = Color(0xFF022C22),
  background = GelDarkBg,
  onBackground = GelDarkText,
  surface = GelDarkSurface,
  onSurface = GelDarkText,
  surfaceVariant = GelDarkCard,
  onSurfaceVariant = GelDarkMuted,
  outline = GelDarkBorder,
  error = SoftCoral,
  onError = Color(0xFF4C0519)
)

private val LibiamaLightScheme = lightColorScheme(
  primary = SkyDeep,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFE0F2FE),
  onPrimaryContainer = Color(0xFF0C4A6E),
  secondary = IrisDeep,
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFE0E7FF),
  onSecondaryContainer = Color(0xFF312E81),
  tertiary = EmeraldDeep,
  onTertiary = Color.White,
  background = GelLightBg,
  onBackground = GelLightText,
  surface = GelLightSurface,
  onSurface = GelLightText,
  surfaceVariant = GelLightCard,
  onSurfaceVariant = GelLightMuted,
  outline = GelLightBorder,
  error = Color(0xFFE11D48),
  onError = Color.White
)

private val LibiamaShapes = Shapes(
  small = RoundedCornerShape(14.dp),
  medium = RoundedCornerShape(20.dp),
  large = RoundedCornerShape(26.dp),
  extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LibiamaTheme(
  themeMode: ThemeMode = ThemeMode.DARK,
  content: @Composable () -> Unit
) {
  val useDark = when (themeMode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
  }

  val extended = if (useDark) {
    LibiamaExtendedColors(
      isDark = true,
      gelSurface = GelDarkCard.copy(alpha = 0.72f),
      gelSurfaceElevated = GelDarkSurface.copy(alpha = 0.86f),
      gelBorderTop = Color.White.copy(alpha = 0.20f),
      gelBorderBottom = GelDarkBorder.copy(alpha = 0.35f),
      dockBackground = Color(0xFF121B33).copy(alpha = 0.90f),
      onlineAccent = MintEmerald,
      warningAccent = SoftAmber,
      recordAccent = SoftCoral,
      gradientStart = SkyAqua,
      gradientEnd = IrisViolet
    )
  } else {
    LibiamaExtendedColors(
      isDark = false,
      gelSurface = Color.White.copy(alpha = 0.82f),
      gelSurfaceElevated = Color.White.copy(alpha = 0.94f),
      gelBorderTop = Color.White.copy(alpha = 0.95f),
      gelBorderBottom = GelLightBorder.copy(alpha = 0.85f),
      dockBackground = Color.White.copy(alpha = 0.92f),
      onlineAccent = EmeraldDeep,
      warningAccent = Color(0xFFD97706),
      recordAccent = Color(0xFFE11D48),
      gradientStart = SkyDeep,
      gradientEnd = IrisDeep
    )
  }

  CompositionLocalProvider(LocalLibiamaColors provides extended) {
    MaterialTheme(
      colorScheme = if (useDark) LibiamaDarkScheme else LibiamaLightScheme,
      typography = LibiamaTypography,
      shapes = LibiamaShapes,
      content = content
    )
  }
}
