package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class EyesChoiceTest {

  @Test
  fun of_readsTheStoredFlagAndState() {
    // Auto wins whatever fixed state is remembered beside it.
    assertThat(EyesChoice.of(auto = true, mode = SessionMode.EYES_CLOSED)).isEqualTo(EyesChoice.AUTO)
    assertThat(EyesChoice.of(auto = true, mode = SessionMode.EYES_OPEN)).isEqualTo(EyesChoice.AUTO)
    assertThat(EyesChoice.of(auto = false, mode = SessionMode.EYES_OPEN)).isEqualTo(EyesChoice.OPEN)
    assertThat(EyesChoice.of(auto = false, mode = SessionMode.EYES_CLOSED)).isEqualTo(EyesChoice.CLOSED)
  }

  @Test
  fun of_roundTripsThroughTheStoredForm() {
    EyesChoice.entries.forEach { choice ->
      val stored = EyesChoice.of(auto = choice == EyesChoice.AUTO, mode = choice.fixedMode ?: SessionMode.EYES_CLOSED)
      assertThat(stored).isEqualTo(choice)
    }
  }

  @Test
  fun startingState_closedStartsClosed() {
    // The bug in the critique: Closed was shown but the sit started open.
    assertThat(EyesChoice.CLOSED.startingState(appVisible = true)).isEqualTo(SessionMode.EYES_CLOSED)
  }

  @Test
  fun startingState_followsTheChoice() {
    assertThat(EyesChoice.OPEN.startingState(appVisible = false)).isEqualTo(SessionMode.EYES_OPEN)
    assertThat(EyesChoice.AUTO.startingState(appVisible = true)).isEqualTo(SessionMode.EYES_OPEN)
    assertThat(EyesChoice.AUTO.startingState(appVisible = false)).isEqualTo(SessionMode.EYES_CLOSED)
  }
}
