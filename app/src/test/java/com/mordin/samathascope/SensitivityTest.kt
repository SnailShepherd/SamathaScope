package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/**
 * The threshold curve shapes the feedback value once, before it drives the sound and the scenes,
 * so the two always agree. It is a power curve, not a cutoff: 0% is the identity, the curve is
 * monotonic and clamped, higher thresholds dampen mid readings, and no reading above 0 is ever
 * silenced. Decided 8 December 2026 (slider replacing the 30/50/70/90 chips).
 */
class SensitivityTest {

  private val thresholds = SensitivityLevel.entries.map { it.threshold }

  @Test
  fun threshold0_isTheIdentity() {
    for (x in listOf(0f, 0.1f, 0.25f, 0.5f, 0.77f, 0.9f, 1f)) {
      assertWithMessage("0% changed $x").that(applySensitivity(x, 0)).isEqualTo(x)
    }
  }

  @Test
  fun curve_isMonotonicAndClamped_forEveryThreshold() {
    thresholds.forEach { t ->
      var prev = -1f
      var x = 0f
      while (x <= 1f) {
        val y = applySensitivity(x, t)
        assertWithMessage("threshold $t maps $x to $y, below 0").that(y).isAtLeast(0f)
        assertWithMessage("threshold $t maps $x to $y, above 1").that(y).isAtMost(1f)
        assertWithMessage("threshold $t not monotonic at $x").that(y).isAtLeast(prev)
        prev = y
        x += 0.01f
      }
    }
  }

  @Test
  fun noReadingAboveZero_isEverSilenced() {
    thresholds.forEach { t ->
      assertWithMessage("threshold $t silenced 0.01").that(applySensitivity(0.01f, t)).isGreaterThan(0f)
    }
  }

  @Test
  fun higherThreshold_dampensMidReadings_butStillFullAtOne() {
    assertThat(applySensitivity(0.5f, 80)).isLessThan(applySensitivity(0.5f, 40))
    assertThat(applySensitivity(0.5f, 40)).isLessThan(applySensitivity(0.5f, 0))
    assertThat(applySensitivity(0.5f, 0)).isEqualTo(0.5f)
    thresholds.forEach { t -> assertWithMessage("threshold $t at 1.0").that(applySensitivity(1f, t)).isEqualTo(1f) }
  }

  @Test
  fun fromThreshold_snapsToTheNearestStop() {
    assertThat(SensitivityLevel.fromThreshold(0)).isEqualTo(SensitivityLevel.T0)
    assertThat(SensitivityLevel.fromThreshold(9)).isEqualTo(SensitivityLevel.T0)
    assertThat(SensitivityLevel.fromThreshold(31)).isEqualTo(SensitivityLevel.T40)
    assertThat(SensitivityLevel.fromThreshold(80)).isEqualTo(SensitivityLevel.T80)
  }

  @Test
  fun fromStorage_migratesTheOldChipLevels() {
    // Before the slider the chips were 30/50/70/90 with 90 meaning a 40% cutoff.
    assertThat(SensitivityLevel.fromStorage("50")).isEqualTo(SensitivityLevel.T0)
    assertThat(SensitivityLevel.fromStorage("30")).isEqualTo(SensitivityLevel.T0)
    assertThat(SensitivityLevel.fromStorage("70")).isEqualTo(SensitivityLevel.T20)
    assertThat(SensitivityLevel.fromStorage("90")).isEqualTo(SensitivityLevel.T40)
    assertThat(SensitivityLevel.fromStorage("60")).isEqualTo(SensitivityLevel.T60)
    assertThat(SensitivityLevel.fromStorage(null)).isEqualTo(SensitivityLevel.T0)
    assertThat(SensitivityLevel.fromStorage("nonsense")).isEqualTo(SensitivityLevel.T0)
  }
}
