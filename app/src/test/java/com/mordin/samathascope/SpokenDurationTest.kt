package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SpokenDurationTest {

  @Test
  fun underAMinute_isSeconds() {
    assertThat(spokenDuration(0)).isEqualTo(SpokenDuration(0, 0, 0))
    assertThat(spokenDuration(59)).isEqualTo(SpokenDuration(0, 0, 59))
  }

  @Test
  fun minutes_roundToTheNearest() {
    assertThat(spokenDuration(60)).isEqualTo(SpokenDuration(0, 1, 0))
    assertThat(spokenDuration(89)).isEqualTo(SpokenDuration(0, 1, 0))
    assertThat(spokenDuration(90)).isEqualTo(SpokenDuration(0, 2, 0))
    // Was "1 minute" when minutes were cut down.
    assertThat(spokenDuration(119)).isEqualTo(SpokenDuration(0, 2, 0))
  }

  @Test
  fun anHourOrMore_splitsIntoHoursAndMinutes() {
    assertThat(spokenDuration(59 * 60 + 40)).isEqualTo(SpokenDuration(1, 0, 0))
    assertThat(spokenDuration(85 * 60)).isEqualTo(SpokenDuration(1, 25, 0))
    assertThat(spokenDuration(2 * 3600)).isEqualTo(SpokenDuration(2, 0, 0))
  }

  @Test
  fun negative_isZeroSeconds() {
    assertThat(spokenDuration(-5)).isEqualTo(SpokenDuration(0, 0, 0))
  }
}
