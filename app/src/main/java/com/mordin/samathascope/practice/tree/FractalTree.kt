package com.mordin.samathascope.practice.tree

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

/**
 * An endlessly zooming fractal tree. Pure model: no Android types, so it is tested on the JVM.
 *
 * Geometry is regenerated on demand: a branch's children come only from its own geometry and seed,
 * so any part of the tree can be rebuilt identically at any time and nothing is stored but the
 * display root and the path the camera follows.
 *
 * Endless zoom without precision loss: the camera zooms exponentially towards the branch it
 * follows. When that branch reaches the reference size on screen, the world is *rebased*: the branch
 * becomes the unit-length, upright origin of new coordinates, and the camera is transformed by the
 * same similarity, so the picture is unchanged while every number returns to a small range. Only
 * [ANCESTOR_LEVELS] ancestors are kept for drawing the surroundings, so memory stays bounded too.
 */
internal class FractalTree(seed: Long) {

  /** One branch in world coordinates. [angle] is in radians, counter-clockwise from +x. */
  data class Branch(
    val startX: Double,
    val startY: Double,
    val angle: Double,
    val length: Double,
    val seed: Long,
    val depth: Int,
  ) {
    val endX: Double get() = startX + cos(angle) * length
    val endY: Double get() = startY + sin(angle) * length
  }

  /** A branch to draw, in pixels. [growth] 0..1 fades in branches that just crossed the detail limit. */
  data class Segment(
    val x0: Float,
    val y0: Float,
    val x1: Float,
    val y1: Float,
    val widthPx: Float,
    val growth: Float,
    val depth: Int,
    val isTip: Boolean,
    val seed: Long,
  )

  private var displayRoot = Branch(0.0, 0.0, PI / 2, 1.0, seed, 0)
  /** Child indices from the display root down to the branch the camera currently follows. */
  private val path = ArrayDeque<Int>()

  // Camera: screen = anchor + zoom * Rot(rotation) * (world - focus), in units of the shorter side.
  private var focusX = 0.0
  private var focusY = 0.9
  private var zoom = 0.26
  private var rotation = 0.0

  /** 0 = each branch at its seeded angle; higher adds per-branch angular variation. Eased by the scene. */
  var jitter: Double = 0.5

  var rebaseCount: Int = 0
    private set

  /** The branch the camera currently follows (the newest rebased origin). */
  private fun focusRoot(): Branch = path.fold(displayRoot) { branch, index -> child(branch, index) }

  private fun focusChild(): Branch = focusRoot().let { child(it, pathIndex(it)) }

  /**
   * Zooms by [zoomPerSec] (e.g. ln 2 / 20 for 2x every 20 s), eases the camera towards the followed
   * branch and rebases when that branch is large enough.
   */
  fun advance(dtSec: Double, zoomPerSec: Double = ln(2.0) / 20.0) {
    zoom *= exp(zoomPerSec * dtSec)
    val target = focusChild()
    val follow = 1.0 - exp(-dtSec / FOCUS_EASE_SEC)
    focusX += (target.endX - focusX) * follow
    focusY += (target.endY - focusY) * follow
    // Turn the view so the followed branch slowly comes upright on screen.
    val wantedRotation = PI / 2 - target.angle
    rotation += wrapAngle(wantedRotation - rotation) * (1.0 - exp(-dtSec / ROTATION_EASE_SEC))
    if (zoom * target.length >= REFERENCE_LENGTH) rebase()
  }

  /** Makes the followed child the new unit-length, upright origin without changing the picture. */
  internal fun rebase() {
    val origin = focusChild()
    val index = pathIndex(focusRoot())
    // New coordinates w' relate to old ones by w = origin.start + origin.length * Rot(a) * w',
    // with a = origin.angle - 90°, so the origin branch points straight up with length 1.
    val a = origin.angle - PI / 2
    val l = origin.length
    fun toNew(x: Double, y: Double): Pair<Double, Double> {
      val dx = (x - origin.startX) / l
      val dy = (y - origin.startY) / l
      return Pair(dx * cos(-a) - dy * sin(-a), dx * sin(-a) + dy * cos(-a))
    }

    val (rx, ry) = toNew(displayRoot.startX, displayRoot.startY)
    displayRoot = displayRoot.copy(startX = rx, startY = ry, angle = displayRoot.angle - a, length = displayRoot.length / l)
    val (fx, fy) = toNew(focusX, focusY)
    focusX = fx
    focusY = fy
    zoom *= l
    rotation += a
    path.addLast(index)
    if (path.size > ANCESTOR_LEVELS) {
      displayRoot = child(displayRoot, path.removeFirst())
    }
    rebaseCount++
  }

