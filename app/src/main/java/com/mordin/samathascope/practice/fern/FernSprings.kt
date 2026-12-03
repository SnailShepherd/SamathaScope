package com.mordin.samathascope.practice.fern

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The fern's physics: damped springs pushed by a gusty wind. Pure Kotlin, stepped by the scene.
 *
 * - The rachis bends in [MODES] places (see [CrozierFern.MODE_D]): each is a damped angular spring.
 *   The outer ones are heavier and slower and swing furthest, so the turns flex like a coiled
 *   spring between the pinned centre and the rooted stalk.
 * - Every visible pinna is a damped angular spring of its own, quicker the shorter it is, pushed
 *   by its local gust and dragged by the rachis moving under it, so pinnae lag behind the frond.
 *   They live in a ring of slots keyed by node, so nothing is allocated; a new pinna starts at rest
 *   (it is too small to see when it appears).
 * - Pinnules follow their pinna's motion with a little lag ([pinnuleLag]); they have no state.
 *
 * The wind is two smoothed random gusts, a slow one and two quick ones; [step]'s wind (0..1) scales
 * how hard they push: restless minds blow, calm ones leave a faint breathing.
 */
internal class FernSprings(seed: Long) {
  private val random = java.util.Random(seed)

  private val x = DoubleArray(MODES)
  private val v = DoubleArray(MODES)
  private val acc = DoubleArray(MODES)
  private var slow = 0.0
  private var quick1 = 0.0
  private var quick2 = 0.0

  private val tag = LongArray(SLOTS) { Long.MIN_VALUE }
  private val y = DoubleArray(SLOTS)
  private val yv = DoubleArray(SLOTS)
  private val omega = DoubleArray(SLOTS)
  private val gain = DoubleArray(SLOTS)
  private val phaseC = DoubleArray(SLOTS)
  private val phaseS = DoubleArray(SLOTS)
  /** The rachis bend modes' weights at each pinna's node, for the drag of the rachis under it. */
  private val weight = DoubleArray(SLOTS * MODES)
  private val seen = IntArray(SLOTS)
  private var frame = 0

  /** The rachis bend of mode [k], radians. */
  fun mode(k: Int): Double = x[k]

  /** Advances the springs by [dt] seconds in a wind of strength [wind] (0..1). */
  fun step(dt: Double, wind: Double) {
    frame++
    val steps = ceil(dt / MAX_SUBSTEP).toInt().coerceIn(1, 16)
    val h = dt / steps
    val w = wind.coerceIn(0.0, 1.0)
    repeat(steps) {
      slow = ou(slow, SLOW_GUST_SEC, h)
      quick1 = ou(quick1, QUICK_GUST_SEC, h)
      quick2 = ou(quick2, QUICK_GUST_SEC, h)
      val gust = slow + QUICK_SHARE * quick1
      for (k in 0 until MODES) {
        val om = 2 * PI * MODE_HZ[k]
        val a = -om * om * (x[k] - MODE_AMP[k] * w * gust) - 2 * ZETA * om * v[k]
        v[k] += a * h
        x[k] += v[k] * h
        acc[k] = a
      }
      for (i in 0 until SLOTS) {
        if (tag[i] == Long.MIN_VALUE || frame - seen[i] > FORGET_FRAMES) continue
        val om = omega[i]
        val local = slow + QUICK_SHARE * (phaseC[i] * quick1 + phaseS[i] * quick2)
        var drag = 0.0
        for (k in 0 until MODES) drag += acc[k] * weight[i * MODES + k]
        val a = -om * om * (y[i] - PINNA_AMP * gain[i] * w * local) - 2 * PINNA_ZETA * om * yv[i] - RACHIS_DRAG * drag
        yv[i] += a * h
        y[i] += yv[i] * h
      }
    }
  }

  /** A return: the frond nods, a soft push on the inner bends. */
  fun nudge(strength: Double = 1.0) {
    for (k in 1 until MODES) v[k] += strength * NUDGE * 2 * PI * MODE_HZ[k] * MODE_AMP[k]
  }

  /**
   * The sway of the pinna on [side] of node [m], radians; [lengthUnits] is its length in units of
   * the screen's shorter side and [d] its node's depth. Registers it for the next [step].
   */
  fun pinna(m: Long, side: Int, lengthUnits: Double, d: Double): Double {
    val key = m * 2 + side
    val i = slot(key)
    if (tag[i] != key) {
      tag[i] = key
      y[i] = 0.0
      yv[i] = 0.0
      val h = FernMath.mix(key, 0x5A7)
      gain[i] = 0.7 + 0.6 * FernMath.unit(h, 1)
      val p = 2 * PI * FernMath.unit(h, 2)
      phaseC[i] = cos(p)
      phaseS[i] = sin(p)
    }
    // Shorter pinnae are stiffer and quicker, as real ones are.
    val hz = (PINNA_HZ * sqrt(PINNA_REF / lengthUnits.coerceAtLeast(1e-4))).coerceIn(PINNA_MIN_HZ, PINNA_MAX_HZ)
    omega[i] = 2 * PI * hz
    for (k in 0 until MODES) weight[i * MODES + k] = CrozierFern.openBasis(k, d)
    seen[i] = frame
    return y[i]
  }

  /** How a pinnule of the pinna on [side] of node [m] follows it: a share of its sway, a little behind. */
  fun pinnuleLag(m: Long, side: Int): Double {
    val key = m * 2 + side
    val i = slot(key)
    if (tag[i] != key) return 0.0
    return PINNULE_FOLLOW * y[i] + PINNULE_LAG * yv[i] / omega[i].coerceAtLeast(1.0)
  }

  private fun slot(key: Long): Int = (key and (SLOTS - 1).toLong()).toInt()

  /** One step of an Ornstein-Uhlenbeck process: noise smoothed over [tau] seconds, unit variance. */
  private fun ou(value: Double, tau: Double, h: Double): Double =
    value - value * h / tau + sqrt(2 * h / tau) * random.nextGaussian()

  internal companion object {
    const val MODES = 4
    /** Ring of pinna slots: two per node, comfortably more than the nodes on screen. */
    const val SLOTS = 1024
    const val FORGET_FRAMES = 30
    const val MAX_SUBSTEP = 0.0125

    /** Rachis modes, outer to inner: frequency (Hz), and bend (radians) in a full, steady wind. */
    val MODE_HZ = doubleArrayOf(0.22, 0.34, 0.5, 0.75)
    val MODE_AMP = doubleArrayOf(0.05, 0.035, 0.025, 0.015)
    const val ZETA = 0.3

    /** A pinna one fifth of the shorter side long sways at [PINNA_HZ]; sway in a full wind, radians. */
    const val PINNA_HZ = 0.7
    const val PINNA_REF = 0.2
    const val PINNA_MIN_HZ = 0.4
    const val PINNA_MAX_HZ = 3.0
    const val PINNA_AMP = 0.09
    const val PINNA_ZETA = 0.25
    /** How much the rachis accelerating under a pinna swings it back (radians per rad/s²). */
    const val RACHIS_DRAG = 1.2

    const val PINNULE_FOLLOW = 0.5
    const val PINNULE_LAG = 0.3

    const val SLOW_GUST_SEC = 3.0
    const val QUICK_GUST_SEC = 0.7
    const val QUICK_SHARE = 0.6
    const val NUDGE = 2.0
  }
}
