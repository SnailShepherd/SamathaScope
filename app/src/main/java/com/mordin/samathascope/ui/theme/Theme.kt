package com.mordin.samathascope.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
  primary = Teal500,
  onPrimary = OnTeal,
  primaryContainer = Teal200,
  onPrimaryContainer = Teal900,
  secondary = Teal700,
  onSecondary = OnTeal,
  secondaryContainer = Teal200,
  onSecondaryContainer = Teal900,
  tertiary = Teal900,
  onTertiary = OnTeal,
  tertiaryContainer = Color(0xFFD9ECEA),
  onTertiaryContainer = Teal900,
  background = BackgroundLight,
  onBackground = Color(0xFF0F1B1B),
  surface = SurfaceLight,
  onSurface = Color(0xFF0F1B1B),
  surfaceVariant = Color(0xFFE9F2F2),
  onSurfaceVariant = Color(0xFF203535),
  outline = OutlineLight,
)

private val DarkColors = darkColorScheme(
  primary = Teal200,
  onPrimary = Color(0xFF062222),
  primaryContainer = Teal700,
  onPrimaryContainer = Color(0xFFE9F2F2),
  secondary = Teal200,
  onSecondary = Color(0xFF062222),
  // Keep the palette teal end to end: Material's defaults here are mauve, which shows up as the
  // slider's inactive track and tonal buttons.
  secondaryContainer = Color(0xFF0E3B3B),
  onSecondaryContainer = Color(0xFFCFE6E6),
  tertiary = Teal200,
  onTertiary = Color(0xFF062222),
  tertiaryContainer = Color(0xFF0E3B3B),
  onTertiaryContainer = Color(0xFFCFE6E6),
  background = BackgroundDarkBottom,
  onBackground = Color(0xFFE9F2F2),
  surface = Color(0xFF0D2020),
  onSurface = Color(0xFFE9F2F2),
  surfaceVariant = Color(0xFF123030),
  onSurfaceVariant = Color(0xFFCFE6E6),
  outline = Color(0xFF3F7A7A),
)

// Rounder corners than Material's defaults: the app's surfaces are calm, not clerical.
private val AppShapes = Shapes(
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(12.dp),
  large = RoundedCornerShape(16.dp),
)

/**
 * The dark palette for one patch of UI inside the light theme: the controls over the Flame, whose
 * wall stays a muted teal in both themes.
 */
@Composable
fun DarkPatch(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = DarkColors,
    shapes = MaterialTheme.shapes,
    typography = MaterialTheme.typography,
    content = content,
  )
}

@Composable
fun SamathaScopeTheme(
  darkTheme: Boolean = false,
  content: @Composable () -> Unit
) {
  MaterialTheme(
    colorScheme = if (darkTheme) DarkColors else LightColors,
    shapes = AppShapes,
    typography = MaterialTheme.typography,
    content = content
  )
}
