package com.mordin.samathascope.practice.tower

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FlockTest {

  @Test
  fun flock_fliesAsAV_behindItsLeader() {
    val flock = Flock(seed = 4L)
    repeat(60 * 120) { flock.step(1.0 / 60, 0.5) }
    for (i in 1 until flock.count) {
      assertThat(flock.x[i].isFinite() && flock.y[i].isFinite()).isTrue()
      // Every bird behind the leader, flying right.
      assertThat(flock.x[i]).isLessThan(flock.x[0])
    }
    // The two arms spread to either side of the leader's line.
    val left = (1 until flock.count step 2).map { flock.y[it] - flock.y[0] }
    val right = (2 until flock.count step 2).map { flock.y[it] - flock.y[0] }
    assertThat(left.average()).isLessThan(0.0)
    assertThat(right.average()).isGreaterThan(0.0)
    // Further down an arm, further back.
    assertThat(flock.x[flock.count - 1]).isLessThan(flock.x[1])
  }

  @Test
  fun flock_crossesTheSky_andComesRound() {
    val flock = Flock(seed = 9L)
    var wrapped = false
    var last = Double.NaN
    repeat(60 * 600) {
      flock.step(1.0 / 60, 0.5)
      if (!last.isNaN() && flock.x[0] < last) wrapped = true
      last = flock.x[0]
      assertThat(flock.y[0]).isIn(com.google.common.collect.Range.closed(0.15, 0.4))
    }
    assertThat(wrapped).isTrue()
  }
}
