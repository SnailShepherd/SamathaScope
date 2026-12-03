package com.mordin.samathascope

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * The navigation rail's tab icons, drawn on a 24-unit grid in one 1.8 dp stroke (the app bundles
 * no icon set, as with [InfoIcon]). They take the rail item's content colour, so selection and
 * disabled states come from Material.
 */
@Composable
internal fun TabIcon(tab: AppTab, modifier: Modifier = Modifier) {
  val color = LocalContentColor.current
  Canvas(modifier = modifier.size(24.dp)) {
    val u = size.minDimension / 24f
    val stroke = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun p(x: Float, y: Float) = Offset(x * u, y * u)
    when (tab) {
      // A trace with one spike: the live signal.
      AppTab.DASHBOARD -> drawPath(
        Path().apply {
          moveTo(2f * u, 13f * u)
          lineTo(7f * u, 13f * u)
          lineTo(9f * u, 8.5f * u)
          lineTo(12f * u, 18f * u)
          lineTo(15f * u, 5.5f * u)
          lineTo(17f * u, 13f * u)
          lineTo(22f * u, 13f * u)
        },
        color,
        style = stroke,
      )
      // A candle flame: the kasina, the first scene.
      AppTab.PRACTICE -> {
        drawPath(
          Path().apply {
            moveTo(12f * u, 2.5f * u)
            cubicTo(16f * u, 7.5f * u, 17.5f * u, 11f * u, 17f * u, 14.5f * u)
            cubicTo(16.5f * u, 18f * u, 14.5f * u, 20.5f * u, 12f * u, 20.5f * u)
            cubicTo(9.5f * u, 20.5f * u, 7.5f * u, 18f * u, 7f * u, 14.5f * u)
            cubicTo(6.5f * u, 11f * u, 8f * u, 7.5f * u, 12f * u, 2.5f * u)
            close()
          },
          color,
          style = stroke,
        )
        drawLine(color, p(12f, 14f), p(12f, 17.5f), strokeWidth = stroke.width, cap = StrokeCap.Round)
      }
      // Three sliders: the sound and session settings.
      AppTab.SETTINGS -> {
        listOf(6f to 8f, 12f to 15.5f, 18f to 10f).forEach { (y, knob) ->
          drawLine(color, p(3f, y), p(21f, y), strokeWidth = stroke.width, cap = StrokeCap.Round)
          drawCircle(color, radius = 2.4f * u, center = p(knob, y))
        }
      }
      // An open book.
      AppTab.LEARN -> {
        drawBookPage(color, u, stroke, left = true)
        drawBookPage(color, u, stroke, left = false)
        drawLine(color, p(12f, 6.5f), p(12f, 19.5f), strokeWidth = stroke.width, cap = StrokeCap.Round)
      }
    }
  }
}

private fun DrawScope.drawBookPage(color: androidx.compose.ui.graphics.Color, u: Float, stroke: Stroke, left: Boolean) {
  // Mirrored about the spine at x = 12.
  fun x(v: Float) = (if (left) v else 24f - v) * u
  drawPath(
    Path().apply {
      moveTo(x(12f), 6.5f * u)
      cubicTo(x(9f), 4.8f * u, x(6f), 4.6f * u, x(2.5f), 5.6f * u)
      lineTo(x(2.5f), 18.4f * u)
      cubicTo(x(6f), 17.4f * u, x(9f), 17.6f * u, x(12f), 19.5f * u)
    },
    color,
    style = stroke,
  )
}
