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
 * Semi-endless: of the stones that have landed on the tower, all but the newest [LIVE_STONES] are
 * frozen (static, as if mortared in, and drawn with a growing cover of moss). Frozen stones never
 * thaw, so a collapse can only take down the live top, and the frozen part only grows. This also
 * bounds the work per step; frozen stones far out of view are removed. A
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
    /** When the stone was frozen into the tower; moss grows from then on. */
    var frozenAtSec = NOT_YET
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

  // The crane: a rope whose top end is fixed just above the top edge of the view, over the plinth
  // centre (it rises only with the camera). The view always shows VIEW_HEIGHT metres, whatever the
  // screen, so the rope enters from the top edge on every screen size.
  val pivotY: Double get() = cameraBottom + VIEW_HEIGHT + PIVOT_ABOVE_VIEW
  /** The stone hanging from the rope, or null between a release and the next hook. */
  var held: Stone? = null
    private set
  /** The held stone's sling (in the stone's own coordinates), or null when nothing hangs. */
  var bridle: Bridle? = null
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
    hook(NeuroInput.IDLE, swing = 0.0)
  }

  /** The eased calm (0..1) the game is responding to; the scene tints the sky with it. */
  val calmLevel: Double get() = calm

  /** How hard a stone swings when it is hooked (metres of swing) for the eased calm. */
  val swingAmplitude: Double get() = MIN_SWING + (MAX_SWING - MIN_SWING) * (1.0 - calm) * (1.0 - calm)

  /** Where the rope's fixed top end is. */
  val pivot: Vec get() = Vec(PIVOT_X, pivotY)

  fun step(dt: Double, input: NeuroInput) {
    time += dt
    if (input.quality != SignalQuality.LOST) {
      calm += (input.value - calm) * (1.0 - exp(-dt / CALM_EASE_SEC))
    }

    updateCrane(input)

    for (s in stones) s.previous = s.current
    held?.let { it.previous = it.current }
    physics.step(dt)
    for (s in stones) physics.pose(s.id)?.let { s.current = it }
    held?.let { h -> physics.pose(h.id)?.let { h.current = it } }

    updateActiveStone(dt)
    updateLostStones()
    updateTowerTop()
    freezeAndPrune()
    maybeDrop(input)

    val cameraTarget = maxOf(CAMERA_MIN_BOTTOM, PLINTH_TOP + height - CAMERA_TOP_MARGIN)
    cameraBottom += (cameraTarget - cameraBottom) * (1.0 - exp(-dt / CAMERA_EASE_SEC))
  }

  /**
   * The crane hooks the next stone as soon as the last one has settled, then pays out rope so the
   * stone comes down to just above the top by release time: a stone dropped from a metre would hit at
   * 4.4 m/s and tumble off. The rope's top stays put; the stone swings as a real pendulum.
   */
  private fun updateCrane(input: NeuroInput) {
    if (held == null && active == null) hook(input)
    val stone = held ?: return
    val sling = bridle ?: return
    physics.movePivot(stone.id, pivot)
    val releaseAt = releaseAtSec()
    val progress = ((time - hookedAtSec) / (releaseAt - hookedAtSec).coerceAtLeast(0.5)).coerceIn(0.0, 1.0)
    val lowering = smoothstep(0.1, 0.85, progress)
    val clearance = LIFT_CLEARANCE + (RELEASE_CLEARANCE - LIFT_CLEARANCE) * lowering
    val length = pivotY - (PLINTH_TOP + height + clearance + sling.depth)
    physics.setRopeLength(stone.id, length.coerceAtLeast(MIN_ROPE))
  }

  /**
   * Hooks the next stone under the rope's top, slung in a bridle. Its only signal-driven property is
   * the push it starts with (a steadier hand hooks it more gently): after that it is plain physics.
   */
  private fun hook(input: NeuroInput, swing: Double = swingAmplitude) {
    val shape = nextShape
    val sling = Bridle.of(shape)
    val length = pivotY - (PLINTH_TOP + height + LIFT_CLEARANCE + sling.depth)
    val ropeLength = length.coerceAtLeast(MIN_ROPE)
    val x = PIVOT_X
    val y = pivotY - ropeLength - sling.ring.y
    // Hooked at the bottom of its swing with the speed that makes a swing of [swingAmplitude], and
    // turning with the rope as one rigid pendulum would, so it swings without starting to rock.
    val reach = ropeLength + sling.ring.y
    val omega = sqrt(StoneMaterial.GRAVITY / reach)
    val direction = if (stoneCounter % 2 == 0) 1.0 else -1.0
    val velocity = direction * swing * omega
    val id = physics.spawn(shape, x = x, y = y, angle = 0.0, velocityX = velocity, velocityY = 0.0, angularVelocity = velocity / reach)
    physics.hang(id, pivot, sling.ring)
    bridle = sling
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
      // Off the slab: below its top, or beside it and no higher than its top (the slab is low, so a
      // thick stone lying on the ground beside it can sit higher than the slab top minus a margin).
      val beside = kotlin.math.abs(s.current.x) > PLINTH_WIDTH / 2 + LOST_MARGIN && s.current.y < PLINTH_TOP + BESIDE_MARGIN
      if (!s.lost && !s.frozen && (s.current.y < PLINTH_TOP - LOST_MARGIN || beside)) {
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

  private fun freezeAndPrune() {
    // Landed stones, oldest first (the list is in drop order): all but the newest LIVE_STONES freeze,
    // each once it is at rest, in order.
    var live = 0
    for (s in stones) if (!s.lost && !s.frozen && s.settled) live++
    for (s in stones) {
      if (live <= LIVE_STONES) break
      if (s.lost || s.frozen || !s.settled) continue
      val resting = physics.isAsleep(s.id) ||
        (physics.speed(s.id) < SETTLE_SPEED && physics.angularSpeed(s.id) < SETTLE_ANGULAR_SPEED)
      if (!resting) break // Wait for it, so stones freeze strictly from the bottom up.
      freeze(s)
      live--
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
    s.frozenAtSec = time
    s.previous = s.current
  }

  private fun maybeDrop(input: NeuroInput) {
    if (active != null || input.quality == SignalQuality.LOST) return
    if (time < releaseAtSec()) return
    val stone = held ?: return
    physics.release(stone.id)
    held = null
    bridle = null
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

  /**
   * When the held stone may be released: the drop interval after the last drop, but never before it
   * has hung [MIN_HANG_SEC] (less for a faster cadence), so a stone hooked late (after a slow
   * settle) is still lowered first.
   */
  private fun releaseAtSec(): Double =
    maxOf(lastDropSec + dropIntervalSec, hookedAtSec + minOf(MIN_HANG_SEC, dropIntervalSec * MIN_HANG_SHARE))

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
    /** Shortest time a stone hangs before release: long enough for the rope to lower it. */
    const val MIN_HANG_SEC = 3.0
    /** With a short drop interval, the shortest hang is this share of it instead. */
    const val MIN_HANG_SHARE = 0.3
    const val GROUND_WIDTH = 60.0
    /** Just wider than a stone (0.5 m), so an off-centre stone falls off instead of landing beside the tower. */
    const val PLINTH_WIDTH = 0.6
    /** The slab's top: a low rock, just off the ground. */
    const val PLINTH_TOP = 0.15
    const val LIFT_CLEARANCE = 0.6
    /** Gap between the stone's underside and the tower top at release: a 0.12 m fall, ~1.5 m/s impact. */
    const val RELEASE_CLEARANCE = 0.12
    /** The rope's fixed top: over the plinth centre, just above the top edge of the view. */
    const val PIVOT_X = 0.0
    const val PIVOT_ABOVE_VIEW = 0.3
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
    const val BESIDE_MARGIN = 0.04
    const val LOST_FADE_SEC = 3.0
    /** Landed stones that stay live physics; all older ones are frozen into the tower. */
    const val LIVE_STONES = 1
    const val PRUNE_BELOW_VIEW = 3.0
    /**
     * The ground sits low on screen, with a strip of pebbled ground in front of the tower — but
     * above the floating session bar and calibration card, which cover the bottom of the view: the
     * floor and the platform it holds stay clearly visible once the calibrations are done.
     */
    const val CAMERA_MIN_BOTTOM = -0.50
    /** The tower's top is kept this far below the top of the view: about half way up. */
    const val CAMERA_TOP_MARGIN = 1.8
    const val CAMERA_EASE_SEC = 2.5
    /** World height shown on screen, metres. */
    const val VIEW_HEIGHT = 3.6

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

/**
 * A crane sling: two legs from points on the stone's top, either side of its centre of mass, up to a
 * ring directly above the centre of mass, where the crane rope is tied. All in the stone's own
 * coordinates (origin at the centre of mass).
 *
 * While both legs are taut, legs and stone form a rigid triangle, so the stone hangs from the ring as
 * if from a point fixed above it: the physics simulates exactly that. Raising the hanging point from
 * the stone's top to the ring is what steadies it: to turn the stone over, the swing has to lift its
 * centre of mass by twice the ring's height above it, three to five times more than before.
 */
internal class Bridle(val ring: Vec, val left: Vec, val right: Vec, val depth: Double) {
  companion object {
    /** How far out the legs grip, as a share of the stone's half-width. */
    const val SPREAD = 0.6
    /** Ring height above the stone's top, per metre of leg spread: legs about 40 degrees from vertical. */
    const val RING_RISE = 1.2
    const val MIN_RING_RISE = 0.12

    fun of(shape: StoneShape): Bridle {
      val reach = minOf(shape.vertices.maxOf { it.x }, -shape.vertices.minOf { it.x }) * SPREAD
      val left = Vec(-reach, topAt(shape, -reach))
      val right = Vec(reach, topAt(shape, reach))
      val ring = Vec(0.0, shape.vertices.maxOf { it.y } + maxOf(MIN_RING_RISE, RING_RISE * reach))
      return Bridle(ring, left, right, depth = ring.y - shape.vertices.minOf { it.y })
    }

    /** The y of the stone's upper outline at [x]. */
    private fun topAt(shape: StoneShape, x: Double): Double {
      var top = -Double.MAX_VALUE
      val v = shape.vertices
      for (i in v.indices) {
        val a = v[i]
        val b = v[(i + 1) % v.size]
        if ((x - a.x) * (x - b.x) > 0 || a.x == b.x) continue
        top = maxOf(top, a.y + (b.y - a.y) * (x - a.x) / (b.x - a.x))
      }
      return if (top == -Double.MAX_VALUE) v.maxOf { it.y } else top
    }
  }
}
