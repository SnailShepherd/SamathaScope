package com.mordin.samathascope

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/**
 * Help that is wrong teaches the user not to trust the app. These claims were true once and are not
 * now (critique of 6 December 2026, finding 2); this keeps them from coming back. When a setting or
 * a rule changes, search Learn (`learn_*`) and the Guide (`guide_*`, `practice_guide_*`) for it.
 */
class HelpTextTest {

  private val strings: String = StringsXml.raw

  /** Only what a person reads: the values, not the names. */
  private val shown: Map<String, String> = StringsXml.values.keys.associateWith { StringsXml.shown(it) }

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

  /** One name per thing (finding 6): a person sits; "session" is for exported files and data. */
  @Test
  fun everythingShown_saysSit_notSession() {
    shown.forEach { (name, text) ->
      assertWithMessage("$name says \"session\": \"$text\"").that(text.contains("session", ignoreCase = true)).isFalse()
    }
  }

  /** Filler that tells the reader nothing (finding 4), and words from older versions of the app. */
  @Test
  fun helpText_hasNoFiller() {
    val filler = mapOf(
      "simply" to "it is never simple to the person stuck",
      "perfectly normal" to "reassurance a reader didn't ask for",
      "for educational transparency" to "say what the number is for, not that it is educational",
      "deep dive" to "the card says what it is: \"Choose a metric\"",
      "pinna" to "the Guide says \"leaflets\", as a reader would",
      "replay" to "the one name is \"debug loop\"",
      "saved EEG" to "the one name is \"debug loop\"",
      "this repo" to "a reader has a phone, not the repository",
    )
    shown.forEach { (name, text) ->
      filler.forEach { (phrase, why) ->
        assertWithMessage("$name says \"$phrase\", but $why").that(text.contains(phrase, ignoreCase = true)).isFalse()
      }
    }
  }

  /**
   * One name per thing (critique of 7 December 2026, finding 2): one scale for the signal (good, fair,
   * poor, contaminated), "Face tension" for the muscle signal and "Mains hum" for the 50/60 Hz noise.
   */
  @Test
  fun signalWords_haveOneNameEach() {
    val outgrown = mapOf(
      "Frontal tension" to "the muscle signal is \"Face tension\"",
      "EMG proxy" to "the muscle signal is \"Face tension\"",
      "EMG reference" to "it is the \"Face tension reference\"",
      "Line noise" to "it is \"Mains hum\"",
      "Signal reliability" to "the signal is good, fair, poor or contaminated",
      "High confidence" to "the signal is good, fair, poor or contaminated",
      "Moderate confidence" to "the signal is good, fair, poor or contaminated",
      "Low confidence" to "the signal is good, fair, poor or contaminated",
      "Total artefact score" to "the metric is \"Artefact score\"",
      "Poor signal (" to "the headset's own number is \"Headset contact\"",
    )
    shown.forEach { (name, text) ->
      outgrown.forEach { (phrase, why) ->
        assertWithMessage("$name says \"$phrase\", but $why").that(text.contains(phrase, ignoreCase = true)).isFalse()
      }
    }
  }

  /** Learn and the Guide use commas, colons and full stops; no spaced em dashes. */
  @Test
  fun prose_hasNoEmDashes() {
    shown.forEach { (name, text) ->
      assertWithMessage("$name has an em dash: \"$text\"").that(text).doesNotContain("—")
    }
  }
}
