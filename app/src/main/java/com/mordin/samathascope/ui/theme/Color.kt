package com.mordin.samathascope.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * SamathaScope colour palette (teal).
 *
 * User-provided palette:
 * - #b2d8d8 (light background tint)
 * - #66b2b2 (soft teal)
 * - #008080 (teal)
 * - #006666 (deep teal)
 * - #004c4c (very deep teal)
 */
val Teal50 = Color(0xFFB2D8D8)
val Teal200 = Color(0xFF66B2B2)
val Teal500 = Color(0xFF008080)
val Teal700 = Color(0xFF006666)
val Teal900 = Color(0xFF004C4C)

val OnTeal = Color(0xFFFFFFFF)

val SurfaceLight = Color(0xFFFFFFFF)
val BackgroundLight = Teal50
val OutlineLight = Color(0xFF6A8F8F)

// The page background is a slow vertical wash, lighter at the top, so the flat palette gets a
// little depth without any imagery. Dark theme: a near-black teal that sinks toward the bottom.
val BackgroundLightTop = Color(0xFFC9E6E4)
val BackgroundLightBottom = Color(0xFFA6D2D0)
val BackgroundDarkTop = Color(0xFF081919)
val BackgroundDarkBottom = Color(0xFF040D0D)
