package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/**
 * The sensitivity curve shapes the feedback value once, before it drives the sound and the scenes,
 * so the two always agree. Level 50 must be the identity (the app's original response), the curve
 * must be monotonic and clamped, and level 90 holds the feedback at zero until the source passes
 * 40%. Decided 7 December 2026.
 */
class SensitivityTest {

  @Test
  fun level50_isTheIdentity() {
    for (x in listOf(0f, 0.1f, 0.25f, 0.5f, 0.77f, 0.9f, 1f)) {
      assertWithMessage("level 50 changed $x").that(applySensitivity(x, 50)).isEqualTo(x)
    }
  }

  @Test
  fun curve_isMonotonicAndClamped_forEveryLevel() {
    SensitivityLevel.entries.forEach { level ->
      var prev = -1f
      var x = 0f
      while (x <= 1f) {
        val y = applySensitivity(x, level.percent)
        assertWithMessage("level ${level.percent} maps $x to $y, below 0").that(y).isAtLeast(0f)
        assertWithMessage("level ${level.percent} maps $x to $y, above 1").that(y).isAtMost(1f)
        assertWithMessage("level ${level.percent} not monotonic at $x").that(y).isAtLeast(prev)
        prev = y
        x += 0.01f
      }
    }
  }

  @Test
  fun level90_holdsUntil40Percent() {
    assertThat(applySensitivity(0.39f, 90)).isEqualTo(0f)
    assertThat(applySensitivity(0.4f, 90)).isEqualTo(0f)
    assertThat(applySensitivity(0.7f, 90)).isWithin(1e-6f).of(0.5f)
    assertThat(applySensitivity(1f, 90)).isEqualTo(1f)
  }

  @Test
  fun level30_answersEarlierThanTheRawValue() {
    assertThat(applySensitivity(0f, 30)).isGreaterThan(0f)
    assertThat(applySensitivity(0.5f, 30)).isGreaterThan(0.5f)
  }

  @Test
  fun level_roundTripsThroughStorage() {
    assertThat(SensitivityLevel.fromStorage(null)).isEqualTo(SensitivityLevel.L50)
    SensitivityLevel.entries.forEach { level ->
      assertThat(SensitivityLevel.fromStorage(level.storageValue)).isEqualTo(level)
    }
    assertThat(SensitivityLevel.fromStorage("120")).isEqualTo(SensitivityLevel.L50)
  }
}
