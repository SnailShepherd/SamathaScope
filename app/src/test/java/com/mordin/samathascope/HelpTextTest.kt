package com.mordin.samathascope

import com.google.common.truth.Truth.assertWithMessage
import java.io.File
import org.junit.Test

/**
 * Help that is wrong teaches the user not to trust the app. These claims were true once and are not
 * now (critique of 6 December 2026, finding 2); this keeps them from coming back. When a setting or
 * a rule changes, search Learn (`learn_*`) and the Guide (`guide_*`, `practice_guide_*`) for it.
 */
class HelpTextTest {

  private val strings: String = listOf("src/main/res/values/strings.xml", "app/src/main/res/values/strings.xml")
    .map(::File)
    .first { it.exists() }
    .readText()

  @Test
  fun helpText_makesNoClaimsTheAppHasOutgrown() {
    val outgrown = mapOf(
      "Session card" to "the feedback source is chosen in Settings, and there is no Session card",
      "dashboard audio" to "the feedback source drives the scenes as well as the sound",
      "speed is set in Settings" to "the blossom speed setting was removed",
      "few top stones" to "only the top stone can fall (LIVE_STONES = 1)",
      "old ratios" to "app history, not something a reader has seen",
      "zooms at one" to "the fern's leaflets change with the state; it doesn't zoom at one pace",
    )
    outgrown.forEach { (phrase, why) ->
      assertWithMessage("strings.xml says \"$phrase\", but $why").that(strings.contains(phrase, ignoreCase = true)).isFalse()
    }
  }
}
