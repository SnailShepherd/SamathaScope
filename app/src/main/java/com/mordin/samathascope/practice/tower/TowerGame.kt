package com.mordin.samathascope.practice.tower

import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.SceneEvent
import com.mordin.samathascope.practice.SignalQuality
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.math.sin

/**
 * The stone tower, hands-free. A crane sways above the tower and releases a stone every
 * [dropIntervalSec] once the previous one has settled. After release, everything is plain physics.
 *
 * The signal never pushes a stone. It only sets initial conditions:
 * - calm narrows and slows the crane's sway, so stones are released closer to the tower's centre
 *   with less sideways speed (a released stone keeps the crane's velocity, as a real one would);
 * - a calm, rising signal makes the next stone flatter and more regular.
 *
 * Semi-endless: settled stones well below the top are frozen (static), which bounds the work per
 * step and stops error building up in a tall stack; frozen stones far out of view are removed. A
 * stone that falls off the plinth is counted as lost and fades away. A collapse costs height but the
 * game goes on.
 */
internal class TowerGame(
  private val seed: Long,
  private val physics: StackPhysics = Dyn4jStackPhysics(),
  private val dropIntervalSec: Double = 10.0,
) {
  class Stone(val id: Int, val shape: StoneShape, val droppedAtSec: Double) {
    var previous: Pose = Pose(0.0, 0.0, 0.0)
    var current: Pose = Pose(0.0, 0.0, 0.0)
    var lostAtSec: Double = NOT_YET
    var frozen = false
    var asleepSec = 0.0
    var settled = false
    val lost: Boolean get() = lostAtSec != NOT_YET
  }

  private val stones = ArrayList<Stone>()
  private val events = ArrayList<SceneEvent>()
  private var stoneCounter = 0
  private var active: Stone? = null
  private var stillSec = 0.0

  var time = 0.0
    private set
  private var calm = 0.5
  private var lastDropSec = FIRST_DROP_AT_SEC - dropIntervalSec

  // The crane: a rope whose top end is fixed above the plinth centre (raised only as the tower grows).
  var pivotY = PLINTH_TOP + PIVOT_ABOVE_TOP
    private set
  /** The stone hanging from the rope, or null between a release and the next hook. */
  var held: Stone? = null
    private set
  private var hookedAtSec = 0.0
  var nextShape: StoneShape = StoneFactory.create(stoneSeed(0), regularity = 0.5)
    private set

  /** Highest point of the settled tower above the plinth top, metres. */
  var height = 0.0
    private set
  var bestHeight = 0.0
    private set
  private var topX = 0.0
  var droppedCount = 0
    private set
  var lostCount = 0
    private set

  /** Lowest visible world y; the camera eases up as the tower grows. */
  var cameraBottom = CAMERA_MIN_BOTTOM
    private set

  init {
    physics.addStaticBox(centerX = 0.0, centerY = -0.5, width = GROUND_WIDTH, height = 1.0, friction = StoneMaterial.GROUND_FRICTION)
    physics.addStaticBox(centerX = 0.0, centerY = PLINTH_TOP / 2, width = PLINTH_WIDTH, height = PLINTH_TOP, friction = StoneMaterial.FRICTION)
    // The first stone already hangs from the rope before the session starts, still.
    hook(NeuroInput.IDLE)
  }

  /** The eased calm (0..1) the game is responding to; the scene tints the sky with it. */
  val calmLevel: Double get() = calm

  /** How hard a stone swings when it is hooked (metres of swing) for the eased calm. */
  val swingAmplitude: Double get() = MIN_SWING + (MAX_SWING - MIN_SWING) * (1.0 - calm)

  /** Where the rope's fixed top end is, and its bottom end on the hanging stone (null when empty). */
  val pivot: Vec get() = Vec(PIVOT_X, pivotY)
  fun ropeEnd(): Vec? = held?.let { physics.ropeEnd(it.id) }

  fun step(dt: Double, input: NeuroInput) {
    time += dt
    if (input.quality != SignalQuality.LOST) {
      calm += (input.value - calm) * (1.0 - exp(-dt / CALM_EASE_SEC))
    }

    updateCrane(dt, input)

    for (s in stones) s.previous = s.current
    held?.let { it.previous = it.current }
    physics.step(dt)
    for (s in stones) physics.pose(s.id)?.let { s.current = it }
    held?.let { h -> physics.pose(h.id)?.let { h.current = it } }

    updateActiveStone(dt)
    updateLostStones()
    updateTowerTop()
    freezeAndPrune(dt)
    maybeDrop(input)

    val cameraTarget = maxOf(CAMERA_MIN_BOTTOM, PLINTH_TOP + height - CAMERA_TOP_MARGIN)
    cameraBottom += (cameraTarget - cameraBottom) * (1.0 - exp(-dt / CAMERA_EASE_SEC))
  }

  /**
   * The crane hooks the next stone as soon as the last one has settled, then pays out rope so the
   * stone comes down to just above the top by release time: a stone dropped from a metre would hit at
   * 4.4 m/s and tumble off. The rope's top stays put; the stone swings as a real pendulum.
   */
  private fun updateCrane(dt: Double, input: NeuroInput) {
    val targetPivot = PLINTH_TOP + height + PIVOT_ABOVE_TOP
    pivotY += (targetPivot - pivotY) * (1.0 - exp(-dt / PIVOT_RAISE_SEC))
    if (held == null && active == null) hook(input)
    val stone = held ?: return
    physics.movePivot(stone.id, pivot)
    val releaseAt = lastDropSec + dropIntervalSec
    val progress = ((time - hookedAtSec) / (releaseAt - hookedAtSec).coerceAtLeast(0.5)).coerceIn(0.0, 1.0)
    val lowering = smoothstep(0.1, 0.85, progress)
    val clearance = LIFT_CLEARANCE + (RELEASE_CLEARANCE - LIFT_CLEARANCE) * lowering
    val stoneHeight = stone.shape.height
    val length = pivotY - (PLINTH_TOP + height + clearance + stoneHeight)
    physics.setRopeLength(stone.id, length.coerceAtLeast(MIN_ROPE))
  }

  /**
   * Hooks the next stone under the rope's top. Its only signal-driven property is the push it starts
   * with (a steadier hand hooks it more gently): after that it is plain physics.
   */
  private fun hook(input: NeuroInput) {
    val shape = nextShape
    val attach = Vec(0.0, shape.vertices.maxOf { it.y })
    val length = pivotY - (PLINTH_TOP + height + LIFT_CLEARANCE + shape.height)
    val ropeLength = length.coerceAtLeast(MIN_ROPE)
    val x = PIVOT_X
    val y = pivotY - ropeLength - attach.y
    // Hooked at the bottom of its swing with the speed that makes a swing of [swingAmplitude].
    val omega = sqrt(StoneMaterial.GRAVITY / (ropeLength + attach.y))
    val direction = if (stoneCounter % 2 == 0) 1.0 else -1.0
    val id = physics.spawn(shape, x = x, y = y, angle = 0.0, velocityX = direction * swingAmplitude * omega, velocityY = 0.0)
    physics.hang(id, pivot, attach)
    held = Stone(id, shape, time).apply {
      current = Pose(x, y, 0.0)
      previous = current
    }
    hookedAtSec = time
    stoneCounter++
    val regularity = (0.3 + 0.55 * input.value + 0.3 * input.trend).coerceIn(0.0, 1.0)
    nextShape = StoneFactory.create(stoneSeed(stoneCounter), regularity)
  }

  private fun updateActiveStone(dt: Double) {
    val stone = active ?: return
    val slow = physics.speed(stone.id) < SETTLE_SPEED && physics.angularSpeed(stone.id) < SETTLE_ANGULAR_SPEED
    stillSec = if (slow) stillSec + dt else 0.0
    if (physics.isAsleep(stone.id) || stillSec >= SETTLE_STILL_SEC || time - stone.droppedAtSec > SETTLE_TIMEOUT_SEC || stone.lost) {
      stone.settled = true
      active = null
    }
  }

  private fun updateLostStones() {
    val iterator = stones.iterator()
    while (iterator.hasNext()) {
      val s = iterator.next()
      if (!s.lost && !s.frozen && s.current.y < PLINTH_TOP - LOST_MARGIN) {
        s.lostAtSec = time
        lostCount++
        events += SceneEvent("stone_lost", height.toFloat())
      }
      if (s.lost && time - s.lostAtSec > LOST_FADE_SEC) {
        physics.remove(s.id)
        iterator.remove()
      }
    }
  }

  private fun updateTowerTop() {
    var top = 0.0
    var x = topX
    for (s in stones) {
      if (s.lost || s === active) continue
      val stoneTop = topOf(s.shape, s.current) - PLINTH_TOP
      if (stoneTop > top) {
        top = stoneTop
        x = s.current.x
      }
    }
    height = top
    topX = if (top > 0) x else 0.0
    if (height > bestHeight + 0.05) {
      bestHeight = height
      events += SceneEvent("height", height.toFloat())
    }
  }

  private fun freezeAndPrune(dt: Double) {
    val towerTop = PLINTH_TOP + height
    val candidates = stones.filter { !it.lost && !it.frozen && it.settled }
    for (s in candidates) {
      s.asleepSec = if (physics.isAsleep(s.id)) s.asleepSec + dt else 0.0
      if (s.asleepSec >= FREEZE_AFTER_ASLEEP_SEC && topOf(s.shape, s.current) < towerTop - FREEZE_DEPTH) freeze(s)
    }
    // Hard cap on simulated stones: freeze the lowest settled ones if there are too many.
    if (physics.dynamicBodyCount() > MAX_DYNAMIC_STONES) {
      candidates.filter { !it.frozen }
        .sortedBy { it.current.y }
        .take(physics.dynamicBodyCount() - MAX_DYNAMIC_STONES)
        .forEach { freeze(it) }
    }
    // Frozen stones far below the view can never matter again.
    val iterator = stones.iterator()
    while (iterator.hasNext()) {
      val s = iterator.next()
      if (s.frozen && topOf(s.shape, s.current) < cameraBottom - PRUNE_BELOW_VIEW) {
        physics.remove(s.id)
        iterator.remove()
      }
    }
  }

  private fun freeze(s: Stone) {
    physics.freeze(s.id)
    s.frozen = true
    s.previous = s.current
  }

  private fun maybeDrop(input: NeuroInput) {
    if (active != null || input.quality == SignalQuality.LOST) return
    if (time - lastDropSec < dropIntervalSec) return
    val stone = held ?: return
    physics.release(stone.id)
    held = null
    val released = Stone(stone.id, stone.shape, time).apply {
      current = stone.current
      previous = stone.previous
    }
    stones += released
    active = released
    stillSec = 0.0
    lastDropSec = time
    droppedCount++
    events += SceneEvent("stone_dropped", calm.toFloat())
  }

  /** Stones to draw, oldest first. */
  fun stones(): List<Stone> = stones

  fun drainEvents(): List<SceneEvent> {
    if (events.isEmpty()) return emptyList()
    val drained = events.toList()
    events.clear()
    return drained
  }

  internal fun dynamicBodyCount() = physics.dynamicBodyCount()
  internal fun bodyCount() = physics.bodyCount()

  private fun stoneSeed(index: Int): Long = seed * 1_000_003L + index * 7_919L

  internal companion object {
    const val NOT_YET = -1.0
    const val FIRST_DROP_AT_SEC = 3.0
    const val GROUND_WIDTH = 60.0
    /** Narrow enough that an off-centre stone falls off instead of starting an unbuildable pile. */
    const val PLINTH_WIDTH = 1.0
    const val PLINTH_TOP = 0.45
    const val LIFT_CLEARANCE = 1.0
    /** Gap between the stone's underside and the tower top at release: a 0.12 m fall, ~1.5 m/s impact. */
    const val RELEASE_CLEARANCE = 0.12
    /** The rope's fixed top: above the plinth centre, this far above the tower top. */
    const val PIVOT_X = 0.0
    const val PIVOT_ABOVE_TOP = 2.6
    const val PIVOT_RAISE_SEC = 4.0
    const val MIN_ROPE = 0.3
    /** Swing a stone starts with: a steady hand to a shaky one. */
    const val MIN_SWING = 0.02
    const val MAX_SWING = 0.45
    const val CALM_EASE_SEC = 3.0
    const val SETTLE_SPEED = 0.03
    const val SETTLE_ANGULAR_SPEED = 0.05
    const val SETTLE_STILL_SEC = 1.0
    const val SETTLE_TIMEOUT_SEC = 10.0
    const val LOST_MARGIN = 0.05
    const val LOST_FADE_SEC = 3.0
    const val FREEZE_AFTER_ASLEEP_SEC = 2.0
    const val FREEZE_DEPTH = 1.2
    const val MAX_DYNAMIC_STONES = 25
    const val PRUNE_BELOW_VIEW = 3.0
    const val CAMERA_MIN_BOTTOM = -0.4
    const val CAMERA_TOP_MARGIN = 3.4
    const val CAMERA_EASE_SEC = 2.5
    /** World height shown on screen, metres. */
    const val VIEW_HEIGHT = 6.0

    fun smoothstep(edge0: Double, edge1: Double, x: Double): Double {
      val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0.0, 1.0)
      return t * t * (3 - 2 * t)
    }

    /** Highest world y of a stone's outline at [pose]. */
    fun topOf(shape: StoneShape, pose: Pose): Double {
      val c = cos(pose.angle)
      val s = sin(pose.angle)
      return pose.y + shape.vertices.maxOf { v -> v.x * s + v.y * c }
    }
  }
}
