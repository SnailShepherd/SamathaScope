package com.mordin.samathascope.practice.fern

import com.google.common.truth.Truth.assertThat
import kotlin.math.hypot
import org.junit.Test

class CrozierFernTest {

  private val width = 1080f
  private val height = 2340f
  private val dp = 2.75f
  private val centreX = width * CrozierFern.CENTRE_X
  private val centreY = height * CrozierFern.CENTRE_Y

  private fun segments(fern: CrozierFern, w: Float = width, h: Float = height): List<CrozierFern.Segment> =
    ArrayList<CrozierFern.Segment>().also { fern.visibleSegments(w, h, it, dp) }

  private fun windy(seed: Long = 3L): FernSprings = FernSprings(seed).apply { repeat(20 * 60) { step(1.0 / 60, 1.0) } }

  @Test
  fun theCentreStaysStill_throughTheZoom_inFullWind() {
    val fern = CrozierFern(1L).apply { springs = windy() }
    for (z in listOf(0.0, 3.3, 10.7, 500.25)) {
      fern.setZoom(z)
      val rachis = segments(fern).filter { it.kind == CrozierFern.RACHIS }
      val innermost = rachis.last()
      assertThat(hypot(innermost.x1 - centreX, innermost.y1 - centreY).toDouble()).isLessThan(4.0)
      val (fx, fy) = fern.focusOnScreen(width, height)
      assertThat(fx).isWithin(1e-6).of(centreX.toDouble())
      assertThat(fy).isWithin(1e-6).of(centreY.toDouble())
    }
  }

  @Test
  fun theWind_flexesTheTurnsAroundTheCentre_whileTheRootStaysPut() {
    val still = CrozierFern(1L)
    val a = segments(still).filter { it.kind == CrozierFern.RACHIS }.map { it.copy() }.associateBy { it.id }
    val springs = FernSprings(3L)
    val blown = CrozierFern(1L).apply { this.springs = springs }
    var peakTurns = 0.0
    var peakRoot = 0.0
    repeat(30 * 20) {
      repeat(3) { springs.step(1.0 / 60, 1.0) }
      for (s in segments(blown).filter { it.kind == CrozierFern.RACHIS }) {
        val twin = a[s.id] ?: continue
        val moved = hypot(s.x1 - twin.x1, s.y1 - twin.y1).toDouble()
        val r = hypot(twin.x1 - centreX, twin.y1 - centreY) / width
        if (twin.y1 > height * 0.9f) peakRoot = maxOf(peakRoot, moved)
        if (r < 0.6) peakTurns = maxOf(peakTurns, moved)
      }
    }
    println("peak sway: turns ${peakTurns} px, near the bottom edge ${peakRoot} px")
    assertThat(peakTurns).isGreaterThan(8.0)
    assertThat(peakRoot).isLessThan(peakTurns * 0.15)
  }

  @Test
  fun theCoilOpensExactlyIntoTheSessionFrond() {
    val open = CrozierFern(7L)
    val almost = CrozierFern(7L).apply { unfurl = 1.0 - 1e-9 }
    val a = segments(open).filter { it.kind == CrozierFern.RACHIS }.associateBy { it.id }
    val b = segments(almost).filter { it.kind == CrozierFern.RACHIS && it.lengthPx > 2f }
    assertThat(b.size).isGreaterThan(50)
    for (s in b) {
      val twin = a[s.id] ?: continue
      assertThat(hypot(s.x1 - twin.x1, s.y1 - twin.y1).toDouble()).isLessThan(0.5)
    }
    val (fx, fy) = almost.focusOnScreen(width, height)
    assertThat(hypot(fx - centreX, fy - centreY)).isLessThan(0.5)
  }

