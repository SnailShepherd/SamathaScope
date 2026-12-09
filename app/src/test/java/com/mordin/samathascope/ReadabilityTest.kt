package com.mordin.samathascope

import androidx.compose.ui.text.font.FontFamily
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.mordin.samathascope.ui.theme.AppFonts
import com.mordin.samathascope.ui.theme.ReadableFont
import com.mordin.samathascope.ui.theme.ReadableFontMono
import com.mordin.samathascope.ui.theme.appTypography
import org.junit.Test

/**
 * The readability floor: the default font is Atkinson Hyperlegible (not the platform default), every
 * body style keeps a line height of at least 1.4× its font size so lines don't crowd (dyslexia-
 * friendly practice), and small text carries a little letter spacing. Decided 7 December 2026.
 */
class ReadabilityTest {

  private val typo = appTypography(ReadableFont)

  @Test
  fun readableFont_isNotThePlatformDefault() {
    assertThat(ReadableFont).isNotEqualTo(FontFamily.Default)
    assertThat(ReadableFontMono).isNotEqualTo(FontFamily.Monospace)
  }

  @Test
  fun bodyStyles_keepRelaxedLineHeight() {
    val bodyStyles = listOf(
      "bodyLarge" to typo.bodyLarge,
      "bodyMedium" to typo.bodyMedium,
      "bodySmall" to typo.bodySmall,
    )
    bodyStyles.forEach { (name, style) ->
      val ratio = style.lineHeight.value / style.fontSize.value
      assertWithMessage("$name line height is ${ratio}x its font size").that(ratio).isAtLeast(1.4f)
    }
  }

  @Test
  fun smallText_carriesLetterSpacing() {
    val smallStyles = listOf(
      "bodySmall" to typo.bodySmall,
      "labelLarge" to typo.labelLarge,
      "labelMedium" to typo.labelMedium,
      "labelSmall" to typo.labelSmall,
    )
    smallStyles.forEach { (name, style) ->
      assertWithMessage("$name letter spacing is ${style.letterSpacing.value}sp")
        .that(style.letterSpacing.value).isGreaterThan(0f)
    }
  }

  @Test
  fun everyStyle_usesTheChosenFontFamily() {
    val styles = listOf(
      typo.displayLarge, typo.headlineLarge, typo.titleLarge, typo.titleMedium, typo.titleSmall,
      typo.bodyLarge, typo.bodyMedium, typo.bodySmall,
      typo.labelLarge, typo.labelMedium, typo.labelSmall,
    )
    styles.forEach { style ->
      assertWithMessage("a style runs in ${style.fontFamily}").that(style.fontFamily).isEqualTo(ReadableFont)
    }
  }

  @Test
  fun fontChoice_defaultsToReadable_andRoundTrips() {
    assertThat(FontChoice.fromStorage(null)).isEqualTo(FontChoice.READABLE)
    FontChoice.entries.forEach { choice ->
      assertThat(FontChoice.fromStorage(choice.storageValue)).isEqualTo(choice)
    }
    assertThat(FontChoice.fromStorage("serif-era-value")).isEqualTo(FontChoice.READABLE)
  }

  @Test
  fun styles_useOnlyTheWeightsTheFontShips() {
    // Atkinson Hyperlegible ships 400 and 700 only; roles must not ask for 500/600 (8 December 2026).
    val styles = listOf(
      typo.displayLarge, typo.displayMedium, typo.displaySmall,
      typo.headlineLarge, typo.headlineMedium, typo.headlineSmall,
      typo.titleLarge, typo.titleMedium, typo.titleSmall,
      typo.bodyLarge, typo.bodyMedium, typo.bodySmall,
      typo.labelLarge, typo.labelMedium, typo.labelSmall,
    )
    val shipped = setOf(400, 700)
    styles.forEach { style ->
      val weight = style.fontWeight?.weight
      assertWithMessage("style weight $weight is not shipped").that(weight in shipped).isTrue()
    }
  }

  @Test
  fun appFonts_pairTheReadableFamilies() {
    val fonts = AppFonts(ReadableFont, ReadableFontMono)
    assertThat(fonts.text).isEqualTo(ReadableFont)
    assertThat(fonts.mono).isEqualTo(ReadableFontMono)
  }
}
