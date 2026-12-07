package com.mordin.samathascope

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Window size classes. Layout follows the space the app actually has (a split-screen pane, an
// unfolded foldable, a phone on its side), never the device model.

/** Width classes, at Material's breakpoints. */
internal enum class WidthClass { COMPACT, MEDIUM, EXPANDED }

/**
 * The space a screen has to lay itself out in. [shortHeight] is a phone held sideways (or a short
 * split-screen pane): too little height to stack controls under the content. [largeFont] is a font
 * scale at which single-line rows of choices no longer fit and must wrap.
 */
internal data class LayoutClass(
  val width: WidthClass,
  val shortHeight: Boolean,
  val largeFont: Boolean,
  val height: Dp = 800.dp,
) {
  /** Side by side rather than stacked: a phone on its side (wide and short), or a tablet. A short
   *  but narrow pane (half of a split screen) stays stacked: two columns there are unreadably
   *  narrow (measured 8 December 2026). */
  val sideBySide: Boolean get() = width == WidthClass.EXPANDED || (shortHeight && width != WidthClass.COMPACT)

  companion object {
    val PHONE = LayoutClass(WidthClass.COMPACT, shortHeight = false, largeFont = false)

    fun of(width: Dp, height: Dp, fontScale: Float): LayoutClass = LayoutClass(
      width = when {
        width < MEDIUM_WIDTH -> WidthClass.COMPACT
        width < EXPANDED_WIDTH -> WidthClass.MEDIUM
        else -> WidthClass.EXPANDED
      },
      shortHeight = height < SHORT_HEIGHT,
      largeFont = fontScale >= LARGE_FONT_SCALE,
      height = height,
    )
  }
}

/** Whether the app navigates with a side rail: any window that is not a phone held upright. */
internal fun usesNavigationRail(window: LayoutClass): Boolean = window.width != WidthClass.COMPACT || window.shortHeight

/** The layout class of the area a tab is drawn in (beside the rail, inside the system bars). */
internal val LocalLayoutClass = staticCompositionLocalOf { LayoutClass.PHONE }

/**
 * Full width up to [max], centred beyond it: a single column of panels stays at a readable measure
 * on a tablet instead of stretching edge to edge.
 */
internal fun Modifier.cappedWidth(max: Dp): Modifier =
  this.fillMaxWidth().wrapContentWidth(Alignment.CenterHorizontally).widthIn(max = max)

internal val MEDIUM_WIDTH = 600.dp
internal val EXPANDED_WIDTH = 840.dp
internal val SHORT_HEIGHT = 480.dp
internal const val LARGE_FONT_SCALE = 1.5f

/** A single column of panels (settings, explanations) at most this wide: about 73 characters of
 *  body text, inside the comfortable 60–75 measure (560 dp at 14 sp, 8 December 2026). */
internal val COLUMN_MAX_WIDTH = 560.dp

/** Two columns side by side at most this wide together. */
internal val TWO_COLUMN_MAX_WIDTH = 1_100.dp
