package com.mordin.samathascope.practice.fern

import com.mordin.samathascope.practice.fern.FernMath.mix
import com.mordin.samathascope.practice.fern.FernMath.smoothstep
import com.mordin.samathascope.practice.fern.FernMath.unit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A fern crozier: one frond whose rachis rises from the bottom of the screen and winds, about two
 * turns on screen, into a still centre. Pure model: no Android types, so it is tested on the JVM.
 *
 * The rachis is a fixed curve that its nodes flow along. Inside, it is a logarithmic spiral (each
 * node turns [TURN] and is [Q] times as long as the one outside it); outside the spiral the stalk
 * makes a calm S across the lower left and leaves the screen through the bottom edge. Node m (a Long, the
 * same node for the whole session) sits at depth `m - zoom`, and its size is `Q^depth`, so as
 * [zoom] grows every node slides outward along the curve and grows: new pinnae keep unfurling at
 * the centre and drifting out, clockwise, while the curve itself and its centre stand still. There
 * is no camera, no loop and no rebasing; a branch's id is derived from its node, so it lasts.
 *
 * Every node carries two pinnae, unmirrored: a long one on the outer side of the spiral and a
 * short one on the inner side. A pinna never shrinks as it flows outward (see [pinnaRatio]), and
 * leaflets keep to the room between pinnae, so branches don't cross. A pinna is a short chain of links curving towards the frond's tip,
 * its own tip curled while it is young (near the centre) and loosening as it drifts out. Each link
 * carries a leaflet on each side; a leaflet that would grow too big becomes a pinnule, a smaller
 * chain with a leaflet per link.
 *
 * Before the session the frond is a tight fiddlehead on the bottom edge: the same rachis, rooted at
 * the bottom edge, but wound tighter, with every node turning further and shorter. As [unfurl]
 * rises it relaxes evenly, the coil growing and rising into the still point while its root stays
 * put; at 1 it is exactly the session's curve, so the zoom starts without a jump.
 *
 * [springs], when set, bends the rachis and sways the pinnae. In the session the rachis flexes
 * between its two fixed ends, the still centre and the root below the screen; while coiled it bends
 * from the base (the root is pinned). [bendGain] scales the rachis bend, so the scene can fade it across
 * the switch between the two.
 */
internal class CrozierFern(seed: Long) {

  /**
   * A piece to draw, in pixels: a quadratic curve from (x0, y0) to (x1, y1) through the control
   * point (cx, cy). For a [LEAFLET] the curve is its midrib, from base to tip.
   *
   * Segments are pooled: [visibleSegments] refills the same objects every frame (thousands a frame
   * would otherwise keep the garbage collector busy), so [copy] one to keep it.
   */
  data class Segment(
    var x0: Float = 0f,
    var y0: Float = 0f,
    var x1: Float = 0f,
    var y1: Float = 0f,
    var cx: Float = 0f,
    var cy: Float = 0f,
    var widthPx: Float = 0f,
    var lengthPx: Float = 0f,
    /** The size of what the piece belongs to: a pinna's or pinnule's whole length, a leaflet's own. */
    var sizePx: Float = 0f,
    /** 0..1: fades in things that just grew past the detail limit, and quiets the outer turns. */
    var growth: Float = 0f,
    /** The lasting identity of the rachis node, pinna, pinnule or leaflet; all links of a chain share it. */
    var id: Long = 0L,
    var parentId: Long = 0L,
    /** How folded the piece is, 0 (open) to 1 (a tight fiddlehead or the curled tip of a young pinna). */
    var coil: Float = 0f,
    var kind: Int = 0,
    /** The last link of a pinna or pinnule: its flower opens at (x1, y1). */
    var tip: Boolean = false,
  )

  private val pool = ArrayList<Segment>()

  private val seedKey = mix(seed, 0xC0)

  /** How far the fiddlehead has opened, 0 (tight, on the bottom edge) to 1 (open: the session's frond). */
  var unfurl: Double = 1.0
    set(value) {
      field = value.coerceIn(0.0, 1.0)
    }

  /** How many nodes have flowed outward since the session began. */
  var zoom: Double = 0.0
    private set

  var springs: FernSprings? = null

  /** Scales the rachis bend from [springs] (pinnae sway regardless). */
  var bendGain: Double = 1.0

  /** Whole turns of the spiral the zoom has passed. */
  val turns: Int get() = floor(zoom / NODES_PER_TURN).toInt()

  /** Advances the zoom at [zoomPerSec] (natural-log zoom rate; ln 2 / 20 = 2x every 20 s). */
  fun advance(dtSec: Double, zoomPerSec: Double = DEFAULT_ZOOM_PER_SEC) {
    zoom += dtSec * zoomPerSec / LN_STEP
  }

  /** Sets the zoom directly; for tests and previews. */
  internal fun setZoom(z: Double) {
    zoom = z
  }

  // The rachis this frame, outer to inner: chord i runs from point i to point i + 1. Positions are
  // in pixels from the still centre, y up.
  private var nodeM = LongArray(CAPACITY)
  private var nodeD = DoubleArray(CAPACITY)
  private var px = DoubleArray(CAPACITY + 1)
  private var py = DoubleArray(CAPACITY + 1)
  private var ang = DoubleArray(CAPACITY)
  private var len = DoubleArray(CAPACITY)
  private var closed = DoubleArray(CAPACITY)
  private var chords = 0
  /** The coil's centre (the still centre once open), from the still centre, y up. */
  private var focusX = 0.0
  private var focusY = 0.0

