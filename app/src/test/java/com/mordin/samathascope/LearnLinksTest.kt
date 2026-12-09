package com.mordin.samathascope

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/**
 * Learn bodies carry inline links as `[text](url)` marks: the mark renders as its text, styled
 * as a link and annotated with the url, so taps open it and screen readers announce a link
 * (8 December 2026).
 */
class LearnLinksTest {

  private val linkStyle = SpanStyle(color = Color.Blue)

  private fun linked(raw: String): AnnotatedString = buildAnnotatedString { appendLinked(raw, linkStyle) }

  @Test
  fun aMark_rendersItsTextPlusTheMarkAndCarriesTheUrl() {
    val text = linked("See [Delta](https://en.wikipedia.org/wiki/Delta_wave), 0.5–4 Hz.")
    // The link's text, then the inline mark's placeholder space.
    assertThat(text.text).isEqualTo("See Delta  , 0.5–4 Hz.")
    // The url annotation spans the text and the mark, so a tap on either opens it.
    val marks = text.getStringAnnotations("url", 4, 11)
    assertThat(marks).hasSize(1)
    assertThat(marks.first().item).isEqualTo("https://en.wikipedia.org/wiki/Delta_wave")
    assertThat(marks.first().start).isEqualTo(4)
    assertThat(marks.first().end).isEqualTo(11)
    // The link text and mark are styled as a link.
    assertThat(text.spanStyles.first { it.start == 4 && it.end == 11 }.item).isEqualTo(linkStyle)
  }

  @Test
  fun severalMarks_eachKeepTheirOwnUrl() {
    val text = linked("[Samatha](https://a) and [Kasina](https://b)")
    assertThat(text.text).isEqualTo("Samatha   and Kasina  ")
    assertThat(text.getStringAnnotations("url", 0, 9).first().item).isEqualTo("https://a")
    assertThat(text.getStringAnnotations("url", 14, 22).first().item).isEqualTo("https://b")
  }

  @Test
  fun plainText_staysPlain() {
    val text = linked("No marks here (parentheses are fine).")
    assertThat(text.text).isEqualTo("No marks here (parentheses are fine).")
    assertThat(text.getStringAnnotations("url", 0, text.length)).isEmpty()
  }

  @Test
  fun everyLearnBody_linkMarks_areWellFormed() {
    StringsXml.values.keys.filter { it.startsWith("learn_") && it.endsWith("_body") }.forEach { name ->
      val shown = StringsXml.shown(name)
      // Every "[" opens a mark that closes as ](url); nothing half-written.
      shown.split('[').drop(1).forEach { rest ->
        assertWithMessage("$name has a half-written link mark: \"$shown\"")
          .that(rest).containsMatch("""[^\]]+]\(https?://[^)\s]+\)""")
      }
      // And the rendered text carries no brackets.
      assertWithMessage("$name renders brackets: \"${linked(shown).text}\"")
        .that(linked(shown).text).doesNotContain("[")
    }
  }
}
