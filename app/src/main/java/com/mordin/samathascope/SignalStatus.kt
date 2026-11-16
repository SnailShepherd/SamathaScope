package com.mordin.samathascope

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** How far the signal can be trusted right now, for the dot shown on every tab. */
internal enum class SignalLevel { NONE, LOW, MEDIUM, HIGH }

/**
 * During a scored session: the same rule as the Dashboard's reliability card (quality confidence and
 * contamination). Before scoring starts: the headset's own poor-signal value. No live stream: none.
 */
internal fun signalLevel(ui: UiState): SignalLevel = when {
  !ui.eegStreamReady -> SignalLevel.NONE
  ui.sessionRunning && !ui.calibrating -> when {
    ui.displayedStateLabel == StateLabel.SIGNAL_CONTAMINATED || ui.qualityConfidence < 0.40f -> SignalLevel.LOW
    ui.qualityConfidence < 0.70f -> SignalLevel.MEDIUM
    else -> SignalLevel.HIGH
  }
  ui.poorSignal >= 51 -> SignalLevel.LOW
  ui.poorSignal > 0 -> SignalLevel.MEDIUM
  else -> SignalLevel.HIGH
}

/** A small coloured dot: green good, amber fair, red poor, grey no signal. Tapping it opens the Dashboard. */
@Composable
internal fun SignalDot(ui: UiState, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val level = signalLevel(ui)
  val color = when (level) {
    SignalLevel.HIGH -> Color(0xFF43A047)
    SignalLevel.MEDIUM -> Color(0xFFF9A825)
    SignalLevel.LOW -> Color(0xFFE53935)
    SignalLevel.NONE -> MaterialTheme.colorScheme.outline
  }
  val description = stringResource(
    when (level) {
      SignalLevel.HIGH -> R.string.signal_dot_high
      SignalLevel.MEDIUM -> R.string.signal_dot_medium
      SignalLevel.LOW -> R.string.signal_dot_low
      SignalLevel.NONE -> R.string.signal_dot_none
    }
  )
  Box(
    contentAlignment = Alignment.Center,
    modifier = modifier
      .clickable(onClick = onClick)
      .padding(horizontal = 14.dp, vertical = 12.dp)
      .semantics { contentDescription = description },
  ) {
    Canvas(modifier = Modifier.size(14.dp)) { drawCircle(color) }
  }
}
