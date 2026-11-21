package com.mordin.samathascope.practice.fern

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import com.mordin.samathascope.practice.BlossomSpeed
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.PracticeScene
import com.mordin.samathascope.practice.PracticeTuning
import com.mordin.samathascope.practice.SceneEvent
import com.mordin.samathascope.practice.SignalQuality
import com.mordin.samathascope.practice.sinkingGrey
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * A fern the view drifts into forever, like a Mandelbrot zoom: the same slow, steady zoom towards
 * the centre, and the fern's shape never changes. The signal only moves what lives on the fern:
 * restlessness stirs the small twigs, sustained calm builds blossom, sinking greys the colours.
 */
internal class FernScene(seed: Long) : PracticeScene {
  override val maxFps: Int get() = 30
  override val mistColor: Color get() = palette.mist

  private val fern = FractalFern(seed = FractalFern.mix(seed, 0x7EE))
  private val segments = ArrayList<FractalFern.Segment>(FractalFern.MAX_SEGMENTS)
  private val paths = HashMap<Int, Path>()
  private val lineBatches = HashMap<Int, PointBatch>()
  private val jointBatches = HashMap<Int, PointBatch>()
  private val paint = android.graphics.Paint().apply {
    isAntiAlias = true
    style = android.graphics.Paint.Style.STROKE
  }

  /** The shared paint set up for a (width, alpha) batch key. */
  private fun batchPaint(key: Int, ink: Color, cap: android.graphics.Paint.Cap): android.graphics.Paint {
    paint.strokeWidth = (key / 16) / 2f
    paint.strokeCap = cap
    paint.color = ink.copy(alpha = (key % 16).toFloat() / ALPHA_STEPS).toArgb()
    return paint
  }

  /** A growing array of x, y pairs, reused every frame. */
  private class PointBatch {
    var points = FloatArray(256)
    var count = 0

    fun clear() {
      count = 0
    }

    fun add(x: Float, y: Float) {
      if (count + 2 > points.size) points = points.copyOf(points.size * 2)
      points[count++] = x
      points[count++] = y
    }
  }
  private val flowers = FlowerMemory()
  private val events = ArrayList<SceneEvent>()
  private val blossom = BlossomMeter()
  private var time = 0.0
  private var calm = 0.5
  private var swayAmplitude = MIN_SWAY
  private var desaturation = 0.0
  private var lastCycles = 0
  private var palette = DARK

  /** 0..1, for the guide and tests. */
  internal val blossomLevel: Float get() = blossom.level

  override fun step(dt: Float, input: NeuroInput) {
    time += dt
    val targetCalm = if (input.quality == SignalQuality.LOST) 0.5 else input.value.toDouble()
    calm += (targetCalm - calm) * (1.0 - exp(-dt / CALM_EASE_SEC))
    // Restlessness raises the wind in the twigs; the amplitude eases like a settling spring.
    val targetSway = MIN_SWAY + (MAX_SWAY - MIN_SWAY) * (1.0 - calm)
    swayAmplitude += (targetSway - swayAmplitude) * (1.0 - exp(-dt / SWAY_EASE_SEC))
    val targetDesat = if (input.quality == SignalQuality.LOST) 0.0 else sinkingGrey(input.sinking).toDouble()
    desaturation += (targetDesat - desaturation) * (1.0 - exp(-dt / CALM_EASE_SEC))
    blossom.update(dt, input)

    fern.advance(dt.toDouble())
    if (fern.cycles != lastCycles) {
      lastCycles = fern.cycles
      events += SceneEvent("fern_cycle", blossom.level)
    }
  }

  override fun applyTuning(tuning: PracticeTuning) {
    blossom.speed = tuning.blossomSpeed
  }

  override fun applyTheme(dark: Boolean) {
    palette = if (dark) DARK else LIGHT
  }

