package com.mordin.samathascope.practice.fern

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.mordin.samathascope.StateLabel
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.PracticeScene
import com.mordin.samathascope.practice.SceneEvent
import com.mordin.samathascope.practice.SignalQuality
import com.mordin.samathascope.practice.sinkingGrey
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * A fern frond painted in teal watercolour, which the view drifts into forever: the same slow,
 * steady zoom into its hooked tip, so new pinnae keep unfurling and flowing outward (see
 * [FractalFern] for the shape, [FernPainter] for the painting).
 *
 * The signal moves what lives on the frond: restlessness stirs the small pinnae, sustained calm
 * builds blossom, sinking greys the colours. Each branch is also born with a character from the
 * state when it first appears: broad, upright, deeper-toned pinnae when calm, narrow, deeply cut,
 * paler ones when restless. It keeps them as it drifts out, so the new growth shows the present and
 * the grown frond remembers the session.
 *
 * And it greets every return. When attention comes back (a settled window after mind wandering or
 * sinking, counted as on the closing card), a soft light rises at the tip and a new pinna there
 * flowers in gold: one golden flower per return. They drift outward too, a quiet record of each
 * return: the app rewards coming back, not only staying.
 */
internal class FernScene(seed: Long) : PracticeScene {
  override val maxFps: Int get() = 30
  override val mistColor: Color get() = palette.mist

  private val fern = FractalFern(seed = FractalFern.mix(seed, 0x7EE))
  private val segments = ArrayList<FractalFern.Segment>(FractalFern.MAX_SEGMENTS)
  private val painter = FernPainter()
  private val paint = android.graphics.Paint().apply { isAntiAlias = true }
  /**
   * The leaf mesh takes its colours from its vertices: drawVertices multiplies them by the paint's
   * colour, so the paint is opaque white.
   */
  private val meshPaint = android.graphics.Paint().apply {
    style = android.graphics.Paint.Style.FILL
    color = android.graphics.Color.WHITE
  }
  /** This frame's ink colours, indexed as in [FernPainter], greyed by sinking. */
  private val inks = Array(InkBatches.COLORS) { Color.Black }

  private val flowers = FlowerMemory()
  // Per visible segment, this frame: flower age (-1 none), gold or not, and the branch's lushness.
  private var ages = IntArray(0)
  private var golden = BooleanArray(0)
  private var lush = FloatArray(0)
  private var parentLush = FloatArray(0)
  private val events = ArrayList<SceneEvent>()
  private val blossom = BlossomMeter()
  private var time = 0.0
  private var calm = 0.5
  private var swayAmplitude = MIN_SWAY
  private var desaturation = 0.0
  private var lastCycles = 0
  private var palette = DARK
  private val returns = ReturnWatch()
  private var sinceReturnSec = Double.MAX_VALUE
  // Gold flowers still to give for the latest return, one at a time, and when the last one opened.
  private var goldLeft = 0
  private var lastGoldAt = Double.NEGATIVE_INFINITY

  /** 0..1, for the guide and tests. */
  internal val blossomLevel: Float get() = blossom.level

  override fun step(dt: Float, input: NeuroInput) {
    time += dt
    val targetCalm = if (input.quality == SignalQuality.LOST) 0.5 else input.value.toDouble()
    calm += (targetCalm - calm) * (1.0 - exp(-dt / CALM_EASE_SEC))
    // Restlessness raises the wind in the pinnae; the amplitude eases like a settling spring.
    val targetSway = MIN_SWAY + (MAX_SWAY - MIN_SWAY) * (1.0 - calm)
    swayAmplitude += (targetSway - swayAmplitude) * (1.0 - exp(-dt / SWAY_EASE_SEC))
    val targetDesat = if (input.quality == SignalQuality.LOST) 0.0 else sinkingGrey(input.sinking).toDouble()
    desaturation += (targetDesat - desaturation) * (1.0 - exp(-dt / CALM_EASE_SEC))
    blossom.update(dt, input)
    sinceReturnSec += dt
    if (returns.update(input)) greetReturn()

    fern.advance(dt.toDouble())
    if (fern.cycles != lastCycles) {
      lastCycles = fern.cycles
      events += SceneEvent("fern_cycle", blossom.level)
    }
  }

  /** Attention came back: light at the tip, and gold flowers on the pinnae that appear next. */
  internal fun greetReturn() {
    sinceReturnSec = 0.0
    goldLeft = RETURN_FLOWERS
    lastGoldAt = Double.NEGATIVE_INFINITY
    events += SceneEvent("fern_return", blossom.level)
  }

  override fun applyTheme(dark: Boolean) {
    palette = if (dark) DARK else LIGHT
  }

