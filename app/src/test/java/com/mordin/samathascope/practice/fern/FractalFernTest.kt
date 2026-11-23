package com.mordin.samathascope.practice.fern

import com.google.common.truth.Truth.assertThat
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Test

class FractalFernTest {

  private val width = 1080f
  private val height = 2200f

  private fun segmentsAt(fern: FractalFern, phase: Double, sway: (Double, Long) -> Double = { _, _ -> 0.0 }): List<FractalFern.Segment> {
    fern.setPhase(phase)
    return ArrayList<FractalFern.Segment>().also { fern.visibleSegments(width, height, it, swayAt = sway) }
  }

  /** Every clearly visible segment of [a] has a twin in [b] at the same place, with the same key. */
  private fun assertSamePicture(a: List<FractalFern.Segment>, b: List<FractalFern.Segment>) {
    val visible = a.filter { it.lengthPx > 4f && it.onScreen() }
    assertThat(visible.size).isGreaterThan(300)
    for (s in visible) {
      val twin = b.firstOrNull {
        abs(it.x0 - s.x0) < 0.05f && abs(it.y0 - s.y0) < 0.05f && abs(it.x1 - s.x1) < 0.05f && abs(it.y1 - s.y1) < 0.05f &&
          abs(it.cx - s.cx) < 0.05f && abs(it.cy - s.cy) < 0.05f
      }
      assertThat(twin).isNotNull()
      assertThat(twin!!.key).isEqualTo(s.key)
      // The id must survive the loop restart too, or remembered flowers would jump.
      assertThat(twin.id).isEqualTo(s.id)
    }
  }

  private fun FractalFern.Segment.onScreen() =
    minOf(x0, x1) > 0f && maxOf(x0, x1) < width && minOf(y0, y1) > 0f && maxOf(y0, y1) < height

  @Test
  fun endOfCycle_isTheSamePictureAsItsStart() {
    for (seed in listOf(1L, 42L, 0x7EEL, 2026L)) {
      val fern = FractalFern(seed)
      // The last frame of a cycle against the first frame of the next one.
      fern.advance(fern.cycleSeconds(FractalFern.DEFAULT_ZOOM_PER_SEC) - 1e-6)
      val end = segmentsAt(fern, fern.cyclePhase)
      fern.advance(2e-6)
      assertThat(fern.cycles).isEqualTo(1)
      val start = segmentsAt(fern, fern.cyclePhase)
      assertSamePicture(start, end)
      assertSamePicture(end, start)
    }
  }

  @Test
  fun swayOnSmallTwigs_keepsTheLoopSeamless() {
    val fern = FractalFern(5L)
    val sway = { lengthPx: Double, key: Long ->
      if (lengthPx > FractalFern.SWAY_MAX_PX) 0.0 else 0.03 * sin(1.7 + FractalFern.unit(key, 9) * 6.0)
    }
    fern.advance(fern.cycleSeconds(FractalFern.DEFAULT_ZOOM_PER_SEC) - 1e-6)
    val end = segmentsAt(fern, fern.cyclePhase, sway)
    fern.advance(2e-6)
    assertSamePicture(segmentsAt(fern, fern.cyclePhase, sway), end)
  }

  @Test
  fun zoomCentre_staysAtTheAnchor() {
    val fern = FractalFern(9L)
    for (phase in listOf(0.0, 0.3, 0.77)) {
      fern.setPhase(phase)
      val (x, y) = fern.fixedPointOnScreen(width, height)
      assertThat(x).isWithin(1e-6).of(width * FractalFern.ANCHOR_X)
      assertThat(y).isWithin(1e-6).of(height * FractalFern.ANCHOR_Y)
    }
  }

  @Test
  fun zoomIsSmoothAndConstant() {
    val fern = FractalFern(11L)
    val rate = FractalFern.DEFAULT_ZOOM_PER_SEC
    // Zoom grows by exactly exp(rate * dt) between frames, except across the seamless wrap.
    var previous = fern.cameraZoom
    var wraps = 0
    repeat(30 * 120) {
      fern.advance(1.0 / 30.0)
      val ratio = fern.cameraZoom / previous
      if (ratio < 1.0) wraps++ else assertThat(ratio).isWithin(1e-9).of(kotlin.math.exp(rate / 30.0))
      previous = fern.cameraZoom
    }
    assertThat(wraps).isEqualTo(fern.cycles)
    assertThat(fern.cycles).isAtLeast(3)
  }

  @Test
  fun sameSeed_drawsTheSameFern() {
    val a = segmentsAt(FractalFern(7L), 0.4)
    val b = segmentsAt(FractalFern(7L), 0.4)
    assertThat(a).isEqualTo(b)
    assertThat(segmentsAt(FractalFern(8L), 0.4)).isNotEqualTo(a)
  }

  @Test
  fun everyPhase_isFullOfDetail_andWithinTheCap() {
    for (seed in 0L until 12L) {
      val fern = FractalFern(seed)
      for (step in 0..10) {
        val segments = segmentsAt(fern, step / 10.0)
        assertThat(segments.size).isGreaterThan(400)
        assertThat(segments.size).isLessThan(FractalFern.MAX_SEGMENTS)
      }
    }
  }

  @Test
  fun segmentCap_isRespected() {
    val segments = ArrayList<FractalFern.Segment>()
    FractalFern(1L).visibleSegments(4000f, 4000f, segments, maxSegments = 100)
    assertThat(segments.size).isAtMost(100)
  }

  @Test
  fun hoursOfZoom_produceNoNaN() {
    val fern = FractalFern(99L)
    repeat(3 * 60 * 60) { fern.advance(1.0) }
    val segments = segmentsAt(fern, fern.cyclePhase)
    assertThat(segments).isNotEmpty()
    segments.forEach {
      assertThat(it.x0.isFinite() && it.y0.isFinite() && it.x1.isFinite() && it.y1.isFinite()).isTrue()
    }
  }

  @Test
  fun branchIds_stayTheSameAsTheZoomRuns() {
    val fern = FractalFern(13L)
    val before = segmentsAt(fern, fern.cyclePhase).associateBy { it.id }
    fern.advance(1.0 / 30.0)
    val after = segmentsAt(fern, fern.cyclePhase)
    // One frame later almost every branch is still there, under the same id.
    val kept = after.count { it.id in before }
    assertThat(kept.toDouble() / after.size).isGreaterThan(0.9)
    assertThat(after.map { it.id }.toSet().size).isEqualTo(after.size) // Ids are unique.
  }
}
