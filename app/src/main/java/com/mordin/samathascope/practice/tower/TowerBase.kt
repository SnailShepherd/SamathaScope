package com.mordin.samathascope.practice.tower

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * What the tower stands on, as geometry (metres, y up, the ground at 0): a low slab whose flat top is
 * the plinth, river pebbles heaped against its sides and scattered over the ground, a few in front
 * of its foot, moss between them and a few small ferns. Pure, so it is tested on the JVM; the painter
 * bakes it once per screen size and theme.
 */
internal class TowerBase(seed: Long) {
  /** A pebble: centre, half-axes, tilt, a tone 0 (light) to 1 (dark), and its outline. */
  class Pebble(val x: Double, val y: Double, val rx: Double, val ry: Double, val tone: Float, val outline: List<Vec>)

  /** A small fern: rooted at ([x], [y]), [height] tall, leaning [lean] radians outward, curling back. */
  class Sprig(val x: Double, val y: Double, val height: Double, val lean: Double, val pairs: Int)

  /** A cushion of moss. */
  class Tuft(val x: Double, val y: Double, val r: Double)

  /** The slab's outline, counter-clockwise from its bottom left: flat on top at [TowerGame.PLINTH_TOP]. */
  val slab: List<Vec>

  /** Pebbles behind and beside the slab, back to front: drawn before it. */
  val back: List<Pebble>

  /** Pebbles in front of the slab's foot: drawn after it. */
  val front: List<Pebble>

  /** Pebbles lying on the ground in front, a little below its line (nearer the viewer): drawn last. */
  val ground: List<Pebble>
  val tufts: List<Tuft>
  val sprigs: List<Sprig>

  init {
    val rnd = Random(seed * 6_271L + 3)
    val top = TowerGame.PLINTH_TOP
    val half = SLAB_HALF_WIDTH
    // The slab: a flat top just as wide as the plinth, its corners worn round, sides a little uneven.
    slab = listOf(
      Vec(-half - 0.01, 0.0),
      Vec(half + 0.012, 0.0),
      Vec(half + 0.006, top * 0.45),
      Vec(half - 0.004, top * 0.82),
      Vec(half - 0.03, top - 0.003),
      Vec(half - 0.055, top),
      Vec(-half + 0.055, top),
      Vec(-half + 0.03, top - 0.003),
      Vec(-half + 0.004, top * 0.8),
      Vec(-half - 0.005, top * 0.4),
    )

    val heaped = ArrayList<Pebble>()
    for (side in intArrayOf(-1, 1)) {
      // Heaped against the slab's side, falling away outwards.
      repeat(HEAP_PEBBLES) {
        val d = HEAP_REACH * rnd.nextDouble().pow(1.5)
        val x = side * (half - 0.02 + d)
        val rx = 0.022 + 0.04 * rnd.nextDouble() * (1.0 - 0.5 * d / HEAP_REACH)
        val ry = rx * (0.55 + 0.3 * rnd.nextDouble())
        // Never above the slab's top, where a stone on its edge would overlap it.
        val y = minOf(heapHeight(abs(x)) * (0.25 + 0.75 * rnd.nextDouble()) + ry * 0.7, BELOW_TOP - ry * 1.15)
        heaped += pebble(x, y, rx, ry, rnd)
      }
      // Scattered over the ground beyond the heap, thinning out.
      repeat(SCATTERED_PEBBLES) {
        val d = HEAP_REACH + (SCATTER_REACH - HEAP_REACH) * rnd.nextDouble().pow(1.6)
        val rx = 0.014 + 0.03 * rnd.nextDouble()
        val ry = rx * (0.5 + 0.3 * rnd.nextDouble())
        heaped += pebble(side * (half + d), ry * 0.75, rx, ry, rnd)
      }
    }
    // Higher pebbles lie further back: draw them first, so the lower ones overlap them.
    back = heaped.sortedByDescending { it.y }

    // Small pebbles along the slab's foot hide where it meets the ground.
    front = List(FRONT_PEBBLES) { k ->
      val x = -half + 2 * half * (k + 0.5 + 0.8 * (rnd.nextDouble() - 0.5)) / FRONT_PEBBLES
      val rx = 0.012 + 0.034 * rnd.nextDouble() * rnd.nextDouble()
      val ry = rx * (0.55 + 0.25 * rnd.nextDouble())
      pebble(x, ry * 0.6 + 0.012 * rnd.nextDouble(), rx, ry, rnd)
    }.sortedByDescending { it.y }

    // Moss gathers between pebbles near the slab and along its foot.
    val mossy = ArrayList<Tuft>()
    for (p in back) {
      if (abs(p.x) > half + HEAP_REACH * 0.8 || rnd.nextDouble() > 0.45) continue
      mossy += Tuft(p.x + p.rx * (rnd.nextDouble() - 0.5), p.y + p.ry * 0.7, 0.012 + 0.02 * rnd.nextDouble())
    }
    repeat(FOOT_TUFTS) { k ->
      val x = -half + 2 * half * (k + rnd.nextDouble()) / FOOT_TUFTS
      mossy += Tuft(x, 0.02 + 0.02 * rnd.nextDouble(), 0.014 + 0.016 * rnd.nextDouble())
    }
    tufts = mossy

    // Along the ground line by the slab and its heaps, pebbles half sunk into it hide where the heap
    // meets the ground; in front, a few small ones lie a little below the line.
    val seam = List(SEAM_PEBBLES) {
      val x = (rnd.nextDouble() * 2 - 1) * (half + HEAP_REACH + 0.2)
      val rx = 0.014 + 0.018 * rnd.nextDouble()
      val ry = rx * (0.5 + 0.25 * rnd.nextDouble())
      pebble(x, ry * 0.2 - 0.012 * rnd.nextDouble(), rx, ry, rnd)
    }
    val scattered = List(GROUND_PEBBLES) {
      val x = (rnd.nextDouble() * 2 - 1) * SCATTER_REACH
      val rx = 0.009 + 0.014 * rnd.nextDouble()
      val ry = rx * (0.45 + 0.25 * rnd.nextDouble())
      pebble(x, -GROUND_DEPTH * rnd.nextDouble(), rx, ry, rnd)
    }
    ground = (seam + scattered).sortedByDescending { it.y }

    // A few small ferns rise from between the pebbles, clear of where stones land.
    sprigs = List(SPRIGS) { k ->
      val side = if (k % 2 == 0) -1 else 1
      // Within the heap, so they stay on screen on a narrow phone.
      val d = 0.06 + (HEAP_REACH - 0.1) * rnd.nextDouble()
      val x = side * (half + d)
      Sprig(
        x = x,
        y = heapHeight(abs(x)) * 0.7,
        height = 0.1 + 0.12 * rnd.nextDouble(),
        lean = side * (0.15 + 0.35 * rnd.nextDouble()),
        pairs = 4 + rnd.nextInt(3),
      )
    }
  }

