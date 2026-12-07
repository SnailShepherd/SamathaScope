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
// Dark enough to keep outlined controls at 3:1 on the pale wash (4E7676 measures 3.00:1 on
// BackgroundLightBottom, 5.03:1 on white; the old 6A8F8F only reached 2.11:1 on the wash).
val OutlineLight = Color(0xFF4A7272)

// Signal dot status colours, per theme. The light theme's steps are darker than the plain Material
// hues, which only reached 1.2–2.5:1 on the pale wash; these measure at least 3.0:1 there and at
// least 4.2:1 on white (8 December 2026).
val SignalGoodDark = Color(0xFF43A047)
val SignalFairDark = Color(0xFFF9A825)
val SignalPoorDark = Color(0xFFE53935)
val SignalNoneDark = Color(0xFF9E9E9E)
val SignalGoodLight = Color(0xFF2E7D32)
val SignalFairLight = Color(0xFF9A5E00)
val SignalPoorLight = Color(0xFFC62828)
val SignalNoneLight = Color(0xFF5F6B6B)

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
