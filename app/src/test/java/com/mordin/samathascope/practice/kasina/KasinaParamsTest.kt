package com.mordin.samathascope.practice.kasina

import com.google.common.truth.Truth.assertThat
import com.mordin.samathascope.StateLabel
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.SignalQuality
import org.junit.Test

class KasinaParamsTest {

  private fun input(value: Float, trend: Float = 0f, sinking: Float = 0f, state: StateLabel = StateLabel.SETTLED) =
    NeuroInput(value, trend, SignalQuality.CLEAN, state, sinking, 0L)

  @Test
  fun calmerSignal_burnsSteadierAndBrighter() {
    val restless = KasinaParams.from(input(0.1f))
    val calm = KasinaParams.from(input(0.9f))
    assertThat(calm.steadiness).isGreaterThan(restless.steadiness)
    assertThat(calm.brightness).isGreaterThan(restless.brightness)
  }

  @Test
  fun risingTrend_brightens() {
    assertThat(KasinaParams.from(input(0.5f, trend = 0.5f)).brightness)
      .isGreaterThan(KasinaParams.from(input(0.5f, trend = -0.5f)).brightness)
  }

  @Test
  fun onlyClearSinking_desaturates() {
    // Live testing: 40-60% is common while awake with eyes open; it must not grey the flame.
    assertThat(KasinaParams.from(input(0.5f, sinking = 0.5f)).desaturation).isEqualTo(0f)
    assertThat(KasinaParams.from(input(0.5f, sinking = 0.5f, state = StateLabel.SINKING)).desaturation).isEqualTo(0f)
    assertThat(KasinaParams.from(input(0.5f, sinking = 0.7f)).desaturation).isWithin(1e-4f).of(0.5f)
    assertThat(KasinaParams.from(input(0.5f, sinking = 0.9f)).desaturation).isEqualTo(1f)
  }

  @Test
  fun lostSignal_restsTheFlame() {
    assertThat(KasinaParams.from(NeuroInput.IDLE)).isEqualTo(KasinaParams.RESTING)
  }

  @Test
  fun everyParameter_staysInUnitRange() {
    for (v in listOf(-1f, 0f, 0.5f, 1f, 2f)) for (t in listOf(-1f, 1f)) for (d in listOf(0f, 1f)) {
      val p = KasinaParams.from(input(v, t, d))
      listOf(p.steadiness, p.brightness, p.desaturation).forEach { assertThat(it).isIn(com.google.common.collect.Range.closed(0f, 1f)) }
    }
  }

  @Test
  fun restingFlame_isSmallerThanAnyLiveFlame_soLostReadsAsItsOwnState() {
    val lost = KasinaParams.from(NeuroInput.IDLE)
    assertThat(lost.brightness).isEqualTo(0.25f)
    // Even a weak held flame burns brighter than the lost one: LOST is unmistakable.
    assertThat(lost.brightness).isLessThan(KasinaParams.from(input(0.1f)).brightness)
  }
}
