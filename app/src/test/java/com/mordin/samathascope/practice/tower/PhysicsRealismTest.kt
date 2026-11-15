package com.mordin.samathascope.practice.tower

import com.google.common.truth.Truth.assertThat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt
import org.junit.Test

/**
 * Checks the tower physics against textbook mechanics, so "realistic" is measured, not eyeballed.
 * Everything runs at the scene's real step (1/120 s) and settings.
 */
class PhysicsRealismTest {

  private val dt = Dyn4jStackPhysics.STEP_SEC
  private val g = StoneMaterial.GRAVITY

  private fun box(width: Double, height: Double) = StoneShape(
    listOf(Vec(-width / 2, -height / 2), Vec(width / 2, -height / 2), Vec(width / 2, height / 2), Vec(-width / 2, height / 2)),
    tone = 0.5f,
  )

  /** Ground: a wide static slab whose top surface is at y = 0. */
  private fun StackPhysics.ground(friction: Double = StoneMaterial.FRICTION) =
    addStaticBox(centerX = 0.0, centerY = -0.5, width = 200.0, height = 1.0, friction = friction)

  private fun StackPhysics.run(seconds: Double) = repeat((seconds / dt).toInt()) { step(dt) }

  @Test
  fun freeFall_takesSqrtTwoHOverG() {
    val physics = Dyn4jStackPhysics()
    val id = physics.spawn(box(0.3, 0.3), x = 0.0, y = 10.0, angle = 0.0, velocityX = 0.0, velocityY = 0.0)
    val h = 2.0
    var t = 0.0
    while (physics.pose(id)!!.y > 10.0 - h) {
      physics.step(dt)
      t += dt
    }
    assertThat(t).isWithin(sqrt(2 * h / g) * 0.02).of(sqrt(2 * h / g))
  }

  @Test
  fun stoneOnRamp_holdsBelowFrictionAngle_slidesAbove() {
    // tan(25°) = 0.47 < μ = 0.65 < tan(40°) = 0.84.
    fun slideAfterThreeSeconds(rampDegrees: Double): Double {
      val physics = Dyn4jStackPhysics(gravityTilt = rampDegrees * PI / 180)
      physics.ground(friction = StoneMaterial.FRICTION)
      val id = physics.spawn(box(0.4, 0.2), x = 0.0, y = 0.1005, angle = 0.0, velocityX = 0.0, velocityY = 0.0)
      physics.run(3.0)
      return abs(physics.pose(id)!!.x)
    }
    assertThat(slideAfterThreeSeconds(25.0)).isLessThan(0.01)
    // Sliding: a = g (sin θ − μ cos θ) ≈ 1.42 m/s², so about 6 m in 3 s.
    val slid = slideAfterThreeSeconds(40.0)
    val expected = 0.5 * g * (kotlin.math.sin(40 * PI / 180) - 0.65 * kotlin.math.cos(40 * PI / 180)) * 9
    assertThat(slid).isWithin(expected * 0.15).of(expected)
  }

  @Test
  fun droppedStone_barelyBounces() {
    // Rebound height of a restitution-e impact is at most e² h (here 0.08² × 1 m = 6.4 mm).
    val physics = Dyn4jStackPhysics()
    physics.ground()
    val id = physics.spawn(box(0.4, 0.2), x = 0.0, y = 1.1, angle = 0.0, velocityX = 0.0, velocityY = 0.0)
    var touched = false
    var highestAfterImpact = 0.0
    repeat((3.0 / dt).toInt()) {
      physics.step(dt)
      val bottom = physics.pose(id)!!.y - 0.1
      if (bottom < 0.002) touched = true
      if (touched) highestAfterImpact = maxOf(highestAfterImpact, bottom)
    }
    assertThat(touched).isTrue()
    assertThat(highestAfterImpact).isAtMost(0.08 * 0.08 * 1.0 + 0.004)
  }

  @Test
  fun restingStone_doesNotCreep() {
    val physics = Dyn4jStackPhysics()
    physics.ground()
    val stone = StoneFactory.create(seed = 11L, regularity = 0.5)
    val id = physics.spawn(stone, x = 0.0, y = stone.height, angle = 0.0, velocityX = 0.0, velocityY = 0.0)
    physics.run(3.0) // Fall and settle.
    val settled = physics.pose(id)!!
    physics.run(10.0)
    val later = physics.pose(id)!!
    assertThat(hypot(later.x - settled.x, later.y - settled.y)).isLessThan(0.001)
    assertThat(abs(later.angle - settled.angle)).isLessThan(0.001)
    assertThat(physics.isAsleep(id)).isTrue()
  }

  @Test
  fun fifteenStoneStack_withFrozenBase_standsForAMinute() {
    val physics = Dyn4jStackPhysics()
    physics.ground()
    val ids = ArrayList<Int>()
    var top = 0.0
    repeat(15) { i ->
      val stone = StoneFactory.create(seed = 100L + i, regularity = 1.0)
      val id = physics.spawn(stone, x = 0.0, y = top + stone.height / 2 + 0.01, angle = 0.0, velocityX = 0.0, velocityY = 0.0)
      ids += id
      physics.run(2.0)
      top = physics.pose(id)!!.y + stone.height / 2
      // The game's rule: stones well below the top become static.
      ids.filter { physics.pose(it)!!.y < top - 4 * 0.2 }.forEach { physics.freeze(it) }
    }
    val before = ids.associateWith { physics.pose(it)!! }
    physics.run(60.0)
    for (id in ids) {
      val a = before.getValue(id)
      val b = physics.pose(id)!!
      assertThat(hypot(b.x - a.x, b.y - a.y)).isLessThan(0.02)
    }
    assertThat(physics.dynamicBodyCount()).isLessThan(8)
  }

  @Test
  fun stones_areConvexCounterClockwiseAndCentred() {
    repeat(200) { seed ->
      val stone = StoneFactory.create(seed.toLong(), regularity = (seed % 5) / 4.0)
      assertThat(stone.vertices.size).isAtLeast(3)
      assertThat(StoneFactory.area(stone.vertices)).isGreaterThan(0.0) // Counter-clockwise.
      assertThat(stone.width).isIn(com.google.common.collect.Range.closed(0.25, 0.9))
      val v = stone.vertices
      for (i in v.indices) {
        val a = v[i]
        val b = v[(i + 1) % v.size]
        val c = v[(i + 2) % v.size]
        val cross = (b.x - a.x) * (c.y - b.y) - (b.y - a.y) * (c.x - b.x)
        assertThat(cross).isGreaterThan(0.0) // Strictly convex.
      }
      // Centroid at the origin.
      val recentred = StoneFactory.centreOnCentroid(v)
      assertThat(abs(recentred[0].x - v[0].x)).isLessThan(1e-9)
    }
  }

  @Test
  fun regularStones_areFlatterThanIrregularOnes() {
    val flat = (0 until 100).map { StoneFactory.create(it.toLong(), 1.0).let { s -> s.width / s.height } }.average()
    val round = (0 until 100).map { StoneFactory.create(it.toLong(), 0.0).let { s -> s.width / s.height } }.average()
    assertThat(flat).isGreaterThan(round + 0.5)
  }
}
