package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SignalLevelTest {
  private val live = UiState(connected = true, eegStreamStatus = EegStreamStatus.LIVE, eegStreamReady = true)
  private val scoring = live.copy(sessionRunning = true, qualityConfidence = 0.85f)

  @Test
  fun noHeadsetOrNoLiveStream_isNone() {
    assertThat(signalLevel(UiState())).isEqualTo(SignalLevel.NONE)
    // A stale "ready" flag must not keep the dot coloured once the headset is gone.
    assertThat(signalLevel(UiState(connected = false, eegStreamReady = true, eegStreamStatus = EegStreamStatus.LIVE))).isEqualTo(SignalLevel.NONE)
    assertThat(signalLevel(live.copy(eegStreamStatus = EegStreamStatus.STALLED))).isEqualTo(SignalLevel.NONE)
  }

  @Test
  fun duringASession_followsTheLastTenSeconds() {
    assertThat(signalLevel(scoring)).isEqualTo(SignalLevel.HIGH)
    assertThat(signalLevel(scoring.copy(recentContaminatedShare = 0.1f))).isEqualTo(SignalLevel.HIGH) // One blinky window.
    assertThat(signalLevel(scoring.copy(recentContaminatedShare = 0.3f))).isEqualTo(SignalLevel.MEDIUM)
    assertThat(signalLevel(scoring.copy(qualityConfidence = 0.6f))).isEqualTo(SignalLevel.MEDIUM)
    assertThat(signalLevel(scoring.copy(qualityConfidence = 0.3f))).isEqualTo(SignalLevel.LOW)
    // Half the last ten seconds contaminated is its own word on the one scale, not just "poor".
    assertThat(signalLevel(scoring.copy(recentContaminatedShare = 0.6f))).isEqualTo(SignalLevel.CONTAMINATED)
    assertThat(signalLevel(scoring.copy(recentContaminatedShare = 0.6f, qualityConfidence = 0.3f))).isEqualTo(SignalLevel.CONTAMINATED)
  }

  @Test
  fun dotFill_tellsTheLevelsApartWithoutColour() {
    val fills = listOf(SignalLevel.HIGH, SignalLevel.MEDIUM, SignalLevel.LOW, SignalLevel.NONE).map(::signalDotFill)
    assertThat(fills).containsExactly(1f, 0.5f, 0.25f, 0f).inOrder()
    // Contaminated looks like poor: the words tell them apart.
    assertThat(signalDotFill(SignalLevel.CONTAMINATED)).isEqualTo(signalDotFill(SignalLevel.LOW))
  }
}
