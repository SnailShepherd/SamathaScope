package com.mordin.samathascope

import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/**
 * The choice rows share their width out instead of shrinking one label: how many items fit per
 * row at a given width, and how the rest balance over the rows (8 December 2026).
 */
class ChoiceRowTest {

  @Test
  fun fourShortLabels_fitOneRowOnAPhone() {
    // 360 dp phone, 16 dp page padding: 328 dp of row, 8 dp spacing, 64 dp minimum per item.
    assertThat(choiceRowLayout(4, 328.dp, 64.dp, 8.dp)).isEqualTo(1 to 4)
  }

  @Test
  fun learnPages_wrapTwoByTwoSoFoundationsKeepsTheRowFont() {
    // With a 96 dp minimum, four pages no longer fit one 328 dp row: two rows of two, each
    // 160 dp wide, enough for "Foundations" at labelLarge without autoSize shrinking it.
    assertThat(choiceRowLayout(4, 328.dp, 96.dp, 8.dp)).isEqualTo(2 to 2)
    // At 320 dp the row is 288 dp: still two by two (140 dp each).
    assertThat(choiceRowLayout(4, 288.dp, 96.dp, 8.dp)).isEqualTo(2 to 2)
    // At font scale 1.5 the minimum grows with the text: 96 dp * 1.5 = 144 dp, still two by two.
    assertThat(choiceRowLayout(4, 328.dp, 144.dp, 8.dp)).isEqualTo(2 to 2)
  }

  @Test
  fun fiveOptions_balanceThreeAndTwoNotFourAndOne() {
    assertThat(choiceRowLayout(5, 328.dp, 96.dp, 8.dp)).isEqualTo(2 to 3)
  }

  @Test
  fun aSingleOption_neverSplits() {
    assertWithMessage("one option must stay one row").that(choiceRowLayout(1, 100.dp, 96.dp, 8.dp)).isEqualTo(1 to 1)
  }
}
