package com.mordin.samathascope.practice.tower

import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.SceneEvent
import com.mordin.samathascope.practice.SignalQuality
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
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

  // Crane.
  private var cranePhase = 0.0
  private var craneCentre = 0.0
  var craneX = 0.0
    private set
  private var craneVelocityX = 0.0
  var craneY = PLINTH_TOP + 1.2
    private set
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
  }

  /** The eased calm (0..1) the game is responding to; the scene tints the sky with it. */
  val calmLevel: Double get() = calm

  /** Current crane sway amplitude (metres) for the eased calm. */
  val craneAmplitude: Double get() = MIN_SWAY + (MAX_SWAY - MIN_SWAY) * (1.0 - calm)

  fun step(dt: Double, input: NeuroInput) {
    time += dt
    if (input.quality != SignalQuality.LOST) {
      calm += (input.value - calm) * (1.0 - exp(-dt / CALM_EASE_SEC))
    }

    updateCrane(dt)

    for (s in stones) s.previous = s.current
    physics.step(dt)
    for (s in stones) physics.pose(s.id)?.let { s.current = it }

    updateActiveStone(dt)
    updateLostStones()
    updateTowerTop()
    freezeAndPrune(dt)
    maybeDrop(input)

    val cameraTarget = maxOf(CAMERA_MIN_BOTTOM, PLINTH_TOP + height - CAMERA_TOP_MARGIN)
    cameraBottom += (cameraTarget - cameraBottom) * (1.0 - exp(-dt / CAMERA_EASE_SEC))
  }

  private fun updateCrane(dt: Double) {
    val frequency = MIN_SWAY_HZ + (MAX_SWAY_HZ - MIN_SWAY_HZ) * (1.0 - calm)
    cranePhase = (cranePhase + 2 * PI * frequency * dt) % (2 * PI)
    craneCentre += (topX - craneCentre) * (1.0 - exp(-dt / CRANE_FOLLOW_SEC))
    val previousX = craneX
    craneX = craneCentre + craneAmplitude * sin(cranePhase)
    craneVelocityX = if (dt > 0) (craneX - previousX) / dt else 0.0
    // The crane lifts the next stone high, then lowers it to just above the top before release, as
    // a careful stacker would: a stone dropped from a metre would hit at 4.4 m/s and tumble off.
    val progress = ((time - lastDropSec) / dropIntervalSec).coerceIn(0.0, 1.0)
    val lowering = smoothstep(0.15, 0.85, progress)
    val clearance = LIFT_CLEARANCE + (RELEASE_CLEARANCE - LIFT_CLEARANCE) * lowering
    val stoneBottom = -nextShape.vertices.minOf { it.y }
    val targetY = PLINTH_TOP + height + clearance + stoneBottom
    craneY += (targetY - craneY) * (1.0 - exp(-dt / CRANE_LOWER_SEC))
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
    val shape = nextShape
    val id = physics.spawn(shape, x = craneX, y = craneY, angle = 0.0, velocityX = craneVelocityX, velocityY = 0.0)
    val stone = Stone(id, shape, time).apply {
      current = Pose(craneX, craneY, 0.0)
      previous = current
    }
    stones += stone
    active = stone
    stillSec = 0.0
    lastDropSec = time
    droppedCount++
    events += SceneEvent("stone_dropped", calm.toFloat())
    stoneCounter++
    val regularity = (0.3 + 0.55 * input.value + 0.3 * input.trend).coerceIn(0.0, 1.0)
    nextShape = StoneFactory.create(stoneSeed(stoneCounter), regularity)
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
    const val PLINTH_WIDTH = 1.4
    const val PLINTH_TOP = 0.45
    const val LIFT_CLEARANCE = 1.0
    /** Gap between the stone's underside and the tower top at release: a 0.12 m fall, ~1.5 m/s impact. */
    const val RELEASE_CLEARANCE = 0.12
    const val CRANE_LOWER_SEC = 0.5
    const val MIN_SWAY = 0.06
    const val MAX_SWAY = 0.75
    const val MIN_SWAY_HZ = 0.07
    const val MAX_SWAY_HZ = 0.22
    const val CALM_EASE_SEC = 3.0
    const val CRANE_FOLLOW_SEC = 3.0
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
