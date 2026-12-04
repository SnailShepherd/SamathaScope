package com.mordin.samathascope.practice.fern

import com.google.common.truth.Truth.assertThat
import com.mordin.samathascope.StateLabel
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.SignalQuality
import org.junit.Test

class ReturnTest {

  private fun window(state: StateLabel, atMs: Long) = NeuroInput(0.6f, 0f, SignalQuality.CLEAN, state, 0f, atMs)

  @Test
  fun aSettledWindowAfterDrifting_isAReturn_onceOnly() {
    val watch = ReturnWatch()
    assertThat(watch.update(window(StateLabel.SETTLED, 1_000))).isFalse() // Never drifted yet.
    assertThat(watch.update(window(StateLabel.MIND_WANDERING, 2_000))).isFalse()
    assertThat(watch.update(window(StateLabel.SETTLED, 3_000))).isTrue()
    // The same window seen again by later simulation steps is not a second return.
    assertThat(watch.update(window(StateLabel.SETTLED, 3_000))).isFalse()
    assertThat(watch.update(window(StateLabel.SETTLED, 4_000))).isFalse()
    assertThat(watch.update(window(StateLabel.SINKING, 5_000))).isFalse()
    assertThat(watch.update(window(StateLabel.UNCERTAIN, 6_000))).isFalse()
    assertThat(watch.update(window(StateLabel.SETTLED, 7_000))).isTrue()
  }

  @Test
  fun aSettledWindowAfterBeingOffTheObject_isAReturn() {
    val watch = ReturnWatch()
    assertThat(watch.update(window(StateLabel.OFF_OBJECT, 1_000))).isFalse()
    assertThat(watch.update(window(StateLabel.SETTLED, 2_000))).isTrue()
    // Wandering also ends in a return, and off-object windows keep the drift alive.
    assertThat(watch.update(window(StateLabel.MIND_WANDERING, 3_000))).isFalse()
    assertThat(watch.update(window(StateLabel.OFF_OBJECT, 4_000))).isFalse()
    assertThat(watch.update(window(StateLabel.SETTLED, 5_000))).isTrue()
  }

  @Test
  fun idleInput_neverCounts() {
    val watch = ReturnWatch()
    repeat(10) { assertThat(watch.update(NeuroInput.IDLE)).isFalse() }
  }

  @Test
  fun returnGlow_risesQuickly_peaksAtOne_andFadesAway() {
    assertThat(FernScene.returnGlow(0.0)).isEqualTo(0f)
    val samples = (0..200).map { FernScene.returnGlow(it * 0.05) }
    assertThat(samples.max()).isWithin(0.01f).of(1f)
    assertThat(samples.indexOf(samples.max()) * 0.05).isLessThan(1.2)
    assertThat(FernScene.returnGlow(10.0)).isLessThan(0.1f)
    assertThat(FernScene.returnGlow(Double.MAX_VALUE)).isEqualTo(0f)
  }
}
