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

// The page background is a slow vertical wash with a little more range than a flat ramp: pale at
// the top, deeper teal at the bottom, so the panels lift off it. On top of the ramp App.kt draws
// a soft bloom of lighter teal behind the top edge, which gives the wash a direction. Dark theme:
// a near-black teal that sinks toward the bottom, with a faint teal glow at the top.
val BackgroundLightTop = Color(0xFFDCEFED)
val BackgroundLightMid = Color(0xFFC3E5E2)
val BackgroundLightBottom = Color(0xFFA1D1CE)
val BloomLight = Color(0xFFEFF8F6)

val BackgroundDarkTop = Color(0xFF0A2020)
val BackgroundDarkMid = Color(0xFF071616)
val BackgroundDarkBottom = Color(0xFF040C0C)
val BloomDark = Color(0xFF11332F)
