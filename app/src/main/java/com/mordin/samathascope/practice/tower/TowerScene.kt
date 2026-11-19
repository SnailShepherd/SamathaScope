package com.mordin.samathascope.practice.tower

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.PracticeScene
import com.mordin.samathascope.practice.SceneEvent
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The stone tower: real rigid-body physics (see [TowerGame] and [Dyn4jStackPhysics]) drawn at true
 * scale, six metres of world on screen. Poses are interpolated between physics steps, so motion is
 * smooth at any frame rate. Calm clears the sky from dusk towards a bright morning.
 */
internal class TowerScene(seed: Long) : PracticeScene {
  override val stepSec: Float get() = Dyn4jStackPhysics.STEP_SEC.toFloat()
  override val maxFps: Int get() = 60
  override val mistColor: Color get() = Color(0xFFDDE3E8)

  private val game = TowerGame(seed = seed)
  private val path = Path()

  override fun step(dt: Float, input: NeuroInput) {
    game.step(Dyn4jStackPhysics.STEP_SEC, input)
  }

  override fun drainEvents(): List<SceneEvent> = game.drainEvents()

  override fun DrawScope.draw(alpha: Float, input: NeuroInput, active: Boolean) {
    val scale = size.height / TowerGame.VIEW_HEIGHT.toFloat()
    val bottom = game.cameraBottom
    fun sx(x: Double) = (size.width / 2 + x * scale).toFloat()
    fun sy(y: Double) = (size.height - (y - bottom) * scale).toFloat()

    drawSky(game.calmLevel.toFloat(), bottom.toFloat())

    // Ground and plinth.
    val groundTop = sy(0.0)
    if (groundTop < size.height) {
      drawRect(GROUND, topLeft = Offset(0f, groundTop), size = Size(size.width, size.height - groundTop))
    }
    val plinthHalf = (TowerGame.PLINTH_WIDTH / 2)
    drawRect(
      PLINTH,
      topLeft = Offset(sx(-plinthHalf), sy(TowerGame.PLINTH_TOP)),
      size = Size((TowerGame.PLINTH_WIDTH * scale).toFloat(), (TowerGame.PLINTH_TOP * scale).toFloat()),
    )

    // Best height so far: a faint line, so progress is visible without text.
    if (game.bestHeight > 0.2) {
      val y = sy(TowerGame.PLINTH_TOP + game.bestHeight)
      drawLine(BEST_LINE, Offset(sx(-1.2), y), Offset(sx(1.2), y), strokeWidth = 2f)
    }

    for (stone in game.stones()) {
      val pose = interpolate(stone.previous, stone.current, alpha)
      val fade = if (stone.lost) (1.0 - (game.time - stone.lostAtSec) / TowerGame.LOST_FADE_SEC).coerceIn(0.0, 1.0) else 1.0
      drawStone(stone.shape, pose, fade.toFloat(), scale, ::sx, ::sy)
    }

    // The crane's rope: its top end fixed above the plinth, the stone swinging from its bottom end.
    val pivot = game.pivot
    val held = game.held
    val end = game.ropeEnd()
    if (held != null && end != null) {
      val pose = interpolate(held.previous, held.current, alpha)
      drawLine(ROPE, Offset(sx(pivot.x), sy(pivot.y)), Offset(sx(end.x), sy(end.y)), strokeWidth = 2f)
      drawStone(held.shape, pose, 1f, scale, ::sx, ::sy)
    } else {
      // Between a release and the next hook: the empty rope hangs straight down.
      drawLine(ROPE, Offset(sx(pivot.x), sy(pivot.y)), Offset(sx(pivot.x), sy(pivot.y - EMPTY_ROPE)), strokeWidth = 2f)
    }
    // The crane's jib, from the top of the view down to the rope's fixed end.
    drawLine(ROPE, Offset(sx(pivot.x), 0f), Offset(sx(pivot.x), sy(pivot.y)), strokeWidth = 4f)
  }

  private fun DrawScope.drawSky(calm: Float, cameraBottom: Float) {
    val top = lerp(SKY_DUSK, SKY_CLEAR, calm)
    drawRect(Brush.verticalGradient(listOf(top, lerp(HORIZON_DUSK, HORIZON_CLEAR, calm))))
    // Two ridges of distant hills that drift down slowly as the camera rises (parallax).
    for ((layer, color) in listOf(0.12f to HILLS_FAR, 0.25f to HILLS_NEAR)) {
      path.reset()
      val base = size.height * (0.72f + layer * 0.4f) + cameraBottom * layer * size.height / 6f
      path.moveTo(0f, size.height)
      var x = 0f
      while (x <= size.width + 8f) {
        val u = x / size.width
        val y = base - size.height * (0.05f + 0.04f * sin(u * 7f + layer * 20f) + 0.02f * sin(u * 17f + layer * 5f))
        path.lineTo(x, y)
        x += 8f
      }
      path.lineTo(size.width, size.height)
      path.close()
      drawPath(path, color)
    }
  }

  private fun DrawScope.drawStone(
    shape: StoneShape,
    pose: Pose,
    alpha: Float,
    scale: Float,
    sx: (Double) -> Float,
    sy: (Double) -> Float,
  ) {
    if (alpha <= 0f) return
    val c = cos(pose.angle)
    val s = sin(pose.angle)
    path.reset()
    shape.vertices.forEachIndexed { i, v ->
      val x = sx(pose.x + v.x * c - v.y * s)
      val y = sy(pose.y + v.x * s + v.y * c)
      if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    val base = lerp(STONE_DARK, STONE_LIGHT, shape.tone)
    drawPath(path, base.copy(alpha = alpha))
    drawPath(path, STONE_EDGE.copy(alpha = 0.7f * alpha), style = Stroke(width = (0.006f * scale).coerceAtLeast(1f)))
  }

  private fun interpolate(a: Pose, b: Pose, t: Float): Pose {
    var da = b.angle - a.angle
    while (da > PI) da -= 2 * PI
    while (da < -PI) da += 2 * PI
    return Pose(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.angle + da * t)
  }

  private companion object {
    val SKY_DUSK = Color(0xFF34405E)
    val SKY_CLEAR = Color(0xFF8DB6DE)
    val HORIZON_DUSK = Color(0xFFC9A27E)
    val HORIZON_CLEAR = Color(0xFFF3E6CC)
    val HILLS_FAR = Color(0x553D4A5C)
    val HILLS_NEAR = Color(0x88384252)
    val GROUND = Color(0xFF4A4238)
    val PLINTH = Color(0xFF6E655B)
    val BEST_LINE = Color(0x66FFD27A)
    val ROPE = Color(0xCC2B2B2B)
    const val EMPTY_ROPE = 0.8
    val STONE_DARK = Color(0xFF6F6B64)
    val STONE_LIGHT = Color(0xFFADA595)
    val STONE_EDGE = Color(0xFF3F3C37)
  }
}
