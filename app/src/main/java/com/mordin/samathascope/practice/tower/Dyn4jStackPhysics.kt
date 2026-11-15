package com.mordin.samathascope.practice.tower

import org.dyn4j.dynamics.Body
import org.dyn4j.dynamics.ContinuousDetectionMode
import org.dyn4j.geometry.Geometry
import org.dyn4j.geometry.MassType
import org.dyn4j.geometry.Polygon
import org.dyn4j.geometry.Vector2
import org.dyn4j.world.World
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * [StackPhysics] on dyn4j, configured for realism rather than for effect:
 * - true gravity and SI units; no linear damping and only a trace of angular damping;
 * - a fixed 1/120 s step with more solver iterations than the defaults, which is what makes tall
 *   stacks of irregular stones hold still instead of creeping;
 * - continuous collision detection, so a falling stone can never tunnel through another;
 * - sleeping, so settled stones cost nothing and stop accumulating solver error.
 */
internal class Dyn4jStackPhysics(
  private val stepSec: Double = STEP_SEC,
  /** Tests only: tilting gravity over a flat floor is physically identical to a ramp. */
  gravityTilt: Double = 0.0,
) : StackPhysics {
  private val world = World<Body>().apply {
    setGravity(StoneMaterial.GRAVITY * sin(gravityTilt), -StoneMaterial.GRAVITY * cos(gravityTilt))
    settings.setStepFrequency(stepSec)
    settings.velocityConstraintSolverIterations = VELOCITY_ITERATIONS
    settings.positionConstraintSolverIterations = POSITION_ITERATIONS
    settings.continuousDetectionMode = ContinuousDetectionMode.ALL
    settings.isAtRestDetectionEnabled = true
  }
  private val bodies = HashMap<Int, Body>()
  private val frozen = HashSet<Int>()
  private var nextId = 1

  override fun addStaticBox(centerX: Double, centerY: Double, width: Double, height: Double, friction: Double) {
    val body = Body()
    body.addFixture(Geometry.createRectangle(width, height)).apply {
      setFriction(friction)
      setRestitution(StoneMaterial.RESTITUTION)
    }
    body.setMass(MassType.INFINITE)
    body.translate(centerX, centerY)
    world.addBody(body)
  }

  override fun spawn(shape: StoneShape, x: Double, y: Double, angle: Double, velocityX: Double, velocityY: Double): Int {
    val body = Body()
    val polygon = Polygon(*shape.vertices.map { Vector2(it.x, it.y) }.toTypedArray())
    body.addFixture(polygon).apply {
      setDensity(StoneMaterial.DENSITY)
      setFriction(StoneMaterial.FRICTION)
      setRestitution(StoneMaterial.RESTITUTION)
    }
    body.setMass(MassType.NORMAL)
    body.setLinearDamping(0.0)
    body.setAngularDamping(ANGULAR_DAMPING)
    body.rotate(angle)
    body.translate(x, y)
    body.setLinearVelocity(velocityX, velocityY)
    val id = nextId++
    bodies[id] = body
    world.addBody(body)
    return id
  }

  /** The world always advances by its configured fixed step; [dt] must match it. */
  override fun step(dt: Double) {
    require(abs(dt - stepSec) < 1e-9) { "Dyn4jStackPhysics steps at $stepSec s, got $dt" }
    world.step(1)
  }

  override fun pose(id: Int): Pose? {
    val t = bodies[id]?.transform ?: return null
    return Pose(t.translationX, t.translationY, t.rotationAngle)
  }

  override fun speed(id: Int): Double = bodies[id]?.linearVelocity?.magnitude ?: 0.0

  override fun angularSpeed(id: Int): Double = abs(bodies[id]?.angularVelocity ?: 0.0)

  override fun isAsleep(id: Int): Boolean = bodies[id]?.isAtRest ?: true

  override fun freeze(id: Int) {
    val body = bodies[id] ?: return
    if (!frozen.add(id)) return
    body.setLinearVelocity(0.0, 0.0)
    body.setAngularVelocity(0.0)
    body.setMass(MassType.INFINITE)
  }

  override fun remove(id: Int) {
    val body = bodies.remove(id) ?: return
    frozen.remove(id)
    world.removeBody(body)
  }

  override fun dynamicBodyCount(): Int = bodies.size - frozen.size

  override fun bodyCount(): Int = world.bodyCount

  internal companion object {
    const val STEP_SEC = 1.0 / 120.0
    const val VELOCITY_ITERATIONS = 20
    const val POSITION_ITERATIONS = 10
    const val ANGULAR_DAMPING = 0.02
  }
}
