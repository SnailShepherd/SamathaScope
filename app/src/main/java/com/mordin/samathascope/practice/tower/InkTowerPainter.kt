package com.mordin.samathascope.practice.tower

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withClip
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/** ARGB colour from components. */
private fun argb(a: Int, r: Int, g: Int, b: Int): Int = (a shl 24) or (r shl 16) or (g shl 8) or b
private fun rgb(r: Int, g: Int, b: Int): Int = argb(255, r, g, b)
private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

/** Mixes two opaque colours. */
private fun mix(a: Int, b: Int, t: Float): Int {
  fun ch(c: Int, s: Int) = (c shr s) and 0xFF
  fun m(s: Int) = (ch(a, s) + (ch(b, s) - ch(a, s)) * t).toInt()
  return rgb(m(16), m(8), m(0))
}

/** The ink-wash look's colours: [LIGHT] after a misty peaks painting, [DARK] a teal night. */
internal class InkPalette(
  val skyTop: Int,
  val skyBottom: Int,
  /** The sky's top when restless: duller, greyer. */
  val skyRestless: Int,
  val sun: Int,
  val halo: Int,
  val haloAlpha: Int,
  val ridges: IntArray,
  val fog: Int,
  val fogAlpha: Int,
  val fogRestlessAlpha: Int,
  val veil: Int,
  /** The restless veil's strength at the top and bottom of the screen, and of fog across the tower. */
  val veilTop: Int,
  val veilBottom: Int,
  val towerFog: Int,
  val cragTop: Int,
  val cragBottom: Int,
  val stoneLight: Int,
  val stoneDark: Int,
  val shadow: Int,
  val ink: Int,
  val fleck: Int,
  val moss: IntArray,
  val flower: Int,
  val vine: Int,
  val bird: Int,
  val bestLine: Int,
  /** The veil drawn while the signal is held. */
  val mist: Int,
) {
  companion object {
    val LIGHT = InkPalette(
      skyTop = rgb(168, 222, 214), skyBottom = rgb(244, 250, 248), skyRestless = rgb(150, 190, 190),
      sun = rgb(222, 108, 76), halo = rgb(255, 238, 220), haloAlpha = 150,
      ridges = intArrayOf(rgb(196, 226, 220), rgb(150, 200, 194), rgb(98, 160, 158), rgb(56, 120, 124)),
      fog = rgb(244, 250, 248), fogAlpha = 170, fogRestlessAlpha = 60, veil = rgb(230, 240, 238), veilTop = 40, veilBottom = 105, towerFog = 105,
      cragTop = rgb(20, 66, 72), cragBottom = rgb(112, 168, 166),
      stoneLight = rgb(206, 228, 224), stoneDark = rgb(52, 100, 106), shadow = rgb(16, 42, 46), ink = rgb(18, 50, 56),
      fleck = rgb(246, 250, 248),
      moss = intArrayOf(rgb(86, 140, 116), rgb(122, 172, 140), rgb(62, 112, 98)), flower = rgb(214, 96, 70),
      vine = rgb(34, 78, 70), bird = rgb(40, 72, 74), bestLine = argb(170, 214, 96, 70), mist = rgb(232, 242, 240),
    )
    val DARK = InkPalette(
      skyTop = rgb(8, 28, 32), skyBottom = rgb(26, 64, 68), skyRestless = rgb(22, 38, 42),
      sun = rgb(210, 226, 220), halo = rgb(150, 190, 184), haloAlpha = 55,
      ridges = intArrayOf(rgb(44, 92, 94), rgb(36, 80, 84), rgb(28, 66, 72), rgb(20, 54, 60)),
      fog = rgb(86, 130, 128), fogAlpha = 110, fogRestlessAlpha = 40, veil = rgb(52, 84, 86), veilTop = 25, veilBottom = 70, towerFog = 70,
      cragTop = rgb(10, 34, 38), cragBottom = rgb(34, 74, 78),
      stoneLight = rgb(142, 176, 172), stoneDark = rgb(28, 60, 66), shadow = rgb(4, 16, 18), ink = rgb(6, 20, 24),
      fleck = rgb(190, 214, 210),
      moss = intArrayOf(rgb(64, 108, 94), rgb(88, 132, 112), rgb(50, 88, 80)), flower = rgb(196, 112, 88),
      vine = rgb(28, 62, 56), bird = rgb(120, 156, 150), bestLine = argb(160, 196, 112, 88), mist = rgb(58, 92, 94),
    )
  }
}

/**
 * Brushed mountain lines for the backdrop: hills of their own height, width, steepness and lean,
 * some flat-topped, placed unevenly, with a little roughness. Pure, so it is tested on the JVM.
 */
internal object InkRidges {
  /** Heights 0..~1.1 at [samples] points evenly across the width. */
  fun heights(seed: Long, peaks: Int, samples: Int): FloatArray {
    val rnd = Random(seed)
    class Hill(val cx: Double, val height: Double, val left: Double, val right: Double, val k: Double, val plateau: Double)
    val hills = ArrayList<Hill>()
    var x = -0.25 + 0.35 * rnd.nextDouble()
    while (x < 1.25) {
      val height = when (rnd.nextInt(3)) {
        0 -> 0.25 + 0.25 * rnd.nextDouble()
        1 -> 0.5 + 0.3 * rnd.nextDouble()
        else -> 0.8 + 0.2 * rnd.nextDouble()
      }
      val plateau = if (rnd.nextInt(3) == 0) 0.01 + 0.04 * rnd.nextDouble() else 0.0
      hills += Hill(x, height, 0.04 + 0.26 * rnd.nextDouble(), 0.04 + 0.26 * rnd.nextDouble(), 1.1 + 1.3 * rnd.nextDouble(), plateau)
      x += (0.6 + rnd.nextDouble()) / peaks
    }
    val out = FloatArray(samples)
    var walk = 0.0
    for (i in 0 until samples) {
      walk = 0.85 * walk + (rnd.nextDouble() * 2 - 1)
      val u = i.toDouble() / (samples - 1)
      var h = 0.0
      for (hill in hills) {
        val d = max(0.0, abs(u - hill.cx) - hill.plateau)
        val w = if (u < hill.cx) hill.left else hill.right
        h = max(h, hill.height * exp(-Math.pow(d / w, hill.k)))
      }
      out[i] = (h + 0.012 * walk * (0.3 + h)).toFloat()
    }
    return out
  }
}

/**
 * Vines that root on the plinth and climb the frozen stones: each shoot wanders upwards in small
 * steps, leaning back towards the middle, and now and then forks into a shorter side shoot. The
 * shapes depend only on the seed and are generated as far up as needed, so they never change once
 * drawn; only how far along them the vine has grown does.
 */
internal class VineField(seed: Long) {
  /** One shoot: points with the path length from the root (metres) at each. */
  class Shoot(val root: Int, val thickness: Float) {
    val x = ArrayList<Double>()
    val y = ArrayList<Double>()
    val s = ArrayList<Double>()
    val leaf = ArrayList<Int>() // 0: no leaf; -1 / 1: a leaf on that side.
  }

