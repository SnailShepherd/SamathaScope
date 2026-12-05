package com.mordin.samathascope.practice.tower

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.PracticeScene
import com.mordin.samathascope.practice.SceneEvent
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The stone tower: real rigid-body physics (see [TowerGame] and [Dyn4jStackPhysics]) drawn at true
 * scale, 3.6 metres of world on screen (the tower top about half way up), as an ink-wash landscape
 * ([InkTowerPainter]): misty teal peaks under a red sun in the light theme, a teal night under the
 * moon in the dark one. Poses are interpolated between physics steps, so motion is smooth at any
 * frame rate. Restlessness thickens the mist; calm clears it. Each session starts in a thick mist
 * that lifts as the baseline is calibrated. A small flock of distant birds crosses the sky.
 */
internal class TowerScene(seed: Long) : PracticeScene {
  override val stepSec: Float get() = Dyn4jStackPhysics.STEP_SEC.toFloat()
  override val maxFps: Int get() = 60
  override val mistColor: Color get() = Color(painter.palette.mist)

  private val game = TowerGame(seed = seed)
  private val painter = InkTowerPainter(seed)
  private val liveIds = HashSet<Int>()
  private val flock = Flock(seed)
  private var aspect = 0.5
  /** Calibration progress, and the starting mist that lifts with it (thick until it begins). */
  private var calibration = 1f
  private var startMist = 1.0

  override fun step(dt: Float, input: NeuroInput) {
    game.step(Dyn4jStackPhysics.STEP_SEC, input)
    flock.step(Dyn4jStackPhysics.STEP_SEC, aspect)
    // The mist lifts a second or so behind the calibration, never faster than over [MIST_LIFT_SEC].
    val target = 1.0 - calibration
    val gap = startMist - target
    if (gap > 0) {
      val sec = Dyn4jStackPhysics.STEP_SEC
      startMist -= minOf(gap, gap * (1.0 - kotlin.math.exp(-sec / MIST_FOLLOW_SEC)) + sec * 0.004, sec / MIST_LIFT_SEC)
    }
  }

  override fun onCalibration(progress: Float) {
    calibration = progress.coerceIn(0f, 1f)
  }

  override fun applyTheme(dark: Boolean) {
    painter.setTheme(dark)
  }

  override fun drainEvents(): List<SceneEvent> = game.drainEvents()

  override fun DrawScope.draw(alpha: Float, input: NeuroInput, active: Boolean) {
    val scale = size.height / TowerGame.VIEW_HEIGHT.toFloat()
    val bottom = game.cameraBottom
    fun sx(x: Double) = (size.width / 2 + x * scale).toFloat()
    fun sy(y: Double) = (size.height - (y - bottom) * scale).toFloat()
    val w = size.width.toInt()
    val h = size.height.toInt()
    if (w <= 0 || h <= 0) return
    aspect = (size.width / size.height).toDouble()
    val mist = TowerGame.smoothstep(0.0, 1.0, startMist).toFloat()
    // The starting mist also thickens the fog, as restlessness does.
    val restless = maxOf((1.0 - game.calmLevel).toFloat().coerceIn(0f, 1f), mist)
    val p = painter.palette

    drawIntoCanvas { canvas ->
      val c = canvas.nativeCanvas
      painter.drawBackdrop(c, w, h, bottom, scale, restless, game.time, flock, ::sx, ::sy)

      // Best height so far: a quiet line, so progress is visible without text.
      if (game.bestHeight > 0.2) {
        val y = sy(TowerGame.PLINTH_TOP + game.bestHeight)
        drawLine(Color(p.bestLine), Offset(sx(-0.9), y), Offset(sx(0.9), y), strokeWidth = 2.5f)
      }

      painter.drawFrozen(c, game, scale, bottom, ::sx, ::sy)
      val viewTop = bottom + TowerGame.VIEW_HEIGHT
      liveIds.clear()
      for (stone in game.stones()) {
        liveIds += stone.id
        if (stone.frozen) continue
        val pose = interpolate(stone.previous, stone.current, alpha)
        if (pose.y < bottom - 1.0 || pose.y > viewTop + 1.0) continue // Off screen.
        val fade = if (stone.lost) (1.0 - (game.time - stone.lostAtSec) / TowerGame.LOST_FADE_SEC).coerceIn(0.0, 1.0) else 1.0
        painter.drawStone(c, stone.id, stone.shape, pose, fade.toFloat(), scale, ::sx, ::sy)
      }

      // The crane's rope comes down from above the top edge; the stone hangs in a two-legged sling,
      // its legs either side of the ring, which sits straight above the stone's centre of mass.
      val rope = Color(p.ink).copy(alpha = 0.85f)
      val pivot = game.pivot
      val held = game.held
      val sling = game.bridle
      val top = Offset(sx(pivot.x), sy(pivot.y))
      if (held != null && sling != null) {
        liveIds += held.id
        val pose = interpolate(held.previous, held.current, alpha)
        fun world(v: Vec): Offset {
          val cs = cos(pose.angle)
          val sn = sin(pose.angle)
          return Offset(sx(pose.x + v.x * cs - v.y * sn), sy(pose.y + v.x * sn + v.y * cs))
        }
        val ring = world(sling.ring)
        painter.drawStone(c, held.id, held.shape, pose, 1f, scale, ::sx, ::sy)
        drawLine(rope, top, ring, strokeWidth = 2f)
        drawLine(rope, ring, world(sling.left), strokeWidth = 1.6f)
        drawLine(rope, ring, world(sling.right), strokeWidth = 1.6f)
        drawCircle(rope, radius = 3.5f, center = ring, style = Stroke(width = 1.6f))
      } else {
        // Between a release and the next hook: the empty rope hangs straight down with its ring.
        val end = Offset(top.x, sy(pivot.y - TowerGame.PIVOT_ABOVE_VIEW - EMPTY_ROPE))
        drawLine(rope, top, end, strokeWidth = 2f)
        drawCircle(rope, radius = 3.5f, center = end, style = Stroke(width = 1.6f))
      }
      painter.retainSprites(liveIds)

      painter.drawTowerFog(c, w, restless, game.time, ::sy, TowerGame.PLINTH_TOP + game.height)
      painter.drawOverlay(c, w, h, restless, mist)
    }
  }

  private fun interpolate(a: Pose, b: Pose, t: Float): Pose {
    var da = b.angle - a.angle
    while (da > PI) da -= 2 * PI
    while (da < -PI) da += 2 * PI
    return Pose(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.angle + da * t)
  }

  private companion object {
    /** Visible length of the empty rope, metres. */
    const val EMPTY_ROPE = 1.0
    const val MIST_FOLLOW_SEC = 1.5
    const val MIST_LIFT_SEC = 6.0
  }
}
