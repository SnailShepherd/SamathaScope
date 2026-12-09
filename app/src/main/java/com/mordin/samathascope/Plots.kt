package com.mordin.samathascope

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.mordin.samathascope.ui.theme.AppPanelShape

// Raw-EEG and metric plots, and the stable per-metric colours.


internal fun metricColorFor(type: PlotType): Color {
  return when (type) {
    PlotType.MEDITATION_PROXY -> Color(0xFF0B8F94)
    PlotType.SETTLEDNESS -> Color(0xFF4E9F3D)
    // Olive, not a second orange: Alertness keeps the orange and the two must tell apart on the plot.
    PlotType.CONTROL -> Color(0xFF8A8A1C)
    PlotType.ALERTNESS -> Color(0xFFE08A1E)
    PlotType.DRIFT_SCORE -> Color(0xFF9A4F3F)
    PlotType.SINKING_SCORE -> Color(0xFF6E6A8A)
    PlotType.ARTEFACT_SCORE -> Color(0xFFC15F7A)
    PlotType.QUALITY_CONFIDENCE -> Color(0xFF568CA7)
    PlotType.FRONTAL_TENSION -> Color(0xFF7A6FF0)
    PlotType.MIND_WANDERING_SCORE -> Color(0xFF8D4CA8)
    PlotType.ESENSE_MEDITATION -> Color(0xFF4F6BED)
    PlotType.ESENSE_ATTENTION -> Color(0xFF1F7C96)
    PlotType.RAW -> Color(0xFF0B8F94)
  }
}

@Composable
internal fun WaveformPlot(
  samples: IntArray,
  yMin: Float,
  yMax: Float,
  heightDp: androidx.compose.ui.unit.Dp = 180.dp,
  pannable: Boolean = false,
  /** Seconds of data across the plot, so a drag scrolls as far as the finger moves. */
  windowSeconds: Int = 10,
  onPan: (Int) -> Unit = {},
) {
  if (samples.size < 8) return

  val safeYMax = if (yMax <= yMin) yMin + 1f else yMax
  val colorScheme = MaterialTheme.colorScheme

  Canvas(
    modifier = Modifier
      .fillMaxWidth()
      .height(heightDp)
      .background(colorScheme.surfaceVariant)
      .border(1.dp, colorScheme.outline.copy(alpha = 0.55f), AppPanelShape)
      .pointerInput(pannable, windowSeconds) {
        if (!pannable) return@pointerInput
        // The trace follows the finger: the plot's width is one window of data.
        val accumulator = DragPanAccumulator((size.width.toFloat() / windowSeconds.coerceAtLeast(1)).coerceAtLeast(1f))
        detectHorizontalDragGestures { _, dragAmount ->
          val seconds = accumulator.add(dragAmount)
          if (seconds != 0) onPan(seconds)
        }
      }
      .padding(6.dp)
  ) {
    val w = size.width
    val h = size.height
    val span = safeYMax - yMin
    fun yFor(value: Float): Float = h - ((value.coerceIn(yMin, safeYMax) - yMin) / span) * h

    val zeroY = yFor(0f)
    drawLine(
      color = colorScheme.outline.copy(alpha = 0.5f),
      start = Offset(0f, zeroY),
      end = Offset(w, zeroY),
      strokeWidth = 1f
    )

    val step = w / (samples.size - 1).toFloat()
    val path = Path()
    path.moveTo(0f, yFor(samples[0].toFloat()))
    for (i in 1 until samples.size) {
      path.lineTo(i * step, yFor(samples[i].toFloat()))
    }
    drawPath(path = path, color = colorScheme.primary, style = Stroke(width = 2f))
  }
}

/**
 * The metric traces on a fixed 0–100 scale, labelled 100, 50 and 0. With [slots] (the points a full
 * window holds) the time axis is pinned to the window: the newest point is at the right edge and a
 * young session fills only part of it. [spanSeconds] and [endSecondsAgo] label the two ends of the
 * time axis ("−5:00" … "now"). With no traces it says why the box is empty.
 */
@Composable
internal fun MultiMetricPlot(
  series: Map<PlotType, List<Float>>,
  pannable: Boolean = false,
  /** Seconds of data across the plot, so a drag scrolls as far as the finger moves. */
  windowSeconds: Int = 60,
  slots: Int? = null,
  spanSeconds: Int = windowSeconds,
  endSecondsAgo: Int = 0,
  onPan: (Int) -> Unit = {},
) {
  val colorScheme = MaterialTheme.colorScheme
  val hasData = series.values.any { it.size >= 2 }
  val textMeasurer = rememberTextMeasurer()
  val axisStyle = MaterialTheme.typography.labelSmall.copy(color = colorScheme.onSurfaceVariant)
  Column(modifier = Modifier.fillMaxWidth()) {
    Box(contentAlignment = Alignment.Center) {
      Canvas(
        modifier = Modifier
          .fillMaxWidth()
          .height(220.dp)
          .clip(AppPanelShape)
          .background(colorScheme.surfaceVariant)
          .border(1.dp, colorScheme.outline.copy(alpha = 0.55f), AppPanelShape)
          .pointerInput(pannable, windowSeconds) {
            if (!pannable) return@pointerInput
            // The trace follows the finger: the plot's width is one window of data.
            val accumulator = DragPanAccumulator((size.width.toFloat() / windowSeconds.coerceAtLeast(1)).coerceAtLeast(1f))
            detectHorizontalDragGestures { _, dragAmount ->
              val seconds = accumulator.add(dragAmount)
              if (seconds != 0) onPan(seconds)
            }
          }
          .padding(6.dp)
      ) {
        val w = size.width
        val h = size.height

        for (i in 0..4) {
          val y = h * i / 4f
          drawLine(
            color = colorScheme.outline.copy(alpha = 0.25f),
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = 1f,
          )
        }
        if (!hasData) return@Canvas

        series.entries.forEach { entry ->
          val values = entry.value
          if (values.size < 2) return@forEach
          val points = PlotMath.toPlotPoints(values, 0f, 100f, width = 1f, height = 1f, slots = slots ?: values.size)
          val path = Path()
          points.forEachIndexed { pointIndex, point ->
            val x = point.x * w
            val y = point.y * h
            if (pointIndex == 0) path.moveTo(x, y) else path.lineTo(x, y)
          }
          drawPath(
            path = path,
            color = metricColorFor(entry.key),
            style = Stroke(width = if (entry.key == PlotType.MEDITATION_PROXY) 3.8f else 3.0f),
          )
        }

        // The scale, at the left edge over the traces: 100 under the top line, 50 and 0 above theirs.
        val gap = 3.dp.toPx()
        listOf(0f to "100", 0.5f to "50", 1f to "0").forEach { (at, label) ->
          val layout = textMeasurer.measure(label, axisStyle)
          val y = if (at == 0f) gap else h * at - layout.size.height - gap
          drawText(layout, topLeft = Offset(gap, y))
        }
      }
      if (!hasData) {
        Text(
          stringResource(if (series.isEmpty()) R.string.plot_none_shown else R.string.plot_idle),
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(24.dp),
        )
      }
    }
    if (hasData) {
      // The two ends of the time axis, counted back from now.
      Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
        Text(PlotMath.timeAgoLabel(endSecondsAgo + spanSeconds), style = axisStyle, modifier = Modifier.weight(1f))
        Text(
          if (endSecondsAgo == 0) stringResource(R.string.plot_time_now) else PlotMath.timeAgoLabel(endSecondsAgo),
          style = axisStyle,
        )
      }
    }
  }
}
