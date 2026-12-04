package com.mordin.samathascope.practice.fern

import org.junit.Assume.assumeTrue
import org.junit.Test

/** Rough per-frame cost of the model and the painter, on the JVM. Runs only with FERN_TIMING set. */
class FernTimingTest {
  @Test
  fun timeAFrame() {
    assumeTrue(System.getenv("FERN_TIMING") != null)
    // At the start, and two hours into a session (the zoom runs at about half a node a second):
    // only what is on screen is built, so the cost stays the same.
    for (start in listOf(0.0, 4000.0)) timeFrom(start)
  }

  private fun timeFrom(start: Double) {
    val w = 1080f
    val h = 2340f
    val dp = 2.75f
    val fern = CrozierFern(FernMath.mix(1L, 0x7EE)).apply { springs = FernSprings(1L) }
    fern.setZoom(start)
    val springs = fern.springs!!
    val segs = ArrayList<CrozierFern.Segment>()
    val painter = FernPainter()
    val n0 = 20_000
    var ages = IntArray(n0) { -1 }
    val golden = BooleanArray(n0)
    val lush = FloatArray(n0) { 0.6f }
    val youth = FloatArray(n0) { 1f }
    val memory = FlowerMemory()
    var tModel = 0L
    var tMemory = 0L
    var tPaint = 0L
    var tSprings = 0L
    val frames = 400
    for (f in 0 until frames + 100) {
      val a = System.nanoTime()
      repeat(3) { springs.step(1.0 / 60, 0.5) }
      fern.advance(0.05)
      val b = System.nanoTime()
      fern.visibleSegments(w, h, segs, dp)
      val c = System.nanoTime()
      memory.beginFrame()
      for (i in segs.indices) {
        val s = segs[i]
        if (s.kind == CrozierFern.PINNA || s.kind == CrozierFern.PINNULE) ages[i] = memory.flowerAge(s.id, 0.5, 0.2, false, 0.5f)
        else if (s.kind == CrozierFern.LEAFLET) lush[i] = memory.traitOf(s.parentId, 0.5f)
      }
      val d = System.nanoTime()
      painter.paint(segs, ages, golden, lush, lush, youth, dp)
      val e = System.nanoTime()
      if (f >= 100) {
        tSprings += b - a
        tModel += c - b
        tMemory += d - c
        tPaint += e - d
      }
    }
    println(
      "from zoom $start: segments=${segs.size} vertices=${painter.leaves.vertexCount} per frame ms: springs=${tSprings / 1e6 / frames} " +
        "model=${tModel / 1e6 / frames} memory=${tMemory / 1e6 / frames} paint=${tPaint / 1e6 / frames}",
    )
  }
}
