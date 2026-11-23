package com.mordin.samathascope.practice.tower

import com.google.common.truth.Truth.assertThat
import kotlin.math.hypot
import org.junit.Test

class FlockTest {

  @Test
  fun flock_staysTogether_inTheSky_andCrossesIt() {
    val flock = Flock(seed = 4L)
    val aspect = 0.5
    val dt = 1.0 / 60
    var travelled = 0.0
    var last = Double.NaN
    repeat((600 / dt).toInt()) { k ->
      flock.step(dt, aspect)
      val (cx, cy) = flock.centre()
      if (!last.isNaN() && cx > last - 0.1) travelled += cx - last // Ignore the jump when it comes round.
      last = cx
      if (k % 600 == 0) {
        for (i in 0 until flock.count) {
          assertThat(flock.x[i].isFinite() && flock.y[i].isFinite()).isTrue()
          // A flock, not a scatter: every bird near the centre.
          assertThat(hypot(flock.x[i] - cx, flock.y[i] - cy)).isLessThan(0.15)
        }
        // High in the sky, above the ridges.
        assertThat(cy).isIn(com.google.common.collect.Range.closed(0.15, 0.4))
      }
    }
    // It keeps moving across the sky, at about the lead's pace.
    assertThat(travelled).isGreaterThan(600 * Flock.LEAD_SPEED * 0.7)
  }

  @Test
  fun birds_neverStallOrRace() {
    val flock = Flock(seed = 9L)
    var px = DoubleArray(flock.count)
    var py = DoubleArray(flock.count)
    val dt = 1.0 / 60
    repeat(3_000) { k ->
      flock.step(dt, 0.6)
      if (k > 0) for (i in 0 until flock.count) {
        val v = hypot(flock.x[i] - px[i], flock.y[i] - py[i]) / dt
        if (v < 0.5) assertThat(v).isIn(com.google.common.collect.Range.closed(Flock.MIN_SPEED * 0.99, Flock.MAX_SPEED * 1.01))
      }
      px = flock.x.copyOf()
      py = flock.y.copyOf()
    }
  }
}
