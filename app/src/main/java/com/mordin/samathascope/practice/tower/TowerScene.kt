package com.mordin.samathascope.practice.tower

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.PracticeScene
import com.mordin.samathascope.practice.SceneEvent
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The stone tower: real rigid-body physics (see [TowerGame] and [Dyn4jStackPhysics]) drawn at true
 * scale, 3.6 metres of world on screen (the tower top about half way up). Poses are interpolated between physics steps, so motion is
 * smooth at any frame rate. Calm clears the sky from dusk towards a bright morning.
 */
internal class TowerScene(seed: Long) : PracticeScene {
  override val stepSec: Float get() = Dyn4jStackPhysics.STEP_SEC.toFloat()
  override val maxFps: Int get() = 60
  override val mistColor: Color get() = Color(0xFFDDE3E8)

  private val game = TowerGame(seed = seed)
  private val path = Path()
  private val moss = Path()
  private val hillsFar = Path()
  private val hillsNear = Path()
  private var hillsSize = Size.Zero
  private val worldX = DoubleArray(32)
  private val worldY = DoubleArray(32)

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

    val viewTop = bottom + TowerGame.VIEW_HEIGHT
    for (stone in game.stones()) {
      val pose = interpolate(stone.previous, stone.current, alpha)
      if (pose.y < bottom - 1.0 || pose.y > viewTop + 1.0) continue // Off screen.
      val fade = if (stone.lost) (1.0 - (game.time - stone.lostAtSec) / TowerGame.LOST_FADE_SEC).coerceIn(0.0, 1.0) else 1.0
      drawStone(stone.shape, pose, fade.toFloat(), scale, ::sx, ::sy)
      if (stone.frozen) drawMoss(stone, pose, scale, ::sx, ::sy)
    }
    // Vines last, so they hang over the stones below.
    for (stone in game.stones()) {
      if (!stone.frozen || stone.current.y < bottom - 1.0 || stone.current.y > viewTop + 1.0) continue
      drawVines(stone, stone.current, scale, ::sx, ::sy)
    }

