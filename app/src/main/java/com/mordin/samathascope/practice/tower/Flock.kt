package com.mordin.samathascope.practice.tower

import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Distant birds crossing the sky in a V, as tiny dots. The leader follows a slowly drifting course
 * across the sky; every other bird holds a place behind it, alternately on the left and right arm,
 * further back and out the further down the arm, as geese do. Each is pulled to its place by a
 * damped spring with a little wander of its own, so the V breathes, lags in turns and never looks
 * drawn with a ruler. When it has passed the right edge it comes round again from the left, out of
 * sight. Units are screen heights and seconds, x from 0 to the screen's aspect (width / height).
 * Pure, so it is tested on the JVM.
 */
internal class Flock(
  seed: Long,
  val count: Int = BIRDS,
  /** How far back and how far out each place down an arm is, screen heights. */
  private val back: Double = BACK,
  private val side: Double = SIDE,
  /** How much the birds wander from their places, screen heights. */
  private val wander: Double = WANDER,
) {
  val x = DoubleArray(count)
  val y = DoubleArray(count)
  private val vx = DoubleArray(count)
  private val vy = DoubleArray(count)
  /** Each bird's own wingbeat phase, for a faint twinkle. */
  val phase = DoubleArray(count)
  /** Each bird's own offsets from its ideal place (the arms are never quite straight). */
  private val slack = DoubleArray(count * 2)
  private var time = 0.0
  private var placed = false
  private val rnd = Random(seed * 3_571L + 11)

  /** Advances the flock by [dt] seconds on a screen [aspect] (width / height) wide. */
  fun step(dt: Double, aspect: Double) {
    if (!placed) place(aspect)
    time += dt
    // The leader: steadily across, rising and falling a little.
    vx[0] = LEAD_SPEED
    vy[0] = 0.035 * 0.05 * kotlin.math.cos(time * 0.05) + 0.015 * 0.13 * kotlin.math.cos(time * 0.13 + 1.3)
    x[0] += vx[0] * dt
    y[0] += vy[0] * dt
    val speed = sqrt(vx[0] * vx[0] + vy[0] * vy[0])
    val hx = vx[0] / speed
    val hy = vy[0] / speed
    for (i in 1 until count) {
      val rank = (i + 1) / 2
      val arm = if (i % 2 == 1) -1.0 else 1.0
      // Its place: behind the leader and out to its side (y grows downwards on screen).
      val px = x[0] - hx * back * rank + (-hy) * arm * side * rank + slack[2 * i] +
        wander * sin(time * (0.21 + 0.05 * i) + phase[i])
      val py = y[0] - hy * back * rank + hx * arm * side * rank + slack[2 * i + 1] +
        wander * sin(time * (0.17 + 0.04 * i) + 2.0 * phase[i])
      vx[i] += ((px - x[i]) * SPRING - (vx[i] - vx[0]) * DAMPING) * dt
      vy[i] += ((py - y[i]) * SPRING - (vy[i] - vy[0]) * DAMPING) * dt
      x[i] += vx[i] * dt
      y[i] += vy[i] * dt
    }
    // Past the right edge, the whole V comes round again from beyond the left one.
    if (x[0] > aspect + WRAP_MARGIN) {
      val shift = aspect + 2 * WRAP_MARGIN + back * count / 2
      for (i in 0 until count) x[i] -= shift
    }
  }

  private fun place(aspect: Double) {
    placed = true
    x[0] = aspect * START_X
    y[0] = SKY_Y
    for (i in 0 until count) {
      phase[i] = rnd.nextDouble() * 6.283
      slack[2 * i] = (rnd.nextDouble() - 0.5) * back * 0.5
      slack[2 * i + 1] = (rnd.nextDouble() - 0.5) * side * 0.5
      if (i == 0) continue
      val rank = (i + 1) / 2
      val arm = if (i % 2 == 1) -1.0 else 1.0
      x[i] = x[0] - back * rank
      y[i] = y[0] + arm * side * rank
      vx[i] = LEAD_SPEED
    }
  }

  /** The flock's centre, for tests. */
  internal fun centre(): Pair<Double, Double> = Pair(x.average(), y.average())

  companion object {
    const val BIRDS = 9
    const val BACK = 0.012
    const val SIDE = 0.009
    const val WANDER = 0.0012
    /** How high the flock flies: a share of the screen height from the top. */
    const val SKY_Y = 0.27
    const val START_X = 0.2
    /** The leader's pace across the sky (screen heights per second): a crossing takes minutes. */
    const val LEAD_SPEED = 0.012
    const val WRAP_MARGIN = 0.25
    const val SPRING = 1.2
    const val DAMPING = 1.6
  }
}