  override fun DrawScope.draw(alpha: Float, input: NeuroInput, active: Boolean) {
    val desat = desaturation.toFloat()
    val p = palette
    drawRect(
      brush = Brush.radialGradient(
        colors = listOf(greyed(p.backgroundCentre, desat), greyed(p.backgroundEdge, desat)),
        center = Offset(size.width / 2, size.height * FractalFern.ANCHOR_Y.toFloat()),
        radius = max(size.width, size.height) * 0.8f,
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
    // The visible tip: the zoom centre lies a little beyond the last painted pinnae, in the
    // finest part of the hook, so the light and the gold flowers gather at the painted tip instead.
    val (fx, fy) = fern.fixedPointOnScreen(size.width, size.height)
    val leafPx = FernPainter.LEAF_LO_DP * density
    var hx = fx.toFloat()
    var hy = fy.toFloat()
    var nearest = Float.MAX_VALUE
    for (seg in segments) {
      if (seg.lengthPx < leafPx) continue
      val d = (seg.x1 - fx.toFloat()) * (seg.x1 - fx.toFloat()) + (seg.y1 - fy.toFloat()) * (seg.y1 - fy.toFloat())
      if (d < nearest) {
        nearest = d
        hx = seg.x1
        hy = seg.y1
      }
    }

    // The light of a return: rises in under a second, then fades over a few, behind the frond.
    val glow = returnGlow(sinceReturnSec)
    if (glow > 0.01f) {
      val radius = minOf(size.width, size.height) * GLOW_RADIUS
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(greyed(p.returnGlow, desat).copy(alpha = GLOW_ALPHA * glow), Color.Transparent),
          center = Offset(hx, hy),
          radius = radius,
        ),
        radius = radius,
        center = Offset(hx, hy),
      )
    }

    // Each branch is born with its flower (or none) and its lushness, decided once, when it first
    // comes into view, from the state at that moment, plus a little of its own.
    val share = blossomDensity(blossom.level.toDouble())
    flowers.beginFrame()
    if (sinceReturnSec > RETURN_FLOWERS_SEC) goldLeft = 0
    // Gold goes only to the newest pinnae at the tip, so it opens where growth begins and drifts
    // outward; elsewhere small branches come into view all over the screen at once.
    val heartPx = minOf(size.width, size.height) * HEART_RADIUS
    val lushNow = FractalFern.smoothstep(LUSH_FROM, LUSH_TO, calm).toFloat()
    if (ages.size < segments.size) {
      ages = IntArray(segments.size * 2)
      golden = BooleanArray(segments.size * 2)
      lush = FloatArray(segments.size * 2)
      parentLush = FloatArray(segments.size * 2)
    }
    for (i in segments.indices) {
      val seg = segments[i]
      val dx = seg.x1 - hx
      val dy = seg.y1 - hy
      val giveGold = goldLeft > 0 && time - lastGoldAt >= GOLD_INTERVAL_SEC && dx * dx + dy * dy < heartPx * heartPx
      val trait = (lushNow + (FractalFern.unit(seg.id, 31).toFloat() - 0.5f) * LUSH_JITTER).coerceIn(0f, 1f)
      ages[i] = flowers.flowerAge(seg.id, FractalFern.unit(seg.id, 11), if (giveGold) 1.0 else share, mark = giveGold, trait = trait)
      if (giveGold && flowers.lastWasNew) {
        goldLeft--
        lastGoldAt = time
      }
      golden[i] = flowers.lastMarked
      lush[i] = flowers.lastTrait
      // Parents come first in the list, so a visible parent's trait is already remembered.
      parentLush[i] = flowers.traitOf(seg.parentId, lush[i])
    }

    for (k in 0 until FernPainter.LEAF_HUES) {
      painter.leafPale[k] = greyed(p.leafPale[k], desat).toArgb() and 0xFFFFFF
      painter.leafDeep[k] = greyed(p.leafDeep[k], desat).toArgb() and 0xFFFFFF
    }
    painter.paint(segments, ages, golden, lush, parentLush, density)
    for (k in 0 until InkBatches.COLORS) inks[k] = greyed(p.inks[k], if (k >= FernPainter.BLOOM) desat * 0.8f else desat)
    drawIntoCanvas { canvas ->
      val native = canvas.nativeCanvas
      // Stems under the washes, flowers over them.
      drawLines(native, painter.stems)
      drawMesh(native, painter.leaves)
      drawDots(native, painter.blooms)
    }
  }

