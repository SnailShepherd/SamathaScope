package com.mordin.samathascope

import android.Manifest
import android.os.Build
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The Threshold slider in Settings (8 December 2026): one slider, 0–80 in steps of 20, instead
 * of the old 30/50/70/90 chips. It must be adjustable by touch and keyboard, announce its value,
 * and keep a visible percentage label. better-accessibility owns the semantics, better-layout
 * the target size.
 */
class SensitivitySliderUiTest {

  @get:Rule
  val composeRule = createAndroidComposeRule<MainActivity>()

  @Before
  fun grantNotificationPermission() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val instrumentation = InstrumentationRegistry.getInstrumentation()
      instrumentation.uiAutomation.grantRuntimePermission(
        instrumentation.targetContext.packageName,
        Manifest.permission.POST_NOTIFICATIONS,
      )
    }
  }

  private fun openSlider() {
    composeRule.onNodeWithTag("tab_settings").performClick()
    composeRule.onNodeWithTag("settings_sensitivity_slider").performScrollTo()
  }

  @Test
  fun slider_isDisplayed_adjustableAndAnnouncesItsRange() {
    openSlider()
    val slider = composeRule.onNodeWithTag("settings_sensitivity_slider")
    slider.assertIsDisplayed()
    val semantics = slider.fetchSemanticsNode()
    // Adjustable (touch and keyboard) and its range is announced.
    assertTrue(semantics.config.contains(SemanticsActions.SetProgress))
    val range = semantics.config[SemanticsProperties.ProgressBarRangeInfo]
    assertEquals(0f, range.range.start)
    assertEquals(80f, range.range.endInclusive)
    // Default stop is 0%, shown in the label beside the slider.
    composeRule.onAllNodesWithText("0%").assertCountEquals(1)
  }

  @Test
  fun settingTheSliderToTheMiddle_shows40Percent() {
    openSlider()
    val slider = composeRule.onNodeWithTag("settings_sensitivity_slider")
    // The same SetProgress action TalkBack and keyboard adjustment use.
    slider.fetchSemanticsNode().config[SemanticsActions.SetProgress].action!!(40f)
    composeRule.waitForIdle()
    composeRule.onAllNodesWithText("40%").assertCountEquals(1)
    // And the semantics now report 40 of 0..80.
    val range = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
    assertEquals(40f, range.current)
  }
}
