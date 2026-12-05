package com.mordin.samathascope.practice.fern

import com.google.common.truth.Truth.assertThat
import kotlin.math.hypot
import org.junit.Test

/**
 * While the session runs, no branch crosses another: rachis and pinnae (as drawn, each
 * quadratic link as two straight halves) only meet where one grows from the other.
 */
class FernOverlapTest {

  private class Line(val ax: Float, val ay: Float, val bx: Float, val by: Float, val chain: Long, val kind: Int, val start: Long)

  private fun lines(segs: List<CrozierFern.Segment>, kinds: Set<Int>): List<Line> {
    val out = ArrayList<Line>()
    for (s in segs) {
      if (s.kind !in kinds || s.growth < 0.3f || s.lengthPx < 2f) continue
      // The quadratic as four straight pieces.
      var px = s.x0
      var py = s.y0
      for (k in 1..4) {
        val t = k / 4f
        val u = 1 - t
        val x = u * u * s.x0 + 2 * u * t * s.cx + t * t * s.x1
        val y = u * u * s.y0 + 2 * u * t * s.cy + t * t * s.y1
        out += Line(px, py, x, y, s.id, s.kind, s.parentId)
        px = x
        py = y
      }
    }
    return out
  }

  /** Where a and b cross, or null; ends touching don't count. */
  private fun cross(a: Line, b: Line): Pair<Float, Float>? {
    val rx = a.bx - a.ax; val ry = a.by - a.ay
    val sx = b.bx - b.ax; val sy = b.by - b.ay
    val den = rx * sy - ry * sx
    if (kotlin.math.abs(den) < 1e-9f) return null
    val qx = b.ax - a.ax; val qy = b.ay - a.ay
    val t = (qx * sy - qy * sx) / den
    val u = (qx * ry - qy * rx) / den
    val e = 1e-3f
    if (t <= e || t >= 1 - e || u <= e || u >= 1 - e) return null
    return Pair(a.ax + t * rx, a.ay + t * ry)
  }

  data class Hit(val zoom: Double, val kinds: String, val x: Float, val y: Float)

  private fun crossings(fern: CrozierFern, w: Float, h: Float, dp: Float, leaflets: Boolean): List<Hit> {
    val segs = ArrayList<CrozierFern.Segment>()
    fern.visibleSegments(w, h, segs, dp)
    // Where each chain starts: it grows from its parent there, so meeting it there is no crossing.
    val starts = HashMap<Long, Pair<Float, Float>>()
    val parents = HashMap<Long, Long>()
    for (s in segs) parents[s.id] = s.parentId
    for (s in segs) if (s.kind != CrozierFern.RACHIS && s.id !in starts) starts[s.id] = Pair(s.x0, s.y0)
    val stems = lines(segs, setOf(CrozierFern.RACHIS, CrozierFern.PINNA))
    val others = if (leaflets) lines(segs, setOf(CrozierFern.LEAFLET)) else stems
    val hits = ArrayList<Hit>()
    // A coarse grid, so not every pair is tried.
    val cell = 64f
    val grid = HashMap<Long, MutableList<Int>>()
    fun key(i: Int, j: Int) = i.toLong() * 100_000 + j
    for ((n, l) in stems.withIndex()) {
      val i0 = (minOf(l.ax, l.bx) / cell).toInt(); val i1 = (maxOf(l.ax, l.bx) / cell).toInt()
      val j0 = (minOf(l.ay, l.by) / cell).toInt(); val j1 = (maxOf(l.ay, l.by) / cell).toInt()
      for (i in i0..i1) for (j in j0..j1) grid.getOrPut(key(i, j)) { ArrayList() } += n
    }
    val seen = HashSet<Long>()
    for ((n, a) in others.withIndex()) {
      val i0 = (minOf(a.ax, a.bx) / cell).toInt(); val i1 = (maxOf(a.ax, a.bx) / cell).toInt()
      val j0 = (minOf(a.ay, a.by) / cell).toInt(); val j1 = (maxOf(a.ay, a.by) / cell).toInt()
      for (i in i0..i1) for (j in j0..j1) for (m in grid[key(i, j)] ?: continue) {
        if (!leaflets && m <= n) continue
        val b = stems[m]
        if (a.chain == b.chain) continue
        if (a.kind == CrozierFern.RACHIS && b.kind == CrozierFern.RACHIS) continue
        // A leaflet on its own stem.
        if (a.kind == CrozierFern.LEAFLET && a.start == b.chain) continue
        val p = cross(a, b) ?: continue
        val near = listOf(a.chain, b.chain).any { c -> starts[c]?.let { hypot(it.first - p.first, it.second - p.second) < 4f } == true }
        if (near) continue
        if (!seen.add(n.toLong() * 10_000_000 + m)) continue
        val kin = when {
          a.start == b.start -> "sibling"
          parents[a.start] == b.chain -> "grandparent"
          parents[a.start] != null && parents[a.start] == b.start -> "cousin"
          else -> "far"
        }
        fun kindName(kind: Int) = when (kind) {
          CrozierFern.RACHIS -> "rachis"
          CrozierFern.PINNA -> "pinna"
          else -> "leaflet"
        }
        val names = listOf(kindName(a.kind), kindName(b.kind)).sorted().joinToString("/") + ":" + kin
        hits += Hit(fern.zoom, names, p.first, p.second)
      }
    }
    return hits
  }

