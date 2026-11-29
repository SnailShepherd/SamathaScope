package com.mordin.samathascope.practice.fern

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sin

/**
 * An endlessly zooming, exactly self-similar fern frond. Pure model: no Android types, so it is
 * tested on the JVM.
 *
 * The frond is pinnate, like the Barnsley fern: every branch carries a main stem that continues it
 * and a pinna on each side, and every pinna is a smaller copy of the whole frond. The main stem bends
 * a little at every node, so the frond arches and its tip hooks into a fiddlehead; the view zooms
 * into that tip forever, so new pinnae keep unfurling from it and flowing outward.
 *
 * Self-similarity: every branch's shape (child count, angles, length ratios) comes from a key, and
 * the key of the grandchild reached by the "loop pair" of children (a, then b) is the root's own key.
 * So the subtree at that grandchild is an exact scaled, rotated copy of the whole fern, reached by
 * one similarity map T (scale [loopScale]). T has a fixed point P, and zooming towards P by 1/scale
 * while counter-rotating by T's angle lands on exactly the same picture. The animation is therefore
 * a seamless loop: zoom and rotation run over one cycle and start again, like a Mandelbrot zoom
 * video. There is no rebasing, nothing jumps, and the numbers never grow.
 *
 * Before the zoom begins the frond can be coiled into a fiddlehead ([unfurl] below 1): its main
 * stem winds into a tight major spiral, and every pinna folds in along its parent and winds into a
 * tight spiral of its own, as in circinate vernation. It opens from the base outward, the tip
 * last, exactly into the zoom's starting picture. While coiled the camera frames the coil's centre
 * nearer the middle of the screen; as it opens, that eases to the zoom's fixed point at the anchor,
 * so the fiddlehead uncurls in place around its own centre and only once open does the fern have
 * its fixed point — the fiddlehead never swings across the screen.
 *
 * The signal never changes the geometry: it only drives sway, blossom and colour in the scene.
 */
internal class FractalFern(seed: Long) {

  /** One branch in world coordinates. [angle] is in radians, counter-clockwise from +x. */
  data class Branch(
    val startX: Double,
    val startY: Double,
    val angle: Double,
    val length: Double,
    val key: Long,
    /** Progress along the loop pair: 0 = at a loop node, 1 = after child a, 2 = left the loop. */
    val loopState: Int,
    /** +1 or -1: which way this branch's main shoots curl. */
    val curl: Double = 1.0,
    /** Direction of the parent branch; the branch is drawn as a curve leaving in between the two. */
    val parentAngle: Double = angle,
    /** How many times the path from the root passed through the loop (the root's own copies). */
    val loopDepth: Int = 0,
    /** The parent's key and loop depth, so a segment can name its parent (see [Segment.parentId]). */
    val parentKey: Long = 0L,
    val parentLoopDepth: Int = -1,
    /** How much a coiled fiddlehead has shrunk this branch (1 when open); its children grow from its full size. */
    val shrink: Double = 1.0,
    /** How tightly coiled this branch is, 0 (open) to 1: the painter draws it leafy. */
    val coil: Double = 0.0,
  ) {
    val endX: Double get() = startX + cos(angle) * length
    val endY: Double get() = startY + sin(angle) * length
  }

  /**
   * A branch to draw, in pixels: a quadratic curve from (x0, y0) to (x1, y1) through the control
   * point (cx, cy), so consecutive branches join smoothly. [growth] 0..1 fades in branches that just
   * crossed the detail limit.
   */
  data class Segment(
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val cx: Float,
    val cy: Float,
    val widthPx: Float,
    val lengthPx: Float,
    val growth: Float,
    val key: Long,
    /**
     * The branch's lasting identity across zoom cycles: a branch keeps its id as it grows on screen,
     * also through the seamless restart of the loop, so the scene can remember things about it.
     */
    val id: Long,
    /** The [id] of the branch this one grows from, so things can flow on from parent to child. */
    val parentId: Long = 0L,
    /** How tightly coiled the branch is (a fiddlehead), 0 (open) to 1: the painter draws it leafy. */
    val coil: Float = 0f,
  )

  private val rootKey: Long
  private val root: Branch

  /** Scale of the loop map T: the loop grandchild is this long relative to the root. */
  val loopScale: Double
  /** Rotation of the loop map T, radians. */
  private val loopAngle: Double
  /** Fixed point of T: the point the camera zooms towards forever. */
  private val fixedX: Double
  private val fixedY: Double
  /** Camera zoom at the start of a cycle (in units of the shorter screen side per world unit). */
  private val baseZoom: Double
  /** Rotation that turns the local growth direction near the fixed point upright on screen. */
  private val baseRotation: Double

