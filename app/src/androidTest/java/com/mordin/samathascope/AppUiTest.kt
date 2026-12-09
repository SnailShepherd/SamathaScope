package com.mordin.samathascope

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isOff
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class AppUiTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Before
  fun grantNotificationPermission() {
    // Starting a session asks for it on Android 13+; a system dialog would block the UI test.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val instrumentation = InstrumentationRegistry.getInstrumentation()
      instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        Manifest.permission.POST_NOTIFICATIONS,
      )
    }
  }

  @Test
  fun tabLabels_areVisible() {
    composeRule.onNodeWithTag("tab_dashboard").assertIsDisplayed()
    composeRule.onNodeWithTag("tab_practice").assertIsDisplayed()
    composeRule.onNodeWithTag("tab_settings").assertIsDisplayed()
    composeRule.onNodeWithTag("tab_learn").assertIsDisplayed()
  }

  @Test
  fun learnTab_showsCalibrationAndGlossaryContent() {
    composeRule.onNodeWithTag("tab_learn").performClick()
    composeRule.onNodeWithTag("learn_page_metrics").performClick()
    composeRule.onNodeWithText("Choose a metric").performScrollTo().assertIsDisplayed()
    composeRule.onAllNodesWithText("Meditation Proxy (MP)")[0].performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("learn_page_signal").performClick()
    composeRule.onNodeWithText("How the calibration works").performScrollTo().assertIsDisplayed()
  }

  /** The seven other measures wait behind a fold; choosing one keeps it open until Hide. */
  @Test
  fun learnTab_otherMeasures_foldAwayUnderTheSix() {
    composeRule.onNodeWithTag("tab_learn").performClick()
    composeRule.onNodeWithTag("learn_page_metrics").performClick()
    composeRule.onNodeWithText("Control").assertDoesNotExist()
    composeRule.onNodeWithTag("learn_other_measures").performScrollTo().performClick()
    composeRule.onNodeWithText("Control").performScrollTo().performClick()
    composeRule.onNodeWithText("The balance of theta and low beta.").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("learn_other_measures").performScrollTo().performClick()
    composeRule.onNodeWithText("Control").assertDoesNotExist()
    composeRule.onAllNodesWithText("Meditation Proxy (MP)")[0].performScrollTo().assertIsDisplayed()
  }

  /** With developer options, the Dashboard's five other measures wait behind a fold under the six. */
  @Test
  fun dashboard_otherMeasures_foldAwayUnderTheSix() {
    switchOnDeveloperOptions()
    composeRule.onNodeWithTag("tab_dashboard").performClick()
    composeRule.onNodeWithTag("metric_chip_SINKING_SCORE").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("metric_chip_CONTROL").assertDoesNotExist()
    composeRule.onNodeWithTag("dashboard_other_measures").performScrollTo().performClick()
    composeRule.onNodeWithTag("metric_chip_CONTROL").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("metric_chip_ESENSE_ATTENTION").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("dashboard_other_measures").performScrollTo().performClick()
    composeRule.onNodeWithTag("metric_chip_CONTROL").assertDoesNotExist()
  }

  /** Learn keeps its page across a visit to another tab. */
  @Test
  fun learnTab_keepsItsPage() {
    composeRule.onNodeWithTag("tab_learn").performClick()
    composeRule.onNodeWithTag("learn_page_texts").performClick()
    composeRule.onNodeWithTag("tab_dashboard").performClick()
    composeRule.onNodeWithTag("tab_learn").performClick()
    composeRule.onNodeWithText("From the early texts").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun dashboard_showsRawEegAndMetricExplorer() {
    composeRule.onNodeWithTag("tab_dashboard").performClick()
    composeRule.onNodeWithText("Metric explorer").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("dashboard_signal_details").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun settingsTab_showsAudioControls() {
    composeRule.onNodeWithTag("tab_settings").performClick()
    // Sound has its own view on a phone; a tablet shows both columns and no switch.
    composeRule.onAllNodes(hasTestTag("settings_view_sound")).fetchSemanticsNodes().takeIf { it.isNotEmpty() }?.let {
      composeRule.onNodeWithTag("settings_view_sound").performClick()
    }
    // The first panel is titled "Sound", like the view switch, so it is found by its tag.
    composeRule.onNodeWithTag("settings_sound_panel").assertIsDisplayed()
    composeRule.onNodeWithText("Sound during sits").assertIsDisplayed()
  }

  @Test
  fun debugLoop_skipCalibrationKeepsSessionRunning() {
    startDebugLoopSit()

    // Skip early, before the baseline has enough windows; the session must keep running.
    Thread.sleep(2000)
    composeRule.waitForIdle()
    if (composeRule.onAllNodesWithTag("dashboard_skip_calibration").fetchSemanticsNodes().isNotEmpty()) {
      composeRule.onNodeWithTag("dashboard_skip_calibration").performScrollTo().performClick()
      composeRule.waitForIdle()
    }

    Thread.sleep(3000)
    composeRule.waitForIdle()
    // Still running: Stop is offered.
    composeRule.onNodeWithTag("dashboard_stop_session").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("dashboard_stop_session").performClick()
  }

  @Test
  fun pause_showsTheLargeHeadline() {
    startDebugLoopSit()

    composeRule.onNodeWithTag("dashboard_pause_session").performScrollTo().performClick()
    composeRule.waitForIdle()
    // "Paused" wins over the calibration countdown.
    composeRule.onNodeWithTag("dashboard_paused_headline").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("dashboard_paused_headline").assertTextEquals("Paused")

    composeRule.onNodeWithTag("dashboard_pause_session").performClick()
    composeRule.waitForIdle()
    composeRule.onAllNodesWithTag("dashboard_paused_headline").assertCountEquals(0)
    composeRule.onNodeWithTag("dashboard_stop_session").performScrollTo().performClick()
  }

  /**
   * Settings persist across installs, so developer options may already be on: only switch them on,
   * never toggle.
   */
  private fun switchOnDeveloperOptions() {
    composeRule.onNodeWithTag("tab_settings").performClick()
    val developerOptionsOff = composeRule
      .onAllNodes(hasTestTag("settings_developer_options_toggle") and isOff())
      .fetchSemanticsNodes().isNotEmpty()
    if (developerOptionsOff) {
      composeRule.onNodeWithTag("settings_developer_options_toggle").performScrollTo().performClick()
    }
  }

  /** Starts a sit on the saved debug loop from the Dashboard, switching on only what is off. */
  private fun startDebugLoopSit() {
    // Debug replay is hidden until developer options are on.
    switchOnDeveloperOptions()

    composeRule.onNodeWithTag("tab_dashboard").performClick()
    composeRule.waitForIdle()
    composeRule.waitUntil(timeoutMillis = 5000) {
      composeRule.onAllNodesWithTag("dashboard_debug_raw_replay_toggle")
        .fetchSemanticsNodes().isNotEmpty()
    }
    // The loop is remembered, and may already be playing.
    val loopOff = composeRule
      .onAllNodes(hasTestTag("dashboard_debug_raw_replay_toggle") and isOff())
      .fetchSemanticsNodes().isNotEmpty()
    if (loopOff) {
      composeRule.onNodeWithTag("dashboard_debug_raw_replay_toggle").performScrollTo().performClick()
    }

    // Start unlocks after a full 2 s rate window at ~512 samples/s.
    composeRule.waitUntil(timeoutMillis = 8000) {
      composeRule.onAllNodes(hasTestTag("dashboard_start_session") and isEnabled())
        .fetchSemanticsNodes().isNotEmpty()
    }

    composeRule.onNodeWithTag("dashboard_start_session").performScrollTo().performClick()
    composeRule.waitForIdle()
  }
}