  override fun DrawScope.draw(alpha: Float, input: NeuroInput, active: Boolean) {
    val desat = desaturation.toFloat()
    val p = palette
    val centre = greyed(p.backgroundCentre, desat)
    val edge = greyed(p.backgroundEdge, desat)
    drawRect(
      brush = Brush.radialGradient(
        colors = listOf(centre, edge),
        center = Offset(size.width / 2, size.height / 2),
        radius = max(size.width, size.height) * 0.7f,
      ),
    )

    val amp = swayAmplitude
    val t = time
    val dp = density.toDouble()
    val swayFull = SWAY_FULL_DP * dp
    val swayMax = SWAY_MAX_DP * dp
    fern.visibleSegments(size.width, size.height, segments, minSegmentPx = DETAIL_DP * dp) { lengthPx, key ->
      val weight = 1.0 - FractalFern.smoothstep(swayFull, swayMax, lengthPx)
      if (weight <= 0.0) 0.0 else amp * weight * sin(t * (0.6 + 0.5 * FractalFern.unit(key, 21)) + 6.283 * FractalFern.unit(key, 22))
    }

    val share = blossomDensity(blossom.level.toDouble())
    val ink = greyed(p.ink, desat)
    val bloom = greyed(p.blossom, desat * 0.8f)
    // How the strokes are drawn matters more than how many there are. A wide antialiased curve is
    // rasterised on the CPU into a mask the size of its path's bounds, and a batched path spans the
    // whole screen: a full-screen mask per batch per frame cost more than a whole core. So:
    // - twigs thinner than HAIRLINE_PX are curves drawn as hairlines (the GPU draws those directly),
    //   batched into one path per alpha step, with their thinness turned into transparency;
    // - wider branches are drawn as a few straight pieces with round joints: plain lines and circles
    //   also go straight to the GPU. Strokes are capped so big branches stay fine, like filaments.
    val maxStroke = (MAX_STROKE_DP * dp).toFloat()
    paths.values.forEach { it.reset() }
    for (s in segments) {
      val stroke = minOf(s.widthPx, maxStroke)
      if (stroke >= HAIRLINE_PX) continue
      val inkAlpha = s.growth * (0.5f + 0.5f * minOf(1f, stroke / 3f)) * stroke.coerceAtLeast(0.35f)
      val alphaBucket = (inkAlpha * ALPHA_STEPS).toInt().coerceIn(1, ALPHA_STEPS)
      val path = paths.getOrPut(alphaBucket) { Path() }
      path.moveTo(s.x0, s.y0)
      path.quadraticTo(s.cx, s.cy, s.x1, s.y1)
    }
    for ((bucket, path) in paths) {
      if (path.isEmpty) continue
      drawPath(path, color = ink.copy(alpha = bucket.toFloat() / ALPHA_STEPS), style = Stroke(width = 0f))
    }
    // The pieces and joints are batched per (width, alpha) step and drawn with one native call each:
    // a Compose call per piece cost the main thread more than the drawing saved.
    lineBatches.values.forEach { it.clear() }
    jointBatches.values.forEach { it.clear() }
    for (s in segments) {
      val stroke = minOf(s.widthPx, maxStroke)
      if (stroke < HAIRLINE_PX) continue
      val inkAlpha = s.growth * (0.5f + 0.5f * minOf(1f, stroke / 3f))
      val key = (stroke * 2f).toInt().coerceIn(1, 255) * 16 + (inkAlpha * ALPHA_STEPS).toInt().coerceIn(1, ALPHA_STEPS)
      val lines = lineBatches.getOrPut(key) { PointBatch() }
      val joints = if (stroke >= ROUND_JOINT_PX) jointBatches.getOrPut(key) { PointBatch() } else null
      var px = s.x0
      var py = s.y0
      joints?.add(px, py)
      // Enough pieces that no corner shows: one per PIECE_PX of length on screen.
      val pieces = (s.lengthPx / PIECE_PX).toInt().coerceIn(2, MAX_PIECES)
      for (k in 1..pieces) {
        val t = k.toFloat() / pieces
        val u = 1f - t
        val x = u * u * s.x0 + 2f * u * t * s.cx + t * t * s.x1
        val y = u * u * s.y0 + 2f * u * t * s.cy + t * t * s.y1
        lines.add(px, py)
        lines.add(x, y)
        if (k < pieces) joints?.add(x, y)
        px = x
        py = y
      }
    }
    drawIntoCanvas { canvas ->
      val native = canvas.nativeCanvas
      for ((key, batch) in lineBatches) {
        if (batch.count == 0) continue
        native.drawLines(batch.points, 0, batch.count, batchPaint(key, ink, android.graphics.Paint.Cap.BUTT))
      }
      for ((key, batch) in jointBatches) {
        if (batch.count == 0) continue
        native.drawPoints(batch.points, 0, batch.count, batchPaint(key, ink, android.graphics.Paint.Cap.ROUND))
      }
    }
    // Flowers are decided once per branch, when it first appears as one of the newest twigs at the
    // centre, from the blossom level at that moment. They then stay on their branch, opening fully as
    // it grows, and drift outward with the zoom: the older spiral keeps the flowers it earned.
    flowers.beginFrame()
    val budPx = (FLOWER_BUD_DP * dp).toFloat()
    val fullPx = (FLOWER_FULL_DP * dp).toFloat()
    val openAtPx = (FLOWER_OPEN_AT_DP * dp).toFloat()
    for (s in segments) {
      val age = flowers.flowerAge(s.id, FractalFern.unit(s.id, 11), share)
      if (age < 0) continue
      val open = (s.lengthPx / openAtPx).coerceIn(0f, 1f)
      val radius = budPx + (fullPx - budPx) * open * (0.8f + 0.4f * FractalFern.unit(s.id, 12).toFloat())
      // A bud fades in with its twig (the newest twigs are barely drawn yet), and over a second for
      // flowers first seen already large, on the first frame of a session.
      val alpha = 0.9f * minOf(1f, age / 30f) * s.growth
      if (alpha < 0.02f) continue
      drawCircle(color = bloom.copy(alpha = alpha), radius = radius, center = Offset(s.x1, s.y1))
    }
  }