    // The crane's rope comes down from above the top edge; the stone hangs in a two-legged sling.
    val pivot = game.pivot
    val held = game.held
    val sling = game.bridle
    val top = Offset(sx(pivot.x), sy(pivot.y))
    if (held != null && sling != null) {
      val pose = interpolate(held.previous, held.current, alpha)
      fun world(v: Vec): Offset {
        val c = cos(pose.angle)
        val s = sin(pose.angle)
        return Offset(sx(pose.x + v.x * c - v.y * s), sy(pose.y + v.x * s + v.y * c))
      }
      val ring = world(sling.ring)
      drawStone(held.shape, pose, 1f, scale, ::sx, ::sy)
      drawLine(ROPE, top, ring, strokeWidth = 2f)
      drawLine(ROPE, ring, world(sling.left), strokeWidth = 1.6f)
      drawLine(ROPE, ring, world(sling.right), strokeWidth = 1.6f)
      drawCircle(ROPE, radius = 3.5f, center = ring, style = Stroke(width = 1.6f))
    } else {
      // Between a release and the next hook: the empty rope hangs straight down with its ring.
      val end = Offset(top.x, sy(pivot.y - TowerGame.PIVOT_ABOVE_VIEW - EMPTY_ROPE))
      drawLine(ROPE, top, end, strokeWidth = 2f)
      drawCircle(ROPE, radius = 3.5f, center = end, style = Stroke(width = 1.6f))
    }
  }

  private fun DrawScope.drawSky(calm: Float, cameraBottom: Float) {
    val top = lerp(SKY_DUSK, SKY_CLEAR, calm)
    drawRect(Brush.verticalGradient(listOf(top, lerp(HORIZON_DUSK, HORIZON_CLEAR, calm))))
    // Two ridges of distant hills that drift down slowly as the camera rises (parallax). Their
    // outlines are built once per screen size and only shifted each frame.
    if (size != hillsSize) {
      hillsSize = size
      buildHills(hillsFar, HILLS_FAR_LAYER)
      buildHills(hillsNear, HILLS_NEAR_LAYER)
    }
    for (layer in 0..1) {
      val depth = if (layer == 0) HILLS_FAR_LAYER else HILLS_NEAR_LAYER
      val base = size.height * (0.72f + depth * 0.4f) + cameraBottom * depth * size.height / TowerGame.VIEW_HEIGHT.toFloat()
      translate(top = base) { drawPath(if (layer == 0) hillsFar else hillsNear, if (layer == 0) HILLS_FAR else HILLS_NEAR) }
    }
  }

  /** A ridge outline with its baseline at y = 0, filled down to well below the screen. */
  private fun DrawScope.buildHills(path: Path, layer: Float) {
    path.reset()
    path.moveTo(0f, size.height)
    var x = 0f
    while (x <= size.width + 8f) {
      val u = x / size.width
      path.lineTo(x, -size.height * (0.05f + 0.04f * sin(u * 7f + layer * 20f) + 0.02f * sin(u * 17f + layer * 5f)))
      x += 8f
    }
    path.lineTo(size.width, size.height)
    path.close()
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

  /** Puts the stone's outline in world coordinates into [worldX]/[worldY]; returns the vertex count. */
  private fun toWorld(stone: TowerGame.Stone, pose: Pose): Int {
    val c = cos(pose.angle)
    val s = sin(pose.angle)
    val v = stone.shape.vertices
    for (i in v.indices) {
      worldX[i] = pose.x + v[i].x * c - v[i].y * s
      worldY[i] = pose.y + v[i].x * s + v[i].y * c
    }
    return v.size
  }

  /** How far moss has grown on a frozen stone, 0..1: it starts at once and fills in over a minute. */
  private fun mossGrowth(stone: TowerGame.Stone): Float =
    (1.0 - exp(-(game.time - stone.frozenAtSec) / MOSS_GROW_SEC)).toFloat()

  /**
   * Moss on a stone frozen into the tower, so the player sees where the solid part ends: cushions
   * along its upward faces that appear one by one and swell, in three greens, with a few tiny pale
   * flowers once it is mature. Clipped to the stone's outline (still in [path] from drawStone).
   */
  private fun DrawScope.drawMoss(
    stone: TowerGame.Stone,
    pose: Pose,
    scale: Float,
    sx: (Double) -> Float,
    sy: (Double) -> Float,
  ) {
    val growth = mossGrowth(stone)
    if (growth <= 0.01f) return
    val n = toWorld(stone, pose)
    clipPath(path) {
      var clump = 0
      for (i in 0 until n) {
        val j = (i + 1) % n
        val dx = worldX[j] - worldX[i]
        val dy = worldY[j] - worldY[i]
        val len = hypot(dx, dy)
        // Counter-clockwise outline: the outward normal is (dy, -dx); keep the faces looking up.
        if (len < 1e-6 || -dx / len < UPWARD_FACE) continue
        val count = (len / CLUMP_SPACING).toInt().coerceAtLeast(1)
        for (k in 0..count) {
          val id = clump++
          // Each cushion starts at its own moment and swells to its own size.
          val start = 0.6f * hash(stone.id, 400 + id).toFloat()
          val own = ((growth - start) / (1f - start)).coerceIn(0f, 1f)
          if (own <= 0f) continue
          val t = (k + 0.5 * (hash(stone.id, 500 + id) - 0.5)) / count
          val x = worldX[i] + dx * t
          val y = worldY[i] + dy * t
          val radius = own * (0.018f + 0.022f * hash(stone.id, 600 + id).toFloat()) * scale
          val shade = when ((hash(stone.id, 700 + id) * 3).toInt()) {
            0 -> MOSS_DARK
            1 -> MOSS
            else -> MOSS_LIGHT
          }
          drawCircle(shade, radius = radius, center = Offset(sx(x), sy(y)))
          // A highlight where the light falls, and on a mature cushion now and then a tiny flower.
          drawCircle(MOSS_LIGHT, radius = radius * 0.35f, center = Offset(sx(x), sy(y) + radius * 0.25f))
          if (own > 0.85f && hash(stone.id, 800 + id) < 0.18) {
            drawCircle(MOSS_FLOWER, radius = 0.006f * scale, center = Offset(sx(x), sy(y) + radius * 0.45f))
          }
        }
      }
    }
  }

  /**
   * Vines on a frozen stone: one to three, hanging from its shoulders over its sides (or from the
   * top of it down its face). They keep growing for a couple of minutes, sway in a slow wind, and
   * their leaves unfurl as the vine passes and flutter. Drawn unclipped, over the stones below.
   */
  private fun DrawScope.drawVines(
    stone: TowerGame.Stone,
    pose: Pose,
    scale: Float,
    sx: (Double) -> Float,
    sy: (Double) -> Float,
  ) {
    val age = game.time - stone.frozenAtSec - VINE_DELAY_SEC
    if (age <= 0) return
    val reachShare = 1.0 - exp(-age / VINE_GROW_SEC)
    val n = toWorld(stone, pose)
    // The upper outline's leftmost and rightmost points, and the highest point.
    var left = -1
    var right = -1
    var top = 0
    for (i in 0 until n) {
      if (worldY[i] > worldY[top]) top = i
      val j = (i + 1) % n
      val dx = worldX[j] - worldX[i]
      val len = hypot(dx, worldY[j] - worldY[i])
      if (len < 1e-6 || -dx / len < UPWARD_FACE) continue
      if (left < 0 || worldX[j] < worldX[left]) left = j
      if (right < 0 || worldX[i] > worldX[right]) right = i
    }
    if (left < 0) return
    val vines = 1 + (hash(stone.id, 900) * 3).toInt().coerceAtMost(2)
    val t = game.time
    for (v in 0 until vines) {
      val anchor = when ((v + (hash(stone.id, 901) * 3).toInt()) % 3) {
        0 -> left
        1 -> right
        else -> top
      }
      // Shoulder vines first reach outward over the edge, then hang.
      val outward = when (anchor) {
        left -> -1.0
        right -> 1.0
        else -> 0.0
      }
      val length = reachShare * (0.22 + 0.4 * hash(stone.id, 910 + v))
      if (length < 0.02) continue
      val step = length / VINE_PIECES
      val phase = 6.283 * hash(stone.id, 920 + v)
      val sway = 0.10 * sin(0.7 * t + phase) + 0.04 * sin(1.9 * t + 2 * phase)
      var x = worldX[anchor] - outward * 0.01
      var y = worldY[anchor] - 0.005
      for (k in 1..VINE_PIECES) {
        val f = k.toDouble() / VINE_PIECES
        // Angle from straight down: an outward reach near the anchor, more sway towards the tip.
        val angle = outward * 1.1 * exp(-k / 2.0) + sway * f
        val nx = x + sin(angle) * step
        val ny = y - cos(angle) * step
        val width = ((0.010 - 0.005 * f) * scale).toFloat()
        drawLine(VINE, Offset(sx(x), sy(y)), Offset(sx(nx), sy(ny)), strokeWidth = width, cap = StrokeCap.Butt)
        // A leaf on alternate sides, unfurling over the vine's newest few pieces, fluttering.
        val unfurl = ((VINE_PIECES - k + 0.5) / 2.5).coerceIn(0.0, 1.0)
        val side = if (k % 2 == 0) 1.0 else -1.0
        val flutter = 0.004 * sin(2.3 * t + k + phase)
        val leafX = nx + side * (0.012 + flutter) * cos(angle)
        val leafY = ny + side * 0.012 * sin(angle) + flutter
        val radius = (unfurl * (0.008 + 0.006 * hash(stone.id, 940 + v * 16 + k)) * scale).toFloat()
        if (radius > 0.5f) drawCircle(if (k % 3 == 0) MOSS_LIGHT else MOSS, radius = radius, center = Offset(sx(leafX), sy(leafY)))
        x = nx
        y = ny
      }
    }
  }

  /** A stable pseudo-random 0..1 per stone and index, so moss is drawn the same every frame. */
  private fun hash(id: Int, k: Int): Double {
    var h = id * 0x27D4EB2D + k * 0x165667B1
    h = h xor (h ushr 15)
    h *= 0x2C1B3C6D
    h = h xor (h ushr 12)
    return (h ushr 8) / 16_777_216.0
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
    const val HILLS_FAR_LAYER = 0.12f
    const val HILLS_NEAR_LAYER = 0.25f
    val HILLS_FAR = Color(0x553D4A5C)
    val HILLS_NEAR = Color(0x88384252)
    val GROUND = Color(0xFF4A4238)
    val PLINTH = Color(0xFF6E655B)
    val BEST_LINE = Color(0x66FFD27A)
    val ROPE = Color(0xCC2B2B2B)
    /** Visible length of the empty rope, metres. */
    const val EMPTY_ROPE = 1.0
    val MOSS = Color(0xFF5B7A35)
    val MOSS_LIGHT = Color(0xFF86A34C)
    val MOSS_DARK = Color(0xFF3E5A27)
    val MOSS_FLOWER = Color(0xFFF2EBC4)
    val VINE = Color(0xFF4A6630)
    /** Seconds for moss to cover most of a frozen stone. */
    const val MOSS_GROW_SEC = 25.0
    /** Gap between moss cushions along a face, metres. */
    const val CLUMP_SPACING = 0.035
    /** Vines start once the moss has a hold, then reach most of their length in a few minutes. */
    const val VINE_DELAY_SEC = 8.0
    const val VINE_GROW_SEC = 70.0
    const val VINE_PIECES = 8
    /** A face counts as upward when its outward normal is within about 70 degrees of straight up. */
    const val UPWARD_FACE = 0.35
    val STONE_DARK = Color(0xFF6F6B64)
    val STONE_LIGHT = Color(0xFFADA595)
    val STONE_EDGE = Color(0xFF3F3C37)
  }
}
