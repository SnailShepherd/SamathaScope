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
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/**
 * A fern crozier painted in teal watercolour: a frond rising from the bottom of the screen and
 * winding into a still centre, where new pinnae keep unfurling and drifting outward along the
 * spiral, forever (see [CrozierFern] for the shape, [FernSprings] for its motion, [FernPainter]
 * for the painting).
 *
 * The signal moves what lives on the frond: restlessness raises a gusty wind that flexes its turns
 * around the pinned centre (the stalk stays rooted) and sets the pinnae swaying, sustained calm builds blossom,
 * sinking greys the colours. Each pinna is born with a character from the state when it first comes
 * into its own: broad, round, deeper-toned leaflets when calm, narrow, pointed, paler ones when
 * restless. It keeps them as it drifts out, so the new growth shows the present and the grown
 * frond remembers the session. Birth happens a little out from the still centre: inside the quiet
 * heart around the tip nothing is born, and a pinna is stem-coloured and flowerless there; only as
 * it crosses out does it take its flower (or none) and, at once, its own colour, so a leaf is never
 * seen changing colour — and nothing appears or becomes fixed at the point the gaze rests on.
 *
 * And it greets every return. When attention comes back (a settled window after mind wandering or
 * sinking, counted as on the closing card), a soft light rises at the centre, the frond nods, and a
 * new pinna there flowers in gold: one golden flower per return. They drift outward too, a quiet
 * record of each return: the app rewards coming back, not only staying. The light is also the
 * light of settle itself: it holds at full while settle is sustained and fades a few seconds after
 * it breaks. While the mind sinks, besides the greying, a soft rounded halo of mist closes in
 * from the screen's edges and clears again.
 *
 * Each session begins with a tight fiddlehead sitting on the bottom edge. It unrolls while the
 * baseline is calibrated (or over a few seconds without one), from the base outward, its coil
 * growing and rising until its centre lands on the still point; only then does the zoom begin,
 * easing in. Only once the calibration is done does the frond have a fixed point: a small fixed
 * mark at the centre, as the background's glow settles on it, so the gaze can rest there while the
 * frond flows out of it. While the fiddlehead uncurls there is no mark. Once the zoom has eased in,
 * the outward flow itself settles to half its pace, so the frond lingers and its small movements
 * (sway, mist, returns) can be seen against it.
 */
internal class FernScene(seed: Long) : PracticeScene {
  // 20 frames a second: the zoom and sway are slow, and on a 60 Hz screen every frame still lasts
  // the same three refreshes, so it moves evenly; a third less work than 30.
  override val maxFps: Int get() = 20
  override val mistColor: Color get() = palette.mist

  private val springs = FernSprings(FernMath.mix(seed, 0x5B1))
  // Before a session the page shows the tight fiddlehead waiting on the bottom edge.
  private val fern = CrozierFern(seed = FernMath.mix(seed, 0x7EE)).apply {
    unfurl = START_UNFURL
    springs = this@FernScene.springs
  }
  private val segments = ArrayList<CrozierFern.Segment>(CrozierFern.MAX_SEGMENTS)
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
  // Per visible segment, this frame: flower age (-1 none), gold or not, the branch's lushness, and
  // how far a newborn leaflet has coloured in from the stem ink to its own colour (1 = fully).
  private var ages = IntArray(0)
  private var golden = BooleanArray(0)
  private var lush = FloatArray(0)
  private var parentLush = FloatArray(0)
  private var youth = FloatArray(0)
  private val events = ArrayList<SceneEvent>()
  private val blossom = BlossomMeter()
  private var time = 0.0
  private var calm = 0.5
  private var swayAmplitude = MIN_SWAY
  private var desaturation = 0.0
  private var lastTurns = 0
  private var palette = DARK
  private val returns = ReturnWatch()
  /**
   * The golden light of settle: rises as a return's light does, holds at full while settle is
   * sustained, and fades over [GLOW_FADE_SEC] when settle breaks.
   */
  private val settleGlow = SettleGlow()
  /** Calibration progress, and how far the fiddlehead has unrolled towards it. */
  private var calibration = 1f
  private var unfurled = START_UNFURL
  /** 0..1 as the zoom eases in after the frond has opened. */
  private var zoomIn = 0.0
  /**
   * 0..1 as the flow settles to its calmer pace once the zoom is fully in: the outward drift halves,
   * so the frond lingers and every motion cue (sway, mist, returns) reads more clearly.
   */
  private var settled = 0.0
  /** The low mist of sinking, 0..1. */
  private var mist = 0.0
  private val mistPaint = android.graphics.Paint().apply { isAntiAlias = true }
  private var mistShaderColor = 0
  /** The mist halo's paint, shader colour and the level its shader was built for. */
  private val haloPaint = android.graphics.Paint().apply { isAntiAlias = true }
  private var haloShaderColor = 0
  private var haloLevel = -1f
  private var sinceReturnSec = Double.MAX_VALUE
  // Gold flowers still to give for the latest return, one at a time, and when the last one opened.
  private var goldLeft = 0
  private var lastGoldAt = Double.NEGATIVE_INFINITY