  override fun drainEvents(): List<SceneEvent> {
    if (events.isEmpty()) return emptyList()
    val drained = events.toList()
    events.clear()
    return drained
  }

  /** Colours for one theme. */
  internal class Palette(
    val backgroundCentre: Color,
    val backgroundEdge: Color,
    val ink: Color,
    val blossom: Color,
    val mist: Color,
  )

  internal companion object {
    /** Chance that a newly appearing twig flowers, for a blossom level 0..1. */
    fun blossomDensity(level: Double): Double = MIN_BLOSSOM + (MAX_BLOSSOM - MIN_BLOSSOM) * level.coerceIn(0.0, 1.0)

    const val MIN_BLOSSOM = 0.01
    const val MAX_BLOSSOM = 0.35
    const val DETAIL_DP = 2.5
    const val MAX_STROKE_DP = 3.5
    const val ALPHA_STEPS = 8
    /** Strokes thinner than this many pixels are drawn as hairlines (see draw). */
    const val HAIRLINE_PX = 1.5f
    /** Wider strokes are drawn as straight pieces about this long, with round joints from this width on. */
    const val PIECE_PX = 18f
    const val MAX_PIECES = 16
    const val ROUND_JOINT_PX = 2.5f
    /** A new flower is a bud this size; it opens fully once its branch is [FLOWER_OPEN_AT_DP] long. */
    const val FLOWER_BUD_DP = 0.8f
    const val FLOWER_FULL_DP = 2.6f
    const val FLOWER_OPEN_AT_DP = 14f
    const val CALM_EASE_SEC = 4.0
    const val SWAY_EASE_SEC = 2.5
    const val MIN_SWAY = 0.004
    const val MAX_SWAY = 0.06
    const val SWAY_FULL_DP = 15.0
    /** Matches [FractalFern.SWAY_MAX_PX] at the default detail limit; longer branches never sway. */
    const val SWAY_MAX_DP = 110.0

    /**
     * Teal, deep in the dark theme and muted in the light theme, so neither glares nor swallows. In the
     * dark theme the ink is a soft sage rather than near-white, so the contrast doesn't tire the eyes.
     */
    val DARK = Palette(
      backgroundCentre = Color(0xFF1B474B),
      backgroundEdge = Color(0xFF102F32),
      ink = Color(0xFF94B8B1),
      blossom = Color(0xFFC995A6),
      mist = Color(0xFF5F7F7E),
    )
    val LIGHT = Palette(
      backgroundCentre = Color(0xFFA7CAC5),
      backgroundEdge = Color(0xFF82AAA5),
      ink = Color(0xFF10292C),
      blossom = Color(0xFFC24F76),
      mist = Color(0xFFDCE8E6),
    )

    /** [color] moved towards a grey of the same lightness by [amount]. */
    fun greyed(color: Color, amount: Float): Color {
      if (amount <= 0f) return color
      val l = color.luminance()
      val grey = Color(l, l, l, color.alpha)
      return lerp(color, lerp(grey, color, 0.15f), amount.coerceIn(0f, 1f))
    }
  }
}

/**
 * Blossom as a reward for staying with it: it builds while the value is above your typical level
 * (0.5), fades half as fast while below, and holds still while the signal is held or lost. The full
 * build takes [BlossomSpeed.growSec] with the value well above typical.
 */
internal class BlossomMeter(var speed: BlossomSpeed = BlossomSpeed.NORMAL) {
  var level = 0f
    private set

  fun update(dtSec: Float, input: NeuroInput) {
    if (input.quality != SignalQuality.CLEAN) return
    val drive = ((input.value - TYPICAL) / DRIVE_SPAN).coerceIn(-1f, 1f)
    val rate = if (drive >= 0f) drive / speed.growSec else drive / (speed.growSec * FADE_SLOWER)
    level = (level + rate * dtSec).coerceIn(0f, 1f)
  }

  companion object {
    const val TYPICAL = 0.5f
    /** How far above typical counts as "well above": full build speed from 0.7 up. */
    const val DRIVE_SPAN = 0.2f
    const val FADE_SLOWER = 2f
  }
}
