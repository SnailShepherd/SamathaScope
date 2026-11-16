package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** How the sea or wind quiets as you settle (the old Noise sound's curve, now the bed's). */
class FeedbackAudioMappingTest {

  @Test
  fun restlessIsFull_settledIsTheChosenDropBelow() {
    assertThat(SoundscapeSynth.bedLevelDb(0f, curve = 1.6f, settledDropDb = 27f)).isWithin(1e-4f).of(0f)
    assertThat(SoundscapeSynth.bedLevelDb(1f, curve = 1.6f, settledDropDb = 27f)).isWithin(1e-4f).of(-27f)
  }

  @Test
  fun curve_decidesWhenTheChangeHappens() {
    val linear = SoundscapeSynth.bedLevelDb(0.5f, curve = 1f, settledDropDb = 20f)
    val early = SoundscapeSynth.bedLevelDb(0.5f, curve = 2f, settledDropDb = 20f)
    val late = SoundscapeSynth.bedLevelDb(0.5f, curve = 0.6f, settledDropDb = 20f)
    assertThat(linear).isWithin(1e-4f).of(-10f)
    assertThat(early).isWithin(1e-4f).of(-15f) // 1 - 0.5^2 = 0.75 of the way down already.
    assertThat(late).isGreaterThan(linear)
  }

  @Test
  fun outOfRangeFeedback_isClamped() {
    assertThat(SoundscapeSynth.bedLevelDb(1.7f, curve = 1f, settledDropDb = 20f)).isWithin(1e-4f).of(-20f)
    assertThat(SoundscapeSynth.bedLevelDb(-0.4f, curve = 1f, settledDropDb = 20f)).isWithin(1e-4f).of(0f)
  }
}
