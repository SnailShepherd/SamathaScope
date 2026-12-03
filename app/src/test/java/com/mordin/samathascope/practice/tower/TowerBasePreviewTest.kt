package com.mordin.samathascope.practice.tower

import java.awt.BasicStroke
import java.awt.Color as AwtColor
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * A rough preview of the base's layout (flat colours, no brushwork), for judging composition without
 * a phone. Runs only when RENDER_TOWER names an output folder.
 */
class TowerBasePreviewTest {

  @Test
  fun renderBase() {
    val outDir = System.getenv("RENDER_TOWER")
    assumeTrue(outDir != null)
    val dir = File(outDir!!).apply { mkdirs() }
    for ((name, p) in listOf("light" to InkPalette.LIGHT, "dark" to InkPalette.DARK)) {
      val w = 1080
      val h = 760
      val m = 650.0 // px per metre, about a phone's
      val top = 0.8
      fun sx(x: Double) = (w / 2 + x * m).toFloat()
      fun sy(y: Double) = ((top - y) * m).toFloat()
      val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
      val g = img.createGraphics()
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
      g.paint = GradientPaint(0f, 0f, AwtColor(p.skyTop), 0f, h.toFloat(), AwtColor(p.skyBottom))
      g.fillRect(0, 0, w, h)
      fun c(argb: Int, a: Int = 255) = AwtColor((argb and 0xFFFFFF) or (a shl 24), true)
      fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(v: Int, s: Int) = (v shr s) and 0xFF
        fun mm(s: Int) = (ch(a, s) + (ch(b, s) - ch(a, s)) * t).toInt()
        return (mm(16) shl 16) or (mm(8) shl 8) or mm(0)
      }
      // Ground.
      g.paint = GradientPaint(0f, sy(0.0), c(mix(p.cragTop, p.cragBottom, 0.35f), 230), 0f, sy(-0.34), c(p.cragBottom, 0))
      g.fillRect(0, sy(0.0).toInt(), w, h)
      val base = TowerBase(seed = 1L)
      fun shape(points: List<Vec>): Path2D.Float {
        val path = Path2D.Float()
        points.forEachIndexed { i, v -> if (i == 0) path.moveTo(sx(v.x), sy(v.y)) else path.lineTo(sx(v.x), sy(v.y)) }
        path.closePath()
        return path
      }
      fun stone(points: List<Vec>, tone: Float) {
        val path = shape(points)
        val y0 = points.maxOf { it.y }
        val y1 = points.minOf { it.y }
        g.paint = GradientPaint(0f, sy(y0), c(mix(p.stoneLight, p.stoneDark, tone * 0.55f)), 0f, sy(y1), c(mix(p.stoneLight, p.stoneDark, 0.88f)))
        g.fill(path)
        g.color = c(p.ink, 130)
        g.stroke = BasicStroke(1.4f)
        g.draw(path)
      }
      fun pebble(pb: TowerBase.Pebble) {
        g.color = c(p.shadow, 60)
        g.fill(Ellipse2D.Float(sx(pb.x - pb.rx * 1.05), sy(pb.y - pb.ry * 0.55), (pb.rx * 2.1 * m).toFloat(), (pb.ry * 0.6 * m).toFloat()))
        stone(pb.outline, pb.tone)
      }
      base.back.forEach(::pebble)
      stone(base.slab, 0.35f)
      base.front.forEach(::pebble)
      base.ground.forEach(::pebble)
      for (t in base.tufts) {
        g.color = c(p.moss[1], 190)
        val r = (t.r * m).toFloat()
        g.fill(Ellipse2D.Float(sx(t.x) - r * 1.3f, sy(t.y) - r * 0.6f, r * 2.6f, r * 1.2f))
      }
      for (s in base.sprigs) {
        var x = s.x
        var y = s.y
        var heading = PI / 2 - s.lean
        g.color = c(p.vine, 210)
        g.stroke = BasicStroke(2f)
        for (k in 0..12) {
          val t = k / 12.0
          val nx = x + cos(heading) * s.height / 12
          val ny = y + sin(heading) * s.height / 12
          g.drawLine(sx(x).toInt(), sy(y).toInt(), sx(nx).toInt(), sy(ny).toInt())
          if (k in 2..10 && k % 2 == 0) {
            val size = s.height * m * 0.14
            for (side in intArrayOf(-1, 1)) {
              val a = heading + side * 1.0
              g.color = c(p.moss[(k + side + 2) % 3], 200)
              g.drawLine(sx(x).toInt(), sy(y).toInt(), (sx(x) + cos(a) * size).toInt(), (sy(y) - sin(a) * size).toInt())
            }
            g.color = c(p.vine, 210)
          }
          heading += s.lean * 0.18 + (if (t > 0.7) -sign(s.lean) * 0.55 * (t - 0.7) / 0.3 else 0.0)
          x = nx
          y = ny
        }
      }
      // Three stones on the slab, for scale.
      var y = TowerGame.PLINTH_TOP
      for ((wd, ht, dx) in listOf(Triple(0.5, 0.13, 0.0), Triple(0.44, 0.12, 0.03), Triple(0.46, 0.11, -0.02))) {
        stone(listOf(Vec(dx - wd / 2, y), Vec(dx + wd / 2, y), Vec(dx + wd / 2 - 0.02, y + ht), Vec(dx - wd / 2 + 0.03, y + ht)), 0.3f)
        y += ht
      }
      g.dispose()
      ImageIO.write(img, "png", File(dir, "tower_base_$name.png"))
    }
  }

  @Test
  fun renderFlocks() {
    val outDir = System.getenv("RENDER_TOWER")
    assumeTrue(outDir != null)
    val dir = File(outDir!!).apply { mkdirs() }
    val p = InkPalette.LIGHT
    val variants = listOf(
      "V1 classic" to Flock(1L),
      "V2 long, thin" to Flock(1L, count = 11, back = 0.010, side = 0.006),
      "V3 small, wide" to Flock(1L, count = 7, back = 0.014, side = 0.012),
    )
    val w = 420
    val h = 300
    val img = BufferedImage(w * variants.size, h, BufferedImage.TYPE_INT_RGB)
    val g = img.createGraphics()
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g.paint = GradientPaint(0f, 0f, AwtColor(p.skyTop), 0f, h * 3f, AwtColor(p.skyBottom))
    g.fillRect(0, 0, img.width, h)
    val screenH = 2340.0 // A phone's tower view, px.
    for ((k, v) in variants.withIndex()) {
      val flock = v.second
      repeat(60 * 90) { flock.step(1.0 / 60, 0.46) }
      val (cx, cy) = flock.centre()
      g.color = AwtColor((p.bird and 0xFFFFFF) or (215 shl 24), true)
      val r = (screenH * 0.0011).toFloat()
      for (i in 0 until flock.count) {
        val x = (k * w + w / 2 + (flock.x[i] - cx) * screenH).toFloat()
        val y = (h / 2 + (flock.y[i] - cy) * screenH).toFloat()
        g.fill(Ellipse2D.Float(x - r, y - r, 2 * r, 2 * r))
      }
      g.color = AwtColor(0, 0, 0)
      g.drawString(v.first, k * w + 10, 20)
    }
    g.dispose()
    ImageIO.write(img, "png", File(dir, "flocks.png"))
  }
}
