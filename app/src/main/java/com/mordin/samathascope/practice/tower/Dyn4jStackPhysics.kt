package com.mordin.samathascope.practice.tower

import org.dyn4j.dynamics.Body
import org.dyn4j.dynamics.ContinuousDetectionMode
import org.dyn4j.dynamics.joint.DistanceJoint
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

  /** A hanging stone's rope: the fixed top (a sensor body that touches nothing) and the joint. */
  private class Rope(val top: Body, val joint: DistanceJoint<Body>, val attach: Vector2)
  private val ropes = HashMap<Int, Rope>()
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

  override fun spawn(shape: StoneShape, x: Double, y: Double, angle: Double, velocityX: Double, velocityY: Double, angularVelocity: Double): Int {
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
    body.setAngularVelocity(angularVelocity)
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

  override fun hang(id: Int, pivot: Vec, attach: Vec) {
    val stone = bodies[id] ?: return
    release(id)
    val top = Body()
    top.addFixture(Geometry.createCircle(0.01)).apply { isSensor = true }
    top.setMass(MassType.INFINITE)
    top.translate(pivot.x, pivot.y)
    world.addBody(top)
    val local = Vector2(attach.x, attach.y)
    val attachWorld = stone.getWorldPoint(local)
    // A taut rope: a fixed-length link, free to swing about both ends.
    val joint = DistanceJoint(top, stone, Vector2(pivot.x, pivot.y), attachWorld)
    joint.setRestDistance(Vector2(pivot.x, pivot.y).distance(attachWorld))
    joint.setSpringEnabled(false)
    world.addJoint(joint)
    // Swinging stones must not fall asleep; air and the rope's own friction damp the swing slowly.
    stone.setAtRestDetectionEnabled(false)
    stone.setLinearDamping(HANGING_DAMPING)
    stone.setAngularDamping(HANGING_ANGULAR_DAMPING)
    ropes[id] = Rope(top, joint, local)
  }

  override fun setRopeLength(id: Int, length: Double) {
    ropes[id]?.joint?.setRestDistance(length)
  }

  override fun movePivot(id: Int, pivot: Vec) {
    val rope = ropes[id] ?: return
    val t = rope.top.transform
    rope.top.translate(pivot.x - t.translationX, pivot.y - t.translationY)
  }

  override fun release(id: Int) {
    val rope = ropes.remove(id) ?: return
    world.removeJoint(rope.joint)
    world.removeBody(rope.top)
    bodies[id]?.apply {
      setAtRestDetectionEnabled(true)
      setLinearDamping(0.0)
      setAngularDamping(ANGULAR_DAMPING)
      setAtRest(false)
    }
  }

  override fun ropeEnd(id: Int): Vec? {
    val rope = ropes[id] ?: return null
    val p = bodies[id]?.getWorldPoint(rope.attach) ?: return null
    return Vec(p.x, p.y)
  }

  override fun remove(id: Int) {
    release(id)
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
    /** Air drag and rope friction on a hanging stone: a swing halves in about 15 s. */
    const val HANGING_DAMPING = 0.045
    /** Friction in the bridle's ring and legs: a rocking stone settles within a few rocks. */
    const val HANGING_ANGULAR_DAMPING = 0.6
  }
}
