package com.mordin.samathascope

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/**
 * The interface never speaks in marketing slop or gamified hints: no hype lexicon, no exclamation
 * marks (the voice is plain and quiet, decided with PRODUCT.md). Guards every string in
 * strings.xml (8 December 2026, better-writing review). Technical terms are unaffected: "Fourier
 * transform" and friends are not in the list.
 */
class SlopTest {

  private val banned = Regex(
    // "welcome back" is practice language (welcoming the return of attention), not a greeting.
    """\b(unlock|unlocks|unlocked|elevate|elevated|journey|seamless|seamlessly|effortless|powerful|welcome(?!\s+back)|discover|embark|unleash|ignite|magic|revolutionary|delve|supercharge|harness|leverage|next-level|cutting-edge|best-in-class|game-changer|learn more|click here|sign up|subscribe|exciting|amazing|incredible)\b""",
    RegexOption.IGNORE_CASE,
  )

  @Test
  fun noString_usesHypeOrGamifiedWords() {
    StringsXml.values.forEach { (name, raw) ->
      val shown = StringsXml.shown(name)
      val hit = banned.find(shown)
      assertWithMessage("string '$name' contains slop word '${hit?.value}': $shown").that(hit).isNull()
    }
  }

  @Test
  fun noString_usesAnExclamationMark() {
    StringsXml.values.forEach { (name, _) ->
      val shown = StringsXml.shown(name)
      assertWithMessage("string '$name' contains '!': $shown").that(shown.contains('!')).isFalse()
    }
  }
}
