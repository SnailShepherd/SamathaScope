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
 * Runs only when the RENDER_FERN environment variable names an output folder. FERN_DETAIL (dp)
 * overrides the scene's detail limit, to compare densities.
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
  fun renderFernPreviews() {
    val outDir = System.getenv("RENDER_FERN")
    assumeTrue(outDir != null)
    val dir = File(outDir!!).apply { mkdirs() }
    val width = 720
    val height = 1560
    val dp = 1.8f
    // The calibration (the fiddlehead opening), then the session at a few zoom positions.
    val frames = listOf(0.0, 0.25, 0.5, 0.75).map { "unfurl${(it * 100).toInt()}" to (it to 0.0) } +
      listOf(0.0, 7.0, 15.0).map { "zoom${it.toInt()}" to (1.0 to it) }
    val sheet = ArrayList<BufferedImage>()
    // FERN_FRAMES (comma-separated frame names) renders only those, for quick iterations.
    val only = System.getenv("FERN_FRAMES")?.split(',')?.toSet()
    for ((themeName, palette) in listOf("light" to FernScene.LIGHT, "dark" to FernScene.DARK)) {
      for ((mood, lushness) in listOf("calm" to 0.9f, "restless" to 0.1f)) {
        for ((frameName, frame) in frames) {
          if ((themeName != "light" || mood != "calm") && frameName != "zoom7") continue
          if (only != null && frameName !in only) continue
          val fern = CrozierFern(FernMath.mix(1L, 0x7EE))
          // FERN_WIND (seconds of full wind) bends it, to see the springs' reach.
          System.getenv("FERN_WIND")?.toIntOrNull()?.let { sec ->
            fern.springs = FernSprings(5L).apply { repeat(sec * 60) { step(1.0 / 60, 1.0) } }
          }
          fern.unfurl = frame.first
          fern.setZoom(frame.second)
          val segments = ArrayList<CrozierFern.Segment>()
          fern.visibleSegments(width.toFloat(), height.toFloat(), segments, dp)
          val n = segments.size
          // Blossom at 70%, by the scene's own rule, on pinnae and pinnules; and three returns' gold flowers.
          val share = FernScene.blossomDensity(0.7)
          val chain = { s: CrozierFern.Segment -> s.kind == CrozierFern.PINNA || s.kind == CrozierFern.PINNULE }
          val ages = IntArray(n) { i -> if (chain(segments[i]) && FernMath.unit(segments[i].id, 11) < share) 100 else -1 }
          val goldIds = segments.filter { it.kind == CrozierFern.PINNA && it.sizePx in 20f..60f }.map { it.id }.distinct()
            .sortedBy { FernMath.unit(it, 90) }.take(3).toSet()
          val golden = BooleanArray(n) { i -> segments[i].id in goldIds }
          for (i in 0 until n) if (golden[i]) ages[i] = 100
          fun lushOf(id: Long) = (lushness + (FernMath.unit(id, 31).toFloat() - 0.5f) * 0.3f).coerceIn(0f, 1f)
          val lush = FloatArray(n) { i -> lushOf(if (segments[i].kind == CrozierFern.LEAFLET) segments[i].parentId else segments[i].id) }
          val parentLush = FloatArray(n) { i -> lushOf(segments[i].parentId) }
          val youth = FloatArray(n) { 1f }
          val painter = FernPainter()
          for (k in 0 until FernPainter.LEAF_HUES) {
            painter.leafPale[k] = palette.leafPale[k].toArgb() and 0xFFFFFF
            painter.leafDeep[k] = palette.leafDeep[k].toArgb() and 0xFFFFFF
          }
          painter.stemInk = palette.inks[FernPainter.STEM].toArgb() and 0xFFFFFF
          painter.paint(segments, ages, golden, lush, parentLush, youth, dp)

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
          // The still centre and the coil's focus, as small crosses.
          val g3 = image.createGraphics()
          g3.color = AwtColor(200, 60, 60)
          val (fx, fy) = fern.focusOnScreen(width.toFloat(), height.toFloat())
          g3.draw(Line2D.Double(fx - 6, fy, fx + 6, fy))
          g3.draw(Line2D.Double(fx, fy - 6, fx, fy + 6))
          g3.dispose()
          val name = "fern_${themeName}_${mood}_$frameName.png"
          ImageIO.write(image, "png", File(dir, name))
          if (themeName == "light" && mood == "calm" || frameName == "zoom7") sheet += image
          println("$name: segments=$n kinds=${segments.groupingBy { it.kind }.eachCount()} leafVertices=${painter.leaves.vertexCount} chunks=${painter.leaves.chunkCount}")
        }
      }
    }
    // All frames side by side, a third of their size, for a quick look.
    val tw = width / 3
    val th = height / 3
    val all = BufferedImage(sheet.size * (tw + 6), th, BufferedImage.TYPE_INT_RGB)
    val ga = all.createGraphics()
    ga.color = AwtColor.WHITE
    ga.fillRect(0, 0, all.width, all.height)
    ga.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    for ((i, im) in sheet.withIndex()) ga.drawImage(im, i * (tw + 6), 0, tw, th, null)
    ga.dispose()
    ImageIO.write(all, "png", File(dir, "sheet.png"))
  }
}