  @Test
  fun theFiddlehead_startsOnTheBottomEdge_andRisesToTheStillPoint() {
    val fern = CrozierFern(2L)
    var lastY = Double.MAX_VALUE
    for (k in 0..20) {
      fern.unfurl = k / 20.0
      val (fx, fy) = fern.focusOnScreen(width, height)
      if (k == 0) assertThat(fy).isGreaterThan(height * 0.75)
      assertThat(fy).isLessThan(lastY)
      lastY = fy
      if (k == 20) assertThat(fx).isWithin(1e-6).of(centreX.toDouble())
    }
    assertThat(lastY).isWithin(1e-6).of(centreY.toDouble())
    // The tight coil, drawn, sits low on the screen.
    fern.unfurl = 0.0
    val coil = segments(fern).filter { it.kind == CrozierFern.RACHIS && it.y0 < height }
    assertThat(coil.minOf { minOf(it.y0, it.y1) }).isGreaterThan(height * 0.6f)
  }

  @Test
  fun branchesKeepTheirIds_andDriftOutward_asTheZoomRuns() {
    val fern = CrozierFern(4L)
    fern.setZoom(5.0)
    // Segments are pooled: copy them to keep them past the next call.
    val before = segments(fern).filter { it.kind == CrozierFern.PINNA }.map { it.copy() }.groupBy { it.id }
    fern.setZoom(5.3)
    val after = segments(fern).filter { it.kind == CrozierFern.PINNA }.groupBy { it.id }
    val shared = before.keys.intersect(after.keys)
    assertThat(shared.size).isGreaterThan(100)
    var outward = 0
    for (id in shared) {
      val s0 = before.getValue(id).first()
      val s1 = after.getValue(id).first()
      if (hypot(s1.x0 - centreX, s1.y0 - centreY) > hypot(s0.x0 - centreX, s0.y0 - centreY)) outward++
    }
    assertThat(outward.toDouble() / shared.size).isGreaterThan(0.95)
  }

  @Test
  fun asTheyFlowOutward_branchesAndLeavesOnlyGrow() {
    val fern = CrozierFern(6L)
    var z = 0.0
    var checked = 0
    while (z < 20.0) {
      fern.setZoom(z)
      val before = segments(fern).filter { it.kind != CrozierFern.RACHIS }.associate { it.id to it.sizePx }
      fern.setZoom(z + 0.05)
      for (s in segments(fern)) {
        if (s.kind == CrozierFern.RACHIS) continue
        val was = before[s.id] ?: continue
        assertThat(s.sizePx).isAtLeast(was * 0.999f)
        checked++
      }
      z += 0.37
    }
    assertThat(checked).isGreaterThan(10_000)
  }

  @Test
  fun eachNodesPinnae_areUnmirrored_theOuterLonger() {
    // In the spiral; along the stalk the long side follows its bends.
    val pinnae = segments(CrozierFern(9L)).filter { it.kind == CrozierFern.PINNA }
      .filter { hypot(it.x0 - centreX, it.y0 - centreY) < width * 0.35f }.groupBy { it.parentId }
    var pairs = 0
    for ((_, chains) in pinnae) {
      val byId = chains.groupBy { it.id }.values.map { it.first() }
      if (byId.size != 2) continue
      pairs++
      val (long, short) = byId.sortedByDescending { it.sizePx }
      assertThat(long.sizePx / short.sizePx).isGreaterThan(1.8f)
      // They leave the rachis at different points, not as a pair.
      assertThat(hypot(long.x0 - short.x0, long.y0 - short.y0)).isGreaterThan(long.sizePx * 0.02f)
    }
    assertThat(pairs).isGreaterThan(30)
  }

  @Test
  fun theSegmentBudget_holdsOnPhonesAndTablets() {
    for ((w, h) in listOf(1080f to 2340f, 720f to 1600f, 1600f to 2560f, 2560f to 1600f)) {
      for (u in listOf(0.0, 0.5, 1.0)) {
        val fern = CrozierFern(5L).apply { unfurl = u; setZoom(12.5) }
        val n = segments(fern, w, h).size
        assertThat(n).isGreaterThan(500)
        assertThat(n).isLessThan(CrozierFern.MAX_SEGMENTS)
      }
    }
  }
}
