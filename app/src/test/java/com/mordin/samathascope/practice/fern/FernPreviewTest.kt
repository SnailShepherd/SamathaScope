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
        for (phase in listOf(0.0, 0.5)) {
          val fern = FractalFern(FractalFern.mix(1L, 0x7EE))
          fern.setPhase(phase)
          val segments = ArrayList<FractalFern.Segment>()
          fern.visibleSegments(width.toFloat(), height.toFloat(), segments, minSegmentPx = FernScene.DETAIL_DP * dp)
          val n = segments.size
          // Blossom at 70%, by the scene's own rule; and three returns' gold flowers.
          val share = FernScene.blossomDensity(0.7)
          val ages = IntArray(n) { i -> if (FractalFern.unit(segments[i].id, 11) < share) 100 else -1 }
          val goldIds = segments.filter { it.lengthPx in 20f..60f }.map { it.id }.sortedBy { FractalFern.unit(it, 90) }.take(3).toSet()
          val golden = BooleanArray(n) { i -> segments[i].id in goldIds }
          for (i in 0 until n) if (golden[i]) ages[i] = 100
          val lush = FloatArray(n) { i -> (lushness + (FractalFern.unit(segments[i].id, 31).toFloat() - 0.5f) * 0.3f).coerceIn(0f, 1f) }
          val painter = FernPainter()
          painter.paint(segments, ages, golden, lush, dp)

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
          fun dots(ink: InkBatches) {
            for (i in 0 until ink.dotKeyCount) {
              val key = ink.dotKey(i)
              val b = ink.dotBatch(key)
              val d = InkBatches.diameterOf(key)
              g.color = color(InkBatches.colorOf(key), InkBatches.alphaOf(key))
              var k = 0
              while (k + 1 < b.count) {
                g.fill(Ellipse2D.Float(b.points[k] - d / 2, b.points[k + 1] - d / 2, d, d))
                k += 2
              }
            }
          }
          lines(painter.stems)
          dots(painter.leaves)
          dots(painter.blooms)
          g.dispose()
          val name = "fern_${themeName}_${mood}_${(phase * 10).toInt()}.png"
          ImageIO.write(image, "png", File(dir, name))
          println("$name: segments=$n dots=${(0 until painter.leaves.dotKeyCount).sumOf { painter.leaves.dotBatch(painter.leaves.dotKey(it)).count / 2 }}")
        }
      }
    }
  }
}