  private val rnd = Random(seed)
  /** Each root grows from its own random stream, so its shape never depends on how far the others got. */
  private val rootRnd = Array(ROOTS) { Random(seed * 1_000_003L + it) }
  val shoots = ArrayList<Shoot>()
  /** Growth speed (m/s) of each root's vine, and how far below the frozen top it stops. */
  val speed = DoubleArray(ROOTS) { 0.008 + 0.008 * rnd.nextDouble() }
  val margin = DoubleArray(ROOTS) { 0.05 + 0.3 * rnd.nextDouble() }
  private val heading = DoubleArray(ROOTS)
  private val main = ArrayList<Shoot>()

  init {
    for (r in 0 until ROOTS) {
      val shoot = Shoot(r, 1f)
      shoot.x += -0.2 + 0.4 * r / (ROOTS - 1) + 0.03 * (rnd.nextDouble() * 2 - 1)
      shoot.y += TowerGame.PLINTH_TOP
      shoot.s += 0.0
      shoot.leaf += 0
      heading[r] = 0.5 * (rnd.nextDouble() * 2 - 1)
      main += shoot
      shoots += shoot
    }
  }

  /** Grows every main shoot's shape up to [topY]. */
  fun ensure(topY: Double) {
    for ((r, shoot) in main.withIndex()) {
      val rnd = rootRnd[r]
      while (shoot.y.last() < topY) {
        val x = shoot.x.last()
        val k = shoot.x.size
        heading[r] += (rnd.nextDouble() * 2 - 1) * 0.45 - 0.25 * heading[r] - 0.72 * x
        val nx = (x + STEP * sin(heading[r])).coerceIn(-LIMIT, LIMIT)
        val ny = shoot.y.last() + STEP * cos(heading[r])
        shoot.x += nx
        shoot.y += ny
        shoot.s += shoot.s.last() + STEP
        shoot.leaf += if (rnd.nextDouble() < 0.85) (if (k % 2 == 0) 1 else -1) else 0
        if (k > 3 && rnd.nextDouble() < 0.07) branch(shoot, r, heading[r], rnd)
      }
    }
  }

  private fun branch(parent: Shoot, root: Int, parentHeading: Double, rnd: Random) {
    val b = Shoot(root, 0.6f)
    var h = parentHeading + (if (rnd.nextBoolean()) 1 else -1) * (0.6 + 0.4 * rnd.nextDouble())
    b.x += parent.x.last()
    b.y += parent.y.last()
    b.s += parent.s.last()
    b.leaf += 0
    val steps = 8 + rnd.nextInt(12)
    for (k in 1..steps) {
      h += (rnd.nextDouble() * 2 - 1) * 0.45 - 0.25 * h
      b.x += (b.x.last() + STEP * sin(h)).coerceIn(-LIMIT, LIMIT)
      b.y += b.y.last() + STEP * cos(h)
      b.s += b.s.last() + STEP
      b.leaf += if (rnd.nextDouble() < 0.85) (if (k % 2 == 0) 1 else -1) else 0
    }
    shoots += b
  }

  companion object {
    const val ROOTS = 4
    const val STEP = 0.02
    const val LIMIT = 0.26
  }
}

/**
 * Paints the tower scene as an ink-wash landscape, cheaply: everything textured is baked once into
 * bitmaps and only placed each frame.
 * - The backdrop (ridges, fog bands) is baked per screen size and theme at a third of the screen's
 *   resolution (a soft wash loses nothing) and shifted for parallax.
 * - The base (a low slab, pebbles heaped about it, moss and small ferns; see [TowerBase]) is baked
 *   once per size and theme at full resolution, its slab and pebbles brushed as the stones are.
 * - Each stone is baked once into a sprite (brushed shading, ink edge) and drawn rotated.
 * - Frozen stones never move, so they are baked together with their moss, seams, contact shadows
 *   and the climbing vines into one layer, refreshed about once a second while things still grow.
 * Per frame that is a handful of bitmap draws, a gradient or two and the rope.
 */
internal class InkTowerPainter(private val seed: Long) {
  var palette: InkPalette = InkPalette.LIGHT
    private set
  private var dark = false

  // Backdrop, per size and theme.
  private var width = 0
  private var height = 0
  private class Band(val bitmap: Bitmap, val topFrac: Float, val heightFrac: Float, val depth: Float, val phase: Double)
  private val ridges = ArrayList<Band>()
  private val fogs = ArrayList<Band>()
  private var base: Bitmap? = null
  private val baseShape = TowerBase(seed)
  private var groundFog: Bitmap? = null
  private var calmSky: Shader? = null
  private var restlessSky: Shader? = null
  private var veilShader: Shader? = null
  private var haloShader: Shader? = null
  private var grain: Paint? = null

  // Stones and the frozen layer.
  private class Sprite(val bitmap: Bitmap, val originX: Float, val originY: Float)
  private val sprites = HashMap<Int, Sprite>()
  private var spriteScale = 0f
  private val vines = VineField(seed * 7_919L + 13)
  private var firstFreezeAt = -1.0

  private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val matrix = Matrix()
  private val rect = RectF()
  private val path = Path()

  private var themeSet = false
  /** Half the base bitmap's width, metres. */
  private var baseHalf = 1.0

  fun setTheme(dark: Boolean) {
    if (themeSet && dark == this.dark) return
    themeSet = true
    this.dark = dark
    palette = if (dark) InkPalette.DARK else InkPalette.LIGHT
    width = 0 // Rebuild everything in the new colours.
    sprites.clear()
    shown = null
  }

  // ---------------------------------------------------------------- backdrop

