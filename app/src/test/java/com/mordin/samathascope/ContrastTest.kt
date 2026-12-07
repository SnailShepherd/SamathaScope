package com.mordin.samathascope

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.google.common.truth.Truth.assertWithMessage
import com.mordin.samathascope.ui.theme.BackgroundDarkBottom
import com.mordin.samathascope.ui.theme.BackgroundLightBottom
import com.mordin.samathascope.ui.theme.DarkColors
import com.mordin.samathascope.ui.theme.LightColors
import com.mordin.samathascope.ui.theme.SignalFairDark
import com.mordin.samathascope.ui.theme.SignalFairLight
import com.mordin.samathascope.ui.theme.SignalGoodDark
import com.mordin.samathascope.ui.theme.SignalGoodLight
import com.mordin.samathascope.ui.theme.SignalNoneDark
import com.mordin.samathascope.ui.theme.SignalNoneLight
import com.mordin.samathascope.ui.theme.SignalPoorDark
import com.mordin.samathascope.ui.theme.SignalPoorLight
import org.junit.Test

/**
 * The rendered colour pairs the interface depends on, measured with the WCAG relative-luminance
 * formula from the declared tokens (decided 8 December 2026, better-interface review): text pairs
 * at 4.5:1 (1.4.3), control borders and the signal dot at 3:1 (1.4.11), in both themes. The page
 * background is a wash, so background pairs are checked against its deepest step.
 */
class ContrastTest {

  private fun ratio(a: Color, b: Color): Double {
    val la = a.luminance()
    val lb = b.luminance()
    return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
  }

  private fun assertText(pair: String, fg: Color, bg: Color) {
    val r = ratio(fg, bg)
    assertWithMessage("$pair measures $r, below 4.5:1").that(r).isAtLeast(4.5)
  }

  private fun assertGraphic(pair: String, fg: Color, bg: Color) {
    val r = ratio(fg, bg)
    assertWithMessage("$pair measures $r, below 3:1").that(r).isAtLeast(3.0)
  }

  @Test
  fun `dark theme text pairs pass 4_5 to 1`() {
    val s = DarkColors
    assertText("onSurface on background", s.onSurface, s.background)
    assertText("onSurfaceVariant on background", s.onSurfaceVariant, s.background)
    assertText("onSurface on panel", s.onSurface, s.surfaceContainerHighest)
    assertText("onSurfaceVariant on panel", s.onSurfaceVariant, s.surfaceContainerHighest)
    assertText("onPrimary on primary (buttons)", s.onPrimary, s.primary)
    assertText("primary on panel (links, info marks)", s.primary, s.surfaceContainerHighest)
    assertText("error on panel", s.error, s.surfaceContainerHighest)
  }

  @Test
  fun `light theme text pairs pass 4_5 to 1`() {
    val s = LightColors
    assertText("onSurface on wash bottom", s.onSurface, BackgroundLightBottom)
    assertText("onSurface on panel", s.onSurface, s.surface)
    assertText("onSurfaceVariant on panel", s.onSurfaceVariant, s.surface)
    assertText("primary on panel (links, values)", s.primary, s.surface)
    assertText("onPrimary on primary (Start, selected chips)", s.onPrimary, s.primary)
    assertText("error on panel", s.error, s.surface)
  }

  @Test
  fun `control borders pass 3 to 1 in both themes`() {
    assertGraphic("dark outline on panel", DarkColors.outline, DarkColors.surfaceContainerHighest)
    assertGraphic("dark outline on background", DarkColors.outline, DarkColors.background)
    assertGraphic("light outline on panel", LightColors.outline, LightColors.surface)
    assertGraphic("light outline on wash bottom", LightColors.outline, BackgroundLightBottom)
  }

  @Test
  fun `signal dot colours pass 3 to 1 on the wash in both themes`() {
    for ((name, dark, light) in listOf(
      Triple("good", SignalGoodDark, SignalGoodLight),
      Triple("fair", SignalFairDark, SignalFairLight),
      Triple("poor", SignalPoorDark, SignalPoorLight),
      Triple("none", SignalNoneDark, SignalNoneLight),
    )) {
      assertGraphic("dark dot $name", dark, BackgroundDarkBottom)
      assertGraphic("light dot $name", light, BackgroundLightBottom)
    }
  }
}
