package com.mordin.samathascope.practice.tree

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import com.mordin.samathascope.StateLabel
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.PracticeScene
import com.mordin.samathascope.practice.PracticeTuning
import com.mordin.samathascope.practice.SceneEvent
import com.mordin.samathascope.practice.SignalQuality
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * An ink-wash tree the view drifts into forever. The zoom speed is constant and always towards the
 * centre, so the eyes can rest. A settled signal makes the tree orderly, still and full of blossom;
 * restlessness makes the branches irregular and sway; drowsiness greys the paper and blossom.
 */
internal class TreeScene(seed: Long) : PracticeScene {
  override val maxFps: Int get() = 30
  override val mistColor: Color get() = Color(0xFFF4F2EC)

  private val tree = FractalTree(seed = FractalTree.mix(seed, 0x7EE))
  private val segments = ArrayList<FractalTree.Segment>(FractalTree.MAX_SEGMENTS)
  private val events = ArrayList<SceneEvent>()
  private var time = 0.0
  private var calm = 0.5
  private var swayAmplitude = 0.01
  private var desaturation = 0.0
  private var lastRebaseCount = 0
  private var blossomThreshold = PracticeTuning.DEFAULT_BLOSSOM_THRESHOLD.toDouble()

  override fun step(dt: Float, input: NeuroInput) {
    time += dt
    val targetCalm = if (input.quality == SignalQuality.LOST) 0.5 else input.value.toDouble()
    calm += (targetCalm - calm) * (1.0 - exp(-dt / CALM_EASE_SEC))
    // Restlessness raises the wind; the amplitude itself eases like a damped spring settling.
    val targetSway = MIN_SWAY + (MAX_SWAY - MIN_SWAY) * (1.0 - calm)
    swayAmplitude += (targetSway - swayAmplitude) * (1.0 - exp(-dt / SWAY_EASE_SEC))
    val drowsy = if (input.quality == SignalQuality.LOST) 0.0 else ((input.drowsy - 0.4) / 0.4).coerceIn(0.0, 1.0)
    val targetDesat = if (input.state == StateLabel.DROWSY) max(drowsy, 0.6) else drowsy
    desaturation += (targetDesat - desaturation) * (1.0 - exp(-dt / CALM_EASE_SEC))

    tree.jitter = 1.1 - 0.9 * calm
    tree.advance(dt.toDouble())
    if (tree.rebaseCount != lastRebaseCount) {
      lastRebaseCount = tree.rebaseCount
      events += SceneEvent("tree_rebase", calm.toFloat())
    }
  }

  override fun applyTuning(tuning: PracticeTuning) {
    blossomThreshold = tuning.blossomThreshold.toDouble()
  }

  override fun DrawScope.draw(alpha: Float, input: NeuroInput, active: Boolean) {
    val desat = desaturation.toFloat()
    val paper = lerp(PAPER_WARM, PAPER_GREY, desat)
    drawRect(
      brush = Brush.radialGradient(
        colors = listOf(paper, lerp(paper, Color(0xFFB9B4A8), 0.55f)),
        center = Offset(size.width / 2, size.height * 0.5f),
        radius = max(size.width, size.height) * 0.75f,
      ),
    )

    tree.visibleSegments(size.width, size.height, segments) { depth ->
      swayAmplitude * sin(time * (0.7 + 0.05 * (depth % 5)) + depth * 0.6)
    }

    val blossomDensity = blossomDensity(calm, blossomThreshold)
    val blossom = lerp(BLOSSOM, Color(0xFF9A9494), desat)
    for (s in segments) {
      val inkAlpha = s.growth * (0.45f + 0.55f * min(1f, s.widthPx / 3f))
      drawLine(
        color = INK.copy(alpha = inkAlpha),
        start = Offset(s.x0, s.y0),
        end = Offset(s.x1, s.y1),
        strokeWidth = s.widthPx,
        cap = StrokeCap.Round,
      )
      if (s.isTip && FractalTree.unit(s.seed, 11) < blossomDensity) {
        val r = (2.2f + 2.2f * FractalTree.unit(s.seed, 12).toFloat()) * s.growth
        drawCircle(color = blossom.copy(alpha = 0.85f * s.growth), radius = r, center = Offset(s.x1, s.y1))
      }
    }
  }

  override fun drainEvents(): List<SceneEvent> {
    if (events.isEmpty()) return emptyList()
    val drained = events.toList()
    events.clear()
    return drained
  }

  internal companion object {
    /**
     * Share of branch tips in blossom: a few buds below the threshold band, opening across the 0.25
     * below [threshold], full blossom at and above it.
     */
    fun blossomDensity(calm: Double, threshold: Double): Double =
      MIN_BLOSSOM + (MAX_BLOSSOM - MIN_BLOSSOM) * FractalTree.smoothstep(threshold - 0.25, threshold, calm)

    const val MIN_BLOSSOM = 0.04
    const val MAX_BLOSSOM = 0.75
    const val CALM_EASE_SEC = 4.0
    const val SWAY_EASE_SEC = 2.5
    const val MIN_SWAY = 0.004
    const val MAX_SWAY = 0.035
    val PAPER_WARM = Color(0xFFF2EDE2)
    val PAPER_GREY = Color(0xFFD9D9D5)
    val INK = Color(0xFF1C2124)
    val BLOSSOM = Color(0xFFD9738E)
  }
}
