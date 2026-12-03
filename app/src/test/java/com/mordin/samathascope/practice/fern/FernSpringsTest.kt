package com.mordin.samathascope.practice.fern

import com.google.common.truth.Truth.assertThat
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Test

class FernSpringsTest {

  private val dt = 1.0 / 60

  private fun rms(wind: Double, seconds: Int): Double {
    val s = FernSprings(11L)
    var sum = 0.0
    var n = 0
    repeat(seconds * 60) {
      s.step(dt, wind)
      sum += s.mode(0) * s.mode(0)
      n++
    }
    return sqrt(sum / n)
  }

  @Test
  fun withoutWind_aNodSettles() {
    val s = FernSprings(1L)
    s.nudge()
    var peak = 0.0
    repeat(60) {
      s.step(dt, 0.0)
      peak = maxOf(peak, abs(s.mode(2)))
    }
    assertThat(peak).isGreaterThan(1e-3)
    repeat(60 * 60) { s.step(dt, 0.0) }
    for (k in 0 until FernSprings.MODES) assertThat(abs(s.mode(k))).isLessThan(1e-4)
  }

  @Test
  fun restlessness_blowsHarder() {
    assertThat(rms(1.0, 120)).isGreaterThan(rms(0.1, 120) * 5)
  }

  @Test
  fun aPinna_swaysInTheWind_andStaysBounded() {
    val s = FernSprings(2L)
    var peakMode = 0.0
    var peakPinna = 0.0
    repeat(10 * 60 * 60) {
      s.step(dt, 1.0)
      // Drawn every third step, as at 20 fps.
      if (it % 3 == 0) peakPinna = maxOf(peakPinna, abs(s.pinna(40L, 0, 0.15, 10.0)))
      for (k in 0 until FernSprings.MODES) peakMode = maxOf(peakMode, abs(s.mode(k)))
    }
    assertThat(peakPinna).isGreaterThan(0.02)
    assertThat(peakPinna).isLessThan(0.6)
    assertThat(peakMode).isLessThan(0.3)
  }

  @Test
  fun aNewPinna_startsAtRest() {
    val s = FernSprings(3L)
    repeat(600) { s.step(dt, 1.0) }
    assertThat(s.pinna(1234L, 1, 0.1, 20.0)).isEqualTo(0.0)
    assertThat(s.pinnuleLag(1234L, 1)).isEqualTo(0.0)
  }
}