  /** 0..1 position within the current zoom cycle. */
  var cyclePhase: Double = 0.0
    private set

  /** Completed zoom cycles; each one is a seamless return to the starting picture. */
  var cycles: Int = 0
    private set

  /**
   * How far the frond has unfurled, 0 (a tight fiddlehead coiled around the zoom centre) to 1
   * (open: the zoom's frond, exactly).
   * The scene holds the zoom at its start while this is below 1.
   */
  var unfurl: Double = 1.0
    set(value) {
      field = value.coerceIn(0.0, 1.0)
    }

  init {
    // Pick the first seed whose loop is well clear of the rest of the fern, so the start of the
    // cycle can be zoomed in far enough to hide branches that only exist "above" the picture.
    val layout = (0 until 64).firstNotNullOfOrNull { layoutFor(mix(seed, it.toLong())) }
      ?: layoutFor(seed, requireClearance = false)!!
    rootKey = layout.key
    // The root curves in as if it had the loop grandchild's parent, so the loop's copy of the root
    // and the root itself are drawn identically.
    root = rootBranch(rootKey).let { it.copy(parentAngle = it.angle - layout.loopTurn) }
    loopScale = layout.scale
    loopAngle = layout.angle
    fixedX = layout.fixedX
    fixedY = layout.fixedY
    baseZoom = VIEW_RADIUS * loopScale / layout.clearance * ZOOM_MARGIN
    baseRotation = PI / 2 - atan2(fixedY - layout.loopStartY, fixedX - layout.loopStartX)
  }

  /** Seconds one zoom cycle takes at [zoomPerSec] (natural-log zoom rate). */
  fun cycleSeconds(zoomPerSec: Double): Double = ln(1.0 / loopScale) / zoomPerSec

  /** Advances the zoom at [zoomPerSec] (ln 2 / 20 = 2x every 20 s). */
  fun advance(dtSec: Double, zoomPerSec: Double = DEFAULT_ZOOM_PER_SEC) {
    cyclePhase += dtSec / cycleSeconds(zoomPerSec)
    while (cyclePhase >= 1.0) {
      cyclePhase -= 1.0
      cycles++
    }
  }

  /** Sets the cycle position directly; for tests. */
  internal fun setPhase(phase: Double) {
    cyclePhase = phase
  }

  internal val cameraZoom: Double get() = baseZoom / Math.pow(loopScale, cyclePhase)
  private val cameraRotation: Double get() = baseRotation - loopAngle * cyclePhase

  /** Branches shorter than this on screen (px) are still coiled; zero once the frond is open. */
  private fun coilPx(widthPx: Float, heightPx: Float): Double =
    if (unfurl >= 1.0) 0.0 else minOf(widthPx, heightPx) * COIL_FROM * Math.pow(1.0 - unfurl, COIL_POWER)

  /**
   * Where the camera looks (world) and where that lands on screen (share of width and height). Once
   * open, the zoom's fixed point sits at the anchor, as always. While coiled, the camera looks at
   * the coil's centre (the main shoot walked [COIL_WALK] nodes in), framed nearer the middle of the
   * screen at ([COIL_ANCHOR_X], [COIL_ANCHOR_Y]); as the frond opens that anchor eases to
   * ([ANCHOR_X], [ANCHOR_Y]) while the walked centre eases towards the fixed point on its own (the
   * coil is gone by then), so the fiddlehead uncurls in place around its own centre, gliding to the
   * fixed point — which the fern only has once it is open.
   */
  private fun view(widthPx: Float, heightPx: Float): DoubleArray {
    if (unfurl >= 1.0) return doubleArrayOf(fixedX, fixedY, ANCHOR_X.toDouble(), ANCHOR_Y.toDouble())
    val scale = cameraZoom * minOf(widthPx, heightPx)
    val coil = coilPx(widthPx, heightPx)
    var b = coiledRoot(scale, coil)
    repeat(COIL_WALK) { b = coiled(childOf(b, LOOP_A, rootKey), b, LOOP_A, scale, coil) }
    val e = smoothstep(0.0, 1.0, unfurl)
    return doubleArrayOf(
      b.endX,
      b.endY,
      COIL_ANCHOR_X + (ANCHOR_X - COIL_ANCHOR_X) * e,
      COIL_ANCHOR_Y + (ANCHOR_Y - COIL_ANCHOR_Y) * e,
    )
  }