  private fun drawLines(canvas: android.graphics.Canvas, ink: InkBatches) {
    paint.style = android.graphics.Paint.Style.STROKE
    paint.strokeCap = android.graphics.Paint.Cap.BUTT
    for (i in 0 until ink.lineKeyCount) {
      val key = ink.lineKey(i)
      val batch = ink.lineBatch(key)
      paint.strokeWidth = InkBatches.widthOf(key)
      paint.color = inks[InkBatches.colorOf(key)].copy(alpha = InkBatches.alphaOf(key)).toArgb()
      canvas.drawLines(batch.points, 0, batch.count, paint)
    }
  }

  /**
   * The leaves: triangles coloured per vertex, one drawVertices call per chunk, into one layer laid
   * down at [FernPainter.LAYER_ALPHA], so overlapping lobes don't darken.
   */
  private fun drawMesh(canvas: android.graphics.Canvas, mesh: InkMesh) {
    if (mesh.vertexCount == 0) return
    val layer = canvas.saveLayerAlpha(null, (FernPainter.LAYER_ALPHA * 255f).toInt())
    for (c in 0 until mesh.chunkCount) {
      val first = mesh.chunkFirstVertex(c)
      canvas.drawVertices(
        android.graphics.Canvas.VertexMode.TRIANGLES,
        mesh.chunkVertexCount(c) * 2, mesh.xy, first * 2,
        null, 0,
        mesh.colors, first,
        mesh.indices, mesh.chunkFirstIndex(c), mesh.chunkIndexCount(c),
        meshPaint,
      )
    }
    canvas.restoreToCount(layer)
  }

  /** Filled circles, drawn as round points: one call per (size, colour, alpha). */
  private fun drawDots(canvas: android.graphics.Canvas, ink: InkBatches) {
    paint.style = android.graphics.Paint.Style.STROKE
    paint.strokeCap = android.graphics.Paint.Cap.ROUND
    for (i in 0 until ink.dotKeyCount) {
      val key = ink.dotKey(i)
      val batch = ink.dotBatch(key)
      paint.strokeWidth = InkBatches.diameterOf(key)
      paint.color = inks[InkBatches.colorOf(key)].copy(alpha = InkBatches.alphaOf(key)).toArgb()
      canvas.drawPoints(batch.points, 0, batch.count, paint)
    }
  }

  override fun drainEvents(): List<SceneEvent> {
    if (events.isEmpty()) return emptyList()
    val drained = events.toList()
    events.clear()
    return drained
  }

  /**
   * Colours for one theme. [inks] is indexed as in [FernPainter] (stem, blues, golds); leaves mix
   * [leafPale] and [leafDeep], each blue-teal, teal and sage.
   */
  internal class Palette(
    val backgroundCentre: Color,
    val backgroundEdge: Color,
    val leafPale: List<Color>,
    val leafDeep: List<Color>,
    val inks: List<Color>,
    val mist: Color,
    val returnGlow: Color,
  )