  private fun sweep(wind: Double, leaflets: Boolean, w: Float = 1080f, h: Float = 2340f, dp: Float = 2.75f): List<Hit> {
    val hits = ArrayList<Hit>()
    val springs = FernSprings(9L)
    val fern = CrozierFern(FernMath.mix(1L, 0x7EE)).apply { if (wind > 0) this.springs = springs }
    var z = 0.0
    while (z < 40.0) {
      if (wind > 0) repeat(20) { springs.step(1.0 / 60, wind) }
      fern.setZoom(z)
      hits += crossings(fern, w, h, dp, leaflets)
      z += 0.29
    }
    return hits
  }

  private fun report(name: String, hits: List<Hit>) {
    println("$name: ${hits.size} crossings ${hits.groupingBy { it.kinds }.eachCount()}")
    for (hit in hits.distinctBy { (it.x / 40).toInt() * 1000 + (it.y / 40).toInt() }.take(25)) println("  $hit")
  }

  /** OVERLAP_IMG names a folder: draws the stems and the crossings at a few zooms. */
  @Test
  fun drawCrossings() {
    val dir = System.getenv("OVERLAP_IMG") ?: return
    val size = (System.getenv("OVERLAP_SIZE") ?: "1080,2340,2.75").split(",")
    val w = size[0].toInt(); val h = size[1].toInt(); val dp = size[2].toFloat()
    for (z in (System.getenv("OVERLAP_Z") ?: "0.0,4.4,9.1").split(",").map { it.toDouble() }) {
      val fern = CrozierFern(FernMath.mix(1L, 0x7EE)).apply { setZoom(z) }
      val segs = ArrayList<CrozierFern.Segment>()
      fern.visibleSegments(w.toFloat(), h.toFloat(), segs, dp)
      val img = java.awt.image.BufferedImage(w / 2, h / 2, java.awt.image.BufferedImage.TYPE_INT_RGB)
      val g = img.createGraphics()
      g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON)
      g.color = java.awt.Color.WHITE; g.fillRect(0, 0, w, h)
      g.scale(0.5, 0.5)
      for (s in segs) {
        if (s.growth < 0.3f) continue
        g.color = when (s.kind) { CrozierFern.RACHIS -> java.awt.Color.BLACK; CrozierFern.PINNA -> java.awt.Color(0, 90, 160); else -> java.awt.Color(200, 200, 200) }
        g.stroke = java.awt.BasicStroke(if (s.kind == CrozierFern.RACHIS) 4f else 2f)
        val p = java.awt.geom.QuadCurve2D.Float(s.x0, s.y0, s.cx, s.cy, s.x1, s.y1)
        g.draw(p)
      }
      g.color = java.awt.Color.RED
      for (hit in crossings(fern, w.toFloat(), h.toFloat(), dp, false)) g.fill(java.awt.geom.Ellipse2D.Float(hit.x - 9, hit.y - 9, 18f, 18f))
      g.dispose()
      javax.imageio.ImageIO.write(img, "png", java.io.File(dir, "overlap_z$z.png"))
    }
  }

  @Test
  fun branchesDontCross_inTheStill() {
    val hits = sweep(0.0, leaflets = false)
    report("still", hits)
    assertThat(hits).isEmpty()
  }

  @Test
  fun branchesDontCross_inACalmBreeze() {
    val hits = sweep(0.3, leaflets = false)
    report("breeze", hits)
    assertThat(hits).isEmpty()
  }

  @Test
  fun branchesDontCross_onOtherScreens() {
    for ((w, h, dp) in listOf(Triple(720f, 1600f, 2f), Triple(1600f, 2560f, 2f), Triple(1440f, 3200f, 3.5f), Triple(2560f, 1600f, 2f))) {
      val still = sweep(0.0, leaflets = false, w = w, h = h, dp = dp)
      val breeze = sweep(0.3, leaflets = false, w = w, h = h, dp = dp)
      report("${w.toInt()}x${h.toInt()} still", still)
      report("${w.toInt()}x${h.toInt()} breeze", breeze)
      assertThat(still).isEmpty()
      assertThat(breeze).isEmpty()
    }
  }

  @Test
  fun inAStrongWind_branchesRarelyTouch() {
    val hits = sweep(1.0, leaflets = false)
    report("strong wind", hits)
    // 138 frames: a brush now and then, as gusts swing neighbours into each other.
    assertThat(hits.size).isLessThan(80)
  }

  @Test
  fun leaflets_rarelyLieAcrossABranch() {
    val hits = sweep(0.3, leaflets = true)
    report("leaflets", hits)
    assertThat(hits.size).isLessThan(30)
  }
}