  /** 0..1, for the guide and tests. */
  internal val blossomLevel: Float get() = blossom.level

  /** The golden light of settle this frame, 0..1, for tests. */
  internal val settleGlowLevel: Float get() = settleGlow.level

  override fun step(dt: Float, input: NeuroInput) {
    time += dt
    val targetCalm = if (input.quality == SignalQuality.LOST) 0.5 else input.value.toDouble()
    calm += (targetCalm - calm) * (1.0 - exp(-dt / CALM_EASE_SEC))
    // Restlessness raises the wind in the pinnae; the amplitude eases like a settling spring.
    val targetSway = MIN_SWAY + (MAX_SWAY - MIN_SWAY) * (1.0 - calm)
    swayAmplitude += (targetSway - swayAmplitude) * (1.0 - exp(-dt / SWAY_EASE_SEC))
    val targetDesat = if (input.quality == SignalQuality.LOST) 0.0 else sinkingGrey(input.sinking).toDouble()
    desaturation += (targetDesat - desaturation) * (1.0 - exp(-dt / CALM_EASE_SEC))
    // The low mist of sinking gathers slowly and clears a little more slowly still.
    val mistTarget = if (input.quality == SignalQuality.LOST) 0.0 else sinkingGrey(input.sinking).toDouble()
    mist += (mistTarget - mist) * (1.0 - exp(-dt / if (mistTarget > mist) MIST_RISE_SEC else MIST_CLEAR_SEC))
    blossom.update(dt, input)
    sinceReturnSec += dt
    if (returns.update(input)) greetReturn()
    // The light of settle: full while the latest scored window is settled, whatever made it
    // arrive — a return's greeting or simply staying with it.
    settleGlow.update(dt, returns.settledNow)
    springs.step(dt.toDouble(), swayAmplitude / MAX_SWAY)

    // The fiddlehead unrolls after the calibration, a second or so behind it, and never faster than
    // over [UNFURL_MIN_SEC]; then the zoom eases in.
    val gap = calibration - unfurled
    if (gap > 0.0) {
      unfurled += minOf(gap, gap * (1.0 - exp(-dt / UNFURL_FOLLOW_SEC)) + dt * 0.004, dt / UNFURL_MIN_SEC)
      if (calibration >= 1f && 1.0 - unfurled < 1e-4) unfurled = 1.0
    }
    fern.unfurl = unfurled
    // The rachis bends from its root while coiled and from its centre once open: the bend fades out
    // as the coil finishes opening and back in with the zoom, so the switch never jumps.
    if (unfurled < 1.0) {
      fern.bendGain = 1.0 - FernMath.smoothstep(0.85, 1.0, unfurled)
      return
    }
    zoomIn = minOf(1.0, zoomIn + dt / ZOOM_EASE_IN_SEC)
    fern.bendGain = FernMath.smoothstep(0.0, 1.0, zoomIn)
    // Once the zoom is fully in the flow eases to half its pace, over [FLOW_SETTLE_SEC].
    settled = minOf(1.0, settled + dt / FLOW_SETTLE_SEC * zoomIn)
    fern.advance(dt.toDouble() * FernMath.smoothstep(0.0, 1.0, zoomIn) * (1.0 - MATURE_FLOW_SLOWDOWN * settled))
    if (fern.turns != lastTurns) {
      lastTurns = fern.turns
      events += SceneEvent("fern_cycle", blossom.level)
    }
  }

