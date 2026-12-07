package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The closing card hedges only where the number is rough (critique of 7 December 2026, finding 7):
 * the settled time is rounded to 10 s, so "about" is honest, and the returns read as words, "once",
 * "about twice", "about three times", before "about 4 times".
 */
class ClosingLinesTest {

  @Test
  fun settledTime_roundsToTheNearestTenSeconds() {
    assertThat(roundedSettledSeconds(0)).isEqualTo(0)
    assertThat(roundedSettledSeconds(4)).isEqualTo(0) // No line: "about 0 seconds" says nothing.
    assertThat(roundedSettledSeconds(5)).isEqualTo(10)
    assertThat(roundedSettledSeconds(42)).isEqualTo(40)
    assertThat(roundedSettledSeconds(45)).isEqualTo(50)
    assertThat(roundedSettledSeconds(65)).isEqualTo(70) // Then "about 1 minute".
    assertThat(roundedSettledSeconds(-3)).isEqualTo(0)
  }

  @Test
  fun returns_areWordsUpToThree_thenTheNumber() {
    assertThat(returnsWords(0)).isNull()
    assertThat(returnsWords(1)).isEqualTo(R.string.summary_returns_once)
    assertThat(returnsWords(2)).isEqualTo(R.string.summary_returns_twice)
    assertThat(returnsWords(3)).isEqualTo(R.string.summary_returns_three)
    assertThat(returnsWords(4)).isNull()
    assertThat(returnsWords(7)).isNull()
  }

  @Test
  fun once_isExact_andTheRestAreAbout() {
    assertThat(StringsXml.shown("summary_returns_once")).isEqualTo("You came back once")
    assertThat(StringsXml.shown("summary_returns_twice")).isEqualTo("You came back about twice")
    assertThat(StringsXml.shown("summary_returns_three")).isEqualTo("You came back about three times")
  }
}