  // The base: the node where the open stalk leaves the screen, for the current screen size.
  private var baseW = -1f
  private var baseH = -1f
  private var mBase = 0L
  private var baseX = 0.0
  private var baseY = 0.0

  /** The base node, for the current screen size (see [visibleSegments]). */
  internal val baseNode: Long get() = mBase

  /** Screen position of the still centre, where the open frond's spiral ends. */
  fun centreOnScreen(widthPx: Float, heightPx: Float): Pair<Double, Double> =
    Pair(CENTRE_X * widthPx, CENTRE_Y * heightPx)

  /** Screen position of the view's focus: the coil's centre while coiled, the still centre once open. */
  fun focusOnScreen(widthPx: Float, heightPx: Float): Pair<Double, Double> {
    build(widthPx, heightPx)
    return Pair(CENTRE_X * widthPx + focusX, CENTRE_Y * heightPx - focusY)
  }

  /**
   * Collects what to draw, outer to inner, until [maxSegments]. [dp] is pixels per dp; the detail
   * limits are in dp.
   */
  fun visibleSegments(widthPx: Float, heightPx: Float, out: MutableList<Segment>, dp: Float, maxSegments: Int = MAX_SEGMENTS) {
    out.clear()
    build(widthPx, heightPx)
    val e = Emitter(out, maxSegments, widthPx, heightPx, dp, minOf(widthPx, heightPx).toDouble())
    for (i in 0..chords) {
      if (out.size >= maxSegments) break
      e.rachisPiece(i)
      if (i < chords) {
        e.pinna(i, 0)
        e.pinna(i, 1)
      }
    }
  }

  // ---- The rachis ----

  private fun build(w: Float, h: Float) {
    val unit = minOf(w, h).toDouble()
    ensureBase(w, h, unit)
    if (unfurl >= 1.0) buildOpen(unit) else buildCoiled(unit)
  }

  /** Finds the node where the open stalk (at zoom 0, unbent) leaves the bottom of the screen. */
  private fun ensureBase(w: Float, h: Float, unit: Double) {
    if (w == baseW && h == baseH) return
    baseW = w
    baseH = h
    val bottom = -(1.0 - CENTRE_Y) * h / unit
    var m = BASE_SEARCH_FROM
    var x = -chordLength(m.toDouble()) * (cos(chordAngle(m.toDouble())) * KR - sin(chordAngle(m.toDouble())) * KI)
    var y = -chordLength(m.toDouble()) * (sin(chordAngle(m.toDouble())) * KR + cos(chordAngle(m.toDouble())) * KI)
    while (y > bottom && m > -BASE_SEARCH_FROM) {
      m--
      x -= chordLength(m.toDouble()) * cos(chordAngle(m.toDouble()))
      y -= chordLength(m.toDouble()) * sin(chordAngle(m.toDouble()))
    }
    mBase = m
    baseX = x * unit
    baseY = y * unit
  }

  /** The open frond, pinned at the centre: built from the innermost node outward. */
  private fun buildOpen(unit: Double) {
    val z = zoom
    val deep = max(ln(DEEP_LEN_PX / (L0 * unit)) / ln(Q), BEND_DEEPEST)
    val mHi = floor(z + deep).toLong()
    val mLo = floor(z + mBase - OUT_MARGIN).toLong()
    val n = (mHi - mLo + 1).toInt().coerceIn(1, CAPACITY)
    val lo = mHi - n + 1
    // The innermost point lies on the pure spiral: the rest of the chain sums to a geometric series.
    val dEnd = (mHi + 1 - z)
    val lEnd = chordLength(dEnd) * unit
    val aEnd = chordAngle(dEnd)
    px[n] = -lEnd * (cos(aEnd) * KR - sin(aEnd) * KI)
    py[n] = -lEnd * (sin(aEnd) * KR + cos(aEnd) * KI)
    val bent = springs != null && bendGain != 0.0
    // The unbent curve, alongside, so the root can be held where it rests.
    var rx = px[n]
    var ry = py[n]
    for (i in n - 1 downTo 0) {
      val m = lo + i
      val d = m - z
      val a0 = chordAngle(d)
      val a = if (bent) a0 + openBend(d) else a0
      val l = chordLength(d) * unit
      px[i] = px[i + 1] - l * cos(a)
      py[i] = py[i + 1] - l * sin(a)
      if (bent) {
        rx -= l * cos(a0)
        ry -= l * sin(a0)
      }
      nodeM[i] = m
      nodeD[i] = d
      ang[i] = a
      len[i] = l
      closed[i] = 0.0
    }
    chords = n
    if (bent) {
      // Each bend is local, so outside them all the curve is only shifted: undo the shift smoothly
      // from the turns out to the stalk, which then stays rooted where it rests while the turns
      // between it and the still centre flex.
      val dx = px[0] - rx
      val dy = py[0] - ry
      for (i in 0..n) {
        val d = if (i < n) nodeD[i] else nodeD[n - 1] + 1
        val w = 1.0 - smoothstep(mBase.toDouble(), ROOT_HOLD_D, d)
        if (w == 0.0) break
        px[i] -= dx * w
        py[i] -= dy * w
      }
      for (i in 0 until n) ang[i] = kotlin.math.atan2(py[i + 1] - py[i], px[i + 1] - px[i])
    }
    focusX = 0.0
    focusY = 0.0
  }

