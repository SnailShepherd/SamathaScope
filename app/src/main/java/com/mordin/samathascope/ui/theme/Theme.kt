package com.mordin.samathascope.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.mordin.samathascope.FontChoice

internal val LightColors = lightColorScheme(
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
  // Chip borders and dividers: a teal grey, not Material's lavender.
  outlineVariant = Color(0xFFC4D9D8),
  // Every role Material would otherwise fill from its purple baseline: the snackbar (inverse), the
  // info dialog (surfaceContainerHigh) and the menus (surfaceContainer) stay in the teal family.
  inverseSurface = Color(0xFF173030),
  inverseOnSurface = Color(0xFFE9F2F2),
  inversePrimary = Teal200,
  surfaceTint = Teal500,
  surfaceBright = SurfaceLight,
  surfaceDim = Color(0xFFD8E6E6),
  surfaceContainerLowest = SurfaceLight,
  surfaceContainerLow = Color(0xFFF7FBFB),
  surfaceContainer = Color(0xFFF1F7F7),
  surfaceContainerHigh = Color(0xFFEAF3F3),
  surfaceContainerHighest = Color(0xFFE2EEEE),
)

internal val DarkColors = darkColorScheme(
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
  // Lighter than before so outlined controls keep 3:1 on the dark panels (5A9C9C measures 4.21:1
  // on surfaceContainerHighest; 3F7A7A only reached 2.70:1 there).
  outline = Color(0xFF5A9C9C),
  outlineVariant = Color(0xFF284848),
  inverseSurface = Color(0xFFE9F2F2),
  inverseOnSurface = Color(0xFF0F1B1B),
  inversePrimary = Teal700,
  surfaceTint = Teal200,
  surfaceBright = Color(0xFF1E3C3C),
  surfaceDim = Color(0xFF081818),
  surfaceContainerLowest = Color(0xFF081818),
  surfaceContainerLow = Color(0xFF0B1D1D),
  surfaceContainer = Color(0xFF102626),
  surfaceContainerHigh = Color(0xFF142C2C),
  surfaceContainerHighest = Color(0xFF1A3434),
)

// Nearly square corners, decided 7 December 2026: the app's surfaces are calm and editorial, not
// bubbly. Buttons and chips take AppButtonShape (8 dp); panels take large (6 dp).
private val AppShapes = Shapes(
  small = RoundedCornerShape(3.dp),
  medium = RoundedCornerShape(4.dp),
  large = RoundedCornerShape(6.dp),
  extraLarge = RoundedCornerShape(8.dp),
)

/** Buttons, choice chips and overlay pills: small rectangles, not pills. */
val AppButtonShape = RoundedCornerShape(8.dp)

/** Panels, plots and dialogs: near-square corners. Same as [AppShapes]'s large. */
val AppPanelShape = RoundedCornerShape(6.dp)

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
  fontChoice: FontChoice = FontChoice.READABLE,
  content: @Composable () -> Unit
) {
  val fonts = when (fontChoice) {
    FontChoice.READABLE -> AppFonts(ReadableFont, ReadableFontMono)
    FontChoice.SYSTEM -> AppFonts(FontFamily.Default, FontFamily.Monospace)
  }
  CompositionLocalProvider(LocalAppFonts provides fonts) {
    MaterialTheme(
      colorScheme = if (darkTheme) DarkColors else LightColors,
      shapes = AppShapes,
      typography = appTypography(fonts.text),
      content = content
    )
  }
}
