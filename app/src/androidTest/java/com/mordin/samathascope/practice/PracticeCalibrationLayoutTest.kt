package com.mordin.samathascope.practice

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mordin.samathascope.ARTEFACT_PROMPT_SECONDS
import com.mordin.samathascope.ArtefactCalibrationUiState
import com.mordin.samathascope.ArtefactPrompt
import com.mordin.samathascope.PracticeSceneKind
import com.mordin.samathascope.R
import com.mordin.samathascope.SessionMode
import com.mordin.samathascope.UiState
import com.mordin.samathascope.artefactPromptText
import com.mordin.samathascope.ui.theme.SamathaScopeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The band over a scene grows upwards, so a prompt that wraps to a second line would move its top
 * just as the countdown asks you to watch it (critique of 7 December 2026, finding 9). The prompt
 * keeps the room of the tallest, through the five calibration lines and the seven capture prompts,
 * and from the capture into the calibration. Pause and Stop hold still too.
 *
 * The clock is driven by hand, as in [PracticeControlsFadeTest]; every change is checked well inside
 * the five seconds before the controls fade.
 */
class PracticeCalibrationLayoutTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()
  private var ui by mutableStateOf(UiState())

  @Before
  fun setUp() {
    composeRule.mainClock.autoAdvance = false
  }

  private fun show(state: UiState, fontScale: Float) {
    ui = state
    composeRule.setContent {
      DeviceConfigurationOverride(
        DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 800.dp)) then
          DeviceConfigurationOverride.FontScale(fontScale)
      ) {
        SamathaScopeTheme(darkTheme = true) {
          PracticeTab(
            ui = ui,
            neuroInput = MutableStateFlow(null),
            generation = MutableStateFlow(0),
            scenes = PracticeSceneCache(),
            onSelectScene = {},
            onStartSession = {},
            onTogglePause = {},
            onStopSession = {},
            onUndoStop = {},
            onDismissSummary = {},
            onSkipCalibration = {},
            onCancelArtefactCapture = {},
            onOpenDashboard = {},
            onSceneEvents = { _, _ -> },
            onFadeHintSeen = {},
          )
        }
      }
    }
    composeRule.mainClock.advanceTimeByFrame()
  }

  private fun bounds(tag: String): DpRect = composeRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()

  private val capturing = UiState(
    eegStreamReady = true,
    sessionRunning = true,
    sessionMode = SessionMode.EYES_OPEN,
    sessionElapsedSec = 62,
    practiceScene = PracticeSceneKind.TOWER,
    practiceFadeHintSeen = true,
    artefactCaptureOn = true,
  )

  private fun capture(prompt: ArtefactPrompt) = ArtefactCalibrationUiState(
    running = true,
    prompt = prompt,
    promptLabel = context.getString(artefactPromptText(prompt)),
    remainingSec = ARTEFACT_PROMPT_SECONDS,
    completedPrompts = prompt.ordinal,
  )

  private fun calibrating(remaining: Int, instruction: String) = capturing.copy(
    calibrating = true,
    calibrationRemainingSec = remaining,
    calibrationInstruction = instruction,
    artefactCalibrationState = ArtefactCalibrationUiState(),
  )

  /** The prompt's top and Pause and Stop, through every capture prompt and then every calibration line. */
  private fun assertBandHolds(fontScale: Float) {
    show(capturing.copy(artefactCalibrationState = capture(ArtefactPrompt.entries.first())), fontScale)
    val prompt = bounds("practice_artefact_prompt")
    val pause = bounds("practice_pause_session")
    val stop = bounds("practice_stop_session")
    fun check(what: String, tag: String) {
      composeRule.mainClock.advanceTimeByFrame()
      assertEquals("the prompt's top moved: $what", prompt.top, bounds(tag).top)
      assertEquals("the prompt's bottom moved: $what", prompt.bottom, bounds(tag).bottom)
      assertEquals("Pause moved: $what", pause, bounds("practice_pause_session"))
      assertEquals("Stop moved: $what", stop, bounds("practice_stop_session"))
    }
    ArtefactPrompt.entries.forEach { step ->
      ui = ui.copy(artefactCalibrationState = capture(step))
      check(step.name, "practice_artefact_prompt")
    }
    listOf(
      58 to context.getString(R.string.calibration_phase_eyes_open),
      35 to context.getString(R.string.calibration_phase_eyes_open_countdown, 5),
      30 to context.getString(R.string.calibration_phase_eyes_closed_now),
      9 to context.getString(R.string.calibration_phase_eyes_closed),
      0 to context.getString(R.string.calibration_phase_complete),
    ).forEach { (remaining, line) ->
      ui = calibrating(remaining, line)
      check("calibration, $remaining s left", "practice_calibration_prompt")
    }
  }

  @Test
  fun band_holdsThroughEveryPrompt() = assertBandHolds(fontScale = 1f)

  @Test
  fun band_holdsThroughEveryPrompt_largeText() = assertBandHolds(fontScale = 1.5f)
}
