package com.mordin.samathascope

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/**
 * A number and its unit never part at a line break: "20 s" split across two lines in the
 * short-calibration note (critique of 7 December 2026, finding 6). Every unit after a number or a
 * format argument takes a no-break space (U+00A0), in strings.xml and its plurals alike.
 */
class UnitSpacingTest {

  @Test
  fun units_takeANoBreakSpace() {
    val plain = Regex("""(\d|%\d\$[ds]|%[ds]) (s|min|ms|dB|Hz)(?![A-Za-z])""")
    val texts = Regex("""<(string|item)( name="([^"]+)")?[^>]*>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)
    texts.findAll(StringsXml.raw).forEach { match ->
      val name = match.groupValues[3].ifEmpty { "a plural item" }
      val found = plain.find(match.groupValues[4])
      assertWithMessage("$name has a plain space before a unit: \"${found?.value}\"").that(found).isNull()
    }
  }
}