  private fun ensureBackdrop(w: Int, h: Int) {
    if (w == width && h == height && calmSky != null) return
    width = w
    height = h
    ridges.clear()
    fogs.clear()
    val p = palette
    val bw = max(8, (w * BACKDROP_RES).toInt())
    // Ridge layers far to near: top of the ridge band, its height, peak count, parallax depth.
    val layers = listOf(
      floatArrayOf(0.25f, 0.27f, 3f, 0.04f),
      floatArrayOf(0.39f, 0.23f, 4f, 0.08f),
      floatArrayOf(0.52f, 0.20f, 3f, 0.13f),
      floatArrayOf(0.66f, 0.16f, 5f, 0.20f),
    )
    for ((i, l) in layers.withIndex()) {
      val fade = 0.125f + 0.03f * i
      val bandH = l[1] * 1.15f + fade
      val bh = max(8, (h * bandH * BACKDROP_RES).toInt())
      val bmp = createBitmap(bw, bh)
      paintRidge(bmp, InkRidges.heights(seed * 31 + i, l[2].toInt(), 160), l[1] / bandH, fade / bandH, p.ridges[i], seed * 37 + i)
      ridges += Band(bmp, l[0], bandH, l[3], 0.0)
      // A fog band at each ridge's foot.
      val fh = 0.15f
      fogs += Band(fogBand(bw * 2, max(8, (h * fh * BACKDROP_RES).toInt()), p.fog, seed * 41 + i), l[0] + l[1] * 1.15f - fh * 0.2f, fh, l[3], i * 1.7)
    }
    base = paintBase(p, w)
    groundFog = fogBand(bw * 2, max(8, (h * 0.16f * BACKDROP_RES).toInt()), p.fog, seed * 43)
    calmSky = LinearGradient(0f, 0f, 0f, h * 0.62f, p.skyTop, p.skyBottom, Shader.TileMode.CLAMP)
    restlessSky = LinearGradient(0f, 0f, 0f, h * 0.62f, p.skyRestless, p.skyBottom, Shader.TileMode.CLAMP)
    veilShader = LinearGradient(0f, h * 0.1f, 0f, h.toFloat(), withAlpha(p.veil, p.veilTop), withAlpha(p.veil, p.veilBottom), Shader.TileMode.CLAMP)
    val sunR = h * 0.027f
    haloShader = RadialGradient(w * 0.76f, h * 0.14f, sunR * 4.5f, withAlpha(p.halo, 255), withAlpha(p.halo, 0), Shader.TileMode.CLAMP)
    grain = Paint().apply {
      shader = BitmapShader(grainTile(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
  }

  /** A ridge: filled below its line, fading into fog from the crest down, darker where pigment pools at the crest, textured. */
  private fun paintRidge(bmp: Bitmap, heights: FloatArray, ampFrac: Float, fadeFrac: Float, color: Int, noiseSeed: Long) {
    val c = Canvas(bmp)
    val w = bmp.width.toFloat()
    val h = bmp.height.toFloat()
    val baseY = (1.15f * ampFrac) * h
    path.reset()
    var crest = h
    for (i in heights.indices) {
      val x = w * i / (heights.size - 1)
      val y = baseY - heights[i] * ampFrac * h
      crest = min(crest, y)
      if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    val line = Path(path)
    path.lineTo(w, h)
    path.lineTo(0f, h)
    path.close()
    paint.reset()
    paint.isAntiAlias = true
    paint.shader = LinearGradient(0f, crest, 0f, crest + fadeFrac * h, color, withAlpha(color, 0), Shader.TileMode.CLAMP)
    paint.maskFilter = BlurMaskFilter(1.2f, BlurMaskFilter.Blur.NORMAL)
    c.drawPath(path, paint)
    // Pigment pooling along the crest.
    paint.reset()
    paint.isAntiAlias = true
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 3f
    paint.color = withAlpha(mix(color, rgb(0, 0, 0), 0.15f), 70)
    paint.maskFilter = BlurMaskFilter(2.5f, BlurMaskFilter.Blur.NORMAL)
    c.withClip(path) { drawPath(line, paint) }
    multiplyAlpha(c, noise(bmp.width, bmp.height, 22, 8, noiseSeed, 150, 255))
  }

  /** A soft horizontal band of fog, twice the screen wide so it can drift, broken up into wisps. */
  private fun fogBand(w: Int, h: Int, color: Int, noiseSeed: Long): Bitmap {
    val bmp = createBitmap(w, h)
    val c = Canvas(bmp)
    paint.reset()
    paint.shader = LinearGradient(
      0f, 0f, 0f, h.toFloat(),
      intArrayOf(withAlpha(color, 0), withAlpha(color, 255), withAlpha(color, 0)), null, Shader.TileMode.CLAMP,
    )
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
    multiplyAlpha(c, noise(w, h, 60, 18, noiseSeed, 40, 255, stretchX = 3))
    return bmp
  }

  /**
   * The base, baked at full resolution: the ground (a wash fading downward), the pebbles heaped about
   * the slab with their contact shadows, the slab itself, small pebbles along its foot, moss between
   * them and a few small ferns uncurling.
   */
  private fun paintBase(p: InkPalette, screenW: Int): Bitmap {
    val pxPerM = height / TowerGame.VIEW_HEIGHT.toFloat()
    baseHalf = min(TowerBase.SCATTER_REACH + TowerBase.SLAB_HALF_WIDTH, screenW / 2.0 / pxPerM + 0.1)
    val bw = ((2 * baseHalf) * pxPerM).toInt().coerceAtLeast(8)
    val bh = ((BASE_TOP - BASE_BOTTOM) * pxPerM).toInt().coerceAtLeast(8)
    val bmp = createBitmap(bw, bh)
    val c = Canvas(bmp)
    fun lx(x: Double) = ((x + baseHalf) * pxPerM).toFloat()
    fun ly(y: Double) = ((BASE_TOP - y) * pxPerM).toFloat()
    val unit = max(1f, pxPerM / 300f)
    val rnd = Random(seed * 67)

    // The ground: a wash from a little below the surface, darkest at the top, fading into the fog.
    path.reset()
    path.moveTo(0f, ly(0.0))
    var x = -baseHalf
    while (x <= baseHalf) {
      path.lineTo(lx(x), ly(0.004 * sin(x * 23.0) + 0.003 * sin(x * 61.0 + 1.0)))
      x += 0.02
    }
    path.lineTo(bw.toFloat(), bh.toFloat())
    path.lineTo(0f, bh.toFloat())
    path.close()
    paint.reset()
    paint.isAntiAlias = true
    paint.shader = LinearGradient(0f, ly(0.0), 0f, ly(BASE_BOTTOM), withAlpha(mix(p.cragTop, p.cragBottom, 0.35f), 230), withAlpha(p.cragBottom, 0), Shader.TileMode.CLAMP)
    c.drawPath(path, paint)
    multiplyAlpha(c, noise(bw, bh, 14, 5, seed * 59, 140, 255))

    fun pebble(pb: TowerBase.Pebble, k: Int) {
      // A soft contact shadow, then the pebble brushed as a stone, lit from above.
      paint.reset()
      paint.isAntiAlias = true
      paint.color = withAlpha(p.shadow, 70)
      paint.maskFilter = BlurMaskFilter(max(1f, (pb.ry * 0.4 * pxPerM).toFloat()), BlurMaskFilter.Blur.NORMAL)
      rect.set(lx(pb.x - pb.rx * 1.05), ly(pb.y - pb.ry * 0.55), lx(pb.x + pb.rx * 1.05), ly(pb.y - pb.ry * 1.15))
      c.drawOval(rect, paint)
      val sprite = bakeStone(PEBBLE_ID - k, StoneShape(pb.outline, pb.tone), pxPerM, pb.tone)
      c.drawBitmap(sprite.bitmap, lx(0.0) - sprite.originX, ly(0.0) - sprite.originY, bitmapPaint)
      sprite.bitmap.recycle()
    }
    baseShape.back.forEachIndexed { k, pb -> pebble(pb, k) }

    // The slab: a broad flat rock, brushed like the stones.
    val slab = bakeStone(SLAB_ID, StoneShape(baseShape.slab, 0.4f), pxPerM, 0.35f)
    c.drawBitmap(slab.bitmap, lx(0.0) - slab.originX, ly(0.0) - slab.originY, bitmapPaint)
    slab.bitmap.recycle()
    baseShape.front.forEachIndexed { k, pb -> pebble(pb, k + 500) }
    baseShape.ground.forEachIndexed { k, pb -> pebble(pb, k + 1_000) }

    // Moss: cushions of small overlapping dabs in the moss greens.
    paint.reset()
    paint.isAntiAlias = true
    for (t in baseShape.tufts) {
      val r = (t.r * pxPerM).toFloat()
      repeat(7) { k ->
        paint.color = withAlpha(p.moss[k % p.moss.size], 150 + rnd.nextInt(80))
        val a = rnd.nextFloat() * 6.283f
        val d = r * 0.7f * rnd.nextFloat()
        c.drawCircle(lx(t.x) + cos(a) * d * 1.4f, ly(t.y) + sin(a) * d * 0.6f, r * (0.3f + 0.35f * rnd.nextFloat()), paint)
      }
    }

    // Small ferns: a curved stem with pairs of leaflets, its tip still curled.
    for (sprig in baseShape.sprigs) {
      paint.reset()
      paint.isAntiAlias = true
      paint.style = Paint.Style.STROKE
      paint.strokeCap = Paint.Cap.ROUND
      paint.strokeWidth = 1.2f * unit
      paint.color = withAlpha(p.vine, 210)
      val steps = 12
      val xs = FloatArray(steps + 1)
      val ys = FloatArray(steps + 1)
      val headings = FloatArray(steps + 1)
      var px = sprig.x
      var py = sprig.y
      var heading = PI / 2 - sprig.lean
      val stepLen = sprig.height / steps
      for (k in 0..steps) {
        xs[k] = lx(px)
        ys[k] = ly(py)
        headings[k] = heading.toFloat()
        // Bending back as it rises, and curling at the tip.
        val t = k.toDouble() / steps
        heading += (sprig.lean * 0.18 + (if (t > 0.7) -sign(sprig.lean) * 0.55 * (t - 0.7) / 0.3 else 0.0))
        px += cos(heading) * stepLen
        py += sin(heading) * stepLen
      }
      path.reset()
      path.moveTo(xs[0], ys[0])
      for (k in 1..steps) path.lineTo(xs[k], ys[k])
      c.drawPath(path, paint)
      paint.style = Paint.Style.FILL
      for (pair in 0 until sprig.pairs) {
        val k = 2 + pair * (steps - 3) / sprig.pairs
        val size = (sprig.height * pxPerM * (0.2 - 0.12 * pair / sprig.pairs)).toFloat()
        for (side in intArrayOf(-1, 1)) {
          paint.color = withAlpha(p.moss[(pair + side + 2) % p.moss.size], 200)
          c.save()
          c.translate(xs[k], ys[k])
          // Screen y runs down: a leaflet leaves the stem at about 60 degrees, towards the tip.
          c.rotate((-(headings[k] * 180 / PI) + side * 58.0).toFloat())
          rect.set(0f, -size * 0.18f, size, size * 0.18f)
          c.drawOval(rect, paint)
          c.restore()
        }
      }
    }
    return bmp
  }

  /**
   * Smooth value noise in the alpha channel, [lo]..[hi]: two lattices of random values scaled up by
   * the system's bilinear filter (no per-pixel work here) and multiplied.
   */
  private fun noise(w: Int, h: Int, coarse: Int, fine: Int, noiseSeed: Long, lo: Int, hi: Int, stretchX: Int = 1): Bitmap {
    val rnd = Random(noiseSeed)
    fun lattice(cell: Int): Bitmap {
      val lw = max(2, w / (cell * stretchX) + 2)
      val lh = max(2, h / cell + 2)
      val px = IntArray(lw * lh) { argb(lo + rnd.nextInt(hi - lo + 1), 0, 0, 0) }
      return Bitmap.createBitmap(px, lw, lh, Bitmap.Config.ARGB_8888).scale(w, h)
    }
    val out = lattice(coarse).copy(Bitmap.Config.ARGB_8888, true)
    val c = Canvas(out)
    paint.reset()
    paint.isFilterBitmap = true
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    // The fine lattice only shades: keep it light so the product stays near the coarse one.
    paint.colorFilter = ColorMatrixColorFilter(alphaRamp(0.5f, 128f))
    c.drawBitmap(lattice(fine), 0f, 0f, paint)
    return out
  }

  /** Multiplies [c]'s target alpha by [mask]'s alpha. */
  private fun multiplyAlpha(c: Canvas, mask: Bitmap, filter: ColorMatrixColorFilter? = null) {
    paint.reset()
    paint.isFilterBitmap = true
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    paint.colorFilter = filter
    c.drawBitmap(mask, 0f, 0f, paint)
  }

  /** alpha' = alpha * k + offset (0..255), clamped: a steep k turns soft noise into crisp patches. */
  private fun alphaRamp(k: Float, offset: Float) = ColorMatrix(
    floatArrayOf(
      0f, 0f, 0f, 0f, 0f,
      0f, 0f, 0f, 0f, 0f,
      0f, 0f, 0f, 0f, 0f,
      0f, 0f, 0f, k, offset,
    )
  )

  /** A small tile of paper grain: faint dark specks. */
  private fun grainTile(): Bitmap {
    val rnd = Random(seed * 61)
    val n = 128
    val px = IntArray(n * n) { argb(rnd.nextInt(if (dark) 10 else 16), 0, 0, 0) }
    return Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
  }

  /**
   * Sky, sun or moon, the flock, ridges and fog (parallax as the camera rises), the base under the
   * tower and the fog at its foot. [restless] 0..1 thickens the fog and dulls the sky.
   */
  fun drawBackdrop(c: Canvas, w: Int, h: Int, cameraBottom: Double, scale: Float, restless: Float, time: Double, flock: Flock, sx: (Double) -> Float, sy: (Double) -> Float) {
    ensureBackdrop(w, h)
    val p = palette
    paint.reset()
    paint.shader = calmSky
    c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
    paint.shader = restlessSky
    paint.alpha = (255 * restless).toInt()
    c.drawRect(0f, 0f, w.toFloat(), h * 0.62f, paint)
    // Sun (or moon) with its glow.
    paint.reset()
    paint.isAntiAlias = true
    paint.shader = haloShader
    paint.alpha = (p.haloAlpha * (1f - restless)).toInt()
    c.drawCircle(w * 0.76f, h * 0.14f, h * 0.027f * 4.5f, paint)
    paint.reset()
    paint.isAntiAlias = true
    paint.color = withAlpha(p.sun, (235 - 90 * restless).toInt())
    c.drawCircle(w * 0.76f, h * 0.14f, h * 0.027f, paint)
    drawFlock(c, h, time, flock)
    // Ridges, each followed by the fog at its foot.
    val shiftPerDepth = (cameraBottom - TowerGame.CAMERA_MIN_BOTTOM) * scale
    for (i in ridges.indices) {
      val r = ridges[i]
      val top = r.topFrac * h + (shiftPerDepth * r.depth).toFloat()
      if (top < h) {
        rect.set(0f, top, w.toFloat(), top + r.heightFrac * h)
        c.drawBitmap(r.bitmap, null, rect, bitmapPaint)
      }
      val f = fogs[i]
      drawFog(c, f.bitmap, w, f.topFrac * h + (shiftPerDepth * f.depth).toFloat(), f.heightFrac * h * (1f + 0.7f * restless), p.fogAlpha + p.fogRestlessAlpha * restless, time, f.phase)
    }
    // The base, in the world: the slab's top is the plinth's; then soft fog over the ground below.
    base?.let {
      rect.set(sx(-baseHalf), sy(BASE_TOP), sx(baseHalf), sy(BASE_BOTTOM))
      c.drawBitmap(it, null, rect, bitmapPaint)
    }
    groundFog?.let {
      val fh = h * 0.16f * (1f + 0.6f * restless)
      drawFog(c, it, w, sy(-0.3) - fh / 2, fh, 200 + 55 * restless, time, 4.0)
    }
  }

  private fun drawFog(c: Canvas, bmp: Bitmap, w: Int, top: Float, h: Float, alpha: Float, time: Double, phase: Double) {
    if (top > c.height || top + h < 0) return
    // Drifts slowly back and forth across its double width.
    val x = (-w / 2.0 * (1 + sin(time * FOG_DRIFT + phase))).toFloat()
    rect.set(x, top, x + 2f * w, top + h)
    bitmapPaint.alpha = alpha.toInt().coerceIn(0, 255)
    c.drawBitmap(bmp, null, rect, bitmapPaint)
    bitmapPaint.alpha = 255
  }

  /** The flock: tiny dots, each twinkling a little with its wingbeat as the flock turns. */
  private fun drawFlock(c: Canvas, h: Int, time: Double, flock: Flock) {
    paint.reset()
    paint.isAntiAlias = true
    paint.color = withAlpha(palette.bird, 215)
    val r = max(1.1f, h * 0.0011f)
    for (i in 0 until flock.count) {
      val beat = (0.85 + 0.3 * (0.5 + 0.5 * sin(time * 9.0 + flock.phase[i]))).toFloat()
      c.drawCircle((flock.x[i] * h).toFloat(), (flock.y[i] * h).toFloat(), r * beat, paint)
    }
  }

  /**
   * A veil over everything when restless, thickest low down; the mist of the session's start,
   * [mist] 0..1, lifting as the baseline is calibrated; and the paper's grain.
   */
  fun drawOverlay(c: Canvas, w: Int, h: Int, restless: Float, mist: Float = 0f) {
    if (restless > 0.02f) {
      paint.reset()
      paint.shader = veilShader
      paint.alpha = (255 * restless).toInt()
      c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
    }
    if (mist > 0.01f) {
      paint.reset()
      paint.color = withAlpha(palette.mist, (255 * START_MIST_ALPHA * mist).toInt())
      c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
    }
    grain?.let { c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), it) }
  }

  /** Fog drifting across the tower itself while restless. */
  fun drawTowerFog(c: Canvas, w: Int, restless: Float, time: Double, sy: (Double) -> Float, towerTop: Double) {
    if (restless < 0.05f) return
    val bmp = fogs.firstOrNull()?.bitmap ?: return
    for (k in 0 until 3) {
      val y = TowerGame.PLINTH_TOP + 0.25 + 0.6 * k
      if (y > towerTop + 0.3) break
      val bandH = 0.35f * (c.height / TowerGame.VIEW_HEIGHT.toFloat())
      drawFog(c, bmp, w, sy(y) - bandH / 2, bandH, palette.towerFog * restless, time * 1.5, k * 2.1)
    }
  }

  // ---------------------------------------------------------------- stones

  /** Draws a stone's sprite at [pose] (screen position and rotation), baking it on first use. */
  fun drawStone(c: Canvas, id: Int, shape: StoneShape, pose: Pose, alpha: Float, scale: Float, sx: (Double) -> Float, sy: (Double) -> Float) {
    if (alpha <= 0f) return
    val sprite = sprite(id, shape, scale)
    placeSprite(sprite, pose, sx, sy)
    bitmapPaint.alpha = (255 * alpha).toInt()
    c.drawBitmap(sprite.bitmap, matrix, bitmapPaint)
    bitmapPaint.alpha = 255
  }

  private fun placeSprite(sprite: Sprite, pose: Pose, sx: (Double) -> Float, sy: (Double) -> Float) {
    matrix.reset()
    matrix.postTranslate(-sprite.originX, -sprite.originY)
    matrix.postRotate((-pose.angle * 180 / PI).toFloat())
    matrix.postTranslate(sx(pose.x), sy(pose.y))
  }

  /** Forgets sprites of stones that are gone. */
  fun retainSprites(ids: Set<Int>) {
    if (sprites.size > ids.size) sprites.keys.retainAll(ids)
  }

  private fun sprite(id: Int, shape: StoneShape, scale: Float): Sprite {
    if (scale != spriteScale) {
      sprites.clear()
      spriteScale = scale
    }
    return sprites.getOrPut(id) { bakeStone(id, shape, scale) }
  }

  /**
   * A stone as an ink wash: lit from above (light upper part, falling into shade below), pools of
   * shade and crisp dabs gathered low, a few flecks of bare paper high up, and an ink outline that
   * is heavier along the shaded underside.
   */
  private fun bakeStone(id: Int, shape: StoneShape, scale: Float, shade: Float = 0f): Sprite {
    val p = palette
    val v = shape.vertices
    val minX = v.minOf { it.x }
    val maxY = v.maxOf { it.y }
    val margin = 4f
    val w = ceil((shape.width * scale) + 2 * margin).toInt()
    val h = ceil((shape.height * scale) + 2 * margin).toInt()
    fun px(x: Double) = ((x - minX) * scale).toFloat() + margin
    fun py(y: Double) = ((maxY - y) * scale).toFloat() + margin
    val outline = Path()
    v.forEachIndexed { i, q -> if (i == 0) outline.moveTo(px(q.x), py(q.y)) else outline.lineTo(px(q.x), py(q.y)) }
    outline.close()
    val bmp = createBitmap(w, h)
    val c = Canvas(bmp)
    val top = margin
    val bottom = h - margin
    paint.reset()
    paint.isAntiAlias = true
    // [shade] darkens the whole wash a little: pebbles vary from pale to dark.
    val light = mix(p.stoneLight, p.stoneDark, shade * 0.55f)
    paint.shader = LinearGradient(0f, top + 0.15f * (bottom - top), 0f, bottom, light, mix(p.stoneLight, p.stoneDark, 0.88f), Shader.TileMode.CLAMP)
    c.drawPath(outline, paint)
    val shade = mix(p.stoneLight, p.stoneDark, 0.6f)
    val cell = max(3, (0.05f * scale).toInt())
    // Pools of shade, then crisp darker dabs, both gathered low; flecks of paper high up.
    wash(c, w, h, shade, 165, noise(w, h, cell * 2, cell, id * 101L + 1, 0, 255), alphaRamp(4f, -4f * 140f), low = true)
    wash(c, w, h, mix(p.stoneDark, rgb(0, 0, 0), 0.2f), 140, noise(w, h, cell, max(2, cell / 2), id * 101L + 2, 0, 255), alphaRamp(10f, -10f * 168f), low = true)
    wash(c, w, h, p.fleck, 150, noise(w, h, max(2, cell * 2 / 3), max(2, cell / 3), id * 101L + 3, 0, 255), alphaRamp(10f, -10f * 182f), low = false)
    // The ink edge: lighter along the lit top, heavier underneath.
    paint.reset()
    paint.isAntiAlias = true
    paint.style = Paint.Style.STROKE
    paint.strokeCap = Paint.Cap.ROUND
    paint.maskFilter = BlurMaskFilter(0.6f, BlurMaskFilter.Blur.NORMAL)
    val unit = max(1f, scale / 300f)
    for (i in v.indices) {
      val a = v[i]
      val b = v[(i + 1) % v.size]
      val under = b.x > a.x // Counter-clockwise outline: faces running left to right are the underside.
      paint.strokeWidth = (if (under) 2.4f else 1.3f) * unit
      paint.color = withAlpha(p.ink, if (under) 170 else 110)
      c.drawLine(px(a.x), py(a.y), px(b.x), py(b.y), paint)
    }
    return Sprite(bmp, px(0.0), py(0.0))
  }

  /** Lays [color] onto the stone through [mask] (ramped by [ramp]), only where the stone is, weighted low or high. */
  private fun wash(c: Canvas, w: Int, h: Int, color: Int, alpha: Int, mask: Bitmap, ramp: ColorMatrix, low: Boolean) {
    val layer = createBitmap(w, h)
    val lc = Canvas(layer)
    lc.drawColor(color)
    multiplyAlpha(lc, mask, ColorMatrixColorFilter(ramp))
    paint.reset()
    paint.shader = LinearGradient(
      0f, 0f, 0f, h.toFloat(),
      if (low) argb(60, 0, 0, 0) else argb(255, 0, 0, 0),
      if (low) argb(255, 0, 0, 0) else argb(0, 0, 0, 0),
      Shader.TileMode.CLAMP,
    )
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    lc.drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
    paint.reset()
    paint.alpha = alpha
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    c.drawBitmap(layer, 0f, 0f, paint)
    layer.recycle()
  }

  // ---------------------------------------------------------------- the frozen part of the tower

  /** A frozen stone as the baker needs it: nothing in here changes after it is taken. */
  private class FrozenStone(val id: Int, val pose: Pose, val outline: List<Vec>, val frozenAt: Double, val sprite: Sprite)

  /** Everything one bake needs, taken on the main thread. */
  private class BakeJob(
    val stones: List<FrozenStone>,
    val time: Double,
    val scale: Float,
    val top: Double,
    val bottom: Double,
    val key: Long,
    val vineLengths: DoubleArray,
    val palette: InkPalette,
  )

  /** A finished layer: the frozen stones with moss and vines, from [top] down to [bottom] (metres). */
  private class Baked(
    val bitmap: Bitmap,
    val top: Double,
    val bottom: Double,
    val key: Long,
    val scale: Float,
    val time: Double,
    val ids: Set<Int>,
    val palette: InkPalette,
  )

  /** Drawing objects of the baker's own, so it never shares them with the main thread. */
  private class Tools {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    val rect = RectF()
    val matrix = Matrix()
  }

  @Volatile private var ready: Baked? = null
  @Volatile private var baking = false
  private var shown: Baked? = null

  /**
   * Draws the frozen stones with their moss and vines from one baked layer. A new layer is baked on
   * a background thread when the set of frozen stones changes, the view has moved below what was
   * baked, or (every [REBAKE_SEC]) while moss or vines still grow; until it is ready the last one
   * stays up, and any newly frozen stone it lacks is drawn as a sprite meanwhile.
   */
  fun drawFrozen(c: Canvas, game: TowerGame, scale: Float, cameraBottom: Double, sx: (Double) -> Float, sy: (Double) -> Float) {
    ready?.let {
      ready = null
      if (it.palette === palette) shown = it
    }
    val frozen = game.stones().filter { it.frozen }
    if (frozen.isEmpty()) return
    if (firstFreezeAt < 0) firstFreezeAt = frozen.minOf { it.frozenAtSec }
    var key = frozen.size.toLong()
    for (s in frozen) key = key * 31 + s.id
    // The layer reaches down to the lowest frozen stone or just below the view, whichever is higher.
    val needBottom = max(frozen.minOf { s -> s.current.y - s.shape.height } - 0.1, cameraBottom - 0.4)
    val growing = frozen.any { game.time - it.frozenAtSec < MOSS_DONE_SEC } || vinesGrowing(game, frozen)
    val layer = shown?.takeIf { it.palette === palette && it.scale == scale }
    val stale = layer == null || key != layer.key || needBottom < layer.bottom - 0.01 ||
      (growing && game.time - layer.time >= REBAKE_SEC)
    if (stale && !baking) startBake(game, frozen, scale, needBottom, key)
    if (layer != null) c.drawBitmap(layer.bitmap, sx(-FROZEN_HALF_WIDTH), sy(layer.top), bitmapPaint)
    for (s in frozen) {
      if (layer == null || s.id !in layer.ids) drawStone(c, s.id, s.shape, s.current, 1f, scale, sx, sy)
    }
  }

  private fun startBake(game: TowerGame, frozen: List<TowerGame.Stone>, scale: Float, bottom: Double, key: Long) {
    val top = frozen.maxOf { TowerGame.topOf(it.shape, it.current) } + 0.1
    vines.ensure(top + 0.5) // On the main thread, while no bake reads the vines.
    val stones = frozen.filter { it.current.y + it.shape.height > bottom }.map { s ->
      FrozenStone(s.id, s.current, world(s), s.frozenAtSec, sprite(s.id, s.shape, scale))
    }
    val job = BakeJob(
      stones, game.time, scale, top, bottom, key,
      DoubleArray(VineField.ROOTS) { vineLength(game, it) }, palette,
    )
    baking = true
    BAKER.execute {
      try {
        val started = System.nanoTime()
        ready = bake(job)
        Log.d(TAG, "Frozen layer baked in ${(System.nanoTime() - started) / 1_000_000} ms (${job.stones.size} stones)")
      } catch (t: Throwable) {
        Log.w(TAG, "Frozen layer bake failed", t)
      } finally {
        baking = false
      }
    }
  }

  private fun vineLength(game: TowerGame, root: Int): Double =
    if (firstFreezeAt < 0) 0.0 else vines.speed[root] * max(0.0, game.time - firstFreezeAt - VINE_DELAY_SEC)

  private fun vinesGrowing(game: TowerGame, frozen: List<TowerGame.Stone>): Boolean {
    val top = frozen.maxOf { TowerGame.topOf(it.shape, it.current) }
    return (0 until VineField.ROOTS).any { r -> TowerGame.PLINTH_TOP + vineLength(game, r) < top - vines.margin[r] }
  }

  /** Runs on the baker thread: stones, the shadows they cast on each other, vines, moss. */
  private fun bake(job: BakeJob): Baked {
    val t = Tools()
    val p = job.palette
    val scale = job.scale
    val w = (2 * FROZEN_HALF_WIDTH * scale).toInt().coerceAtLeast(8)
    val h = ((job.top - job.bottom) * scale).toInt().coerceAtLeast(8)
    val bmp = createBitmap(w, h)
    val c = Canvas(bmp)
    fun lx(x: Double) = ((x + FROZEN_HALF_WIDTH) * scale).toFloat()
    fun ly(y: Double) = ((job.top - y) * scale).toFloat()
    val outlines = job.stones.map { s ->
      Path().apply {
        s.outline.forEachIndexed { i, v -> if (i == 0) moveTo(lx(v.x), ly(v.y)) else lineTo(lx(v.x), ly(v.y)) }
        close()
      }
    }
    for (s in job.stones) {
      t.matrix.reset()
      t.matrix.postTranslate(-s.sprite.originX, -s.sprite.originY)
      t.matrix.postRotate((-s.pose.angle * 180 / PI).toFloat())
      t.matrix.postTranslate(lx(s.pose.x), ly(s.pose.y))
      c.drawBitmap(s.sprite.bitmap, t.matrix, t.bitmapPaint)
    }
    // Each stone's shadow on the one it rests on.
    t.paint.reset()
    t.paint.isAntiAlias = true
    t.paint.maskFilter = BlurMaskFilter(max(1f, 0.02f * scale), BlurMaskFilter.Blur.NORMAL)
    t.paint.color = withAlpha(p.shadow, 130)
    for (i in 0 until job.stones.size - 1) {
      c.withClip(outlines[i]) {
        translate(0f, (0.05 * scale).toFloat())
        drawPath(outlines[i + 1], t.paint)
      }
    }
    // Vines, drawn apart and then laid only over stone (SRC_ATOP keeps the layer's own coverage),
    // which is much cheaper than clipping every stroke to the stones' outlines.
    val vineLayer = createBitmap(w, h)
    drawVines(Canvas(vineLayer), job, t, ::lx, ::ly)
    t.paint.reset()
    t.paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
    c.drawBitmap(vineLayer, 0f, 0f, t.paint)
    vineLayer.recycle()
    // Moss in the seams and on the upward faces.
    for (i in 0 until job.stones.size - 1) seamMoss(c, job.stones[i], job.stones[i + 1], job, t, ::lx, ::ly)
    for (s in job.stones) topMoss(c, s, job, t, ::lx, ::ly)
    return Baked(bmp, job.top, job.bottom, job.key, scale, job.time, job.stones.map { it.id }.toSet(), p)
  }

  private fun world(s: TowerGame.Stone): List<Vec> {
    val cs = cos(s.current.angle)
    val sn = sin(s.current.angle)
    return s.shape.vertices.map { v -> Vec(s.current.x + v.x * cs - v.y * sn, s.current.y + v.x * sn + v.y * cs) }
  }

  private fun mossGrowth(job: BakeJob, s: FrozenStone): Float =
    (1.0 - exp(-(job.time - s.frozenAt) / MOSS_GROW_SEC)).toFloat()

  private fun drawVines(c: Canvas, job: BakeJob, t: Tools, lx: (Double) -> Float, ly: (Double) -> Float) {
    val p = job.palette
    val scale = job.scale
    val paint = t.paint
    paint.reset()
    paint.isAntiAlias = true
    paint.strokeCap = Paint.Cap.ROUND
    for ((n, shoot) in vines.shoots.withIndex()) {
      val length = job.vineLengths[shoot.root]
      val cap = job.top - 0.1 - vines.margin[shoot.root]
      for (k in 1 until shoot.x.size) {
        val s = shoot.s[k]
        if (s > length || shoot.y[k] > cap) break
        if (shoot.y[k] < job.bottom - 0.1) continue
        val tip = ((length - s) / 0.4).coerceIn(0.0, 1.0)
        paint.style = Paint.Style.STROKE
        paint.color = withAlpha(p.vine, 235)
        paint.strokeWidth = max(1f, ((0.004 + 0.005 * tip) * shoot.thickness * scale).toFloat())
        c.drawLine(lx(shoot.x[k - 1]), ly(shoot.y[k - 1]), lx(shoot.x[k]), ly(shoot.y[k]), paint)
        val side = shoot.leaf[k]
        if (side != 0) {
          // Leaves unfurl over the newest few centimetres of the shoot.
          val unfurl = ((length - s) / 0.06).coerceIn(0.0, 1.0)
          val r = ((0.009 + 0.005 * hash(n * 977 + k, 3)) * shoot.thickness.coerceAtLeast(0.75f) * unfurl * scale).toFloat()
          if (r > 0.6f) {
            paint.style = Paint.Style.FILL
            paint.color = withAlpha(p.moss[(hash(n * 977 + k, 5) * 3).toInt().coerceAtMost(2)], 240)
            val cx = lx(shoot.x[k] + side * 0.013)
            val cy = ly(shoot.y[k] + 0.006)
            t.rect.set(cx - r, cy - r * 0.55f, cx + r, cy + r * 0.55f)
            c.drawOval(t.rect, paint)
          }
        }
      }
    }
  }

  /** Cushions on a frozen stone's upward faces, appearing one by one, with a highlight and the odd flower. */
  private fun topMoss(c: Canvas, s: FrozenStone, job: BakeJob, t: Tools, lx: (Double) -> Float, ly: (Double) -> Float) {
    val growth = mossGrowth(job, s)
    if (growth <= 0.01f) return
    val p = job.palette
    val scale = job.scale
    val pts = s.outline
    val paint = t.paint
    var clump = 0
    paint.reset()
    paint.isAntiAlias = true
    for (i in pts.indices) {
      val a = pts[i]
      val b = pts[(i + 1) % pts.size]
      val dx = b.x - a.x
      val len = hypot(dx, b.y - a.y)
      if (len < 1e-6 || -dx / len < UPWARD_FACE) continue
      val count = (len / CLUMP_SPACING).toInt().coerceAtLeast(1)
      for (k in 0..count) {
        val id = clump++
        val start = 0.6f * hash(s.id, 400 + id).toFloat()
        val own = ((growth - start) / (1f - start)).coerceIn(0f, 1f)
        if (own <= 0f) continue
        val f = (k + 0.5 * (hash(s.id, 500 + id) - 0.5)) / count
        val x = lx(a.x + dx * f)
        val y = ly(a.y + (b.y - a.y) * f)
        // The moss is the calm the tower records, so its cushions read clearly from across the room.
        val r = own * (0.024f + 0.024f * hash(s.id, 600 + id).toFloat()) * scale
        paint.color = withAlpha(p.moss[(hash(s.id, 700 + id) * 3).toInt().coerceAtMost(2)], 242)
        t.rect.set(x - r, y - r * 0.8f, x + r, y + r * 0.8f)
        c.drawOval(t.rect, paint)
        paint.color = withAlpha(p.moss[1], 215)
        c.drawCircle(x, y - r * 0.25f, r * 0.35f, paint)
        if (own > 0.85f && hash(s.id, 800 + id) < 0.15) {
          paint.color = withAlpha(p.flower, 235)
          c.drawCircle(x, y - r * 0.5f, 0.006f * scale, paint)
        }
      }
    }
  }

  /**
   * Moss packing the seam where a stone rests on another: cushions up the gap wherever the outlines
   * part, and short trails down the lower stone's sides. Deterministic per pair; grows with the
   * lower stone's moss.
   */
  private fun seamMoss(c: Canvas, lower: FrozenStone, upper: FrozenStone, job: BakeJob, t: Tools, lx: (Double) -> Float, ly: (Double) -> Float) {
    val growth = mossGrowth(job, lower)
    if (growth <= 0.05f) return
    val p = job.palette
    val scale = job.scale
    val lo = lower.outline
    val up = upper.outline
    val rnd = Random(lower.id * 7_919L + upper.id)
    val paint = t.paint
    paint.reset()
    paint.isAntiAlias = true
    fun cushion(x: Double, y: Double, r: Double) {
      paint.color = withAlpha(p.moss[rnd.nextInt(3)], 242)
      val cx = lx(x)
      val cy = ly(y)
      val rr = (r * scale).toFloat()
      t.rect.set(cx - rr, cy - rr * 0.85f, cx + rr, cy + rr * 0.85f)
      c.drawOval(t.rect, paint)
    }
    val left = max(lo.minOf { it.x }, up.minOf { it.x })
    val right = min(up.maxOf { it.x }, lo.maxOf { it.x })
    var x = left - 0.01
    while (x <= right + 0.01) {
      val ly0 = outlineAt(lo, x, top = true)
      val uy = outlineAt(up, x, top = false)
      if (ly0 != null && uy != null && uy - ly0 > 0.01) {
        var y = ly0 - 0.004
        while (y < uy + 0.006) {
          if (rnd.nextDouble() < 0.8 * growth) cushion(x + 0.008 * (rnd.nextDouble() * 2 - 1), y, 0.012 + 0.009 * rnd.nextDouble())
          y += 0.014
        }
      }
      x += 0.018
    }
    for (side in intArrayOf(-1, 1)) {
      if (rnd.nextDouble() < 0.25) continue
      val anchor = lo.maxByOrNull { it.y + side * 0.6 * it.x } ?: continue
      val length = (0.03 + 0.05 * rnd.nextDouble()) * growth
      var y = anchor.y
      while (y > anchor.y - length) {
        val xs = sideAt(lo, y) ?: break
        val edge = if (side > 0) xs.second else xs.first
        val shrink = 1 - (anchor.y - y) / length
        cushion(edge - side * (0.004 + 0.012 * rnd.nextDouble()), y, (0.008 + 0.012 * shrink) * (0.7 + 0.5 * rnd.nextDouble()))
        y -= 0.01 + 0.01 * rnd.nextDouble()
      }
    }
  }

  /** The y of a polygon's upper (or lower) outline at [x], or null outside it. */
  private fun outlineAt(poly: List<Vec>, x: Double, top: Boolean): Double? {
    var best: Double? = null
    for (i in poly.indices) {
      val a = poly[i]
      val b = poly[(i + 1) % poly.size]
      if (a.x == b.x || (x - a.x) * (x - b.x) > 0) continue
      val y = a.y + (b.y - a.y) * (x - a.x) / (b.x - a.x)
      best = when {
        best == null -> y
        top -> max(best, y)
        else -> min(best, y)
      }
    }
    return best
  }

  /** The polygon's left and right x at height [y], or null outside it. */
  private fun sideAt(poly: List<Vec>, y: Double): Pair<Double, Double>? {
    var lo = Double.MAX_VALUE
    var hi = -Double.MAX_VALUE
    for (i in poly.indices) {
      val a = poly[i]
      val b = poly[(i + 1) % poly.size]
      if (a.y == b.y || (y - a.y) * (y - b.y) > 0) continue
      val x = a.x + (b.x - a.x) * (y - a.y) / (b.y - a.y)
      lo = min(lo, x)
      hi = max(hi, x)
    }
    return if (lo <= hi) lo to hi else null
  }

  /** A stable pseudo-random 0..1 per id and index. */
  private fun hash(id: Int, k: Int): Double {
    var h = id * 0x27D4EB2D + k * 0x165667B1
    h = h xor (h ushr 15)
    h *= 0x2C1B3C6D
    h = h xor (h ushr 12)
    return (h ushr 8) / 16_777_216.0
  }

  internal companion object {
    /** The backdrop is baked at this share of the screen's resolution. */
    const val BACKDROP_RES = 0.34f
    /** The base bitmap's extent, metres: from below the ground to above the tallest fern. */
    const val BASE_TOP = 0.42
    /** Below the lowest the camera ever shows, so the ground wash covers the whole lower strip. */
    const val BASE_BOTTOM = -0.56
    /** How thick the session's starting mist is at its thickest. */
    const val START_MIST_ALPHA = 0.72f
    const val FOG_DRIFT = 0.012
    const val FROZEN_HALF_WIDTH = 0.6
    /** Sprite ids for the base's slab and pebbles, clear of the stones' ids. */
    const val SLAB_ID = -7
    const val PEBBLE_ID = -100
    /** While moss or vines still grow, the frozen layer is re-baked this often (they grow slowly). */
    const val REBAKE_SEC = 2.0
    const val TAG = "InkTower"

    /** One low-priority thread bakes frozen layers for every tower scene. */
    private val BAKER: java.util.concurrent.ExecutorService by lazy {
      java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread({
          android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
          r.run()
        }, "InkTowerBake").apply { isDaemon = true }
      }
    }
    const val MOSS_GROW_SEC = 25.0
    /** After this long, a frozen stone's moss has stopped visibly growing. */
    const val MOSS_DONE_SEC = 120.0
    const val VINE_DELAY_SEC = 8.0
    const val CLUMP_SPACING = 0.026
    const val UPWARD_FACE = 0.35
  }
}
