package com.mordin.samathascope.practice.tree

import com.google.common.truth.Truth.assertThat
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Test

class FractalTreeTest {

  private val width = 1080f
  private val height = 2200f

  private fun segmentsAt(tree: FractalTree, phase: Double, sway: (Double, Long) -> Double = { _, _ -> 0.0 }): List<FractalTree.Segment> {
    tree.setPhase(phase)
    return ArrayList<FractalTree.Segment>().also { tree.visibleSegments(width, height, it, swayAt = sway) }
  }

  /** Every clearly visible segment of [a] has a twin in [b] at the same place, with the same key. */
  private fun assertSamePicture(a: List<FractalTree.Segment>, b: List<FractalTree.Segment>) {
    val visible = a.filter { it.lengthPx > 4f && it.onScreen() }
    assertThat(visible.size).isGreaterThan(300)
    for (s in visible) {
      val twin = b.firstOrNull {
        abs(it.x0 - s.x0) < 0.05f && abs(it.y0 - s.y0) < 0.05f && abs(it.x1 - s.x1) < 0.05f && abs(it.y1 - s.y1) < 0.05f &&
          abs(it.cx - s.cx) < 0.05f && abs(it.cy - s.cy) < 0.05f
      }
      assertThat(twin).isNotNull()
      assertThat(twin!!.key).isEqualTo(s.key)
    }
  }

  private fun FractalTree.Segment.onScreen() =
    minOf(x0, x1) > 0f && maxOf(x0, x1) < width && minOf(y0, y1) > 0f && maxOf(y0, y1) < height

  @Test
  fun endOfCycle_isTheSamePictureAsItsStart() {
    for (seed in listOf(1L, 42L, 0x7EEL, 2026L)) {
      val tree = FractalTree(seed)
      val start = segmentsAt(tree, 0.0)
      val end = segmentsAt(tree, 1.0)
      assertSamePicture(start, end)
      assertSamePicture(end, start)
    }
  }

  @Test
  fun swayOnSmallTwigs_keepsTheLoopSeamless() {
    val tree = FractalTree(5L)
    val sway = { lengthPx: Double, key: Long ->
      if (lengthPx > FractalTree.SWAY_MAX_PX) 0.0 else 0.03 * sin(1.7 + FractalTree.unit(key, 9) * 6.0)
    }
    assertSamePicture(segmentsAt(tree, 0.0, sway), segmentsAt(tree, 1.0, sway))
  }

  @Test
  fun zoomCentre_staysInTheMiddleOfTheScreen() {
    val tree = FractalTree(9L)
    for (phase in listOf(0.0, 0.3, 0.77)) {
      tree.setPhase(phase)
      val (x, y) = tree.fixedPointOnScreen(width, height)
      assertThat(x).isWithin(1e-6).of(width / 2.0)
      assertThat(y).isWithin(1e-6).of(height / 2.0)
    }
  }

  @Test
  fun zoomIsSmoothAndConstant() {
    val tree = FractalTree(11L)
    val rate = FractalTree.DEFAULT_ZOOM_PER_SEC
    // Zoom grows by exactly exp(rate * dt) between frames, except across the seamless wrap.
    var previous = tree.cameraZoom
    var wraps = 0
    repeat(30 * 120) {
      tree.advance(1.0 / 30.0)
      val ratio = tree.cameraZoom / previous
      if (ratio < 1.0) wraps++ else assertThat(ratio).isWithin(1e-9).of(kotlin.math.exp(rate / 30.0))
      previous = tree.cameraZoom
    }
    assertThat(wraps).isEqualTo(tree.cycles)
    assertThat(tree.cycles).isAtLeast(3)
  }

  @Test
  fun sameSeed_drawsTheSameTree() {
    val a = segmentsAt(FractalTree(7L), 0.4)
    val b = segmentsAt(FractalTree(7L), 0.4)
    assertThat(a).isEqualTo(b)
    assertThat(segmentsAt(FractalTree(8L), 0.4)).isNotEqualTo(a)
  }

  @Test
  fun everyPhase_isFullOfDetail_andWithinTheCap() {
    for (seed in 0L until 12L) {
      val tree = FractalTree(seed)
      for (step in 0..10) {
        val segments = segmentsAt(tree, step / 10.0)
        assertThat(segments.size).isGreaterThan(400)
        assertThat(segments.size).isLessThan(FractalTree.MAX_SEGMENTS)
      }
    }
  }

  @Test
  fun segmentCap_isRespected() {
    val segments = ArrayList<FractalTree.Segment>()
    FractalTree(1L).visibleSegments(4000f, 4000f, segments, maxSegments = 100)
    assertThat(segments.size).isAtMost(100)
  }

  @Test
  fun hoursOfZoom_produceNoNaN() {
    val tree = FractalTree(99L)
    repeat(3 * 60 * 60) { tree.advance(1.0) }
    val segments = segmentsAt(tree, tree.cyclePhase)
    assertThat(segments).isNotEmpty()
    segments.forEach {
      assertThat(it.x0.isFinite() && it.y0.isFinite() && it.x1.isFinite() && it.y1.isFinite()).isTrue()
    }
  }
}
