package com.mordin.samathascope.practice

import com.google.common.truth.Truth.assertThat
import com.mordin.samathascope.StateLabel
import com.mordin.samathascope.practiceEventCsvRow
import org.junit.Test

class NeuroSignalAdapterTest {

  private fun NeuroSignalAdapter.feed(raw: Float, atMs: Long, contaminated: Boolean = false) =
    update(rawMetric = raw, contaminated = contaminated, state = StateLabel.SETTLED, sinking = 0f, atMs = atMs)

  @Test
  fun afterWarmup_typicalValueMapsNearMiddleEvenWhenRawIsLow() {
    // Meditation Proxy sits near 0.2 at baseline; scenes should still see "typical" as ~0.5.
    val adapter = NeuroSignalAdapter()
    for (i in 0 until 120) adapter.feed(0.15f + (i % 11) * 0.01f, i * 1000L)
    val out = adapter.feed(0.20f, 120_000L) // The median of the values seen.
    assertThat(out.value).isWithin(0.1f).of(0.5f)
  }

  @Test
  fun bestRecentWindow_mapsNearTop() {
    val adapter = NeuroSignalAdapter()
    for (i in 0 until 100) adapter.feed(0.1f + (i % 10) * 0.01f, i * 1000L)
    val out = adapter.feed(0.35f, 100_000L)
    assertThat(out.value).isGreaterThan(0.95f)
    assertThat(out.quality).isEqualTo(SignalQuality.CLEAN)
  }

  @Test
  fun firstWindow_usesRawValue() {
    val out = NeuroSignalAdapter().feed(0.8f, 0L)
    assertThat(out.value).isWithin(0.05f).of(0.8f)
  }

  @Test
  fun contaminatedWindow_holdsLastCleanValue_thenBecomesLost() {
    val adapter = NeuroSignalAdapter(lostAfterMs = 10_000L)
    val clean = adapter.feed(0.6f, 0L)

    val held = adapter.feed(0.0f, 1_000L, contaminated = true)
    assertThat(held.quality).isEqualTo(SignalQuality.HELD)
    assertThat(held.value).isEqualTo(clean.value)

    assertThat(adapter.feed(0.0f, 10_500L, contaminated = true).quality).isEqualTo(SignalQuality.HELD)
    assertThat(adapter.feed(0.0f, 11_000L, contaminated = true).quality).isEqualTo(SignalQuality.LOST)

    assertThat(adapter.feed(0.6f, 12_000L).quality).isEqualTo(SignalQuality.CLEAN)
  }

  @Test
  fun contaminationBeforeAnyCleanWindow_isLost() {
    assertThat(NeuroSignalAdapter().feed(0.5f, 0L, contaminated = true).quality).isEqualTo(SignalQuality.LOST)
  }

  @Test
  fun smallChanges_areIgnoredByHysteresis() {
    val adapter = NeuroSignalAdapter(warmupWindows = 1_000, hysteresis = 0.03f)
    val first = adapter.feed(0.50f, 0L)
    val nudged = adapter.feed(0.52f, 1_000L)
    assertThat(nudged.value).isEqualTo(first.value)
    val moved = adapter.feed(0.60f, 2_000L)
    assertThat(moved.value).isGreaterThan(first.value)
  }

  @Test
  fun risingSignal_hasPositiveTrend_fallingHasNegative() {
    val rising = NeuroSignalAdapter(warmupWindows = 1_000, hysteresis = 0f)
    var up = rising.feed(0.1f, 0L)
    for (i in 1..10) up = rising.feed(0.1f + i * 0.05f, i * 1000L)
    assertThat(up.trend).isGreaterThan(0.2f)

    val falling = NeuroSignalAdapter(warmupWindows = 1_000, hysteresis = 0f)
    var down = falling.feed(0.9f, 0L)
    for (i in 1..10) down = falling.feed(0.9f - i * 0.05f, i * 1000L)
    assertThat(down.trend).isLessThan(-0.2f)
  }

  @Test
  fun reset_forgetsHistory() {
    val adapter = NeuroSignalAdapter()
    repeat(50) { adapter.feed(0.1f, it * 1000L) }
    adapter.reset()
    assertThat(adapter.feed(0.9f, 0L).value).isWithin(0.05f).of(0.9f)
  }
}

class NeuroInterpolatorTest {

  @Test
  fun rampsLinearlyToNewValueOverOneSecond() {
    val interpolator = NeuroInterpolator(rampMs = 1_000L)
    interpolator.submit(NeuroInput.IDLE.copy(value = 0f), 0L)
    interpolator.submit(NeuroInput.IDLE.copy(value = 1f, quality = SignalQuality.CLEAN), 2_000L)

    assertThat(interpolator.current(2_000L).value).isWithin(1e-4f).of(0f)
    assertThat(interpolator.current(2_500L).value).isWithin(1e-4f).of(0.5f)
    assertThat(interpolator.current(3_000L).value).isWithin(1e-4f).of(1f)
    assertThat(interpolator.current(2_500L).quality).isEqualTo(SignalQuality.CLEAN)
  }

  @Test
  fun midRampSubmission_continuesFromCurrentPosition() {
    val interpolator = NeuroInterpolator(rampMs = 1_000L)
    interpolator.submit(NeuroInput.IDLE.copy(value = 0f), 0L)
    interpolator.submit(NeuroInput.IDLE.copy(value = 1f), 1_000L)
    interpolator.submit(NeuroInput.IDLE.copy(value = 0f), 1_500L)
    assertThat(interpolator.current(1_500L).value).isWithin(1e-4f).of(0.5f)
  }
}

class FixedStepClockTest {

  @Test
  fun accumulatesPartialFramesIntoWholeSteps() {
    val clock = FixedStepClock(stepSec = 0.01f)
    assertThat(clock.advance(0.004f)).isEqualTo(0)
    assertThat(clock.alpha).isWithin(1e-3f).of(0.4f)
    assertThat(clock.advance(0.007f)).isEqualTo(1)
    assertThat(clock.alpha).isWithin(1e-3f).of(0.1f)
  }

  @Test
  fun longHitch_isCappedAtMaxSteps() {
    val clock = FixedStepClock(stepSec = 0.01f, maxSteps = 8)
    assertThat(clock.advance(5f)).isEqualTo(8)
    assertThat(clock.advance(0f)).isAtMost(1)
  }
}

class PracticeEventCsvTest {

  @Test
  fun row_isLocaleIndependent() {
    assertThat(practiceEventCsvRow(1234L, "tower", "stone_dropped", 0.5f)).isEqualTo("1234,tower,stone_dropped,0.5000")
  }
}