  /**
   * The fiddlehead, rooted at the base: built from the base inward. It is the open frond wound
   * tighter: the spiral's nodes turn further and are shorter, the stalk keeps its S but is shorter
   * still, so the coil sits low on the bottom edge; all of it relaxes together as it opens. The
   * root stays where it is, and the coil's centre rises into the still point.
   */
  private fun buildCoiled(unit: Double) {
    val wound = (1.0 - unfurl).pow(COIL_EASE)
    var x = baseX
    var y = baseY
    var extra = 0.0
    var i = 0
    var m = mBase
    var c: Double
    while (true) {
      val d = m.toDouble()
      val spiral = smoothstep(COIL_FROM_D, COIL_TO_D, d)
      c = wound * spiral
      if (i > 0) extra += COIL_TURN * c
      val a = chordAngle(d) + extra + coiledBend(d)
      val l = chordLength(d) * unit * (1.0 - wound * (STALK_SHRINK + (COIL_SHRINK - STALK_SHRINK) * spiral))
      nodeM[i] = m
      nodeD[i] = d
      ang[i] = a
      len[i] = l
      closed[i] = wound * (STALK_FOLD + (1.0 - STALK_FOLD) * spiral)
      px[i] = x
      py[i] = y
      x += l * cos(a)
      y += l * sin(a)
      i++
      m++
      if ((l < DEEP_LEN_PX && d > COIL_TO_D) || i == CAPACITY) break
    }
    px[i] = x
    py[i] = y
    chords = i
    // The rest of the chain is a spiral turning TURN + COIL_TURN * c a node: a geometric series.
    val d = m.toDouble()
    val turn = TURN + COIL_TURN * c
    val a = chordAngle(d) + extra + COIL_TURN * c + coiledBend(d)
    val l = chordLength(d) * unit * (1.0 - COIL_SHRINK * c)
    val dr = 1.0 - Q * cos(turn)
    val di = -Q * sin(turn)
    val den = dr * dr + di * di
    val kr = dr / den
    val ki = -di / den
    focusX = x + l * (cos(a) * kr - sin(a) * ki)
    focusY = y + l * (sin(a) * kr + cos(a) * ki)
  }

  private fun openBend(d: Double): Double {
    val s = springs ?: return 0.0
    if (bendGain == 0.0) return 0.0
    var b = 0.0
    for (k in 0 until FernSprings.MODES) b += s.mode(k) * openBasis(k, d)
    return b * bendGain
  }

  private fun coiledBend(d: Double): Double {
    val s = springs ?: return 0.0
    if (bendGain == 0.0) return 0.0
    var b = 0.0
    for (k in 0 until FernSprings.MODES) b += s.mode(k) * smoothstep(mBase + COIL_MODE_D[k] - MODE_WIDTH, mBase + COIL_MODE_D[k] + MODE_WIDTH, d)
    return b * bendGain
  }

  // ---- Pinnae, pinnules and leaflets ----

