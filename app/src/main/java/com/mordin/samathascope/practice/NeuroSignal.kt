package com.mordin.samathascope.practice

import com.mordin.samathascope.StateLabel
import kotlin.math.abs

/** How far a scene can trust the current [NeuroInput]. */
enum class SignalQuality {
  /** The value comes from a clean, scored window. */
  CLEAN,

  /** The latest windows were contaminated; the value is the last clean one, held. */
  HELD,

  /** No usable signal: no session, still calibrating, or contaminated for too long. */
  LOST,
}

/**
 * What a practice scene receives. [value] is relative to the user's own recent range (0..1, where
 * 0.5 is typical for this session), so scenes don't have to know that the raw Meditation Proxy sits
 * near 0.2 at baseline. [trend] is the change of [value] over the last ~10 windows, clamped to -1..1.
 */
data class NeuroInput(
  val value: Float,
  val trend: Float,
  val quality: SignalQuality,
  val state: StateLabel,
  val sinking: Float,
  val atMs: Long,
) {
  companion object {
    /** Shown when there is no session or no scored window yet. */
    val IDLE = NeuroInput(
      value = 0.5f,
      trend = 0f,
      quality = SignalQuality.LOST,
      state = StateLabel.UNCERTAIN,
      sinking = 0f,
      atMs = 0L,
    )
  }
}

/**
 * Turns the once-per-second feedback metric into a [NeuroInput]. Pure and single-threaded: the
 * ViewModel calls [update] with its lock held, once per scored window.
 *
 * - Rescaling: the value is the metric's percentile among the last [historySize] clean windows. For
 *   the first [warmupWindows] windows it blends from the raw metric, since a percentile of a few
 *   samples is meaningless.
 * - Hysteresis: changes smaller than [hysteresis] are ignored, so scenes don't shimmer on noise.
 * - Holding: a contaminated window keeps the last clean value ([SignalQuality.HELD]); after
 *   [lostAfterMs] of contamination the quality becomes [SignalQuality.LOST].
 */
class NeuroSignalAdapter(
  private val historySize: Int = 180,
  private val warmupWindows: Int = 30,
  private val hysteresis: Float = 0.03f,
  private val lostAfterMs: Long = 10_000L,
  private val trendWindow: Int = 10,
) {
  private val history = ArrayDeque<Float>(historySize)
  private val recentValues = ArrayDeque<Float>(trendWindow)
  private var lastValue = NeuroInput.IDLE.value
  private var hasValue = false
  private var heldSinceMs = NOT_HELD

  fun reset() {
    history.clear()
    recentValues.clear()
    lastValue = NeuroInput.IDLE.value
    hasValue = false
    heldSinceMs = NOT_HELD
  }

  fun update(rawMetric: Float, contaminated: Boolean, state: StateLabel, sinking: Float, atMs: Long): NeuroInput {
    if (contaminated) {
      if (heldSinceMs == NOT_HELD) heldSinceMs = atMs
      val quality = if (!hasValue || atMs - heldSinceMs >= lostAfterMs) SignalQuality.LOST else SignalQuality.HELD
      return NeuroInput(lastValue, trend(), quality, state, sinking.coerceIn(0f, 1f), atMs)
    }
    heldSinceMs = NOT_HELD

    val raw = rawMetric.coerceIn(0f, 1f)
    if (history.size >= historySize) history.removeFirst()
    history.addLast(raw)

    val weight = (history.size.toFloat() / warmupWindows).coerceAtMost(1f)
    val target = raw * (1f - weight) + percentileOf(raw) * weight
    if (!hasValue || abs(target - lastValue) > hysteresis) {
      lastValue = target
      hasValue = true
    }

    if (recentValues.size >= trendWindow) recentValues.removeFirst()
    recentValues.addLast(lastValue)
    return NeuroInput(lastValue, trend(), SignalQuality.CLEAN, state, sinking.coerceIn(0f, 1f), atMs)
  }

  /** Mid-rank percentile of [value] in the history (ties count half), so a constant signal maps to 0.5. */
  private fun percentileOf(value: Float): Float {
    var below = 0
    var equal = 0
    for (sample in history) {
      if (sample < value) below++ else if (sample == value) equal++
    }
    return (below + 0.5f * equal) / history.size
  }

  /** Least-squares slope of the recent values, scaled to the change across the whole trend window. */
  private fun trend(): Float {
    val n = recentValues.size
    if (n < 3) return 0f
    val meanX = (n - 1) / 2f
    val meanY = recentValues.sum() / n
    var num = 0f
    var den = 0f
    recentValues.forEachIndexed { i, y ->
      val dx = i - meanX
      num += dx * (y - meanY)
      den += dx * dx
    }
    return (num / den * trendWindow).coerceIn(-1f, 1f)
  }

  private companion object {
    const val NOT_HELD = Long.MIN_VALUE
  }
}

/**
 * How grey a scene should turn for a sinking score: nothing below [SINKING_GREY_ONSET], fully grey
 * at [SINKING_GREY_FULL]. Sinking (Sk) reads 0.25 at baseline and only passes 0.55 when drift is
 * strong and the alpha frequency has slowed below its baseline, so the mist marks real drowsiness;
 * the state label alone flickers too much to drive a visible change.
 */
fun sinkingGrey(sinking: Float): Float =
  ((sinking - SINKING_GREY_ONSET) / (SINKING_GREY_FULL - SINKING_GREY_ONSET)).coerceIn(0f, 1f)

const val SINKING_GREY_ONSET = 0.55f
const val SINKING_GREY_FULL = 0.85f

/**
 * Ramps between successive window values over [rampMs] so scenes animate smoothly at 60 fps instead
 * of jumping once per second. All times come from the same frame clock.
 */
class NeuroInterpolator(private val rampMs: Long = 1_000L) {
  private var from = NeuroInput.IDLE
  private var to = NeuroInput.IDLE
  private var startMs = 0L

  fun submit(input: NeuroInput, nowMs: Long) {
    from = current(nowMs)
    to = input
    startMs = nowMs
  }

  fun current(nowMs: Long): NeuroInput {
    val t = ((nowMs - startMs).toFloat() / rampMs).coerceIn(0f, 1f)
    if (t >= 1f) return to
    return to.copy(
      value = lerp(from.value, to.value, t),
      trend = lerp(from.trend, to.trend, t),
      sinking = lerp(from.sinking, to.sinking, t),
    )
  }

  private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
}

/**
 * Fixed-timestep accumulator: converts variable frame times into a whole number of fixed simulation
 * steps plus an interpolation fraction for rendering. Long hitches are capped at [maxSteps] so a
 * stalled frame can't trigger a catch-up spiral.
 */
class FixedStepClock(val stepSec: Float, private val maxSteps: Int = 8) {
  private var accumulator = 0f

  /** Number of steps to run for this frame. Read [alpha] afterwards for the render fraction. */
  fun advance(frameDtSec: Float): Int {
    accumulator += frameDtSec.coerceIn(0f, stepSec * maxSteps)
    var steps = 0
    while (accumulator >= stepSec && steps < maxSteps) {
      accumulator -= stepSec
      steps++
    }
    if (steps == maxSteps) accumulator = accumulator.coerceAtMost(stepSec)
    return steps
  }

  /** How far the render time is between the last two simulation steps, 0..1. */
  val alpha: Float get() = (accumulator / stepSec).coerceIn(0f, 1f)

  fun reset() {
    accumulator = 0f
  }
}
