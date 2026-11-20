package com.mordin.samathascope.practice.tower

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class InkTowerTest {

  @Test
  fun ridges_haveRealPeaks_andDifferEveryLayer() {
    val a = InkRidges.heights(seed = 1L, peaks = 3, samples = 200)
    val b = InkRidges.heights(seed = 2L, peaks = 3, samples = 200)
    // Proper mountains: tall somewhere, low somewhere else, never wild.
    assertThat(a.max()).isGreaterThan(0.6f)
    assertThat(a.min()).isLessThan(0.35f)
    assertThat(a.max()).isLessThan(1.4f)
    // Two layers never share a silhouette.
    val difference = a.indices.maxOf { kotlin.math.abs(a[it] - b[it]) }
    assertThat(difference).isGreaterThan(0.2f)
    // And a seed always gives the same line, so a rebuilt backdrop looks the same.
    assertThat(InkRidges.heights(1L, 3, 200).toList()).isEqualTo(a.toList())
  }

  @Test
  fun vines_climbFromThePlinth_stayOnTheTower_andFork() {
    val vines = VineField(seed = 5L)
    vines.ensure(topY = 4.0)
    assertThat(vines.shoots.size).isGreaterThan(VineField.ROOTS) // Some shoots forked.
    for (shoot in vines.shoots) {
      assertThat(shoot.x.all { kotlin.math.abs(it) <= VineField.LIMIT + 1e-9 }).isTrue()
      // Path length grows along every shoot, so growth reveals it from the root outwards.
      assertThat(shoot.s.zipWithNext().all { (p, q) -> q > p }).isTrue()
    }
    val mains = vines.shoots.take(VineField.ROOTS)
    assertThat(mains.all { it.y.first() == TowerGame.PLINTH_TOP && it.y.last() >= 4.0 }).isTrue()
  }

  @Test
  fun vines_areTheSame_however_farTheyAreGenerated() {
    // Shapes must not change as the tower grows and more vine is generated.
    val once = VineField(seed = 9L).apply { ensure(3.0) }
    val inSteps = VineField(seed = 9L).apply { ensure(1.0); ensure(2.0); ensure(3.0) }
    val first = once.shoots.first()
    val second = inSteps.shoots.first()
    val n = minOf(first.x.size, second.x.size)
    assertThat(first.x.take(n)).isEqualTo(second.x.take(n))
  }
}
