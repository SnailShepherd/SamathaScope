package com.mordin.samathascope.practice.tower

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/** A point in metres. */
internal data class Vec(val x: Double, val y: Double)

/**
 * A stone outline: convex, counter-clockwise, centred on its area centroid, in metres. [tone] picks
 * the stone's colour (0..1) so it is drawn the same every frame.
 */
internal data class StoneShape(val vertices: List<Vec>, val tone: Float) {
  val width: Double get() = vertices.maxOf { it.x } - vertices.minOf { it.x }
  val height: Double get() = vertices.maxOf { it.y } - vertices.minOf { it.y }
}

/** Where a body is: centroid position (metres) and rotation (radians, counter-clockwise). */
internal data class Pose(val x: Double, val y: Double, val angle: Double)

/**
 * The rigid-body physics the tower needs, in SI units with y up. The game talks only to this
 * interface, so the engine behind it ([Dyn4jStackPhysics] today) can be replaced, e.g. by Box2D.
 */
internal interface StackPhysics {
  /** Adds a static box (ground, plinth). */
  fun addStaticBox(centerX: Double, centerY: Double, width: Double, height: Double, friction: Double)

  /** Adds a dynamic stone at orientation [angle] with an initial velocity; returns its id. */
  fun spawn(shape: StoneShape, x: Double, y: Double, angle: Double, velocityX: Double, velocityY: Double, angularVelocity: Double = 0.0): Int

  /** Advances the world by one fixed step of [dt] seconds. */
  fun step(dt: Double)

  fun pose(id: Int): Pose?

  /** Linear speed (m/s) and absolute angular speed (rad/s). */
  fun speed(id: Int): Double

  fun angularSpeed(id: Int): Double

  /** True when the engine has put the body to sleep: it rests and costs nothing until disturbed. */
  fun isAsleep(id: Int): Boolean

  /** Makes a body static: it keeps its place forever and supports whatever rests on it. */
  fun freeze(id: Int)

  fun remove(id: Int)

  fun dynamicBodyCount(): Int

  fun bodyCount(): Int

  /**
   * Hangs a stone from a taut rope: the rope's top end is fixed at [pivot] (world), its bottom end at
   * [attach] (the stone's local coordinates). The engine then simulates rope and stone together, a
   * real pendulum, until [release]. The rope length starts as the current distance.
   */
  fun hang(id: Int, pivot: Vec, attach: Vec)

  /** Pays rope out or in. */
  fun setRopeLength(id: Int, length: Double)

  /** Moves the rope's fixed top end (the crane is raised as the tower grows). */
  fun movePivot(id: Int, pivot: Vec)

  /** Cuts the rope: the stone flies on with whatever motion it had. */
  fun release(id: Int)

  /** World position of the rope's bottom end on a hanging stone, or null if it isn't hanging. */
  fun ropeEnd(id: Int): Vec?
}

/** Real-world material constants. Stones are granite slabs; the scene is at true scale and speed. */
internal object StoneMaterial {
  const val GRAVITY = 9.81
  /** kg per m² for a 2D slab one metre deep, i.e. the density of granite in kg/m³. */
  const val DENSITY = 2_600.0
  /** Rock on rock. */
  const val FRICTION = 0.65
  /** Rock barely bounces. */
  const val RESTITUTION = 0.08
  const val GROUND_FRICTION = 0.8
}

/**
 * Generates stone outlines: points jittered around a superellipse, then their convex hull, so every
 * stone is one valid convex polygon. Seeded, so a seed always gives the same stone.
 *
 * Why a superellipse: two ellipse-like pebbles touch at a single point, which is an unstable
 * balance (like stacking eggs), so even a perfectly aligned column of them topples. Stones that
 * stack, like those chosen for a cairn, have broad, nearly flat faces with rounded edges. A
 * superellipse |x/a|^n + |y/b|^n = 1 with n > 2 gives exactly that: higher n, flatter faces.
 */
internal object StoneFactory {

