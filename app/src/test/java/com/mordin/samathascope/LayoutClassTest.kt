package com.mordin.samathascope

import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LayoutClassTest {
  @Test
  fun phoneUpright_isCompact_withTopTabs() {
    val phone = LayoutClass.of(360.dp, 760.dp, fontScale = 1f)
    assertThat(phone.width).isEqualTo(WidthClass.COMPACT)
    assertThat(phone.shortHeight).isFalse()
    assertThat(phone.sideBySide).isFalse()
    assertThat(usesNavigationRail(phone)).isFalse()
  }

  @Test
  fun smallPhone_isCompact() {
    assertThat(LayoutClass.of(320.dp, 600.dp, fontScale = 1f).width).isEqualTo(WidthClass.COMPACT)
  }

  @Test
  fun phoneOnItsSide_isShort_sideBySide_withRail() {
    val sideways = LayoutClass.of(760.dp, 330.dp, fontScale = 1f)
    assertThat(sideways.shortHeight).isTrue()
    assertThat(sideways.sideBySide).isTrue()
    assertThat(usesNavigationRail(sideways)).isTrue()
  }

  @Test
  fun tabletUpright_isMedium_stacked_withRail() {
    val tablet = LayoutClass.of(800.dp, 1_200.dp, fontScale = 1f)
    assertThat(tablet.width).isEqualTo(WidthClass.MEDIUM)
    assertThat(tablet.sideBySide).isFalse()
    assertThat(usesNavigationRail(tablet)).isTrue()
  }

  @Test
  fun tabletOnItsSide_isExpanded_sideBySide() {
    val tablet = LayoutClass.of(1_280.dp, 800.dp, fontScale = 1f)
    assertThat(tablet.width).isEqualTo(WidthClass.EXPANDED)
    assertThat(tablet.shortHeight).isFalse()
    assertThat(tablet.sideBySide).isTrue()
  }

  @Test
  fun breakpoints_matchMaterial() {
    assertThat(LayoutClass.of(599.dp, 900.dp, 1f).width).isEqualTo(WidthClass.COMPACT)
    assertThat(LayoutClass.of(600.dp, 900.dp, 1f).width).isEqualTo(WidthClass.MEDIUM)
    assertThat(LayoutClass.of(839.dp, 900.dp, 1f).width).isEqualTo(WidthClass.MEDIUM)
    assertThat(LayoutClass.of(840.dp, 900.dp, 1f).width).isEqualTo(WidthClass.EXPANDED)
    assertThat(LayoutClass.of(400.dp, 479.dp, 1f).shortHeight).isTrue()
    assertThat(LayoutClass.of(400.dp, 480.dp, 1f).shortHeight).isFalse()
  }

  @Test
  fun shortNarrowPane_stacks_notSideBySide() {
    // Half of a split screen: short but COMPACT width — two columns would be unreadably narrow.
    val pane = LayoutClass.of(360.dp, 400.dp, fontScale = 1f)
    assertThat(pane.shortHeight).isTrue()
    assertThat(pane.sideBySide).isFalse()
    assertThat(usesNavigationRail(pane)).isTrue()
  }

  @Test
  fun largeFont_fromOneAndAHalf() {
    assertThat(LayoutClass.of(360.dp, 760.dp, fontScale = 1.3f).largeFont).isFalse()
    assertThat(LayoutClass.of(360.dp, 760.dp, fontScale = 1.5f).largeFont).isTrue()
  }
}
