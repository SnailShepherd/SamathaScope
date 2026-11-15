package com.mordin.samathascope.practice.tree

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class BlossomTest {

  @Test
  fun fullBlossomAtTheThreshold_budsWellBelowIt() {
    assertThat(TreeScene.blossomDensity(calm = 0.6, threshold = 0.6)).isWithin(1e-9).of(TreeScene.MAX_BLOSSOM)
    assertThat(TreeScene.blossomDensity(calm = 0.9, threshold = 0.6)).isWithin(1e-9).of(TreeScene.MAX_BLOSSOM)
    assertThat(TreeScene.blossomDensity(calm = 0.3, threshold = 0.6)).isWithin(1e-9).of(TreeScene.MIN_BLOSSOM)
    val half = TreeScene.blossomDensity(calm = 0.475, threshold = 0.6)
    assertThat(half).isWithin(0.01).of((TreeScene.MIN_BLOSSOM + TreeScene.MAX_BLOSSOM) / 2)
  }

  @Test
  fun lowerThreshold_bringsBlossomSooner() {
    assertThat(TreeScene.blossomDensity(calm = 0.5, threshold = 0.4))
      .isGreaterThan(TreeScene.blossomDensity(calm = 0.5, threshold = 0.8))
  }
}