  private fun pebble(x: Double, y: Double, rx: Double, ry: Double, rnd: Random): Pebble {
    val tilt = (rnd.nextDouble() - 0.5) * 0.5
    val phase = rnd.nextDouble() * 2 * PI
    val lumpy = 0.05 + 0.06 * rnd.nextDouble()
    val c = cos(tilt)
    val s = sin(tilt)
    val outline = List(PEBBLE_POINTS) { k ->
      val a = 2 * PI * k / PEBBLE_POINTS
      // Rounded, flatter underneath, a little lumpy, as river pebbles are.
      val r = 1.0 + lumpy * sin(2 * a + phase) + 0.03 * sin(3 * a + phase * 1.7)
      val ex = cos(a) * rx * r
      val ey = sin(a) * ry * r * (if (sin(a) < 0) 0.85 else 1.0)
      Vec(x + ex * c - ey * s, y + ex * s + ey * c)
    }
    return Pebble(x, y, rx, ry, (0.15 + 0.6 * rnd.nextDouble()).toFloat(), outline)
  }

  companion object {
    /** Half the slab's width: just over the plinth's, so stones on its edge still stand on rock. */
    val SLAB_HALF_WIDTH = TowerGame.PLINTH_WIDTH / 2 + 0.01
    /** How far the heap reaches out from the slab's side, and the scattered pebbles beyond it. */
    const val HEAP_REACH = 0.42
    const val SCATTER_REACH = 1.3
    /** The heap's height against the slab: a little below its top, so the slab still shows. */
    val HEAP_TOP = TowerGame.PLINTH_TOP * 0.62
    /** No pebble reaches higher than this. */
    val BELOW_TOP = TowerGame.PLINTH_TOP - 0.012
    const val HEAP_PEBBLES = 26
    const val SCATTERED_PEBBLES = 22
    /** Pebbles on the ground in front, down to this far below its line. */
    const val GROUND_PEBBLES = 20
    const val GROUND_DEPTH = 0.1
    /** Pebbles half sunk along the ground line by the slab and heaps. */
    const val SEAM_PEBBLES = 30
    const val FRONT_PEBBLES = 7
    const val FOOT_TUFTS = 7
    const val SPRIGS = 4
    const val PEBBLE_POINTS = 14

    /** The heap's height at distance [ax] from the centre: highest against the slab, falling away. */
    fun heapHeight(ax: Double): Double {
      val d = (ax - SLAB_HALF_WIDTH).coerceAtLeast(0.0) / HEAP_REACH
      return HEAP_TOP * max(0.0, 1.0 - d).pow(1.4)
    }
  }
}
