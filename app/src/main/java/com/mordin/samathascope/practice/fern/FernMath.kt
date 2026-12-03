package com.mordin.samathascope.practice.fern

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Small numeric helpers shared by the fern's model, physics and painter. */
internal object FernMath {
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
