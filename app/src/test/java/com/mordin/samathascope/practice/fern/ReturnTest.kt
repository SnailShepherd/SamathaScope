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
  fun settledNow_followsTheLatestScoredWindow() {
    val watch = ReturnWatch()
    assertThat(watch.settledNow).isFalse()
    watch.update(window(StateLabel.MIND_WANDERING, 1_000))
    assertThat(watch.settledNow).isFalse()
    watch.update(window(StateLabel.SETTLED, 2_000))
    assertThat(watch.settledNow).isTrue()
    // Steps between windows keep the last window's verdict; IDLE (no session) never counts.
    watch.update(window(StateLabel.SETTLED, 2_000))
    assertThat(watch.settledNow).isTrue()
    watch.update(window(StateLabel.UNCERTAIN, 3_000))
    assertThat(watch.settledNow).isFalse()
  }

  @Test
  fun settleGlow_risesQuickly_holdsWhileSettleLasts_andFadesWhenItBreaks() {
    val glow = SettleGlow()
    // No settle yet: dark.
    repeat(60) { glow.update(0.05f, settledNow = false) }
    assertThat(glow.level).isEqualTo(0f)
    // Settle arrives: nearly full within a second.
    repeat(20) { glow.update(0.05f, settledNow = true) }
    assertThat(glow.level).isGreaterThan(0.9f)
    // Sustained settle: it holds at full, however long the settle lasts.
    repeat(20 * 120) { glow.update(0.05f, settledNow = true) }
    assertThat(glow.level).isWithin(0.01f).of(1f)
    // Settle breaks: the light lingers through the hold, then fades away, not at a jump.
    repeat(20 * 3) { glow.update(0.05f, settledNow = false) }
    assertThat(glow.level).isWithin(0.01f).of(1f)
    repeat(20 * 7) { glow.update(0.05f, settledNow = false) }
    assertThat(glow.level).isLessThan(0.2f)
    repeat(20 * 6) { glow.update(0.05f, settledNow = false) }
    assertThat(glow.level).isLessThan(0.05f)
    // A flicker of unsettled windows inside a settle doesn't pulse it: the light rides out
    // anything shorter than the hold, and the next settled window changes nothing.
    repeat(60) { glow.update(0.05f, settledNow = true) }
    val held = glow.level
    repeat(10) { glow.update(0.05f, settledNow = false) }
    assertThat(glow.level).isWithin(0.01f).of(held)
    repeat(20) { glow.update(0.05f, settledNow = true) }
    assertThat(glow.level).isWithin(0.01f).of(1f)
  }
}
