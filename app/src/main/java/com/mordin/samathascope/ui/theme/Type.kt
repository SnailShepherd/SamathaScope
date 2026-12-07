package com.mordin.samathascope.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Typography
import com.mordin.samathascope.R

/**
 * The readable voice: Atkinson Hyperlegible (SIL OFL, see licenses/Atkinson-Hyperlegible-OFL.txt),
 * designed by the Braille Institute for low-vision readers and widely recommended for dyslexia:
 * distinct letterforms, a heavy bottom edge that anchors the line, and generous apertures. Its Mono
 * cut carries formulas and numeric readouts. [FontChoice.SYSTEM] falls back to the platform's
 * default sans (Roboto) with the same relaxed line heights.
 */
val ReadableFont = FontFamily(
  Font(R.font.atkinson_hyperlegible_regular, FontWeight.Normal),
  Font(R.font.atkinson_hyperlegible_italic, FontWeight.Normal, style = androidx.compose.ui.text.font.FontStyle.Italic),
  Font(R.font.atkinson_hyperlegible_bold, FontWeight.Bold),
  Font(R.font.atkinson_hyperlegible_bold_italic, FontWeight.Bold, style = androidx.compose.ui.text.font.FontStyle.Italic),
)

/** The monospace companion for formulas and numeric values, same family. */
val ReadableFontMono = FontFamily(
  Font(R.font.atkinson_hyperlegible_mono_regular, FontWeight.Normal),
  Font(R.font.atkinson_hyperlegible_mono_bold, FontWeight.Bold),
)

/** The two font families the app can run with, provided to the tree so any Text can reach them. */
data class AppFonts(val text: FontFamily, val mono: FontFamily)

val LocalAppFonts = staticCompositionLocalOf { AppFonts(FontFamily.Default, FontFamily.Monospace) }

/**
 * Dyslexia-friendly metrics applied to every style: line height at least 1.5× the font size for
 * body text (1.3× for large headings) so lines don't crowd, and a small positive letter spacing on
 * small text. The system choice keeps Roboto but still gets the relaxed line heights.
 */
fun appTypography(font: FontFamily): Typography {
  fun body(size: Float, weight: FontWeight = FontWeight.Normal, spacing: Float = 0.01f) = TextStyle(
    fontFamily = font,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (size * 1.5f).sp,
    letterSpacing = spacing.sp,
  )

  fun heading(size: Float, weight: FontWeight = FontWeight.SemiBold) = TextStyle(
    fontFamily = font,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (size * 1.3f).sp,
    letterSpacing = 0.005f.sp,
  )

  fun label(size: Float, weight: FontWeight = FontWeight.Medium) = TextStyle(
    fontFamily = font,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (size * 1.45f).sp,
    letterSpacing = 0.02f.sp,
  )

  return Typography(
    displayLarge = heading(32f),
    displayMedium = heading(28f),
    displaySmall = heading(24f),
    headlineLarge = heading(34f),
    headlineMedium = heading(28f),
    headlineSmall = heading(24f),
    titleLarge = heading(22f),
    titleMedium = heading(16f, FontWeight.SemiBold),
    titleSmall = heading(14f, FontWeight.SemiBold),
    bodyLarge = body(16f),
    bodyMedium = body(14f),
    bodySmall = body(12f),
    labelLarge = label(14f, FontWeight.Medium),
    labelMedium = label(12f),
    labelSmall = label(11f),
  )
}
