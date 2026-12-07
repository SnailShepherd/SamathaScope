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
 * A shown chip's value sits in a slot as wide as "100", so values crossing 9 → 10 or 99 → 100 never
 * re-wrap the row under the thumb (critique of 7 December 2026, finding 1). Every chip keeps its
 * bounds as the values change, from no value to the first and on to 100.
 */
class MetricChipLayoutTest {

  @get:Rule
  val composeRule = createComposeRule()

  private var latest by mutableStateOf<Map<PlotType, Float?>>(emptyMap())
  private val options = MetricGlossary.dashboardMetrics(developer = true)
  private val shown = setOf(PlotType.MEDITATION_PROXY, PlotType.SETTLEDNESS, PlotType.ALERTNESS, PlotType.SINKING_SCORE, PlotType.DRIFT_SCORE)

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
              latest = latest,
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
    listOf(7f, 44f, 9f, 10f, 99f, 100f).forEach { value ->
      latest = shown.associateWith { value }
      composeRule.waitForIdle()
      assertEquals("a chip moved or grew at $value", before, chips())
    }
  }

  @Test
  fun chips_holdStillAsValuesChange() = assertChipsHoldStill(fontScale = 1f)

  @Test
  fun chips_holdStillAsValuesChange_largeText() = assertChipsHoldStill(fontScale = 2f)
}
