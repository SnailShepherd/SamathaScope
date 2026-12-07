package com.mordin.samathascope

import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.mordin.samathascope.AppOutlinedButton

// The end of a sit, shared by the Dashboard's sit card and the Practice scenes.

/** Settled time as the closing card says it: to the nearest 10 s, and 0 (no line) under 5 s. */
internal fun roundedSettledSeconds(seconds: Int): Int = (seconds.coerceAtLeast(0) + 5) / 10 * 10

/**
 * The returns in words up to three ("once", "about twice", "about three times"): English plurals
 * can't say "twice", so the code picks the line. Null above three, for the plural "about N times".
 */
@StringRes
internal fun returnsWords(returns: Int): Int? = when (returns) {
  1 -> R.string.summary_returns_once
  2 -> R.string.summary_returns_twice
  3 -> R.string.summary_returns_three
  else -> null
}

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
    // One line at 360 dp for the usual sit ("You practised for 25 minutes"); with large text it
    // breaks evenly rather than leaving one word alone on the second line.
    Text(
      stringResource(R.string.summary_title, duration(summary.durationSec)),
      style = MaterialTheme.typography.titleLarge.copy(lineBreak = LineBreak.Heading),
      color = main,
      modifier = Modifier.appHeading().testTag("summary_title"),
    )
    // Only what happened: a line saying "0" reads as a verdict on a short or restless sit. The
    // settled time is rounded to 10 s, so "about" is honest.
    val settled = roundedSettledSeconds(summary.settledSec)
    if (settled > 0) {
      Text(stringResource(R.string.summary_settled, duration(settled)), style = MaterialTheme.typography.bodyLarge, color = main)
    }
    if (summary.returns > 0) {
      Text(
        returnsWords(summary.returns)?.let { stringResource(it) }
          ?: pluralStringResource(R.plurals.summary_returns, summary.returns, summary.returns),
        style = MaterialTheme.typography.bodyLarge,
        color = main,
      )
    }
    Text(stringResource(R.string.summary_note), style = MaterialTheme.typography.bodyMedium, color = quiet)
    AppOutlinedButton(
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
      PlainProgressBar(progress = { remaining }, modifier = Modifier.fillMaxWidth())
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

/** Whole seconds left until [untilMs] (elapsedRealtime), counting down on screen; 0 once passed. */
@Composable
internal fun secondsUntil(untilMs: Long): Int {
  val left by produceState(initialValue = secondsLeft(untilMs), untilMs) {
    while (value > 0) {
      delay(250)
      value = secondsLeft(untilMs)
    }
  }
  return left
}

private fun secondsLeft(untilMs: Long): Int =
  ((untilMs - SystemClock.elapsedRealtime() + 999) / 1000).toInt().coerceAtLeast(0)

/** How much of the Undo window is left, 1 to 0. */
private fun stopUndoFraction(untilMs: Long): Float =
  ((untilMs - SystemClock.elapsedRealtime()).toFloat() / STOP_UNDO_MS).coerceIn(0f, 1f)

/**
 * A sit's length as the closing lines say it: seconds under a minute, then minutes to the nearest
 * one, and from an hour "1 hour 25 minutes".
 */
@Composable
internal fun duration(seconds: Int): String {
  val spoken = spokenDuration(seconds)
  val hours = pluralStringResource(R.plurals.duration_hours, spoken.hours, spoken.hours)
  val minutes = pluralStringResource(R.plurals.duration_minutes, spoken.minutes, spoken.minutes)
  return when {
    spoken.hours == 0 && spoken.minutes == 0 -> pluralStringResource(R.plurals.duration_seconds, spoken.seconds, spoken.seconds)
    spoken.hours == 0 -> minutes
    spoken.minutes == 0 -> hours
    else -> stringResource(R.string.duration_hours_minutes, hours, minutes)
  }
}

/** A length split the way [duration] says it; only one of the forms is non-zero below an hour. */
internal data class SpokenDuration(val hours: Int, val minutes: Int, val seconds: Int)

/** Seconds under a minute; otherwise whole minutes, rounded to the nearest, split into hours past 60. */
internal fun spokenDuration(totalSeconds: Int): SpokenDuration {
  val seconds = totalSeconds.coerceAtLeast(0)
  if (seconds < 60) return SpokenDuration(hours = 0, minutes = 0, seconds = seconds)
  val minutes = (seconds + 30) / 60
  return SpokenDuration(hours = minutes / 60, minutes = minutes % 60, seconds = 0)
}