  /**
   * Collects the branches to draw, coarse to fine, until branches are smaller than the detail limit
   * on screen or [maxSegments] is reached. Subtrees that can't reach the screen are skipped.
   * [swayAt] adds an angle (radians) to a branch from its on-screen length and key; children inherit
   * it. To keep the loop seamless it must be zero for branches longer than [SWAY_MAX_PX].
   */
  fun visibleSegments(
    widthPx: Float,
    heightPx: Float,
    out: MutableList<Segment>,
    maxSegments: Int = MAX_SEGMENTS,
    minSegmentPx: Double = MIN_SEGMENT_PX,
    swayAt: (lengthPx: Double, key: Long) -> Double = { _, _ -> 0.0 },
  ) {
    out.clear()
    val unit = minOf(widthPx, heightPx).toDouble()
    val view = view(widthPx, heightPx)
    val focusX = view[0]
    val focusY = view[1]
    val anchorX = widthPx * view[2]
    val anchorY = heightPx * view[3]
    val scale = cameraZoom * unit
    val coil = coilPx(widthPx, heightPx)
    // One frond (ARMS = 1), its tip at the anchor. More arms would be copies turned about the tip.
    val queue = ArrayDeque<Branch>()
    for (arm in 0 until ARMS) {
      val rotation = cameraRotation + arm * 2 * PI / ARMS
      val cr = cos(rotation)
      val sr = sin(rotation)
      fun sx(x: Double, y: Double) = anchorX + scale * (cr * (x - focusX) - sr * (y - focusY))
      fun sy(x: Double, y: Double) = anchorY - scale * (sr * (x - focusX) + cr * (y - focusY))
      queue.clear()
      queue.addLast(if (coil > 0.0) coiledRoot(scale, coil) else root)
      collect(queue, out, arm, maxSegments, minSegmentPx, widthPx, heightPx, scale, coil, ::sx, ::sy, swayAt)
    }
  }

  private inline fun collect(
    queue: ArrayDeque<Branch>,
    out: MutableList<Segment>,
    arm: Int,
    maxSegments: Int,
    minSegmentPx: Double,
    widthPx: Float,
    heightPx: Float,
    scale: Double,
    coil: Double,
    sx: (Double, Double) -> Double,
    sy: (Double, Double) -> Double,
    swayAt: (lengthPx: Double, key: Long) -> Double,
  ) {
    while (queue.isNotEmpty() && out.size < maxSegments) {
      val b = queue.removeFirst()
      val lenPx = b.length * scale
      if (lenPx < minSegmentPx) continue
      val reach = lenPx * SUBTREE_REACH
      val x0 = sx(b.startX, b.startY)
      val y0 = sy(b.startX, b.startY)
      if (x0 + reach < 0 || x0 - reach > widthPx || y0 + reach < 0 || y0 - reach > heightPx) continue

      val swayed = b.copy(angle = b.angle + swayAt(lenPx, b.key))
      val ex = swayed.endX
      val ey = swayed.endY
      // Leave halfway between the parent's direction and this branch's chord: with equal turns,
      // each curve then ends in exactly the direction the next one starts, so stems are smooth.
      val half = wrapAngle(swayed.angle - b.parentAngle) / 2
      val tangent = b.parentAngle + half
      val reachToControl = b.length / 2 / maxOf(cos(half), 0.5)
      val cxWorld = b.startX + cos(tangent) * reachToControl
      val cyWorld = b.startY + sin(tangent) * reachToControl
      out += Segment(
        x0 = x0.toFloat(),
        y0 = y0.toFloat(),
        x1 = sx(ex, ey).toFloat(),
        y1 = sy(ex, ey).toFloat(),
        cx = sx(cxWorld, cyWorld).toFloat(),
        cy = sy(cxWorld, cyWorld).toFloat(),
        widthPx = (lenPx * WIDTH_RATIO).coerceAtLeast(0.6).toFloat(),
        lengthPx = lenPx.toFloat(),
        growth = smoothstep(minSegmentPx, minSegmentPx * GROWN_FACTOR, lenPx).toFloat(),
        key = b.key,
        // A branch n loops deep in cycle c is the same branch as one n + 1 deep in cycle c - 1 (the
        // loop restarts one copy further out), so loop depth plus cycles names it for good.
        id = mix(b.key, ((b.loopDepth + cycles).toLong() shl 2) + arm),
        parentId = mix(b.parentKey, ((b.parentLoopDepth + cycles).toLong() shl 2) + arm),
        coil = b.coil.toFloat(),
      )
      for (i in 0 until childCount(b.key)) {
        val c = child(swayed, i)
        queue.addLast(if (coil > 0.0) coiled(c, swayed, i, scale, coil) else c)
      }
    }
  }

