package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SessionStatsTest {
  @Test
  fun countsSettledTime_andReturnsFromWanderingOrSinking() {
    val stats = SessionStats()
    var t = 0L
    fun window(state: StateLabel) {
      stats.add(0.5f, atMs = t, state = state)
      t += 1_000L
    }
    repeat(3) { window(StateLabel.SETTLED) }        // Settled from the start: no return yet.
    repeat(2) { window(StateLabel.MIND_WANDERING) }
    window(StateLabel.SETTLED)                       // Came back once.
    window(StateLabel.SINKING)
    window(StateLabel.UNCERTAIN)
    repeat(2) { window(StateLabel.SETTLED) }         // And again.
    assertThat(stats.returns).isEqualTo(2)
    // Settled windows after the first each add the second since the previous window.
    assertThat(stats.secondsSettled).isEqualTo(5)
    stats.reset()
    assertThat(stats.returns).isEqualTo(0)
    assertThat(stats.secondsSettled).isEqualTo(0)
  }
}
