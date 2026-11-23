package com.mordin.samathascope.practice.tower

import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A small flock of distant birds crossing the sky, as tiny dots: each keeps close to its neighbours,
 * flies their way and keeps a little room (the classic boids rules), while the flock as a whole
 * follows a slowly drifting lead across the sky. When it has passed the right edge it comes round
 * again from the left, out of sight. Units are screen heights and seconds, x from 0 to the screen's
 * aspect (width / height). Pure, so it is tested on the JVM.
 */
internal class Flock(seed: Long, val count: Int = BIRDS) {
  val x = DoubleArray(count)
  val y = DoubleArray(count)
  private val vx = DoubleArray(count)
  private val vy = DoubleArray(count)
  /** Each bird's own wingbeat phase, for a faint twinkle as the flock turns. */
  val phase = DoubleArray(count)
  private var leadX = 0.0
  private var leadY = SKY_Y
  private var time = 0.0
  private var placed = false
  private val rnd = Random(seed * 3_571L + 11)

  /** Advances the flock by [dt] seconds on a screen [aspect] (width / height) wide. */
  fun step(dt: Double, aspect: Double) {
    if (!placed) place(aspect)
    time += dt
    leadX += LEAD_SPEED * dt
    leadY = SKY_Y + 0.035 * sin(time * 0.05) + 0.015 * sin(time * 0.13 + 1.3)
    for (i in 0 until count) {
      var cx = 0.0
      var cy = 0.0
      var ax = 0.0
      var ay = 0.0
      var sx = 0.0
      var sy = 0.0
      var n = 0
      for (j in 0 until count) {
        if (j == i) continue
        val dx = x[j] - x[i]
        val dy = y[j] - y[i]
        val d2 = dx * dx + dy * dy
        if (d2 > NEIGHBOUR * NEIGHBOUR) continue
        n++
        cx += dx
        cy += dy
        ax += vx[j]
        ay += vy[j]
        if (d2 < ROOM * ROOM && d2 > 1e-12) {
          val d = sqrt(d2)
          sx -= dx / d * (ROOM - d) / ROOM
          sy -= dy / d * (ROOM - d) / ROOM
        }
      }
      var fx = (leadX - x[i]) * LEAD_PULL
      var fy = (leadY - y[i]) * LEAD_PULL
      if (n > 0) {
        fx += cx / n * COHESION + (ax / n - vx[i]) * ALIGNMENT
        fy += cy / n * COHESION + (ay / n - vy[i]) * ALIGNMENT
      }
      fx += sx * SEPARATION
      fy += sy * SEPARATION
      vx[i] += fx * dt
      vy[i] += fy * dt
      // Birds keep flying: never stall, never race.
      val speed = sqrt(vx[i] * vx[i] + vy[i] * vy[i])
      val limited = speed.coerceIn(MIN_SPEED, MAX_SPEED)
      if (speed > 1e-9) {
        vx[i] *= limited / speed
        vy[i] *= limited / speed
      } else {
        vx[i] = MIN_SPEED
      }
    }
    for (i in 0 until count) {
      x[i] += vx[i] * dt
      y[i] += vy[i] * dt
    }
    // Past the right edge, the whole flock comes round again from beyond the left one.
    if (leadX > aspect + WRAP_MARGIN) {
      val shift = aspect + 2 * WRAP_MARGIN
      leadX -= shift
      for (i in 0 until count) x[i] -= shift
    }
  }

  private fun place(aspect: Double) {
    placed = true
    leadX = aspect * START_X
    for (i in 0 until count) {
      x[i] = leadX + (rnd.nextDouble() - 0.5) * 0.06
      y[i] = leadY + (rnd.nextDouble() - 0.5) * 0.03
      vx[i] = LEAD_SPEED * (0.8 + 0.4 * rnd.nextDouble())
      vy[i] = (rnd.nextDouble() - 0.5) * 0.004
      phase[i] = rnd.nextDouble() * 6.283
    }
  }

  /** The flock's centre, for tests. */
  internal fun centre(): Pair<Double, Double> = Pair(x.average(), y.average())

  companion object {
    const val BIRDS = 14
    /** How high the flock flies: a share of the screen height from the top. */
    const val SKY_Y = 0.27
    const val START_X = 0.2
    /** The lead's pace across the sky (screen heights per second): a crossing takes minutes. */
    const val LEAD_SPEED = 0.012
    const val WRAP_MARGIN = 0.25
    const val NEIGHBOUR = 0.05
    const val ROOM = 0.012
    const val COHESION = 0.25
    const val ALIGNMENT = 0.6
    const val SEPARATION = 0.02
    const val LEAD_PULL = 0.05
    const val MIN_SPEED = 0.008
    const val MAX_SPEED = 0.022
  }
}
