package com.mordin.samathascope.practice.tree

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FractalTreeTest {

  private val width = 1080f
  private val height = 1600f

  @Test
  fun rebase_keepsThePictureInPlace() {
    val tree = FractalTree(seed = 42L)
    repeat(30) { tree.advance(0.3) } // Let the camera settle onto the path.
    val before = tree.focusChildTipOnScreen(width, height)
    val segmentsBefore = ArrayList<FractalTree.Segment>().also { tree.visibleSegments(width, height, it) }

    tree.rebase()

    // The followed child became the origin; its tip must not move on screen.
    val after = tree.focusRootTipOnScreen(width, height)
    assertThat(after.first).isWithin(1e-3).of(before.first)
    assertThat(after.second).isWithin(1e-3).of(before.second)

    // Every branch still drawn after the rebase was drawn at the same place before it.
    val segmentsAfter = ArrayList<FractalTree.Segment>().also { tree.visibleSegments(width, height, it) }
    val beforeBySeed = segmentsBefore.associateBy { it.seed }
    val common = segmentsAfter.filter { it.seed in beforeBySeed }
    assertThat(common.size).isGreaterThan(50)
    for (s in common) {
      val b = beforeBySeed.getValue(s.seed)
      assertThat(s.x0.toDouble()).isWithin(0.01).of(b.x0.toDouble())
      assertThat(s.y1.toDouble()).isWithin(0.01).of(b.y1.toDouble())
    }
  }

  @Test
  fun sameSeed_drawsTheSameTree() {
    val a = ArrayList<FractalTree.Segment>().also { FractalTree(7L).visibleSegments(width, height, it) }
    val b = ArrayList<FractalTree.Segment>().also { FractalTree(7L).visibleSegments(width, height, it) }
    assertThat(a).isEqualTo(b)
    val c = ArrayList<FractalTree.Segment>().also { FractalTree(8L).visibleSegments(width, height, it) }
    assertThat(c).isNotEqualTo(a)
  }

  @Test
  fun zoomingTwentyMinutes_neverRunsOutOfTree_andStaysBounded() {
    val tree = FractalTree(seed = 3L)
    val segments = ArrayList<FractalTree.Segment>()
    var maxSegments = 0
    repeat(20 * 60 * 30) { frame -> // 20 minutes at 30 fps.
      tree.advance(1.0 / 30.0)
      if (frame % 300 == 0) {
        tree.visibleSegments(width, height, segments)
        maxSegments = maxOf(maxSegments, segments.size)
        assertThat(segments.size).isGreaterThan(500)
      }
    }
    // 2x per 20 s with child ratios of 0.64..0.78: roughly one rebase every 6..14 s.
    assertThat(tree.rebaseCount).isIn(com.google.common.collect.Range.closed(80, 200))
    assertThat(maxSegments).isAtMost(FractalTree.MAX_SEGMENTS)
    assertThat(tree.cameraZoom).isLessThan(FractalTree.REFERENCE_LENGTH / FractalTree.MIN_CHILD_RATIO * 2)
  }

  @Test
  fun thousandsOfRebases_produceNoNaNOrDrift() {
    val tree = FractalTree(seed = 99L)
    // Zoom 1.25x per call, faster than real time, so rebases happen about every other call.
    repeat(3_000) { tree.advance(1.0, zoomPerSec = kotlin.math.ln(1.25)) }
    assertThat(tree.rebaseCount).isGreaterThan(1_000)
    assertThat(tree.cameraZoom.isFinite()).isTrue()
    assertThat(tree.displayRootLength).isLessThan(20.0)
    repeat(200) { tree.advance(0.1) }
    val segments = ArrayList<FractalTree.Segment>().also { tree.visibleSegments(width, height, it) }
    assertThat(segments).isNotEmpty()
    segments.forEach {
      assertThat(it.x0.isFinite() && it.y0.isFinite() && it.x1.isFinite() && it.y1.isFinite()).isTrue()
    }
  }

  @Test
  fun segmentCap_isRespected() {
    val segments = ArrayList<FractalTree.Segment>()
    FractalTree(1L).visibleSegments(4000f, 4000f, segments, maxSegments = 100)
    assertThat(segments.size).isAtMost(100)
  }
}
