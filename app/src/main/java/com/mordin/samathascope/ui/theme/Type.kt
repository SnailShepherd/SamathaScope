package com.mordin.samathascope.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.mordin.samathascope.R

/**
 * The display voice of the app's chrome: Fraunces at its largest optical size (SIL OFL, see
 * licenses/Fraunces-OFL.txt), an old-style serif against Roboto everywhere else. It speaks for the
 * shell — the screen headline, the panel titles, the wordmark — never for the practice scenes or
 * the sit card, which keep their own voices.
 */
val DisplayFont = FontFamily(
  Font(R.font.fraunces_144_500, FontWeight.Medium),
  Font(R.font.fraunces_144_600, FontWeight.SemiBold),
)

/** The big screen headline at the top of a tab. */
val ScreenHeadlineStyle = TextStyle(
  fontFamily = DisplayFont,
  fontWeight = FontWeight.SemiBold,
  fontSize = 34.sp,
  lineHeight = 40.sp,
  letterSpacing = (-0.5).sp,
)

/** A panel's title: the same voice, one step down. */
val PanelTitleStyle = TextStyle(
  fontFamily = DisplayFont,
  fontWeight = FontWeight.SemiBold,
  fontSize = 19.sp,
  lineHeight = 24.sp,
  letterSpacing = (-0.2).sp,
)
