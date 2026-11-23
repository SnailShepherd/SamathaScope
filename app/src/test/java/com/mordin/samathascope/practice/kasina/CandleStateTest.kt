package com.mordin.samathascope.practice.kasina

import com.google.common.truth.Truth.assertThat
import com.mordin.samathascope.StateLabel
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.SignalQuality
import org.junit.Test

class CandleStateTest {
  private val dt = 1f / 30f

  private fun burn(candle: CandleState, sec: Float, input: NeuroInput = NeuroInput.IDLE, steadiness: Float = 0.5f) {
    repeat((sec / dt).toInt()) { candle.burn(dt, input, steadiness, smoke = 0f, desaturation = 0f) }
  }

  @Test
  fun calibrating_glowsAsAnEmber_thenCatchesAsItCompletes() {
    val candle = CandleState()
    candle.calibration = 0.3f
    burn(candle, 10f)
    assertThat(candle.flame).isEqualTo(0f)
    assertThat(candle.ember).isGreaterThan(0.5f)
    candle.calibration = 1f
    burn(candle, 3f)
    assertThat(candle.flame).isEqualTo(1f)
    assertThat(candle.ember).isLessThan(0.01f)
  }

  @Test
  fun withoutCalibration_itLightsInAFewSeconds() {
    val candle = CandleState()
    burn(candle, 1f)
    assertThat(candle.flame).isIn(com.google.common.collect.Range.open(0.2f, 0.6f))
    burn(candle, 2f)
    assertThat(candle.flame).isEqualTo(1f)
  }

  @Test
  fun aReturn_swellsTheLight_thenItSettles() {
    val candle = CandleState()
    burn(candle, 3f)
    fun window(state: StateLabel, at: Long) = NeuroInput(0.6f, 0f, SignalQuality.CLEAN, state, 0f, at)
    candle.burn(dt, window(StateLabel.MIND_WANDERING, 1_000L), 0.6f, 0f, 0f)
    candle.burn(dt, window(StateLabel.SETTLED, 2_000L), 0.6f, 0f, 0f)
    burn(candle, 1.5f, window(StateLabel.SETTLED, 2_000L), 0.6f)
    assertThat(candle.swell).isGreaterThan(0.9f)
    burn(candle, 15f, window(StateLabel.SETTLED, 2_000L), 0.6f)
    assertThat(candle.swell).isLessThan(0.05f)
  }

  @Test
  fun sustainedCalm_gathersAHaloSlowly_andLosesItQuickly() {
    val candle = CandleState()
    val calm = NeuroInput(0.95f, 0f, SignalQuality.CLEAN, StateLabel.SETTLED, 0f, 1L)
    burn(candle, 3f, calm, 0.95f)
    assertThat(candle.halo).isLessThan(0.3f)
    burn(candle, 45f, calm, 0.95f)
    assertThat(candle.halo).isGreaterThan(0.9f)
    burn(candle, 6f, calm, 0.3f)
    assertThat(candle.halo).isLessThan(0.15f)
  }

  @Test
  fun snuffing_killsTheFlame_curlsSmoke_andEnds() {
    val candle = CandleState()
    burn(candle, 4f)
    candle.snuff()
    assertThat(candle.snuffing).isTrue()
    repeat(15) { candle.settle(dt) }
    assertThat(candle.flame).isLessThan(0.01f)
    repeat(30) { candle.settle(dt) }
    assertThat(candle.wisp).isGreaterThan(0.5f)
    repeat((CandleState.SNUFF_SEC / dt).toInt()) { candle.settle(dt) }
    assertThat(candle.snuffing).isFalse()
    assertThat(candle.wisp).isLessThan(0.01f)
  }

  @Test
  fun anUnlitCandle_isNotSnuffed() {
    val candle = CandleState()
    candle.snuff()
    assertThat(candle.snuffing).isFalse()
  }
}
