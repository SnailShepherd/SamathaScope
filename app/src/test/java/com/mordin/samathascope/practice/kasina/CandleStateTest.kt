package com.mordin.samathascope.practice.kasina

import com.google.common.truth.Truth.assertThat
import com.mordin.samathascope.StateLabel
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.SignalQuality
import org.junit.Test

class CandleStateTest {
  private val dt = 1f / 30f

  private fun burn(
    candle: CandleState,
    sec: Float,
    input: NeuroInput = NeuroInput.IDLE,
    steadiness: Float = 0.5f,
    smoke: Float = 0f,
  ) {
    repeat((sec / dt).toInt()) { candle.burn(dt, input, steadiness, smoke, desaturation = 0f) }
  }

  @Test
  fun calibrating_glowsAsAnEmber_thenCatchesAsItCompletes() {
    val candle = CandleState()
    candle.calibration = 0.3f
    burn(candle, 10f)
    assertThat(candle.flame).isEqualTo(0f)
    assertThat(candle.ember).isGreaterThan(0.5f)
    candle.calibration = 1f
    burn(candle, 10f)
    assertThat(candle.flame).isEqualTo(1f)
    assertThat(candle.ember).isLessThan(0.01f)
  }

  @Test
  fun withoutCalibration_itCatchesAtOnce_small_thenGrows() {
    val candle = CandleState()
    burn(candle, 0.5f)
    assertThat(candle.flame).isGreaterThan(0.25f)
    assertThat(candle.unsettled).isGreaterThan(0.5f)
    burn(candle, 1f)
    assertThat(candle.flame).isLessThan(0.95f)
    burn(candle, 8f)
    assertThat(candle.flame).isEqualTo(1f)
    assertThat(candle.unsettled).isLessThan(0.01f)
  }

  @Test
  fun asCalibrationEnds_theFlameGrowsSmoothly_notInSteps() {
    // Calibration's progress arrives once a second, as the screen shows it.
    val candle = CandleState()
    var t = 0f
    val steps = ArrayList<Float>()
    var last = 0f
    while (t < 70f) {
      candle.calibration = (kotlin.math.floor(t) / 60f).coerceAtMost(1f)
      candle.burn(dt, NeuroInput.IDLE, 0.5f, 0f, 0f)
      t += dt
      // After the catch and its flare: from then on it only grows, without stalls or jumps.
      if (t > 45f && t < 58f) steps += candle.flame - last
      last = candle.flame
    }
    assertThat(steps.min()).isGreaterThan(0f)
    assertThat(steps.max()).isLessThan(steps.average().toFloat() * 3f)
    assertThat(candle.flame).isEqualTo(1f)
  }

  @Test
  fun theFlame_catchesIntoASmallFlame_inAFractionOfASecond() {
    val candle = CandleState()
    candle.calibration = 0.69f
    burn(candle, 5f)
    assertThat(candle.flame).isEqualTo(0f)
    candle.calibration = 0.7f
    burn(candle, 0.6f)
    assertThat(candle.flame).isIn(com.google.common.collect.Range.open(0.25f, 0.5f))
  }

  @Test
  fun afterSnuffing_theNextSessionCatchesAfresh() {
    val candle = CandleState()
    burn(candle, 10f)
    candle.snuff()
    repeat((CandleState.SNUFF_SEC / dt).toInt() + 2) { candle.settle(dt) }
    candle.calibration = 0f
    burn(candle, 2f)
    assertThat(candle.flame).isEqualTo(0f)
    candle.calibration = 0.75f
    burn(candle, 0.3f)
    assertThat(candle.unsettled).isGreaterThan(0.8f)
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

  @Test
  fun smoke_dimsTheHaloHarderThanLinearly() {
    val candle = CandleState()
    val calm = NeuroInput(0.95f, 0f, SignalQuality.CLEAN, StateLabel.SETTLED, 0f, 1L)
    burn(candle, 3f, calm, 0.95f, smoke = 0f)
    // Half smoke must leave the halo well under half of the calm halo would allow (the veil is
    // squared, not linear): a guttering flame reads clearly as contaminated.
    burn(candle, 12f, calm, 0.95f, smoke = 0.5f)
    assertThat(candle.halo).isLessThan(0.25f)
    burn(candle, 20f, calm, 0.95f, smoke = 1f)
    assertThat(candle.halo).isLessThan(0.05f)
  }
}
