package com.mordin.samathascope.practice.tower

import com.google.common.truth.Truth.assertThat
import kotlin.math.abs
import org.junit.Test

class TowerBaseTest {

  @Test
  fun slab_isLowAndFlatOnTop_whereTheStonesStand() {
    val base = TowerBase(seed = 3L)
    val top = base.slab.maxOf { it.y }
    assertThat(top).isEqualTo(TowerGame.PLINTH_TOP)
    val flat = base.slab.filter { it.y == top }
    // The flat top spans nearly the whole plinth.
    assertThat(flat.maxOf { it.x } - flat.minOf { it.x }).isGreaterThan(TowerGame.PLINTH_WIDTH * 0.75)
    assertThat(base.slab.minOf { it.y }).isEqualTo(0.0)
  }

  @Test
  fun pebbles_neverRiseAboveTheSlab_andHideItsFoot() {
    val base = TowerBase(seed = 11L)
    for (p in base.back + base.front) {
      assertThat(p.outline.maxOf { it.y }).isAtMost(TowerGame.PLINTH_TOP)
      assertThat(p.outline.minOf { it.y }).isAtLeast(-0.02)
    }
    // Along the slab's foot there are pebbles in front of it.
    assertThat(base.front.count { abs(it.x) < TowerBase.SLAB_HALF_WIDTH }).isAtLeast(TowerBase.FRONT_PEBBLES - 1)
    // And both sides have a heap.
    assertThat(base.back.count { it.x < -TowerBase.SLAB_HALF_WIDTH }).isAtLeast(10)
    assertThat(base.back.count { it.x > TowerBase.SLAB_HALF_WIDTH }).isAtLeast(10)
  }

  @Test
  fun ferns_growBesideTheSlab_notWhereStonesLand() {
    val base = TowerBase(seed = 5L)
    for (s in base.sprigs) assertThat(abs(s.x)).isGreaterThan(TowerBase.SLAB_HALF_WIDTH)
  }

  @Test
  fun aSeed_alwaysGivesTheSameBase() {
    val a = TowerBase(seed = 8L)
    val b = TowerBase(seed = 8L)
    assertThat(a.back.map { it.outline }).isEqualTo(b.back.map { it.outline })
    assertThat(a.sprigs.map { it.x }).isEqualTo(b.sprigs.map { it.x })
  }
}
