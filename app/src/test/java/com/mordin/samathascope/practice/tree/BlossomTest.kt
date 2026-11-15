package com.mordin.samathascope.practice.tree

import com.google.common.truth.Truth.assertThat
import com.mordin.samathascope.StateLabel
import com.mordin.samathascope.practice.BlossomSpeed
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.SignalQuality
import org.junit.Test

class BlossomTest {

  private fun input(value: Float, quality: SignalQuality = SignalQuality.CLEAN) =
    NeuroInput(value, 0f, quality, StateLabel.UNCERTAIN, 0f, 0L)

  private fun BlossomMeter.run(seconds: Float, value: Float, quality: SignalQuality = SignalQuality.CLEAN) {
    repeat((seconds * 10).toInt()) { update(0.1f, input(value, quality)) }
  }

  @Test
  fun buildsToFullInGrowSec_whenWellAboveTypical() {
    val meter = BlossomMeter(BlossomSpeed.NORMAL)
    meter.run(BlossomSpeed.NORMAL.growSec / 2, 0.8f)
    assertThat(meter.level).isWithin(0.01f).of(0.5f)
    meter.run(BlossomSpeed.NORMAL.growSec, 0.8f)
    assertThat(meter.level).isEqualTo(1f)
  }

  @Test
  fun fadesHalfAsFast_andHoldsWhileTheSignalIsHeld() {
    val meter = BlossomMeter(BlossomSpeed.FAST)
    meter.run(BlossomSpeed.FAST.growSec, 0.9f)
    meter.run(BlossomSpeed.FAST.growSec / 2, 0.1f)
    assertThat(meter.level).isWithin(0.01f).of(0.75f)
    meter.run(60f, 0.0f, SignalQuality.HELD)
    meter.run(60f, 0.0f, SignalQuality.LOST)
    assertThat(meter.level).isWithin(0.01f).of(0.75f)
  }

  @Test
  fun aTypicalSession_alternatingAboveAndBelow_stillBlossoms() {
    // Equal time above and below typical: the slower fade means returning keeps winning.
    val meter = BlossomMeter(BlossomSpeed.NORMAL)
    repeat(20) {
      meter.run(15f, 0.75f)
      meter.run(15f, 0.25f)
    }
    assertThat(meter.level).isGreaterThan(0.9f)
  }

  @Test
  fun typicalValue_neitherBuildsNorFades() {
    val meter = BlossomMeter()
    meter.run(30f, 0.9f)
    val before = meter.level
    meter.run(120f, 0.5f)
    assertThat(meter.level).isEqualTo(before)
  }

  @Test
  fun densityFollowsLevel() {
    assertThat(TreeScene.blossomDensity(0.0)).isEqualTo(TreeScene.MIN_BLOSSOM)
    assertThat(TreeScene.blossomDensity(1.0)).isEqualTo(TreeScene.MAX_BLOSSOM)
  }
}
