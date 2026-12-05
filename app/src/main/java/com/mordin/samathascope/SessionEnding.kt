package com.mordin.samathascope

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

// The end of a sit, shared by the Dashboard's sit card and the Practice scenes.

/**
 * The end of a sit, remembered gently: how long, how long settled, how often the mind came back.
 * No score: the returns are the practice. [onScene] sets it in white for the dark card over a
 * Practice scene; otherwise it takes the theme's colours.
 */
@Composable
internal fun SessionClosing(
  summary: SessionSummary,
  onDone: () -> Unit,
  doneTag: String,
  modifier: Modifier = Modifier,
  onScene: Boolean = false,
) {
  val main = if (onScene) Color.White else MaterialTheme.colorScheme.onSurface
  val quiet = if (onScene) Color.White.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Text(
      stringResource(R.string.summary_title, duration(summary.durationSec)),
      style = MaterialTheme.typography.headlineSmall,
      color = main,
    )
    // Only what happened: a line saying "0" reads as a verdict on a short or restless sit.
    if (summary.settledSec > 0) {
      Text(stringResource(R.string.summary_settled, duration(summary.settledSec)), style = MaterialTheme.typography.bodyLarge, color = main)
    }
    if (summary.returns > 0) {
      Text(
        pluralStringResource(R.plurals.summary_returns, summary.returns, summary.returns),
        style = MaterialTheme.typography.bodyLarge,
        color = main,
      )
    }
    Text(stringResource(R.string.summary_note), style = MaterialTheme.typography.bodyMedium, color = quiet)
    OutlinedButton(
      onClick = onDone,
      colors = if (onScene) ButtonDefaults.outlinedButtonColors(contentColor = Color.White) else ButtonDefaults.outlinedButtonColors(),
      border = if (onScene) BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)) else ButtonDefaults.outlinedButtonBorder(),
      modifier = Modifier
        .fillMaxWidth()
        .height(MIN_TOUCH)
        .testTag(doneTag),
    ) {
      Text(stringResource(R.string.summary_done))
    }
  }
}

/**
 * Shown in place of Pause and Stop while a stop is pending: the sit is paused and ends when the line
 * has drained, unless Undo is pressed. [contentColor] is for the text over a Practice scene.
 */
@Composable
internal fun StopUndoRow(
  untilMs: Long,
  onUndo: () -> Unit,
  modifier: Modifier = Modifier,
  contentColor: Color = Color.Unspecified,
) {
  val remaining by produceState(initialValue = stopUndoFraction(untilMs), untilMs) {
    while (value > 0f) {
      withFrameMillis { }
      value = stopUndoFraction(untilMs)
    }
  }
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        stringResource(R.string.stop_pending),
        style = MaterialTheme.typography.labelLarge,
        color = contentColor,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
      )
      LinearProgressIndicator(progress = { remaining }, modifier = Modifier.fillMaxWidth())
    }
    CompactActionButton(
      label = stringResource(R.string.undo),
      enabled = true,
      filled = true,
      onClick = onUndo,
      modifier = Modifier
        .widthIn(min = 112.dp)
        .height(MIN_TOUCH)
        .testTag("stop_undo"),
    )
  }
}

/** How much of the Undo window is left, 1 to 0. */
private fun stopUndoFraction(untilMs: Long): Float =
  ((untilMs - SystemClock.elapsedRealtime()).toFloat() / STOP_UNDO_MS).coerceIn(0f, 1f)

/** A sit's length as the closing lines say it: seconds under a minute, then whole minutes. */
@Composable
internal fun duration(seconds: Int): String =
  if (seconds < 60) {
    pluralStringResource(R.plurals.duration_seconds, seconds, seconds)
  } else {
    pluralStringResource(R.plurals.duration_minutes, seconds / 60, seconds / 60)
  }
