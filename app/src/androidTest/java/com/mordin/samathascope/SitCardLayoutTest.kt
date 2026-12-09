package com.mordin.samathascope

import android.content.Context
import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mordin.samathascope.ui.theme.SamathaScopeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * Pause and Stop must not move during a sit: they are what a meditator reaches for with half-open
 * eyes, and a tap that lands on empty card is a sit that doesn't end. Every line above them sits in
 * a slot that keeps its height, so the reading flipping to contaminated and back, a note coming and
 * going, a pause, a dropped headset link or a change of Eyes leave them where they were; and Undo
 * comes up where Stop was pressed, with "Sit ending" the card's one message. Checked at the usual
 * text size and at 150 %.
 */
class SitCardLayoutTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private var ui by mutableStateOf(UiState())

  private fun show(state: UiState, fontScale: Float) {
    ui = state
    composeRule.setContent {
      DeviceConfigurationOverride(
        DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 1600.dp)) then
          DeviceConfigurationOverride.FontScale(fontScale)
      ) {
        SamathaScopeTheme(darkTheme = false) {
          Column(modifier = Modifier.padding(16.dp)) {
            SitCard(
              ui = ui,
              onStartSession = {},
              onEyesChoiceChange = {},
              onSkipCalibration = {},
              onTogglePause = {},
              onStopSession = {},
              onUndoStop = {},
              onArtefactCaptureChange = {},
              onCancelArtefactCapture = {},
              onDismissSummary = {},
              onDismissBaselineDrowsy = {},
              onRecalibrateBaseline = {},
              onGrantPermissions = {},
              onConnect = {},
            )
          }
        }
      }
    }
    composeRule.waitForIdle()
  }

  private fun bounds(tag: String): DpRect = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()

  /** Applies each change in turn, checking after each that Pause and Stop are where they started. */
  private fun assertButtonsHoldStill(changes: List<Pair<String, (UiState) -> UiState>>) {
    val pause = bounds("dashboard_pause_session")
    val stop = bounds("dashboard_stop_session")
    changes.forEach { (what, change) ->
      ui = change(ui)
      composeRule.waitForIdle()
      assertEquals("Pause moved: $what", pause, bounds("dashboard_pause_session"))
      assertEquals("Stop moved: $what", stop, bounds("dashboard_stop_session"))
    }
  }

  /**
   * Presses nothing: sets a pending stop and checks Undo has come up where Stop was, and that
   * "Sit ending" is the card's one message: no "Paused", no reading, no calibration instruction.
   */
  private fun assertUndoTakesStopsPlace() {
    val stop = bounds("dashboard_stop_session")
    val instruction = ui.calibrationInstruction.takeIf { ui.calibrating }
    ui = ui.copy(sessionPaused = true, stopUndoUntilMs = SystemClock.elapsedRealtime() + 5_000L)
    composeRule.waitForIdle()
    val undo = bounds("stop_undo")
    assertEquals("Undo's top", stop.top, undo.top)
    assertEquals("Undo's right edge", stop.right, undo.right)

    composeRule.onNodeWithText(context.getString(R.string.stop_pending)).assertExists()
    composeRule.onNodeWithTag("dashboard_paused_headline").assertDoesNotExist()
    composeRule.onNodeWithText(context.getString(R.string.sit_paused)).assertDoesNotExist()
    if (instruction != null) {
      composeRule.onNodeWithText(instruction).assertDoesNotExist()
    } else {
      composeRule.onNodeWithTag("sit_clock").assertExists()
      composeRule.onNodeWithTag("dashboard_reading").assertDoesNotExist()
    }
  }

  private val sitting = UiState(
    eegStreamReady = true,
    sessionRunning = true,
    sessionMode = SessionMode.EYES_OPEN,
    eyesChoice = EyesChoice.AUTO,
    sessionElapsedSec = 125,
    practiceStartSec = 65,
    hasScore = true,
    displayedStateLabel = StateLabel.SETTLED,
  )

  private val sitChanges: List<Pair<String, (UiState) -> UiState>> = listOf(
    "contaminated" to { s -> s.copy(displayedStateLabel = StateLabel.SIGNAL_CONTAMINATED) },
    "settled again" to { s -> s.copy(displayedStateLabel = StateLabel.SETTLED) },
    "mind wandering" to { s -> s.copy(displayedStateLabel = StateLabel.MIND_WANDERING) },
    "uncertain, so the reading is blank" to { s -> s.copy(displayedStateLabel = StateLabel.UNCERTAIN) },
    "settled after the blank" to { s -> s.copy(displayedStateLabel = StateLabel.SETTLED) },
    "no score yet" to { s -> s.copy(hasScore = false) },
    "scored again" to { s -> s.copy(hasScore = true) },
    "short calibration note" to { s -> s.copy(baselineProvisional = true) },
    "short calibration note gone" to { s -> s.copy(baselineProvisional = false) },
    "drowsy baseline note" to { s -> s.copy(baselineDrowsy = true) },
    "drowsy baseline note gone" to { s -> s.copy(baselineDrowsy = false) },
    "paused" to { s -> s.copy(sessionPaused = true) },
    "paused by another app's sound" to { s -> s.copy(pausedByAudioFocus = true) },
    "headset link lost" to { s -> s.copy(pausedByAudioFocus = false, linkHoldUntilMs = SystemClock.elapsedRealtime() + 45_000L) },
    "link back, resumed" to { s -> s.copy(linkHoldUntilMs = null, sessionPaused = false) },
    "Auto, eyes now closed" to { s -> s.copy(sessionMode = SessionMode.EYES_CLOSED) },
    "Eyes fixed open" to { s -> s.copy(eyesChoice = EyesChoice.OPEN, sessionMode = SessionMode.EYES_OPEN) },
    "past an hour" to { s -> s.copy(sessionElapsedSec = 3_725) },
  )

  /** Straight after the baseline, with the artefact capture chosen before the sit. */
  private fun capturing(): UiState = UiState(
    eegStreamReady = true,
    sessionRunning = true,
    sessionMode = SessionMode.EYES_OPEN,
    eyesChoice = EyesChoice.AUTO,
    sessionElapsedSec = 62,
    artefactCaptureOn = true,
    artefactCalibrationState = ArtefactCalibrationUiState(
      running = true,
      prompt = ArtefactPrompt.LOOK_LEFT_RIGHT,
      promptLabel = context.getString(R.string.artifact_prompt_look_left_right),
      remainingSec = ARTEFACT_PROMPT_SECONDS,
    ),
  )

  private fun captureChanges(): List<Pair<String, (UiState) -> UiState>> = listOf(
    "next task" to { s ->
      s.copy(
        artefactCalibrationState = s.artefactCalibrationState.copy(
          prompt = ArtefactPrompt.BLINK,
          promptLabel = context.getString(R.string.artifact_prompt_blink),
          completedPrompts = 2,
          remainingSec = 3,
        ),
      )
    },
    "paused" to { s -> s.copy(sessionPaused = true) },
    "resumed" to { s -> s.copy(sessionPaused = false) },
    "capture saved, practice not yet scored" to { s ->
      s.copy(
        sessionElapsedSec = 104,
        artefactCalibrationState = ArtefactCalibrationUiState(
          completed = true,
          completedPrompts = ArtefactPrompt.entries.size,
          savedNoticeUntilMs = SystemClock.elapsedRealtime() + 5_000L,
        ),
      )
    },
    "practice begins" to { s -> s.copy(hasScore = true, practiceStartSec = 105, sessionElapsedSec = 105) },
  )

  /**
   * While a stop can be undone, and while calibrating, the Eyes row is on hold: untappable, at its
   * full height (7 December, finding 11).
   */
  @Test
  fun eyesRow_onHoldWhileStopping_keepsItsHeight() {
    show(sitting, fontScale = 1f)
    val row = bounds("dashboard_eyes_row")
    EyesChoice.entries.forEach { composeRule.onNodeWithTag("dashboard_eyes_${it.storageKey}").assertIsEnabled() }
    ui = ui.copy(sessionPaused = true, stopUndoUntilMs = SystemClock.elapsedRealtime() + 5_000L)
    composeRule.waitForIdle()
    assertEquals("the Eyes row moved or changed height", row, bounds("dashboard_eyes_row"))
    EyesChoice.entries.forEach { composeRule.onNodeWithTag("dashboard_eyes_${it.storageKey}").assertIsNotEnabled() }
    composeRule.onNodeWithTag("dashboard_eyes_line").assertDoesNotExist()
  }

  @Test
  fun eyesRow_onHoldWhileCalibrating() {
    show(calibrating(), fontScale = 1f)
    EyesChoice.entries.forEach { composeRule.onNodeWithTag("dashboard_eyes_${it.storageKey}").assertIsNotEnabled() }
  }

  /** The closing headline fits one line at 360 dp, with no word left alone (7 December, finding 7). */
  @Test
  fun closingTitle_isOneLine() {
    show(UiState(sessionSummary = SessionSummary(durationSec = 25 * 60, settledSec = 42, returns = 2)), fontScale = 1f)
    val layouts = mutableListOf<TextLayoutResult>()
    composeRule.onNodeWithTag("summary_title").fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
    assertEquals("lines in \"${layouts.firstOrNull()?.layoutInput?.text}\"", 1, layouts.single().lineCount)
    composeRule.onNodeWithText(context.getString(R.string.summary_returns_twice)).assertExists()
    composeRule.onNodeWithText(context.getString(R.string.summary_settled, "40 seconds")).assertExists()
  }

  /** "Uncertain" is the model's doubt, not the sitter's: the reading says nothing (7 December, finding 10). */
  @Test
  fun uncertain_leavesTheReadingBlank() {
    show(sitting.copy(displayedStateLabel = StateLabel.UNCERTAIN), fontScale = 1f)
    composeRule.onNodeWithTag("dashboard_reading").assertDoesNotExist()
    composeRule.onNodeWithText(context.getString(R.string.state_uncertain), substring = true).assertDoesNotExist()
  }

  /** The hint asks for the headset's fit, which means nothing while the debug loop plays. */
  @Test
  fun contaminatedHint_notUnderTheDebugLoop() {
    val contaminated = sitting.copy(displayedStateLabel = StateLabel.SIGNAL_CONTAMINATED)
    show(contaminated, fontScale = 1f)
    composeRule.onNodeWithTag("dashboard_contaminated_hint").assertExists()
    ui = contaminated.copy(debugRawLoopEnabled = true)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("dashboard_contaminated_hint").assertDoesNotExist()
  }

  @Test
  fun sitting_clockCountsPractice_notTheLeadIn() {
    show(sitting, fontScale = 1f)
    composeRule.onNodeWithTag("sit_clock").assertTextEquals("1:00")
  }

  @Test
  fun capture_countsDown_thenPracticeFromZero() {
    show(capturing(), fontScale = 1f)
    // Seven tasks of six seconds, the first just begun.
    composeRule.onNodeWithTag("sit_clock").assertTextEquals(clock(ArtefactPrompt.entries.size * ARTEFACT_PROMPT_SECONDS))
    composeRule.onNodeWithText(context.getString(R.string.artifact_calibration_title)).assertExists()
    ui = ui.copy(artefactCalibrationState = ArtefactCalibrationUiState(), hasScore = true, practiceStartSec = 104, sessionElapsedSec = 104)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("sit_clock").assertTextEquals("0:00")
    composeRule.onNodeWithText(context.getString(R.string.sit_sitting)).assertExists()
  }

  @Test
  fun capture_buttonsHoldStill() {
    show(capturing(), fontScale = 1f)
    assertButtonsHoldStill(captureChanges())
  }

  @Test
  fun capture_largeText_buttonsHoldStill() {
    show(capturing(), fontScale = 1.5f)
    assertButtonsHoldStill(captureChanges())
  }

  private fun calibrating() = UiState(
    eegStreamReady = true,
    sessionRunning = true,
    calibrating = true,
    calibrationRemainingSec = 56,
    calibrationInstruction = context.getString(R.string.calibration_phase_eyes_open),
  )

  private fun calibrationChanges(): List<Pair<String, (UiState) -> UiState>> = listOf(
    "countdown to closing the eyes" to { s ->
      s.copy(calibrationRemainingSec = 35, calibrationInstruction = context.getString(R.string.calibration_phase_eyes_open_countdown, 5))
    },
    "close your eyes now" to { s ->
      s.copy(calibrationRemainingSec = 30, calibrationInstruction = context.getString(R.string.calibration_phase_eyes_closed_now))
    },
    "eyes closed" to { s ->
      s.copy(calibrationRemainingSec = 9, calibrationInstruction = context.getString(R.string.calibration_phase_eyes_closed))
    },
    "paused" to { s -> s.copy(sessionPaused = true) },
    "paused by another app's sound" to { s -> s.copy(pausedByAudioFocus = true) },
    "headset link lost" to { s -> s.copy(pausedByAudioFocus = false, linkHoldUntilMs = SystemClock.elapsedRealtime() + 45_000L) },
    "link back, resumed" to { s -> s.copy(linkHoldUntilMs = null, sessionPaused = false) },
  )

  @Test
  fun sitting_buttonsHoldStill() {
    show(sitting, fontScale = 1f)
    assertButtonsHoldStill(sitChanges)
    assertUndoTakesStopsPlace()
  }

  @Test
  fun sitting_largeText_buttonsHoldStill() {
    show(sitting, fontScale = 1.5f)
    assertButtonsHoldStill(sitChanges)
    assertUndoTakesStopsPlace()
  }

  @Test
  fun calibrating_buttonsHoldStill() {
    show(calibrating(), fontScale = 1f)
    assertButtonsHoldStill(calibrationChanges())
    assertUndoTakesStopsPlace()
  }

  @Test
  fun calibrating_largeText_buttonsHoldStill() {
    show(calibrating(), fontScale = 1.5f)
    assertButtonsHoldStill(calibrationChanges())
    assertUndoTakesStopsPlace()
  }
}