  /**
   * Collects the branches to draw, coarse to fine, until branches get smaller than the detail limit
   * on screen or [maxSegments] is reached. Subtrees that can't reach the screen are skipped.
   * [swayAt] adds a per-depth angle (radians) for wind; it moves the picture but not the camera.
   */
  fun visibleSegments(
    widthPx: Float,
    heightPx: Float,
    out: MutableList<Segment>,
    maxSegments: Int = MAX_SEGMENTS,
    swayAt: (depth: Int) -> Double = { 0.0 },
  ) {
    out.clear()
    val unit = minOf(widthPx, heightPx).toDouble()
    val anchorX = widthPx * 0.5
    val anchorY = heightPx * ANCHOR_Y
    val cr = cos(rotation)
    val sr = sin(rotation)
    val scale = zoom * unit
    fun sx(x: Double, y: Double) = anchorX + scale * (cr * (x - focusX) - sr * (y - focusY))
    fun sy(x: Double, y: Double) = anchorY - scale * (sr * (x - focusX) + cr * (y - focusY))

    val queue = ArrayDeque<Branch>()
    queue.addLast(displayRoot)
    while (queue.isNotEmpty() && out.size < maxSegments) {
      val b = queue.removeFirst()
      val lenPx = b.length * scale
      // A subtree fits in a circle of radius length / (1 - max ratio) around its start.
      val reach = lenPx * SUBTREE_REACH
      val x0 = sx(b.startX, b.startY)
      val y0 = sy(b.startX, b.startY)
      if (x0 + reach < 0 || x0 - reach > widthPx || y0 + reach < 0 || y0 - reach > heightPx) continue
      // Depth counts from the display root: absolute depth grows with every rebase.
      if (lenPx < MIN_SEGMENT_PX || b.depth - displayRoot.depth > MAX_DEPTH_BELOW_ROOT) continue

      val growth = smoothstep(MIN_SEGMENT_PX, GROWN_SEGMENT_PX, lenPx)
      val swayed = b.copy(angle = b.angle + swayAt(b.depth))
      // New branches fade in rather than grow in length, so children always start at the tip.
      val ex = swayed.endX
      val ey = swayed.endY
      val childrenVisible = lenPx * MIN_CHILD_RATIO >= MIN_SEGMENT_PX
      out += Segment(
        x0 = x0.toFloat(),
        y0 = y0.toFloat(),
        x1 = sx(ex, ey).toFloat(),
        y1 = sy(ex, ey).toFloat(),
        widthPx = (lenPx * WIDTH_RATIO).coerceAtLeast(0.6).toFloat(),
        growth = growth.toFloat(),
        depth = b.depth,
        isTip = !childrenVisible,
        seed = b.seed,
      )
      if (childrenVisible) {
        for (i in 0 until childCount(b.seed)) queue.addLast(child(swayed, i))
      }
    }
  }

  /** Screen position (pixels) of the followed branch's tip; used by tests to check continuity. */
  internal fun focusChildTipOnScreen(widthPx: Float, heightPx: Float): Pair<Double, Double> =
    worldToScreen(focusChild().let { it.endX to it.endY }, widthPx, heightPx)

  /** Screen position of the followed branch (the rebased origin) tip. */
  internal fun focusRootTipOnScreen(widthPx: Float, heightPx: Float): Pair<Double, Double> =
    worldToScreen(focusRoot().let { it.endX to it.endY }, widthPx, heightPx)

  internal val cameraZoom: Double get() = zoom
  internal val displayRootLength: Double get() = displayRoot.length

  private fun worldToScreen(p: Pair<Double, Double>, widthPx: Float, heightPx: Float): Pair<Double, Double> {
    val unit = minOf(widthPx, heightPx).toDouble()
    val scale = zoom * unit
    val dx = p.first - focusX
    val dy = p.second - focusY
    return Pair(
      widthPx * 0.5 + scale * (cos(rotation) * dx - sin(rotation) * dy),
      heightPx * ANCHOR_Y - scale * (sin(rotation) * dx + cos(rotation) * dy),
    )
  }

  private fun child(parent: Branch, index: Int): Branch {
    val count = childCount(parent.seed)
    val childSeed = mix(parent.seed, index + 1L)
    val spread = 0.30 + 0.25 * unit(parent.seed, 2)
    val side = if (count == 2) (if (index == 0) -1.0 else 1.0) else (index - 1).toDouble()
    val offset = side * spread + (unit(childSeed, 3) - 0.5) * 0.7 * jitter
    val third = if (count == 3 && index == 1) 0.85 else 1.0
    val ratio = (MIN_CHILD_RATIO + (MAX_CHILD_RATIO - MIN_CHILD_RATIO) * unit(childSeed, 4)) * third
    return Branch(
      startX = parent.endX,
      startY = parent.endY,
      angle = parent.angle + offset,
      length = parent.length * ratio,
      seed = childSeed,
      depth = parent.depth + 1,
    )
  }

  private fun pathIndex(branch: Branch): Int = (unit(branch.seed, 7) * childCount(branch.seed)).toInt()

  internal companion object {
    const val ANCESTOR_LEVELS = 3
    const val MAX_SEGMENTS = 3_500
    const val MAX_DEPTH_BELOW_ROOT = 24
    const val REFERENCE_LENGTH = 0.30
    const val ANCHOR_Y = 0.62
    const val FOCUS_EASE_SEC = 3.0
    const val ROTATION_EASE_SEC = 7.0
    const val MIN_CHILD_RATIO = 0.64
    const val MAX_CHILD_RATIO = 0.78
    const val SUBTREE_REACH = 1.0 / (1.0 - MAX_CHILD_RATIO) + 0.5
    const val MIN_SEGMENT_PX = 2.0
    const val GROWN_SEGMENT_PX = 9.0
    const val WIDTH_RATIO = 0.075

    fun childCount(seed: Long): Int = if (unit(seed, 1) < 0.25) 3 else 2

    /** SplitMix64 finaliser: a well-mixed 64-bit hash of a seed and a salt. */
    fun mix(seed: Long, salt: Long): Long {
      var z = seed + salt * -7046029254386353131L
      z = (z xor (z ushr 30)) * -4658895280553007687L
      z = (z xor (z ushr 27)) * -7723592293110705685L
      return z xor (z ushr 31)
    }

    /** A uniform value in [0, 1) derived from [seed] and [salt]. */
    fun unit(seed: Long, salt: Long): Double = (mix(seed, salt) ushr 11).toDouble() / (1L shl 53).toDouble()

    fun smoothstep(edge0: Double, edge1: Double, x: Double): Double {
      val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0.0, 1.0)
      return t * t * (3 - 2 * t)
    }

    fun wrapAngle(a: Double): Double = atan2(sin(a), cos(a))
  }
}