  private inner class Emitter(
    val out: MutableList<Segment>,
    val max: Int,
    w: Float,
    h: Float,
    dp: Float,
    val unit: Double,
  ) {
    val cxs = CENTRE_X * w
    val cys = CENTRE_Y * h
    val left = -cxs
    val right = w - cxs
    val top = cys
    val bottom = -(h - cys)
    val pinnaMin = PINNA_MIN_DP * dp.toDouble()
    /** The depth at which the outermost node is dropped (see [buildOpen]); it fades out over the node before. */
    val open = unfurl >= 1.0
    val cut = mBase - OUT_MARGIN - 1

    fun edgeFade(d: Double): Double = if (open) smoothstep(cut, cut + 1, d) else 1.0
    val leafMin = LEAF_MIN_DP * dp.toDouble()
    val leafMax = LEAF_MAX_DP * dp.toDouble()
    val rachisMax = RACHIS_MAX_DP * dp.toDouble()
    val pinnaMax = PINNA_MAX_DP * dp.toDouble()
    val pinnuleMax = PINNULE_MAX_DP * dp.toDouble()
    // Scratch for one chain: points and link angles and lengths.
    val cx = DoubleArray(16)
    val cy = DoubleArray(16)
    val ca = DoubleArray(16)
    val qx = DoubleArray(16)
    val qy = DoubleArray(16)
    val qa = DoubleArray(16)
    // The last [rachisPoint].
    var ax = 0.0
    var ay = 0.0
    var aa = 0.0

    fun visible(x: Double, y: Double, r: Double) = x + r >= left && x - r <= right && y + r >= bottom && y - r <= top

    // The outer turns fade to a lighter wash, so the eye rests on the centre.
    val fadeFrom = FADE_FROM * unit
    val fadeTo = FADE_TO * unit

    fun add(
      x0: Double, y0: Double, x1: Double, y1: Double, kx: Double, ky: Double,
      width: Double, length: Double, size: Double, growth: Double, id: Long, parent: Long, coil: Double, kind: Int, tip: Boolean,
    ) {
      if (out.size >= max) return
      val n = out.size
      val s = if (n < pool.size) pool[n] else Segment().also { pool += it }
      val r = norm(kx - focusX, ky - focusY)
      val quiet = (if (kind == RACHIS) FADE_RACHIS else FADE) * smoothstep(fadeFrom, fadeTo, r)
      s.x0 = (cxs + x0).toFloat()
      s.y0 = (cys - y0).toFloat()
      s.x1 = (cxs + x1).toFloat()
      s.y1 = (cys - y1).toFloat()
      s.cx = (cxs + kx).toFloat()
      s.cy = (cys - ky).toFloat()
      s.widthPx = width.toFloat()
      s.lengthPx = length.toFloat()
      s.sizePx = size.toFloat()
      s.growth = (growth * (1.0 - quiet)).toFloat()
      s.id = id
      s.parentId = parent
      s.coil = coil.toFloat()
      s.kind = kind
      s.tip = tip
      out += s
    }

    /**
     * Piece [j] of the rachis: the curve through the chord midpoints, bending at point j. The first
     * and last pieces are straight halves.
     */
    fun rachisPiece(j: Int) {
      val n = chords
      val l = if (j == 0) len[0] else if (j == n) len[n - 1] else (len[j - 1] + len[j]) / 2
      if (l < DEEP_LEN_PX) return
      val sx: Double
      val sy: Double
      val ex: Double
      val ey: Double
      val kx: Double
      val ky: Double
      if (j == 0) {
        sx = px[0]; sy = py[0]; ex = (px[0] + px[1]) / 2; ey = (py[0] + py[1]) / 2
        kx = (sx + ex) / 2; ky = (sy + ey) / 2
      } else if (j == n) {
        sx = (px[n - 1] + px[n]) / 2; sy = (py[n - 1] + py[n]) / 2; ex = px[n]; ey = py[n]
        kx = (sx + ex) / 2; ky = (sy + ey) / 2
      } else {
        sx = (px[j - 1] + px[j]) / 2; sy = (py[j - 1] + py[j]) / 2
        ex = (px[j] + px[j + 1]) / 2; ey = (py[j] + py[j + 1]) / 2
        kx = px[j]; ky = py[j]
      }
      if (!visible((sx + ex) / 2, (sy + ey) / 2, l)) return
      val m = if (j < n) nodeM[j] else nodeM[n - 1] + 1
      val c = if (j < n) closed[j] else closed[n - 1]
      add(
        sx, sy, ex, ey, kx, ky,
        (l * RACHIS_WIDTH).coerceIn(0.7, rachisMax), l, l, smoothstep(DEEP_LEN_PX, DEEP_LEN_PX * 4, l) * edgeFade(if (j < n) nodeD[j] else 1e9),
        mix(seedKey, m * 4), 0L, c, RACHIS, false,
      )
    }

    /** Sets ([ax], [ay]) and the direction [aa] to the drawn rachis at share [t] along chord [i]. */
    fun rachisPoint(i: Int, t: Double) {
      val n = chords
      val j = if (t >= 0.5) i + 1 else i
      if (j == 0 || j == n) {
        ax = px[i] + (px[i + 1] - px[i]) * t
        ay = py[i] + (py[i + 1] - py[i]) * t
        aa = ang[i]
        return
      }
      val s = if (t >= 0.5) t - 0.5 else t + 0.5
      val sx = (px[j - 1] + px[j]) / 2
      val sy = (py[j - 1] + py[j]) / 2
      val ex = (px[j] + px[j + 1]) / 2
      val ey = (py[j] + py[j + 1]) / 2
      val u = 1 - s
      ax = u * u * sx + 2 * u * s * px[j] + s * s * ex
      ay = u * u * sy + 2 * u * s * py[j] + s * s * ey
      aa = kotlin.math.atan2(u * (py[j] - sy) + s * (ey - py[j]), u * (px[j] - sx) + s * (ex - px[j]))
    }

    /** The pinna on [side] (0 outer, 1 inner) of chord [i]. */
    fun pinna(i: Int, side: Int) {
      val m = nodeM[i]
      val c = closed[i]
      val pid = mix(seedKey, m * 4 + 1 + side)
      val lp = len[i] * pinnaRatio(nodeD[i], side) * (0.85 + 0.3 * unit(pid, 2)) * (1.0 - PINNA_SHRINK * c)
      if (lp < pinnaMin) return
      val t = if (side == 0) 0.18 + 0.16 * unit(pid, 3) else 0.6 + 0.22 * unit(pid, 3)
      rachisPoint(i, t)
      if (!visible(ax, ay, lp * 1.2)) return
      val d = nodeD[i]
      val young = max(c, youngness(d))
      // The outer pinna leaves on the right of the rachis (it winds anticlockwise), the inner on the left.
      val sg = if (side == 0) -1.0 else 1.0
      // The long outer pinnae keep their length out along the stalk, where its bend turns them inward:
      // there they stand out more squarely and curve back less, so they don't crowd. The change runs
      // from the spiral outward, so each pinna turns a little further out than the one inside it.
      val inside = if (side == 0) 1.0 - smoothstep(INSIDE_FROM_D, 0.0, d) else 0.0
      val alpha = (PINNA_ANGLE + PINNA_ANGLE_JITTER * (unit(pid, 4) - 0.5) + INSIDE_OPEN * inside) * (1.0 - COIL_FOLD * c)
      val sway = springs?.pinna(m, side, lp / unit, d) ?: 0.0
      val back = -sg * (PINNA_BEND + 0.05 * unit(pid, 5)) * (1.0 - INSIDE_STRAIGHTEN * inside)
      val n = PINNA_LINKS
      val first = lp * PINNA_FIRST
      var a = aa + sg * alpha + sway
      var taper = 1.0
      cx[0] = ax
      cy[0] = ay
      for (k in 0 until n) {
        val curl = young * smoothstep(0.3, 1.0, k / (n - 1.0))
        if (k > 0) a += back - sg * PINNA_CURL * curl
        val l = first * taper * (1.0 - CURL_SHRINK * curl)
        taper *= PINNA_TAPER
        ca[k] = a
        cx[k + 1] = cx[k] + l * cos(a)
        cy[k + 1] = cy[k] + l * sin(a)
      }
      val growth = smoothstep(pinnaMin, pinnaMin * 2.5, lp) * edgeFade(d)
      chain(cx, cy, n, (lp * PINNA_WIDTH).coerceIn(0.5, pinnaMax), lp, growth, pid, mix(seedKey, m * 4), max(c, young * 0.5), PINNA)

      // Leaflets: one on each side of every link, not opposite each other, each no longer than the
      // room between this pinna and the next (which grows as the node flows out, so nothing shrinks).
      val lag = springs?.pinnuleLag(m, side) ?: 0.0
      val leafRoom = len[i] * LEAF_ROOM
      for (k in 0 until n) {
        val curl = young * smoothstep(0.3, 1.0, k / (n - 1.0))
        val fold = max(curl, c)
        for (j in 0..1) {
          val lid = mix(pid, 16L + k * 2 + j)
          val lf = minOf(LEAF_RATIO * lp * (1.0 - LEAF_TAPER * k / n) * (0.85 + 0.3 * unit(lid, 2)), leafRoom) * (1.0 - 0.45 * fold)
          if (lf < leafMin) continue
          val tl = if (j == 0) 0.2 + 0.2 * unit(lid, 1) else 0.6 + 0.2 * unit(lid, 1)
          val bx = cx[k] + (cx[k + 1] - cx[k]) * tl
          val by = cy[k] + (cy[k + 1] - cy[k]) * tl
          val ls = if (j == 0) -1.0 else 1.0
          val la = ca[k] + ls * (LEAF_ANGLE * (1.0 - 0.8 * fold) + 0.25 * (unit(lid, 3) - 0.5))
          val toPinnule = smoothstep(leafMax, leafMax * 1.7, lf)
          if (toPinnule < 1.0) leaflet(bx, by, la, ls, lf, growth * (1.0 - toPinnule) * smoothstep(leafMin, leafMin * 2, lf), lid, pid, fold)
          if (toPinnule > 0.0) {
            val qa = ca[k] + ls * (PINNULE_ANGLE * (1.0 - 0.8 * fold) + 0.1 * (unit(lid, 3) - 0.5) + lag)
            // No longer than the room to the next pinnule on its side, a link along.
            val room = norm(cx[k + 1] - cx[k], cy[k + 1] - cy[k]) * PINNULE_ROOM
            pinnule(bx, by, qa, ls, minOf(lf * PINNULE_RATIO, room), growth * toPinnule, mix(pid, 64L + k * 2 + j), pid)
          }
        }
      }
    }

    /** A pinnule: a short chain from (x, y) at angle [a0], curving towards its pinna's tip. */
    fun pinnule(x: Double, y: Double, a0: Double, ls: Double, lq: Double, growth: Double, qid: Long, pid: Long) {
      if (!visible(x, y, lq * 1.1)) return
      val n = PINNULE_LINKS
      val first = lq * PINNULE_FIRST
      val back = -ls * (PINNULE_BEND + 0.04 * unit(qid, 5))
      var a = a0
      var taper = 1.0
      qx[0] = x
      qy[0] = y
      for (k in 0 until n) {
        if (k > 0) a += back
        val l = first * taper
        taper *= PINNULE_TAPER
        qa[k] = a
        qx[k + 1] = qx[k] + l * cos(a)
        qy[k + 1] = qy[k] + l * sin(a)
      }
      chain(qx, qy, n, (lq * PINNA_WIDTH).coerceIn(0.45, pinnuleMax), lq, growth, qid, pid, 0.0, PINNULE)
      // One leaflet a link, on alternate sides: small branches need few leaves.
      for (k in 0 until n) {
        val lid = mix(qid, 16L + k)
        val lf = PINNULE_LEAF_RATIO * lq * (1.0 - 0.5 * k / n) * (0.85 + 0.3 * unit(lid, 2))
        if (lf < leafMin) continue
        val s = if ((k + (unit(qid, 6) * 2).toInt()) % 2 == 0) -1.0 else 1.0
        val t = 0.4 + 0.3 * unit(lid, 1)
        val bx = qx[k] + (qx[k + 1] - qx[k]) * t
        val by = qy[k] + (qy[k + 1] - qy[k]) * t
        val la = qa[k] + s * (PINNULE_LEAF_ANGLE + 0.2 * (unit(lid, 3) - 0.5))
        leaflet(bx, by, la, s, lf, growth * smoothstep(leafMin, leafMin * 2, lf), lid, qid, 0.0)
      }
    }

    /** A leaflet from (x, y) at angle [a], [length] long, its midrib bending a little towards its chain's tip. */
    fun leaflet(x: Double, y: Double, a: Double, ls: Double, length: Double, growth: Double, id: Long, parent: Long, fold: Double) {
      if (growth < 0.02 || !visible(x, y, length)) return
      val tipA = a - ls * LEAF_SWEEP
      val ex = x + length * cos(tipA)
      val ey = y + length * sin(tipA)
      val kx = x + length * 0.5 * cos(a + ls * LEAF_SWEEP * 0.5)
      val ky = y + length * 0.5 * sin(a + ls * LEAF_SWEEP * 0.5)
      add(x, y, ex, ey, kx, ky, length, length, length, growth, id, parent, fold, LEAFLET, false)
    }

    /** The links of a chain of [n] links through points ([xs], [ys]), smoothed through their midpoints. */
    fun chain(xs: DoubleArray, ys: DoubleArray, n: Int, width: Double, size: Double, growth: Double, id: Long, parent: Long, coil: Double, kind: Int) {
      if (growth < 0.02) return
      for (k in 0 until n) {
        val sx = if (k == 0) xs[0] else (xs[k] + xs[k + 1]) / 2
        val sy = if (k == 0) ys[0] else (ys[k] + ys[k + 1]) / 2
        val last = k == n - 1
        val ex = if (last) xs[n] else (xs[k + 1] + xs[k + 2]) / 2
        val ey = if (last) ys[n] else (ys[k + 1] + ys[k + 2]) / 2
        val kx = if (last) (sx + ex) / 2 else xs[k + 1]
        val ky = if (last) (sy + ey) / 2 else ys[k + 1]
        val l = norm(ex - kx, ey - ky) + norm(kx - sx, ky - sy)
        if (!visible(kx, ky, l)) continue
        add(sx, sy, ex, ey, kx, ky, width, l, size, growth, id, parent, coil, kind, last)
      }
    }
  }

