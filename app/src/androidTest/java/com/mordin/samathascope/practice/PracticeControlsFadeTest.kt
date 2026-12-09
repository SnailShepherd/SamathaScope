package com.mordin.samathascope.practice

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import com.mordin.samathascope.PracticeSceneKind
import com.mordin.samathascope.SessionMode
import com.mordin.samathascope.UiState
import com.mordin.samathascope.ui.theme.SamathaScopeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The controls over a running scene fade after five seconds without a touch. Arriving on a scene
 * mid-sit must find them there, and the first fade ever says once how to bring them back. While a
 * stop can be undone, the band's "Sit ending" speaks alone: no pill and no Reset scene above it.
 *
 * The clock is driven by hand: an animating scene is never idle, so the test advances time itself.
 */
class PracticeControlsFadeTest {

  @get:Rule
  val composeRule = createComposeRule()

  private var ui by mutableStateOf(UiState())
  private var hintsMarked = 0

  private val practising = UiState(
    eegStreamReady = true,
    sessionRunning = true,
    sessionMode = SessionMode.EYES_OPEN,
    sessionElapsedSec = 90,
    practiceStartSec = 60,
    hasScore = true,
    practiceScene = PracticeSceneKind.TOWER,
    practiceFadeHintSeen = true,
  )

  @Before
  fun setUp() {
    composeRule.mainClock.autoAdvance = false
  }

  private fun show(state: UiState) {
    ui = state
    composeRule.setContent {
      SamathaScopeTheme(darkTheme = true) {
        PracticeTab(
          ui = ui,
          neuroInput = MutableStateFlow(null),
          generation = MutableStateFlow(0),
          scenes = PracticeSceneCache(),
          onSelectScene = { ui = ui.copy(practiceScene = it) },
          onStartSession = {},
          onTogglePause = {},
          onStopSession = {},
          onUndoStop = {},
          onDismissSummary = {},
          onSkipCalibration = {},
          onCancelArtefactCapture = {},
          onOpenDashboard = {},
          onSceneEvents = { _, _ -> },
          onFadeHintSeen = {
            hintsMarked++
            ui = ui.copy(practiceFadeHintSeen = true)
          },
        )
      }
    }
    composeRule.mainClock.advanceTimeByFrame()
  }

  private fun advance(ms: Long) = composeRule.mainClock.advanceTimeBy(ms)

  private fun controlsShown(): Boolean =
    composeRule.onAllNodesWithTagCount("practice_pause_session") > 0

  private fun hintShown(): Boolean =
    composeRule.onAllNodesWithTagCount("practice_fade_hint") > 0

  @Test
  fun controlsFade_thenComeBackOnAChangeOfScene() {
    show(practising)
    assertEquals("controls on arrival", true, controlsShown())

    advance(FADE_MS + FADE_OUT_MS)
    assertEquals("controls after five quiet seconds", false, controlsShown())

    ui = ui.copy(practiceScene = PracticeSceneKind.FERN)
    advance(FADE_IN_MS)
    composeRule.onNodeWithTag("practice_pause_session").assertIsDisplayed()

    // And the fade starts afresh from the change.
    advance(FADE_MS - 1_000L)
    assertEquals("controls a second before the new fade", true, controlsShown())
  }

  @Test
  fun firstFade_showsTheHintOnce() {
    show(practising.copy(practiceFadeHintSeen = false))
    assertEquals(false, hintShown())

    advance(FADE_MS + FADE_OUT_MS + HINT_IN_MS)
    assertEquals("hint on the first fade", true, hintShown())
    assertEquals(1, hintsMarked)

    advance(HINT_MS + FADE_OUT_MS)
    assertEquals("hint gone after its four seconds", false, hintShown())

    // A touch brings the controls back; the next fade is silent.
    composeRule.onNodeWithTag("practice_scene_canvas").performTouchInput { click() }
    advance(FADE_IN_MS)
    assertEquals(true, controlsShown())
    advance(FADE_MS + FADE_OUT_MS + HINT_IN_MS)
    assertEquals(false, controlsShown())
    assertEquals("no hint on the second fade", false, hintShown())
    assertEquals(1, hintsMarked)
  }

  @Test
  fun stopPending_theBandSpeaksAlone() {
    show(practising)
    assertEquals("the clock pill while practising", 1, composeRule.onAllNodesWithTagCount("practice_status"))
    assertEquals("Reset scene while practising", 1, composeRule.onAllNodesWithTagCount("practice_reset_scene"))

    ui = ui.copy(sessionPaused = true, stopUndoUntilMs = SystemClock.elapsedRealtime() + 5_000L)
    advance(FADE_IN_MS)
    assertEquals("no pill while the sit is ending", 0, composeRule.onAllNodesWithTagCount("practice_status"))
    assertEquals("no Reset scene while the sit is ending", 0, composeRule.onAllNodesWithTagCount("practice_reset_scene"))
    assertEquals("Undo in the band", 1, composeRule.onAllNodesWithTagCount("stop_undo"))
  }

  private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTagCount(tag: String): Int =
    onAllNodes(androidx.compose.ui.test.hasTestTag(tag)).fetchSemanticsNodes().size

  private companion object {
    // PracticeTab's timings, with a little room.
    const val FADE_MS = 5_000L
    const val FADE_IN_MS = 400L
    const val FADE_OUT_MS = 800L
    const val HINT_IN_MS = 600L
    const val HINT_MS = 4_000L
  }
}
