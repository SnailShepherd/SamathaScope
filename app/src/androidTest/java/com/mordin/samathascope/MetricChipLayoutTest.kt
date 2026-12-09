package com.mordin.samathascope

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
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
import com.mordin.samathascope.ui.theme.SamathaScopeTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * The chips carry no numbers (decided 7 December 2026), so nothing inside them changes during a sit,
 * and a chip is the same size shown or hidden: showing or hiding a line never re-wraps the row under
 * the thumb (critique of 7 December 2026, finding 1).
 */
class MetricChipLayoutTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val options = MetricGlossary.dashboardMetrics(developer = true)
  private var shown by mutableStateOf(options.toSet())

  private fun show(fontScale: Float) {
    composeRule.setContent {
      DeviceConfigurationOverride(
        DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 800.dp)) then
          DeviceConfigurationOverride.FontScale(fontScale)
      ) {
        SamathaScopeTheme(darkTheme = false) {
          Column(modifier = Modifier.padding(16.dp)) {
            MetricChipRow(
              options = options,
              visibleMetrics = shown,
              explained = PlotType.MEDITATION_PROXY,
              onTap = {},
              onLongPress = {},
            )
          }
        }
      }
    }
    composeRule.waitForIdle()
  }

  private fun chips(): Map<PlotType, DpRect> =
    options.associateWith { composeRule.onNodeWithTag("metric_chip_${it.name}").getUnclippedBoundsInRoot() }

  private fun assertChipsHoldStill(fontScale: Float) {
    show(fontScale)
    val before = chips()
    listOf(
      setOf(PlotType.MEDITATION_PROXY),
      options.take(3).toSet(),
      emptySet(),
      options.toSet(),
    ).forEach { lines ->
      shown = lines
      composeRule.waitForIdle()
      assertEquals("a chip moved or changed size with ${lines.size} lines shown", before, chips())
    }
  }

  @Test
  fun chips_holdStillAsLinesAreShownAndHidden() = assertChipsHoldStill(fontScale = 1f)

  @Test
  fun chips_holdStillAsLinesAreShownAndHidden_largeText() = assertChipsHoldStill(fontScale = 2f)
}
