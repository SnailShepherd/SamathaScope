package com.mordin.samathascope.practice.fern

import androidx.compose.ui.graphics.toArgb
import java.awt.BasicStroke
import java.awt.Color as AwtColor
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Renders the frond to PNGs with the scene's own painter, for judging the look without a phone.
 * Runs only when the RENDER_FERN environment variable names an output folder.
 */
class FernPreviewTest {

  /**
   * Draws the mesh's triangles, colour and alpha interpolated per pixel, into a layer (premultiplied,
   * source-over), then lays the layer over [image] at [FernPainter.LAYER_ALPHA], as the scene does.
   */
  private fun mesh(image: BufferedImage, mesh: InkMesh, layerAlpha: Float = FernPainter.LAYER_ALPHA) {
    val w = image.width
    val h = image.height
    val la = FloatArray(w * h)
    val lr = FloatArray(w * h)
    val lg = FloatArray(w * h)
    val lb = FloatArray(w * h)
    for (c in 0 until mesh.chunkCount) {
      val v0 = mesh.chunkFirstVertex(c)
      val i0 = mesh.chunkFirstIndex(c)
      var t = 0
      while (t < mesh.chunkIndexCount(c)) {
        val ia = v0 + mesh.indices[i0 + t]
        val ib = v0 + mesh.indices[i0 + t + 1]
        val ic = v0 + mesh.indices[i0 + t + 2]
        t += 3
        val ax = mesh.xy[ia * 2]; val ay = mesh.xy[ia * 2 + 1]
        val bx = mesh.xy[ib * 2]; val by = mesh.xy[ib * 2 + 1]
        val cx = mesh.xy[ic * 2]; val cy = mesh.xy[ic * 2 + 1]
        val area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax)
        if (kotlin.math.abs(area) < 1e-4f) continue
        val argb = intArrayOf(mesh.colors[ia], mesh.colors[ib], mesh.colors[ic])
        val x0 = maxOf(0, kotlin.math.floor(minOf(ax, bx, cx)).toInt())
        val x1 = minOf(w - 1, kotlin.math.ceil(maxOf(ax, bx, cx)).toInt())
        val y0 = maxOf(0, kotlin.math.floor(minOf(ay, by, cy)).toInt())
        val y1 = minOf(h - 1, kotlin.math.ceil(maxOf(ay, by, cy)).toInt())
        for (y in y0..y1) for (x in x0..x1) {
          val px = x + 0.5f
          val py = y + 0.5f
          val wa = ((bx - px) * (cy - py) - (by - py) * (cx - px)) / area
          val wb = ((cx - px) * (ay - py) - (cy - py) * (ax - px)) / area
          val wc = 1f - wa - wb
          if (wa < 0f || wb < 0f || wc < 0f) continue
          val ws = floatArrayOf(wa, wb, wc)
          var a = 0f; var r = 0f; var g = 0f; var b = 0f
          for (k in 0..2) {
            val col = argb[k]
            val alpha = (col ushr 24) / 255f * ws[k]
            // Premultiplied, as the GPU interpolates.
            a += alpha
            r += alpha * (col shr 16 and 0xFF)
            g += alpha * (col shr 8 and 0xFF)
            b += alpha * (col and 0xFF)
          }
          if (a <= 0f) continue
          val p = y * w + x
          la[p] = a + (1f - a) * la[p]
          lr[p] = r + (1f - a) * lr[p]
          lg[p] = g + (1f - a) * lg[p]
          lb[p] = b + (1f - a) * lb[p]
        }
      }
    }
    val k = layerAlpha
    for (y in 0 until h) for (x in 0 until w) {
      val p = y * w + x
      if (la[p] <= 0f) continue
      val a = la[p] * k
      val dst = image.getRGB(x, y)
      val nr = lr[p] * k + (1f - a) * (dst shr 16 and 0xFF)
      val ng = lg[p] * k + (1f - a) * (dst shr 8 and 0xFF)
      val nb = lb[p] * k + (1f - a) * (dst and 0xFF)
      image.setRGB(x, y, (nr.toInt().coerceIn(0, 255) shl 16) or (ng.toInt().coerceIn(0, 255) shl 8) or nb.toInt().coerceIn(0, 255))
    }
  }

  @Test
  fun renderBloomPreviews() {
    val outDir = System.getenv("RENDER_FERN")
    assumeTrue(outDir != null)
    val dir = File(outDir!!).apply { mkdirs() }
    for ((themeName, palette) in listOf("light" to FernScene.LIGHT, "dark" to FernScene.DARK)) {
      val ages = listOf(0.3f, 1.2f, 3f, 6f, 8.5f)
      val image = BufferedImage(300 * ages.size, 300, BufferedImage.TYPE_INT_RGB)
      val g = image.createGraphics()
      g.color = AwtColor(palette.backgroundCentre.toArgb())
      g.fillRect(0, 0, image.width, image.height)
      g.dispose()
      val ink = InkMesh()
      for ((i, age) in ages.withIndex()) {
        InkBloom.paint(ink, 150f + 300f * i, 150f, 1000f * InkBloom.RADIUS, age, 7L, palette.bloomInk.toArgb() and 0xFFFFFF, 8f)
      }
      mesh(image, ink, layerAlpha = 1f)
      ImageIO.write(image, "png", File(dir, "bloom_$themeName.png"))
    }
  }

  @Test
  fun renderFernPreviews() {
    val outDir = System.getenv("RENDER_FERN")
    assumeTrue(outDir != null)
    val dir = File(outDir!!).apply { mkdirs() }
    val width = 1000
    val height = 1300
    val dp = 2.75f
    for ((themeName, palette) in listOf("light" to FernScene.LIGHT, "dark" to FernScene.DARK)) {
      for ((mood, lushness) in listOf("calm" to 0.9f, "restless" to 0.1f)) {
        for (phase in listOf(0.0, 0.5)) for (unfurl in if (themeName == "light" && mood == "calm" && phase == 0.0) listOf(1.0, 0.0, 0.3, 0.6, 0.85) else listOf(1.0)) {
          val fern = FractalFern(FractalFern.mix(1L, 0x7EE))
          fern.setPhase(phase)
          fern.unfurl = unfurl
          val segments = ArrayList<FractalFern.Segment>()
          fern.visibleSegments(width.toFloat(), height.toFloat(), segments, minSegmentPx = FernScene.DETAIL_DP * dp)
          val n = segments.size
          // Blossom at 70%, by the scene's own rule; and three returns' gold flowers.
          val share = FernScene.blossomDensity(0.7)
          val ages = IntArray(n) { i -> if (FractalFern.unit(segments[i].id, 11) < share) 100 else -1 }
          val goldIds = segments.filter { it.lengthPx in 20f..60f }.map { it.id }.sortedBy { FractalFern.unit(it, 90) }.take(3).toSet()
          val golden = BooleanArray(n) { i -> segments[i].id in goldIds }
          for (i in 0 until n) if (golden[i]) ages[i] = 100
          fun lushOf(id: Long) = (lushness + (FractalFern.unit(id, 31).toFloat() - 0.5f) * 0.3f).coerceIn(0f, 1f)
          val lush = FloatArray(n) { i -> lushOf(segments[i].id) }
          val parentLush = FloatArray(n) { i -> lushOf(segments[i].parentId) }
          val painter = FernPainter()
          for (k in 0 until FernPainter.LEAF_HUES) {
            painter.leafPale[k] = palette.leafPale[k].toArgb() and 0xFFFFFF
            painter.leafDeep[k] = palette.leafDeep[k].toArgb() and 0xFFFFFF
          }
          painter.paint(segments, ages, golden, lush, parentLush, dp)

          val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
          val g = image.createGraphics()
          g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
          g.color = AwtColor(palette.backgroundCentre.toArgb())
          g.fillRect(0, 0, width, height)
          fun color(index: Int, alpha: Float) = AwtColor((palette.inks[index].toArgb() and 0xFFFFFF) or ((alpha * 255).toInt() shl 24), true)
          fun lines(ink: InkBatches) {
            for (i in 0 until ink.lineKeyCount) {
              val key = ink.lineKey(i)
              val b = ink.lineBatch(key)
              g.color = color(InkBatches.colorOf(key), InkBatches.alphaOf(key))
              g.stroke = BasicStroke(InkBatches.widthOf(key), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND)
              var k = 0
              while (k + 3 < b.count) {
                g.draw(Line2D.Float(b.points[k], b.points[k + 1], b.points[k + 2], b.points[k + 3]))
                k += 4
              }
            }
          }
          lines(painter.stems)
          g.dispose()
          mesh(image, painter.leaves)
          val g2 = image.createGraphics()
          g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
          val gBlooms = g2
          for (i in 0 until painter.blooms.dotKeyCount) {
            val key = painter.blooms.dotKey(i)
            val b = painter.blooms.dotBatch(key)
            val d = InkBatches.diameterOf(key)
            gBlooms.color = color(InkBatches.colorOf(key), InkBatches.alphaOf(key))
            var k = 0
            while (k + 1 < b.count) {
              gBlooms.fill(Ellipse2D.Float(b.points[k] - d / 2, b.points[k + 1] - d / 2, d, d))
              k += 2
            }
          }
          g2.dispose()
          val name = "fern_${themeName}_${mood}_${(phase * 10).toInt()}" + (if (unfurl < 1.0) "_unfurl${(unfurl * 100).toInt()}" else "") + ".png"
          ImageIO.write(image, "png", File(dir, name))
          println("$name: segments=$n leafVertices=${painter.leaves.vertexCount} chunks=${painter.leaves.chunkCount}")
        }
      }
    }
  }
}
