package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The sit's clock counts practice: it starts at the first scored window, so it agrees with the
 * closing line. Before that, the artefact capture counts down its own time.
 */
class PracticeClockTest {

  @Test
  fun practiceTime_isNull_untilTheFirstScoredWindow() {
    assertThat(UiState(sessionRunning = true, sessionElapsedSec = 50).practiceElapsedSec).isNull()
  }

  @Test
  fun practiceTime_countsFromTheFirstScoredWindow() {
    val state = UiState(sessionRunning = true, sessionElapsedSec = 125, practiceStartSec = 65)
    assertThat(state.practiceElapsedSec).isEqualTo(60)
    assertThat(state.copy(sessionElapsedSec = 65).practiceElapsedSec).isEqualTo(0)
  }

  @Test
  fun practiceTime_neverRunsBackwards() {
    assertThat(UiState(sessionElapsedSec = 10, practiceStartSec = 20).practiceElapsedSec).isEqualTo(0)
  }

  @Test
  fun capture_countsDownEveryTaskLeft() {
    val tasks = ArtefactPrompt.entries.size
    val first = ArtefactCalibrationUiState(running = true, remainingSec = ARTEFACT_PROMPT_SECONDS)
    assertThat(first.totalRemainingSec).isEqualTo(tasks * ARTEFACT_PROMPT_SECONDS)

    val third = ArtefactCalibrationUiState(running = true, completedPrompts = 2, remainingSec = 4)
    assertThat(third.totalRemainingSec).isEqualTo((tasks - 3) * ARTEFACT_PROMPT_SECONDS + 4)

    val last = ArtefactCalibrationUiState(running = true, completedPrompts = tasks - 1, remainingSec = 1)
    assertThat(last.totalRemainingSec).isEqualTo(1)
  }

  @Test
  fun capture_notRunning_hasNoTimeLeft() {
    assertThat(ArtefactCalibrationUiState(remainingSec = 5, completedPrompts = 1).totalRemainingSec).isEqualTo(0)
  }
}