  /**
   * [regularity] 0..1: 1 gives flat, smooth, even stones that stack well; 0 gives rounder, lumpier,
   * more irregular ones. Widths stay close, 0.46..0.54 m: a much
   * narrower stone below a wider one leaves it nowhere to land. Stones differ in height instead,
   * about 0.15..0.4 m, and in shape.
   */
  fun create(seed: Long, regularity: Double): StoneShape {
    val rng = Random(seed)
    val r = regularity.coerceIn(0.0, 1.0)
    val halfWidth = HALF_WIDTH * (1.0 + WIDTH_SPREAD * (rng.nextDouble() - 0.5))
    val aspect = 1.3 + (0.6 + 0.8 * r) * rng.nextDouble() + 0.5 * r // Flatter when regular.
    val halfHeight = halfWidth / aspect
    val count = 10 + rng.nextInt(4)
    val exponent = 2.4 + 3.6 * r // 2.4: a rounded pebble; 6: a slab with flat faces.
    val radialJitter = 0.03 + 0.17 * (1.0 - r)
    val angularJitter = 0.15 + 0.35 * (1.0 - r)
    val points = List(count) { i ->
      val t = 2 * PI * (i + (rng.nextDouble() - 0.5) * angularJitter) / count
      val k = 1.0 + (rng.nextDouble() - 0.5) * 2 * radialJitter
      Vec(superellipse(cos(t), exponent) * halfWidth * k, superellipse(sin(t), exponent) * halfHeight * k)
    }
    // The jitter makes the outline lumpy but would also stretch the width: rescale it horizontally
    // to the chosen width, which keeps the lumps and keeps widths close.
    val hull = convexHull(points)
    val stretch = 2 * halfWidth / (hull.maxOf { it.x } - hull.minOf { it.x })
    return StoneShape(centreOnCentroid(hull.map { Vec(it.x * stretch, it.y) }), tone = rng.nextFloat())
  }

  private fun superellipse(c: Double, exponent: Double): Double = sign(c) * abs(c).pow(2.0 / exponent)

  /** Andrew's monotone chain; returns a counter-clockwise hull without collinear points. */
  fun convexHull(points: List<Vec>): List<Vec> {
    val sorted = points.distinct().sortedWith(compareBy<Vec>({ it.x }, { it.y }))
    if (sorted.size < 3) return sorted
    fun cross(o: Vec, a: Vec, b: Vec) = (a.x - o.x) * (b.y - o.y) - (a.y - o.y) * (b.x - o.x)
    val lower = ArrayList<Vec>()
    for (p in sorted) {
      while (lower.size >= 2 && cross(lower[lower.size - 2], lower.last(), p) <= COLLINEAR_EPS) lower.removeAt(lower.lastIndex)
      lower += p
    }
    val upper = ArrayList<Vec>()
    for (p in sorted.asReversed()) {
      while (upper.size >= 2 && cross(upper[upper.size - 2], upper.last(), p) <= COLLINEAR_EPS) upper.removeAt(upper.lastIndex)
      upper += p
    }
    return lower.dropLast(1) + upper.dropLast(1)
  }

  /** Shifts a polygon so its area centroid is at the origin (so the body rotates about its centre of mass). */
  fun centreOnCentroid(polygon: List<Vec>): List<Vec> {
    var area = 0.0
    var cx = 0.0
    var cy = 0.0
    for (i in polygon.indices) {
      val a = polygon[i]
      val b = polygon[(i + 1) % polygon.size]
      val c = a.x * b.y - b.x * a.y
      area += c
      cx += (a.x + b.x) * c
      cy += (a.y + b.y) * c
    }
    area *= 0.5
    if (abs(area) < 1e-12) return polygon
    cx /= 6 * area
    cy /= 6 * area
    return polygon.map { Vec(it.x - cx, it.y - cy) }
  }

  fun area(polygon: List<Vec>): Double {
    var sum = 0.0
    for (i in polygon.indices) {
      val a = polygon[i]
      val b = polygon[(i + 1) % polygon.size]
      sum += a.x * b.y - b.x * a.y
    }
    return sum * 0.5
  }

  private const val COLLINEAR_EPS = 1e-9
  /** Typical half-width, metres, and the spread of widths around it (0.18: +-9 %). */
  const val HALF_WIDTH = 0.25
  const val WIDTH_SPREAD = 0.18
}