  internal companion object {
    /** Chance that a newly appearing branch flowers, for a blossom level 0..1. */
    fun blossomDensity(level: Double): Double = MIN_BLOSSOM + (MAX_BLOSSOM - MIN_BLOSSOM) * level.coerceIn(0.0, 1.0)

    /**
     * The light of a return, 0..1: rises over about [GLOW_RISE_SEC], peaks near 0.8 s, then fades
     * over a few seconds ([GLOW_FADE_SEC]).
     */
    fun returnGlow(sinceSec: Double): Float {
      if (sinceSec > GLOW_FADE_SEC * 5) return 0f
      val raw = (1.0 - exp(-sinceSec / GLOW_RISE_SEC)) * exp(-sinceSec / GLOW_FADE_SEC)
      return (raw / GLOW_PEAK).toFloat().coerceIn(0f, 1f)
    }

    const val GLOW_RISE_SEC = 0.35
    const val GLOW_FADE_SEC = 3.0
    /** The peak of the raw envelope, so [returnGlow] reaches 1. */
    val GLOW_PEAK = run {
      val tPeak = GLOW_RISE_SEC * kotlin.math.ln(1.0 + GLOW_FADE_SEC / GLOW_RISE_SEC)
      (1.0 - exp(-tPeak / GLOW_RISE_SEC)) * exp(-tPeak / GLOW_FADE_SEC)
    }
    const val GLOW_RADIUS = 0.3f
    const val GLOW_ALPHA = 0.3f
    /**
     * A return gives [RETURN_FLOWERS] gold flower (one every [GOLD_INTERVAL_SEC] at most, if more), to new
     * branches within [HEART_RADIUS] (of the short side) of the tip; any not given within
     * [RETURN_FLOWERS_SEC] lapse.
     */
    const val RETURN_FLOWERS = 1
    const val GOLD_INTERVAL_SEC = 0.35
    const val RETURN_FLOWERS_SEC = 8.0
    const val HEART_RADIUS = 0.22f

    const val MIN_BLOSSOM = 0.025
    const val MAX_BLOSSOM = 0.34
    /** Branches shorter than this (dp) are not drawn at all; see [FernPainter.LEAF_LO_DP]. */
    const val DETAIL_DP = 3.5
    /** Lushness follows calm from [LUSH_FROM] to [LUSH_TO] (0.5 is typical), ± half [LUSH_JITTER]. */
    const val LUSH_FROM = 0.3
    const val LUSH_TO = 0.8
    const val LUSH_JITTER = 0.3f
    const val CALM_EASE_SEC = 4.0
    const val SWAY_EASE_SEC = 2.5
    const val MIN_SWAY = 0.004
    const val MAX_SWAY = 0.06
    const val SWAY_FULL_DP = 15.0
    /** Matches [FractalFern.SWAY_MAX_PX] at the default detail limit; longer branches never sway. */
    const val SWAY_MAX_DP = 110.0

    /**
     * Light theme: deep teal ink on pale teal paper, like the indigo studies it is after. Dark theme:
     * soft sage-teal washes on deep teal, kept gentle so the contrast doesn't tire the eyes. Leaves
     * range from blue-teal through teal to sage, pale to deep (on the dark theme "deep" is the
     * stronger, lighter wash). Flowers are drops of deep blue and violet ink around a brighter heart; a
     * return's are bright golds. On the dark theme the blues are lifted, or they would vanish.
     */
    val LIGHT = Palette(
      backgroundCentre = Color(0xFFEAF2F0),
      backgroundEdge = Color(0xFFCFE1DD),
      leafPale = listOf(Color(0xFF74B8C9), Color(0xFF66B1AA), Color(0xFF8CC29A)),
      leafDeep = listOf(Color(0xFF0F5170), Color(0xFF0B4E53), Color(0xFF235F40)),
      inks = listOf(
        Color(0xFF184A51),
        Color(0xFF1F2E70), Color(0xFF2A3D93), Color(0xFF47307F), Color(0xFF6A6FD8),
        Color(0xFFE8A817), Color(0xFFF5C33B), Color(0xFFD9970F), Color(0xFFFFE08A),
      ),
      mist = Color(0xFFF2F7F6),
      returnGlow = Color(0xFFF6E3B0),
    )
    val DARK = Palette(
      backgroundCentre = Color(0xFF1B474B),
      backgroundEdge = Color(0xFF102F32),
      leafPale = listOf(Color(0xFF43829A), Color(0xFF4A8B85), Color(0xFF5E9068)),
      leafDeep = listOf(Color(0xFF9CCFE3), Color(0xFFA2D6C8), Color(0xFFBFDDA4)),
      inks = listOf(
        Color(0xFF8DB5AE),
        Color(0xFF5B72C8), Color(0xFF6B66CC), Color(0xFF8A66C4), Color(0xFFB7B2F4),
        Color(0xFFE2BE6A), Color(0xFFF0CF7E), Color(0xFFD4AE55), Color(0xFFF8E3A8),
      ),
      mist = Color(0xFF5F7F7E),
      returnGlow = Color(0xFFD9C08A),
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
 * build takes [GROW_SEC] with the value well above typical.
 */
internal class BlossomMeter {
  var level = 0f
    private set

  fun update(dtSec: Float, input: NeuroInput) {
    if (input.quality != SignalQuality.CLEAN) return
    val drive = ((input.value - TYPICAL) / DRIVE_SPAN).coerceIn(-1f, 1f)
    val rate = if (drive >= 0f) drive / GROW_SEC else drive / (GROW_SEC * FADE_SLOWER)
    level = (level + rate * dtSec).coerceIn(0f, 1f)
  }

  companion object {
    const val TYPICAL = 0.5f
    /** Bare to full blossom with the value held well above typical: a minute and a half. */
    const val GROW_SEC = 90f
    /** How far above typical counts as "well above": full build speed from 0.7 up. */
    const val DRIVE_SPAN = 0.2f
    const val FADE_SLOWER = 2f
  }
}

/**
 * Spots a return: a settled window after mind wandering or sinking, the same rule as the session's
 * closing card. Each scored window counts once, however many simulation steps it spans.
 */
internal class ReturnWatch {
  private var lastWindowAtMs = Long.MIN_VALUE
  private var drifted = false

  /** True on the step whose new window is a return. */
  fun update(input: NeuroInput): Boolean {
    if (input.atMs == 0L || input.atMs == lastWindowAtMs) return false
    lastWindowAtMs = input.atMs
    when (input.state) {
      StateLabel.SETTLED -> if (drifted) {
        drifted = false
        return true
      }
      StateLabel.MIND_WANDERING, StateLabel.SINKING -> drifted = true
      else -> Unit
    }
    return false
  }
}