  /** Screen position of the zoom centre (the frond's tip): at ([ANCHOR_X], [ANCHOR_Y]) of the screen. */
  internal fun fixedPointOnScreen(widthPx: Float, heightPx: Float): Pair<Double, Double> =
    worldToScreen(fixedX, fixedY, widthPx, heightPx)

  /**
   * Screen position of the view's focus — while coiled, the centre of the coil; always at
   * ([ANCHOR_X], [ANCHOR_Y]) of the screen, so the still point never moves.
   */
  internal fun focusOnScreen(widthPx: Float, heightPx: Float): Pair<Double, Double> {
    val v = view(widthPx, heightPx)
    return worldToScreen(v[0], v[1], widthPx, heightPx)
  }

  internal fun worldToScreen(x: Double, y: Double, widthPx: Float, heightPx: Float): Pair<Double, Double> {
    val scale = cameraZoom * minOf(widthPx, heightPx)
    val r = cameraRotation
    val view = view(widthPx, heightPx)
    val dx = x - view[0]
    val dy = y - view[1]
    return Pair(
      widthPx * view[2] + scale * (cos(r) * dx - sin(r) * dy),
      heightPx * view[3] - scale * (sin(r) * dx + cos(r) * dy),
    )
  }

  private fun child(parent: Branch, index: Int): Branch = childOf(parent, index, rootKey)

  /**
   * The root while coiled: the frond's own base is part of the spiral too, so no straight stalk
   * sticks out of the coil — in a real fiddlehead the whole rachis, base included, is wound up.
   */
  private fun coiledRoot(scale: Double, coilPx: Double): Branch {
    if (coilPx <= 0.0) return root
    val closed = 1.0 - smoothstep(-COIL_SOFT, COIL_SOFT, ln(root.length * scale / coilPx))
    if (closed <= 0.0) return root
    val size = 1.0 - COIL_STEM_SHRINK * closed
    return root.copy(angle = root.angle + root.curl * COIL_TURN * closed, length = root.length * size, shrink = size, coil = closed)
  }

  /**
   * [c], the child at [index] of [parent], while the frond is still coiled: coiled as much as its
   * full on-screen length (at [scale]) is below [coilPx]. A main shoot curls further the way it
   * already bends, so the rachis winds into the fiddlehead's tight major spiral and every pinna's
   * own stem into a tight spiral of its own; a pinna folds in along its parent, towards the tip,
   * as in circinate vernation. Branches open gradually over a few nodes (the front runs in
   * ln length), the base first and the tip last, so the spiral uncurls in place rather than snaps.
   * A young fiddlehead is also compact: while coiled a branch is shorter than its open self
   * ([shrink], relative to the parent's full size, so it never compounds) and grows as it opens,
   * so the branches pack tightly together — the distance between them is minimal while coiled and
   * returns to normal only as the calibration ends.
   */
  private fun coiled(c: Branch, parent: Branch, index: Int, scale: Double, coilPx: Double): Branch {
    val full = c.length / parent.shrink
    val closed = 1.0 - smoothstep(-COIL_SOFT, COIL_SOFT, ln(full * scale / coilPx))
    if (closed <= 0.0) return if (parent.shrink == 1.0) c else c.copy(length = full, shrink = 1.0, coil = 0.0)
    val size = 1.0 - (if (index == LOOP_A) COIL_STEM_SHRINK else COIL_SHRINK) * closed
    val extra = if (index == LOOP_A) parent.curl * COIL_TURN * closed else -(c.angle - parent.angle) * COIL_FOLD * closed
    return c.copy(angle = c.angle + extra, length = full * size, shrink = size, coil = closed)
  }

  /** Geometry of the loop: the map T and how far the rest of the fern stays from its fixed point. */
  private class Layout(
    val key: Long,
    val scale: Double,
    val angle: Double,
    val fixedX: Double,
    val fixedY: Double,
    val loopStartX: Double,
    val loopStartY: Double,
    val clearance: Double,
    /** How far the loop grandchild turns from its parent, radians. */
    val loopTurn: Double,
  )

