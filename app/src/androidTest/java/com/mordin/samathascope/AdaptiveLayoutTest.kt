package com.mordin.samathascope

import android.app.Application
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.then
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mordin.samathascope.ui.theme.SamathaScopeTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The app at the window sizes and text sizes it ships to: a phone upright, a small phone with large
 * text, a phone on its side, and a tablet. Checks the navigation's shape (tab row or side rail) and
 * that controls keep a 48 dp touch target.
 */
class AdaptiveLayoutTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun show(width: Int, height: Int, fontScale: Float = 1f) {
    val vm = MainViewModel(ApplicationProvider.getApplicationContext<Application>())
    composeRule.setContent {
      DeviceConfigurationOverride(
        DeviceConfigurationOverride.ForcedSize(DpSize(width.dp, height.dp)) then
          DeviceConfigurationOverride.FontScale(fontScale)
      ) {
        SamathaScopeTheme(darkTheme = false) { App(vm) }
      }
    }
    composeRule.waitForIdle()
  }

  /** True when the tabs stand in a column (the rail), false when they stand in a row. */
  private fun tabsAreARail(): Boolean {
    val first = composeRule.onNodeWithTag("tab_dashboard").getUnclippedBoundsInRoot()
    val last = composeRule.onNodeWithTag("tab_learn").getUnclippedBoundsInRoot()
    return when {
      last.top > first.bottom -> true
      last.left > first.right -> false
      else -> error("tabs are neither in a row nor a column: $first, $last")
    }
  }

  @Test
  fun phoneUpright_hasTopTabs() {
    show(360, 760)
    assertTrue(!tabsAreARail())
    composeRule.onNodeWithTag("tab_dashboard").assertHeightIsAtLeast(48.dp)
    composeRule.onNodeWithTag("dashboard_plot_window_60").assertHeightIsAtLeast(48.dp)
  }

  @Test
  fun phoneUpright_plotWindowsInOneRow() {
    show(360, 760)
    // Five plot-window choices share one row on a 360 dp phone at the usual text size.
    val first = composeRule.onNodeWithTag("dashboard_plot_window_60").getUnclippedBoundsInRoot()
    val last = composeRule.onNodeWithTag("dashboard_plot_window_0").getUnclippedBoundsInRoot()
    assertEquals(first.top, last.top)
  }

  @Test
  fun smallPhone_largeText_keepsTargetsAndTabs() {
    show(320, 640, fontScale = 2f)
    assertTrue(!tabsAreARail())
    composeRule.onNodeWithTag("tab_dashboard").assertHeightIsAtLeast(48.dp)
    // Five plot-window choices cannot share one row at this size: they wrap.
    val first = composeRule.onNodeWithTag("dashboard_plot_window_60").getUnclippedBoundsInRoot()
    val last = composeRule.onNodeWithTag("dashboard_plot_window_0").getUnclippedBoundsInRoot()
    assertTrue("plot-window choices should wrap", last.top > first.top)
    composeRule.onNodeWithTag("dashboard_plot_window_60").assertHeightIsAtLeast(48.dp)
  }

  /** The regrouped Sound view (7 December 2026, finding 5) at 2× text on a small phone, and on its side. */
  private fun assertSoundViewFits(width: Int) {
    composeRule.onNodeWithTag("tab_settings").performClick()
    composeRule.onNodeWithTag("settings_view_sound").performClick()
    composeRule.waitForIdle()
    val panel = composeRule.onNodeWithTag("settings_sound_panel").getUnclippedBoundsInRoot()
    assertTrue("the Sound panel runs past the screen: $panel", panel.right <= width.dp)
    composeRule.onNodeWithTag("settings_sound_preview").performScrollTo().assertHeightIsAtLeast(48.dp)
    composeRule.onNodeWithTag("settings_bed_curve").performScrollTo().assertHeightIsAtLeast(48.dp)
  }

  @Test
  fun smallPhone_largeText_soundViewFits() {
    show(320, 640, fontScale = 2f)
    assertSoundViewFits(320)
  }

  @Test
  fun phoneOnItsSide_soundViewFits() {
    show(760, 340)
    assertSoundViewFits(760)
  }

  @Test
  fun phoneOnItsSide_hasARail() {
    show(760, 340)
    assertTrue(tabsAreARail())
    composeRule.onNodeWithTag("tab_practice").assertHeightIsAtLeast(48.dp)
  }

  @Test
  fun tablet_hasARail_andPlotWindowsInOneRow() {
    show(1_280, 800)
    assertTrue(tabsAreARail())
    val first = composeRule.onNodeWithTag("dashboard_plot_window_60").getUnclippedBoundsInRoot()
    val last = composeRule.onNodeWithTag("dashboard_plot_window_0").getUnclippedBoundsInRoot()
    assertEquals(first.top, last.top)
  }
}