  /** Attention came back: light at the centre, a nod, and a gold flower on a pinna that appears next. */
  internal fun greetReturn() {
    sinceReturnSec = 0.0
    goldLeft = RETURN_FLOWERS
    lastGoldAt = Double.NEGATIVE_INFINITY
    springs.nudge()
    events += SceneEvent("fern_return", blossom.level)
  }

  override fun onCalibration(progress: Float) {
    calibration = progress.coerceIn(0f, 1f)
  }

  override fun applyTheme(dark: Boolean) {
    palette = if (dark) DARK else LIGHT
  }

  override fun DrawScope.draw(alpha: Float, input: NeuroInput, active: Boolean) {
    val desat = desaturation.toFloat()
    val p = palette
    // The paper's light is centred on the view's focus — under the fiddlehead while it uncurls,
    // settling on the zoom centre (the fixed point) once the frond has opened.
    val (focusX, focusY) = fern.focusOnScreen(size.width, size.height)
    val anchor = Offset(focusX.toFloat(), focusY.toFloat())
    drawRect(
      brush = Brush.radialGradient(
        colors = listOf(greyed(p.backgroundCentre, desat), greyed(p.backgroundEdge, desat)),
        center = anchor,
        radius = max(size.width, size.height) * 0.8f,
      ),
    )
    // The still point itself, only once the calibration is done and the frond has opened: a small
    // fixed mark at the zoom centre (where the frond's tip sits and the camera is anchored), fading
    // in with the zoom, so the gaze can rest there while the view drifts into the tip. A warm halo,
    // and a dot in the stem ink so it reads on the pale paper as on the dark. While the fiddlehead
    // is still uncurling there is no mark — the uncurling is the thing to watch.
    if (zoomIn > 0.01) {
      val fade = zoomIn.toFloat()
      val mark = greyed(p.returnGlow, desat)
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(mark.copy(alpha = STILL_HALO_ALPHA * fade), Color.Transparent),
          center = anchor,
          radius = STILL_HALO_DP * density,
        ),
        radius = STILL_HALO_DP * density,
        center = anchor,
      )
      drawCircle(
        color = greyed(p.inks[FernPainter.STEM], desat).copy(alpha = STILL_DOT_ALPHA * fade),
        radius = STILL_DOT_DP * density,
        center = anchor,
      )
    }

    fern.visibleSegments(size.width, size.height, segments, density)
    // The light of settle gathers at the view's focus: the spiral's centre. A return greets it
    // (a nod, a gold flower); staying with it keeps it lit.
    val hx = focusX.toFloat()
    val hy = focusY.toFloat()
    val glow = settleGlow.level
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

    // Each pinna and pinnule is born with its flower (or none) and its lushness, decided once,
    // from the state at that moment, plus a little of its own. Its leaflets take after it. The
    // decision waits: within the quiet heart (this much of the short side around the tip) nothing
    // is born — a pinna there is stem-coloured and flowerless, and only as it crosses out does it
    // come into its own: flower (or none), character, and its colour at once. Flowers open only at
    // the heart — every flower appears between the last one and the centre, along the spiral — so
    // nothing appears or becomes fixed at the still point the gaze rests on, and none open out at
    // the frond's outer edge where old growth scrolls into view.
    val share = blossomDensity(blossom.level.toDouble())
    flowers.beginFrame()
    if (sinceReturnSec > RETURN_FLOWERS_SEC) goldLeft = 0
    // Gold goes only to the newest pinnae at the centre, so it opens where growth begins and drifts
    // outward; the violet blossom flowers keep to the same heart band.
    val heartPx = minOf(size.width, size.height) * HEART_RADIUS
    val quietPx = minOf(size.width, size.height) * QUIET_RADIUS
    val lushNow = FernMath.smoothstep(LUSH_FROM, LUSH_TO, calm).toFloat()
    if (ages.size < segments.size) {
      ages = IntArray(segments.size * 2)
      golden = BooleanArray(segments.size * 2)
      lush = FloatArray(segments.size * 2)
      parentLush = FloatArray(segments.size * 2)
      youth = FloatArray(segments.size * 2)
    }
    for (i in segments.indices) {
      val seg = segments[i]
      when (seg.kind) {
        CrozierFern.PINNA -> {
          val dx = seg.x1 - hx
          val dy = seg.y1 - hy
          val insideQuiet = dx * dx + dy * dy < quietPx * quietPx
          if (insideQuiet && !flowers.isKnown(seg.id)) {
            // Still in the quiet heart: indistinct — stem ink, no flower, nothing decided yet.
            ages[i] = -1
            golden[i] = false
            lush[i] = lushNow
            parentLush[i] = lushNow
            youth[i] = 0f
          } else {
            val giveGold = goldLeft > 0 && seg.kind == CrozierFern.PINNA && time - lastGoldAt >= GOLD_INTERVAL_SEC &&
              !insideQuiet && dx * dx + dy * dy < heartPx * heartPx
            // Blossom flowers open only at the heart too, like the gold: each flower appears
            // between the last one and the centre, along the spiral, never off at the frond's
            // outer edge where old growth scrolls into view.
            val chance = if (dx * dx + dy * dy < heartPx * heartPx) share else 0.0
            val trait = clamp01(lushNow + (FernMath.unit(seg.id, 31).toFloat() - 0.5f) * LUSH_JITTER)
            ages[i] = flowers.flowerAge(seg.id, FernMath.unit(seg.id, 11), if (giveGold) 1.0 else chance, mark = giveGold, trait = trait)
            if (giveGold && flowers.lastWasNew) {
              goldLeft--
              lastGoldAt = time
            }
            golden[i] = flowers.lastMarked
            lush[i] = flowers.lastTrait
            parentLush[i] = flowers.traitOf(seg.parentId, lush[i])
            youth[i] = colourIn(flowers.lastAge)
          }
        }
        else -> {
          // Pinnules and leaflets take their colour from the branch they grew from, not from
          // their own first appearance: a pinnule is born mid-screen, wherever its leaflet
          // grows past the detail limit, and it must arrive already in colour, not blink in.
          // Neither carries a flower — flowers open only at the heart, on pinnae.
          ages[i] = -1
          golden[i] = false
          lush[i] = flowers.traitOf(seg.parentId, lushNow)
          parentLush[i] = lush[i]
          youth[i] = if (seg.kind == CrozierFern.LEAFLET || seg.kind == CrozierFern.PINNULE) {
            val dx = seg.x1 - hx
            val dy = seg.y1 - hy
            if (dx * dx + dy * dy < quietPx * quietPx) 0f else colourIn(flowers.ageOf(seg.parentId, COLOUR_IN_FRAMES))
          } else {
            1f
          }
        }
      }
    }

    for (k in 0 until FernPainter.LEAF_HUES) {
      painter.leafPale[k] = greyed(p.leafPale[k], desat).toArgb() and 0xFFFFFF
      painter.leafDeep[k] = greyed(p.leafDeep[k], desat).toArgb() and 0xFFFFFF
    }
    painter.stemInk = greyed(p.inks[FernPainter.STEM], desat).toArgb() and 0xFFFFFF
    painter.paint(segments, ages, golden, lush, parentLush, youth, density)
    for (k in 0 until InkBatches.COLORS) inks[k] = greyed(p.inks[k], if (k >= FernPainter.BLOOM) desat * 0.8f else desat)
    drawIntoCanvas { canvas ->
      val native = canvas.nativeCanvas
      // Stems under the washes, flowers over them.
      drawLines(native, painter.stems)
      drawMesh(native, painter.leaves, layerAlpha = FernPainter.LAYER_ALPHA)
      drawDots(native, painter.blooms)
      if (mist > 0.01) drawMist(native, size.width, size.height, density, p.mist)
    }
  }

  /**
   * The mist of sinking: a soft rounded halo that closes in from all four edges of the screen —
   * its contours are ellipses in the screen's own shape, so it never shows corners — thickening and
   * pressing inwards as dullness lasts and thinning back out as attention returns, with a couple
   * of slow wisps drifting over it so it lives. (The controls' floating card hides the very
   * bottom, which is why the mist is a halo around the whole view rather than a bank below.)
   */
  private fun drawMist(canvas: android.graphics.Canvas, w: Float, h: Float, dp: Float, color: Color) {
    val level = FernMath.smoothstep(0.0, 1.0, mist).toFloat()
    if (level <= 0.01f) return
    val argb = color.toArgb()
    val rgb = argb and 0xFFFFFF
    val cx = w / 2f
    val cy = h / 2f

    // The halo: one elliptical wash, transparent at the centre, full at the rim. The inner edge
    // starts just outside the view and presses in by [HALO_REACH] as the mist thickens; the shader
    // is rebuilt only when the level has moved enough to see.
    haloPaint.alpha = (255f * MIST_ALPHA * level).toInt().coerceIn(0, 255)
    if (haloShaderColor != argb || Math.abs(level - haloLevel) > 0.004f) {
      haloShaderColor = argb
      haloLevel = level
      val inner = (HALO_INNER - HALO_REACH * level).toFloat()
      val bandEnd = (inner + HALO_BAND).toFloat()
      haloPaint.shader = android.graphics.RadialGradient(
        0f, 0f, HALO_RADIUS_U,
        intArrayOf(0, 0, rgb or (0xFF shl 24), rgb or (0xFF shl 24)),
        floatArrayOf(0f, inner / HALO_RADIUS_U, bandEnd / HALO_RADIUS_U, 1f),
        android.graphics.Shader.TileMode.CLAMP,
      )
    }
    canvas.save()
    canvas.translate(cx, cy)
    canvas.scale(cx, cy)
    canvas.drawCircle(0f, 0f, HALO_RADIUS_U, haloPaint)
    canvas.restore()

    // The wisps: two soft banks over the halo, one travelling along the bottom and one swaying
    // at the side, a fraction of the halo's strength.
    if (mistPaint.shader == null || argb != mistShaderColor) {
      mistShaderColor = argb
      mistPaint.shader = android.graphics.RadialGradient(
        0f, 0f, 1f,
        intArrayOf(rgb or (0xFF shl 24), rgb or (0x99 shl 24), rgb),
        floatArrayOf(0f, 0.5f, 1f),
        android.graphics.Shader.TileMode.CLAMP,
      )
    }
    val t = time.toFloat()
    val spanX = w * 1.8f
    for (k in MIST_BANKS.indices step BANK_FIELDS) {
      val drift = MIST_BANKS[k + 4] * dp * t
      val x = if (MIST_BANKS[k + 4] == 0f) {
        MIST_BANKS[k] * w
      } else {
        ((MIST_BANKS[k] * w + drift) % spanX + spanX) % spanX - w * 0.4f
      }
      val sway = MIST_BANKS[k + 5] * h * sin(t * SWAY_RATE + k)
      val y = MIST_BANKS[k + 1] * h + sway
      mistPaint.alpha = (255f * MIST_ALPHA * WISP_ALPHA * level).toInt().coerceIn(0, 255)
      canvas.save()
      canvas.translate(x, y)
      canvas.scale(MIST_BANKS[k + 2] * w, MIST_BANKS[k + 3] * h * (0.6f + 0.4f * level))
      canvas.drawCircle(0f, 0f, 1f, mistPaint)
      canvas.restore()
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
   * Triangles coloured per vertex, one drawVertices call per chunk. Below [layerAlpha] 1 they go into
   * one layer laid down at that alpha, so overlapping lobes don't darken.
   */
  private var chunkXy = FloatArray(0)
  private var chunkColors = IntArray(0)

  private fun drawMesh(canvas: android.graphics.Canvas, mesh: InkMesh, layerAlpha: Float) {
    if (mesh.vertexCount == 0) return
    val layer = if (layerAlpha < 1f) canvas.saveLayerAlpha(null, (layerAlpha * 255f).toInt()) else canvas.save()
    for (c in 0 until mesh.chunkCount) {
      val first = mesh.chunkFirstVertex(c)
      val count = mesh.chunkVertexCount(c)
      // Android's drawVertices offsets the (absent) texture array by the vertex offset too, and so
      // reads from a bad address unless that offset is 0: later chunks are copied to the start of
      // scratch arrays first.
      var xy = mesh.xy
      var colors = mesh.colors
      if (first != 0) {
        if (chunkXy.size < count * 2) {
          chunkXy = FloatArray(count * 2)
          chunkColors = IntArray(count)
        }
        System.arraycopy(mesh.xy, first * 2, chunkXy, 0, count * 2)
        System.arraycopy(mesh.colors, first, chunkColors, 0, count)
        xy = chunkXy
        colors = chunkColors
      }
      canvas.drawVertices(
        android.graphics.Canvas.VertexMode.TRIANGLES,
        count * 2, xy, 0,
        null, 0,
        colors, 0,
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

  /** How far a branch [COLOUR_IN_FRAMES] old has coloured in from the stem ink to its own colour. */
  private fun colourIn(ageFrames: Int): Float =
    FernMath.smoothstep(0.0, COLOUR_IN_FRAMES.toDouble(), ageFrames.toDouble()).toFloat()

  internal companion object {
    /** Chance that a newly appearing branch flowers, for a blossom level 0..1. */
    fun blossomDensity(level: Double): Double = MIN_BLOSSOM + (MAX_BLOSSOM - MIN_BLOSSOM) * level.coerceIn(0.0, 1.0)

    /** The still mark at the zoom centre: a halo and a dot, in dp and alpha. */
    const val STILL_HALO_DP = 7.0f
    const val STILL_HALO_ALPHA = 0.30f
    const val STILL_DOT_DP = 1.8f
    const val STILL_DOT_ALPHA = 0.85f
    /** The light of settle rises over [GLOW_RISE_SEC] and, when settle breaks, eases away over [GLOW_FADE_SEC]. */
    const val GLOW_RISE_SEC = 0.35
    const val GLOW_FADE_SEC = 3.0
    /**
     * The light holds this long after the last settled window before it begins to fade, so brief
     * flickers of uncertain or drifting windows inside a stretch of settle don't pulse it.
     */
    const val GLOW_HOLD_SEC = 4.0
    const val GLOW_RADIUS = 0.3f
    const val GLOW_ALPHA = 0.3f
    /**
     * A return gives [RETURN_FLOWERS] gold flower (one every [GOLD_INTERVAL_SEC] at most, if more),
     * to the next pinna that crosses out of the quiet heart — so it opens right at the halo's
     * edge, where the gaze rests; any not given within [RETURN_FLOWERS_SEC] lapse.
     */
    const val RETURN_FLOWERS = 1
    const val GOLD_INTERVAL_SEC = 0.35
    const val RETURN_FLOWERS_SEC = 20.0
    /**
     * Flowers open only in the narrow band between the quiet heart's edge and this radius (of the
     * short side) around the tip: every flower, violet or gold, appears in the same small ring
     * between the last flower and the centre, predictable enough to be noticed.
     */
    const val HEART_RADIUS = 0.16f
    /**
     * The quiet heart: within this much of the short side around the tip nothing is born. A pinna
     * is stem-coloured and flowerless inside it, and is first seen to itself — flower, character,
     * colour — only once it has crossed out.
     */
    const val QUIET_RADIUS = 0.15f

    const val MIN_BLOSSOM = 0.025
    const val MAX_BLOSSOM = 0.34
    /** Lushness follows calm from [LUSH_FROM] to [LUSH_TO] (0.5 is typical), ± half [LUSH_JITTER]. */
    const val LUSH_FROM = 0.3
    const val LUSH_TO = 0.8
    const val LUSH_JITTER = 0.3f
    const val CALM_EASE_SEC = 4.0
    /**
     * How many frames a newborn pinna takes to colour in from the stem ink to its own colour
     * (at [maxFps] frames a second). A blink: the change reads as instant — a leaf is stem-coloured
     * in the quiet heart and itself the moment it is out — so no leaf is ever seen changing colour.
     */
    const val COLOUR_IN_FRAMES = 6
    /** The fiddlehead follows the calibration this far behind, and never opens faster than this. */
    const val UNFURL_FOLLOW_SEC = 1.2
    const val UNFURL_MIN_SEC = 6.0
    /** How far uncurled the fiddlehead starts: tight, on the bottom edge. */
    const val START_UNFURL = 0.0
    const val ZOOM_EASE_IN_SEC = 4.0
    /** Once the zoom is fully in, the outward flow eases to this much slower a pace over [FLOW_SETTLE_SEC]. */
    const val FLOW_SETTLE_SEC = 12.0
    const val MATURE_FLOW_SLOWDOWN = 0.5
    const val MIST_RISE_SEC = 5.0
    const val MIST_CLEAR_SEC = 7.0
    const val MIST_ALPHA = 0.8f
    /** How strong the drifting wisps are over the halo, as a share of [MIST_ALPHA]. */
    const val WISP_ALPHA = 0.4f
    /**
     * The halo, in a unit ellipse space where 1 is the distance from the centre to each edge's
     * midpoint (the screen's corners sit at about 1.41): the gradient runs to [HALO_RADIUS_U], the
     * mist starts just outside the view at [HALO_INNER] and presses in by [HALO_REACH] as the mist
     * thickens, fading in over [HALO_BAND]. Its contours are ellipses in the screen's own shape,
     * so the halo is rounded and never shows corners.
     */
    const val HALO_RADIUS_U = 1.6f
    const val HALO_INNER = 1.02
    const val HALO_REACH = 0.34
    const val HALO_BAND = 0.5
    /** One wisp's values in [MIST_BANKS]: see the array. */
    const val BANK_FIELDS = 6
    /** The side wisp's slow up-and-down sway: full cycle in [SWAY_PERIOD_SEC]. */
    const val SWAY_PERIOD_SEC = 45.0
    const val SWAY_RATE = (2.0 * PI / SWAY_PERIOD_SEC).toFloat()
    /**
     * The two mist wisps, drifting over the halo so it lives: x, y (shares of width and height, of
     * the wisp's centre), half-width, half-height (shares), drift (dp per second; 0 to hold an edge
     * off-screen, swaying instead), and the sway (share of height).
     */
    val MIST_BANKS = floatArrayOf(
      0.15f, 1.06f, 0.62f, 0.26f, 2.5f, 0.00f,
      1.13f, 0.55f, 0.26f, 0.45f, 0.0f, 0.06f,
    )
    /** The wind (as a share of [MAX_SWAY]) follows restlessness, easing like a settling spring. */
    const val SWAY_EASE_SEC = 2.5
    const val MIN_SWAY = 0.004
    const val MAX_SWAY = 0.06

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
 * The golden light of settle, 0..1: rises over [FernScene.GLOW_RISE_SEC] while the latest scored
 * window is settled and holds at full for as long as settle is sustained — and for
 * [FernScene.GLOW_HOLD_SEC] after it breaks, so a flicker of uncertain or drifting windows between
 * settled ones doesn't pulse the light. After that it eases away over [FernScene.GLOW_FADE_SEC].
 */
internal class SettleGlow {
  var level = 0f
    private set

  private var sinceSettledSec = Double.MAX_VALUE

  fun update(dtSec: Float, settledNow: Boolean) {
    sinceSettledSec = if (settledNow) 0.0 else sinceSettledSec + dtSec
    val target = if (sinceSettledSec < FernScene.GLOW_HOLD_SEC) 1f else 0f
    val tau = if (target > level) FernScene.GLOW_RISE_SEC else FernScene.GLOW_FADE_SEC
    level += (target - level) * (1f - exp(-dtSec / tau.toFloat()))
  }
}

/**
 * Spots a return: a settled window after mind wandering, sinking or being off the object, the same
 * closing card. Each scored window counts once, however many simulation steps it spans.
 */
internal class ReturnWatch {
  private var lastWindowAtMs = Long.MIN_VALUE
  private var drifted = false

  /**
   * Whether the latest scored window is settled. The scene's golden light holds at full while
   * this is true, so sustained settle keeps the light that reaching it raised.
   */
  var settledNow = false
    private set

  /** True on the step whose new window is a return. */
  fun update(input: NeuroInput): Boolean {
    if (input.atMs == 0L || input.atMs == lastWindowAtMs) return false
    lastWindowAtMs = input.atMs
    settledNow = input.state == StateLabel.SETTLED
    when (input.state) {
      StateLabel.SETTLED -> if (drifted) {
        drifted = false
        return true
      }
      StateLabel.MIND_WANDERING, StateLabel.SINKING, StateLabel.OFF_OBJECT -> drifted = true
      else -> Unit
    }
    return false
  }
}
