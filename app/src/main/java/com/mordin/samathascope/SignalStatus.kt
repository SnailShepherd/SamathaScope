package com.mordin.samathascope

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mordin.samathascope.ui.theme.SignalFairDark
import com.mordin.samathascope.ui.theme.SignalFairLight
import com.mordin.samathascope.ui.theme.SignalGoodDark
import com.mordin.samathascope.ui.theme.SignalGoodLight
import com.mordin.samathascope.ui.theme.SignalNoneDark
import com.mordin.samathascope.ui.theme.SignalNoneLight
import com.mordin.samathascope.ui.theme.SignalPoorDark
import com.mordin.samathascope.ui.theme.SignalPoorLight

/**
 * How far the signal can be trusted right now, for the dot shown on every tab: one scale, said the
 * same way on the dot, the Signal details heading and the reading (good, fair, poor, contaminated).
 */
internal enum class SignalLevel { NONE, CONTAMINATED, LOW, MEDIUM, HIGH }

/**
 * Shared by the dot on every tab and the Dashboard's reliability card.
 *
 * - No headset (or replay) delivering a live stream: none.
 * - During a scored sit, over the last [RECENT_WINDOWS] windows (about 10 s): contaminated when half
 *   or more were contaminated; poor when quality is under 40%; fair when a fifth or more were
 *   contaminated, or quality is under 70%; good otherwise. One blink no longer flips it.
 * - Before scoring: the headset's own poor-signal value.
 */
internal fun signalLevel(ui: UiState): SignalLevel = when {
  !(ui.connected || ui.debugRawLoopEnabled) -> SignalLevel.NONE
  ui.eegStreamStatus != EegStreamStatus.LIVE && ui.eegStreamStatus != EegStreamStatus.DEBUG_REPLAY -> SignalLevel.NONE
  ui.sessionRunning && !ui.calibrating -> when {
    ui.recentContaminatedShare >= 0.5f -> SignalLevel.CONTAMINATED
    ui.qualityConfidence < 0.40f -> SignalLevel.LOW
    ui.recentContaminatedShare >= 0.2f || ui.qualityConfidence < 0.70f -> SignalLevel.MEDIUM
    else -> SignalLevel.HIGH
  }
  ui.poorSignal >= 51 -> SignalLevel.LOW
  ui.poorSignal > 0 -> SignalLevel.MEDIUM
  else -> SignalLevel.HIGH
}

/** How much of the signal dot is filled: the level without its colour. */
internal fun signalDotFill(level: SignalLevel): Float = when (level) {
  SignalLevel.HIGH -> 1f
  SignalLevel.MEDIUM -> 0.5f
  // Contaminated is at least as bad as poor, and looks it; only the words differ.
  SignalLevel.LOW, SignalLevel.CONTAMINATED -> 0.25f
  SignalLevel.NONE -> 0f
}

/** How many recent windows the signal level looks at (one per second). */
internal const val RECENT_WINDOWS = 10

/**
 * A small coloured dot: green good, amber fair, red poor or contaminated, grey no signal. Its fill says the same
 * without colour, like a gauge: full, half, a quarter, empty. Tapping it opens the Dashboard.
 */
@Composable
internal fun SignalDot(ui: UiState, onClick: () -> Unit, modifier: Modifier = Modifier, compact: Boolean = false) {
  val level = signalLevel(ui)
  // The light theme takes the darker status steps: the plain hues fell under 3:1 on the pale wash.
  val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val color = when (level) {
    SignalLevel.HIGH -> if (dark) SignalGoodDark else SignalGoodLight
    SignalLevel.MEDIUM -> if (dark) SignalFairDark else SignalFairLight
    SignalLevel.LOW, SignalLevel.CONTAMINATED -> if (dark) SignalPoorDark else SignalPoorLight
    SignalLevel.NONE -> if (dark) SignalNoneDark else SignalNoneLight
  }
  val description = stringResource(
    when (level) {
      SignalLevel.HIGH -> R.string.signal_dot_high
      SignalLevel.MEDIUM -> R.string.signal_dot_medium
      SignalLevel.LOW -> R.string.signal_dot_low
      SignalLevel.CONTAMINATED -> R.string.signal_dot_contaminated
      SignalLevel.NONE -> R.string.signal_dot_none
    }
  )
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      // A full 48 dp touch target around the small dot (never smaller, whatever the padding).
      .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = if (compact) 0.dp else 12.dp)
      .semantics { contentDescription = description },
  ) {
    Canvas(modifier = Modifier.size(14.dp)) {
      val fill = signalDotFill(level)
      if (fill >= 1f) {
        drawCircle(color)
        return@Canvas
      }
      // A ring, filled from the bottom up to the level.
      val stroke = 2.dp.toPx()
      drawCircle(color, radius = size.minDimension / 2 - stroke / 2, style = Stroke(width = stroke))
      if (fill > 0f) {
        clipRect(top = size.height * (1f - fill)) { drawCircle(color) }
      }
    }
  }
}