  internal companion object {
    const val RACHIS = 0
    const val PINNA = 1
    const val PINNULE = 2
    const val LEAFLET = 3

    const val MAX_SEGMENTS = 14_000
    private const val CAPACITY = 600

    /** The still centre, as a share of the screen's width and height. */
    const val CENTRE_X = 0.5
    const val CENTRE_Y = 0.4

    /** Nodes per turn of the spiral, and how much bigger each turn is than the one inside it. */
    const val NODES_PER_TURN = 17.0
    const val GROWTH_PER_TURN = 3.0
    val TURN = 2 * PI / NODES_PER_TURN
    val Q = GROWTH_PER_TURN.pow(-1.0 / NODES_PER_TURN)
    val LN_STEP = ln(1.0 / Q)
    val DEFAULT_ZOOM_PER_SEC = ln(2.0) / 20.0

    /** The spiral's radius at depth 0, where it starts to turn into the stalk, in units of the shorter side. */
    const val R_OUT = 0.42
    /**
     * Outside depth 0 the stalk bends the other way before it straightens, an S that carries it
     * across the lower left: the turn per node (a share of [TURN]) falls from 1 at depth 0 to
     * -[REVERSE] by -[EASE_SPAN], and eases back to 0 from [REVERSE_TO] out to [REVERSE_FROM].
     */
    const val EASE_SPAN = 1.5
    const val REVERSE = 0.6
    const val REVERSE_TO = -4.0
    const val REVERSE_FROM = -9.0
    /** The direction of the chord at depth 0, base to tip, radians from +x (y up): under the centre, heading right. */
    val DEPTH0_ANGLE = 45.0 * PI / 180.0
    /** Along the stalk the nodes grow outward at this share of the spiral's rate, over [GROW_EASE] nodes. */
    const val STALK_GROWTH = 0.3
    const val GROW_EASE = 4.0

    // K = 1 / (1 - Q e^(i TURN)): a pure-spiral node lies at -len * e^(i angle) * K from the centre.
    private val DEN_R = 1.0 - Q * cos(TURN)
    private val DEN_I = -Q * sin(TURN)
    private val KR = DEN_R / (DEN_R * DEN_R + DEN_I * DEN_I)
    private val KI = -DEN_I / (DEN_R * DEN_R + DEN_I * DEN_I)
    /** Chord length at depth 0 (units of the shorter side): the spiral there has radius [R_OUT]. */
    val L0 = R_OUT / hypot(KR, KI)
    /** The integral of a smoothstep over 0..1: 0 before, t - 1/2 after. */
    private fun ramp(t: Double): Double = if (t <= 0.0) 0.0 else if (t >= 1.0) t - 0.5 else t * t * t * (1.0 - t / 2)

    private const val REVERSE_SPAN = REVERSE_TO - REVERSE_FROM
    /** [turnsAt] beyond the root, so that it is d inside the spiral. */
    private val TURNS_ROOT = -(1 + REVERSE) * EASE_SPAN / 2 - REVERSE * (REVERSE_FROM + REVERSE_SPAN / 2)
    private val THETA0 = DEPTH0_ANGLE

    /** The turn per node at depth [d], as a share of [TURN]: 1 in the spiral, negative in the stalk's S, 0 at its root. */
    fun turnRate(d: Double): Double =
      if (d >= 0.0) 1.0
      else (1 + REVERSE) * smoothstep(-EASE_SPAN, 0.0, d) - REVERSE * smoothstep(REVERSE_FROM, REVERSE_TO, d)

    /** How many nodes' worth the curve has turned by depth [d] (the integral of [turnRate]): d inside the spiral. */
    fun turnsAt(d: Double): Double {
      if (d >= 0.0) return d
      return (1 + REVERSE) * EASE_SPAN * ramp((d + EASE_SPAN) / EASE_SPAN) -
        REVERSE * REVERSE_SPAN * ramp((d - REVERSE_FROM) / REVERSE_SPAN) + TURNS_ROOT
    }

    /** Direction of the chord from the node at depth [d] to the next one in, unbent. */
    fun chordAngle(d: Double): Double = THETA0 + TURN * turnsAt(d)

    /** Depth as far as size goes: d inside the spiral, growing slower outward along the stalk. */
    fun sizeDepth(d: Double): Double {
      if (d >= 0.0) return d
      return STALK_GROWTH * d + (1 - STALK_GROWTH) * (GROW_EASE * ramp((d + GROW_EASE) / GROW_EASE) - GROW_EASE / 2)
    }

    /** Length of that chord, in units of the shorter side. */
    fun chordLength(d: Double): Double = L0 * Q.pow(sizeDepth(d))

    /** Rachis chords shorter than this (px) are the end: the rest is summed, not drawn. */
    const val DEEP_LEN_PX = 0.4
    /** Nodes outside the base, kept so that pinnae flowing out past the bottom edge stay drawn. */
    const val OUT_MARGIN = 2.0
    private const val BASE_SEARCH_FROM = 60L

    /**
     * The rachis bends in [FernSprings.MODES] places. Open, mode k bends the curve around depth
     * [MODE_D] (±[MODE_WIDTH]), so the centre never moves and the root is held (see [ROOT_HOLD_D]);
     * coiled, it turns everything inside [COIL_MODE_D] nodes from the base (so the root never moves).
     */
    val MODE_D = doubleArrayOf(2.0, 8.0, 15.0, 23.0)
    val COIL_MODE_D = doubleArrayOf(2.0, 5.0, 10.0, 15.0)
    const val MODE_WIDTH = 4.0
    /** The innermost node any mode bends: the spiral inside it is always pure. */
    val BEND_DEEPEST = 23.0 + MODE_WIDTH + 2
    /** The bends shift what lies outside them; the shift is undone from the root (all) to this depth (none). */
    const val ROOT_HOLD_D = 12.0

    /** Length of (x, y): Math.hypot guards against overflow and is several times slower on ART. */
    @Suppress("NOTHING_TO_INLINE")
    inline fun norm(x: Double, y: Double): Double = sqrt(x * x + y * y)

    fun openBasis(k: Int, d: Double): Double {
      val c = MODE_D[k]
      return smoothstep(c - MODE_WIDTH, c, d) * (1.0 - smoothstep(c, c + MODE_WIDTH, d))
    }

    /** 1 for pinnae near the centre (tight curled tips), 0 by about a turn outward. */
    fun youngness(d: Double): Double = smoothstep(YOUNG_OPEN_D, YOUNG_TIGHT_D, d)
    const val YOUNG_OPEN_D = 5.0
    const val YOUNG_TIGHT_D = 23.0

    // Coiled: how much further each closed node turns, how much shorter it is, how its pinnae fold.
    const val COIL_TURN = 0.65
    const val COIL_SHRINK = 0.5
    const val COIL_FOLD = 0.75
    const val PINNA_SHRINK = 0.45
    /** How wound the coil is: (1 - unfurl) to this power, so it relaxes fastest at the start. */
    const val COIL_EASE = 0.8
    /** The spiral winds tighter from [COIL_FROM_D] in, fully from [COIL_TO_D]; the stalk outside keeps its S. */
    const val COIL_FROM_D = -2.5
    const val COIL_TO_D = 0.5
    /** How much shorter the stalk is, wound, and how folded its pinnae. */
    const val STALK_SHRINK = 0.75
    const val STALK_FOLD = 0.6

    /**
     * Pinna length relative to its node's chord: long on the outer (convex) side of a bend, short on
     * the inner, alike where the rachis runs straight; so in the spiral, outer [OUTER_RATIO] and
     * inner [INNER_RATIO], and in the stalk's S the long ones swap sides.
     */
    const val OUTER_RATIO = 2.2
    const val INNER_RATIO = 0.7
    const val MID_RATIO = (OUTER_RATIO + INNER_RATIO) / 2
    const val HALF_RATIO = (OUTER_RATIO - INNER_RATIO) / 2
    /** Inside a bend sharper than the spiral's the pinnae crowd: they shrink further, to this at the least. */
    const val TIGHT_RATIO = 0.4
    /** Where the stalk's S runs right under the spiral, its left side faces the spiral: short pinnae there. */
    const val UNDER_FROM_D = -3.5
    const val UNDER_TO_D = -1.5

    /** What a pinna's length over its node's chord would be from the bend there alone: long on the convex side, short on the concave. */
    private fun bendRatio(d: Double, side: Int): Double {
      val k = turnRate(d)
      // Positive: this side is convex.
      val convex = if (side == 0) k else -maxOf(k, smoothstep(UNDER_FROM_D, UNDER_TO_D, d))
      return if (convex >= 0.0) MID_RATIO + HALF_RATIO * minOf(convex, 1.0)
      else maxOf(TIGHT_RATIO, MID_RATIO + HALF_RATIO * convex)
    }

    private const val RATIO_STEP = 0.05
    private const val RATIO_FROM_D = 0.5
    private const val RATIO_TO_D = -60.0
    private val RATIO_COUNT = ((RATIO_FROM_D - RATIO_TO_D) / RATIO_STEP).toInt() + 2

    /**
     * Per side, from depth [RATIO_FROM_D] outward: a pinna's length over its chord, so that as a
     * pinna flows outward it never shrinks. It is the bend's ratio where that gives a longer pinna
     * than any it had further in, and holds its length otherwise, until the chord catches up.
     */
    private val HELD_RATIO: Array<DoubleArray> = Array(2) { side ->
      val out = DoubleArray(RATIO_COUNT)
      var longest = 0.0
      for (k in 0 until RATIO_COUNT) {
        val d = RATIO_FROM_D - k * RATIO_STEP
        val chord = chordLength(d)
        longest = maxOf(longest, chord * bendRatio(d, side))
        out[k] = longest / chord
      }
      out
    }

    /** A pinna's length over its node's chord at depth [d]: see [HELD_RATIO]; in the spiral, the bend's. */
    fun pinnaRatio(d: Double, side: Int): Double {
      if (d >= RATIO_FROM_D) return bendRatio(d, side)
      val t = ((RATIO_FROM_D - d) / RATIO_STEP).coerceAtMost(RATIO_COUNT - 1.001)
      val k = t.toInt()
      val r = HELD_RATIO[side]
      return r[k] + (r[k + 1] - r[k]) * (t - k)
    }
    /** Angle from the rachis towards the tip, radians, and the bend back towards it per link. */
    const val PINNA_ANGLE = 1.05
    const val PINNA_ANGLE_JITTER = 0.12
    /** On the inside of the stalk's reverse bend: how much more squarely outer pinnae stand, and how much less they curve. */
    const val INSIDE_OPEN = 0.5
    const val INSIDE_STRAIGHTEN = 1.0
    const val INSIDE_FROM_D = -5.0
    const val PINNA_BEND = 0.07
    const val PINNA_LINKS = 7
    const val PINNA_TAPER = 0.85
    /** Extra turn per link at a young pinna's tip, and how much shorter its curled links are. */
    const val PINNA_CURL = 0.75
    const val CURL_SHRINK = 0.35
    const val PINNA_WIDTH = 0.012

    const val PINNULE_LINKS = 5
    /** The first link's share of a chain's length, links shrinking by the taper. */
    val PINNA_FIRST = (1 - PINNA_TAPER) / (1 - PINNA_TAPER.pow(PINNA_LINKS))
    val PINNULE_FIRST = (1 - PINNULE_TAPER) / (1 - PINNULE_TAPER.pow(PINNULE_LINKS))
    const val PINNULE_TAPER = 0.85
    const val PINNULE_BEND = 0.08
    /** A pinnule is this long against the leaflet it replaces, and leaves its pinna at this angle. */
    const val PINNULE_RATIO = 1.0
    const val PINNULE_ANGLE = 0.75
    /** A pinnule is at most this many times its pinna's link long. */
    const val PINNULE_ROOM = 1.3
    const val PINNULE_LEAF_RATIO = 0.32
    const val PINNULE_LEAF_ANGLE = 0.8

    /** Leaflet length relative to its pinna, shrinking towards the tip, and its angle from the stem. */
    const val LEAF_RATIO = 0.27
    const val LEAF_TAPER = 0.55
    const val LEAF_ANGLE = 0.95
    const val LEAF_SWEEP = 0.25
    /** A leaflet (or the pinnule it becomes) is at most this share of its node's chord, the room to the next pinna. */
    const val LEAF_ROOM = 0.55

    /**
     * Beyond [FADE_FROM] short sides from the focus the frond fades, by [FADE] at [FADE_TO] (the
     * rachis by [FADE_RACHIS]), so the busy outer turns recede.
     */
    const val FADE_FROM = 0.3
    const val FADE_TO = 1.0
    const val FADE = 0.55
    const val FADE_RACHIS = 0.3

    const val RACHIS_WIDTH = 0.05
    const val RACHIS_MAX_DP = 3.2f
    const val PINNA_MAX_DP = 1.8f
    const val PINNULE_MAX_DP = 1.1f
    /** Pinnae shorter than this (dp) aren't drawn; leaflets between [LEAF_MIN_DP] and [LEAF_MAX_DP]. */
    const val PINNA_MIN_DP = 3f
    const val LEAF_MIN_DP = 1.8f
    const val LEAF_MAX_DP = 24f
  }
}