  internal companion object {
    const val MAX_SEGMENTS = 9_000
    const val ARMS = 1
    /** Where the tip sits, as a share of the height from the top: the frond rises from below it. */
    const val ANCHOR_Y = 0.2
    /** The frond arches to one side of its tip, so the tip sits off centre to balance it. */
    const val ANCHOR_X = 0.2
    /** Longest child relative to its parent (a main shoot); bounds how far a subtree reaches. */
    const val MAX_CHILD_RATIO = 0.89
    /** A main stem's length relative to its parent (+0.04), and a pinna's (+0.05). */
    const val MAIN_RATIO = 0.84
    const val PINNA_RATIO = 0.34
    const val SUBTREE_REACH = 1.0 / (1.0 - MAX_CHILD_RATIO) + 0.2
    /** Detail limit: shorter branches aren't drawn. The scene passes about 2.5 dp. */
    const val MIN_SEGMENT_PX = 6.5
    /** Branches fade in between the detail limit and this multiple of it. */
    const val GROWN_FACTOR = 3.0
    const val WIDTH_RATIO = 0.075
    /** Branches longer than this on screen (at the default detail limit) never sway. */
    const val SWAY_MAX_PX = 300.0
    /**
     * The farthest screen corner from the anchor, in units of the shorter side: covers aspect ratios
     * up to about 1:2.3 with the anchor at ([ANCHOR_X], [ANCHOR_Y]).
     */
    const val VIEW_RADIUS = 2.0
    const val ZOOM_MARGIN = 1.1
    const val MIN_CLEARANCE = 0.25
    val DEFAULT_ZOOM_PER_SEC = ln(2.0) / 20.0

    /** Fully coiled, branches shorter than this share of the short side curl up. */
    const val COIL_FROM = 1.6
    /** How the coil's reach shrinks as the frond opens: (1 - unfurl) to this power. */
    const val COIL_POWER = 1.5
    /** Extra turn per node of a coiled main shoot, radians: about three and a half nodes to a turn. */
    const val COIL_TURN = 1.6
    /** How far a coiled pinna folds in along its parent (share of its angle). */
    const val COIL_FOLD = 0.8
    /** How much smaller a coiled pinna is than an open one, and how much shorter a coiled stem. */
    const val COIL_SHRINK = 0.55
    const val COIL_STEM_SHRINK = 0.55
    /** Width of the uncurling front, in ln(length): a branch opens over a few nodes. */
    const val COIL_SOFT = 0.6
    /** Main-shoot nodes walked to find the coil's centre. */
    const val COIL_WALK = 70
    /**
     * Where the coil's centre sits on screen while coiled, easing to ([ANCHOR_X], [ANCHOR_Y]) as
     * the frond opens: nearer the middle, so the fiddlehead is framed properly until it has its
     * fixed point.
     */
    const val COIL_ANCHOR_X = 0.5
    const val COIL_ANCHOR_Y = 0.4

    /** The loop follows the main shoot twice: child [LOOP_A], then its child [LOOP_A] again. */
    const val LOOP_A = 0

    @Suppress("UNUSED_PARAMETER")
    fun loopB(keyAfterA: Long): Int = LOOP_A

    /** The main stem plus a pinna on each side. */
    @Suppress("UNUSED_PARAMETER")
    fun childCount(key: Long): Int = 3

    private fun rootBranch(key: Long) =
      // The root is the loop grandchild of the copy one loop out: its parent is that copy's loop child.
      Branch(0.0, 0.0, PI / 2, 1.0, key, loopState = 0, parentKey = mix(key, 0x5EED), parentLoopDepth = -1)

    /**
     * The child of [parent] at [index]. Keys follow the loop: after the pair (a, b) the key returns
     * to the root key, so that grandchild repeats the whole fern.
     */
    fun childOf(parent: Branch, index: Int, rootKey: Long): Branch {
      val (childKey, childState) = when (parent.loopState) {
        0 -> if (index == LOOP_A) Pair(mix(parent.key, 0x5EED), 1) else Pair(mix(parent.key, index + 1L), 2)
        1 -> if (index == loopB(parent.key)) Pair(rootKey, 0) else Pair(mix(parent.key, index + 1L), 2)
        else -> Pair(mix(parent.key, index + 1L), 2)
      }
      // A frond: the main stem (index 0) bends a little and stays long, so the frond arches and its
      // tip hooks; a pinna leaves on each side (1 left, 2 right) and bends back towards the tip, as
      // pinnae do. Each node differs a little, so no two pinnae are quite alike.
      val curl = parent.curl
      val u = unit(mix(parent.key, index + 7L), 3)
      val v = unit(mix(parent.key, index + 7L), 4)
      val (offset, ratio) = when (index) {
        0 -> Pair(curl * (0.05 + 0.04 * u), MAIN_RATIO + 0.04 * v)
        1 -> Pair(1.0 + 0.28 * u, PINNA_RATIO + 0.05 * v)
        else -> Pair(-(1.0 + 0.28 * u), PINNA_RATIO + 0.05 * v)
      }
      return Branch(
        startX = parent.endX,
        startY = parent.endY,
        angle = parent.angle + offset,
        length = parent.length * ratio,
        key = childKey,
        loopState = childState,
        // A pinna bends back towards the tip it grows beside.
        curl = when (index) {
          0 -> curl
          1 -> -1.0
          else -> 1.0
        },
        parentAngle = parent.angle,
        loopDepth = if (parent.loopState == 1 && childState == 0) parent.loopDepth + 1 else parent.loopDepth,
        parentKey = parent.key,
        parentLoopDepth = parent.loopDepth,
      )
    }

    private fun layoutFor(key: Long, requireClearance: Boolean = true): Layout? {
      val root = rootBranch(key)
      val a = childOf(root, LOOP_A, key)
      val loop = childOf(a, loopB(a.key), key)
      check(loop.key == key && loop.loopState == 0)

      // T(w) = q + s * Rot(theta) * (w - o), mapping the root onto the loop grandchild.
      val s = loop.length / root.length
      val theta = loop.angle - root.angle
      val c = cos(theta)
      val sn = sin(theta)
      // Fixed point: (I - s Rot) P = q - s Rot o, with o = root start = origin.
      val m00 = 1 - s * c
      val m01 = s * sn
      val m10 = -s * sn
      val m11 = 1 - s * c
      val det = m00 * m11 - m01 * m10
      val px = (m11 * loop.startX - m01 * loop.startY) / det
      val py = (-m10 * loop.startX + m00 * loop.startY) / det

      // Clearance: the closest any branch outside the loop subtree comes to P.
      var clearance = Double.MAX_VALUE
      val queue = ArrayDeque<Pair<Branch, Int>>()
      queue.addLast(root to 0)
      while (queue.isNotEmpty()) {
        val (b, depth) = queue.removeFirst()
        if (depth == 2 && b.loopState == 0) continue // The loop subtree itself.
        val bound = hypot(b.startX - px, b.startY - py) - b.length * SUBTREE_REACH
        if (bound > clearance) continue
        clearance = minOf(clearance, distanceToSegment(px, py, b))
        if (depth < CLEARANCE_DEPTH) {
          for (i in 0 until childCount(b.key)) queue.addLast(childOf(b, i, key) to depth + 1)
        }
      }
      if (requireClearance && clearance < MIN_CLEARANCE) return null
      return Layout(key, s, theta, px, py, loop.startX, loop.startY, clearance, loop.angle - a.angle)
    }

    private const val CLEARANCE_DEPTH = 16

    private fun distanceToSegment(px: Double, py: Double, b: Branch): Double {
      val dx = b.endX - b.startX
      val dy = b.endY - b.startY
      val t = (((px - b.startX) * dx + (py - b.startY) * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
      return hypot(b.startX + t * dx - px, b.startY + t * dy - py)
    }

    /** SplitMix64 finaliser: a well-mixed 64-bit hash of a seed and a salt. */
    fun mix(seed: Long, salt: Long): Long {
      var z = seed + salt * -7046029254386353131L
      z = (z xor (z ushr 30)) * -4658895280553007687L
      z = (z xor (z ushr 27)) * -7723592293110705685L
      return z xor (z ushr 31)
    }

    /** A uniform value in [0, 1) derived from [seed] and [salt]. */
    fun unit(seed: Long, salt: Long): Double = (mix(seed, salt) ushr 11).toDouble() / (1L shl 53).toDouble()

    fun wrapAngle(a: Double): Double = atan2(sin(a), cos(a))

    fun smoothstep(edge0: Double, edge1: Double, x: Double): Double {
      val t = clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0)
      return t * t * (3 - 2 * t)
    }
  }
}
