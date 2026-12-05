package com.mordin.samathascope.practice.kasina

import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.SignalQuality
import com.mordin.samathascope.practice.fern.ReturnWatch
import kotlin.math.exp

/**
 * The candle's life apart from its flicker, for the flame shader. All outputs 0..1 except [wispAge].
 * Pure, so it is tested on the JVM.
 *
 * - Lighting: while the baseline is calibrated the wick glows as an ember, brighter as calibration
 *   goes on. Near its end ([CATCH_FROM]) the wick catches: in a fraction of a second a small flame
 *   stands on it ([CATCH_LEVEL], with a brief flare), flickering more for a moment ([unsettled]),
 *   then it grows smoothly to full as calibration completes. With no calibration it catches at once
 *   and grows over a few seconds.
 * - A return (as on the closing card) swells the flame's light for a few seconds ([swell]).
 * - Sustained calm gathers a still halo of light around the flame ([halo]); it builds slowly and
 *   fades quickly when calm breaks, smoke rises or the mind sinks.
 * - When the session ends the flame is snuffed: it dies in a moment, the wick glows on briefly and a
 *   thin curl of smoke rises from it and thins away ([wisp]).
 */
internal class CandleState {
  var flame = 0f
    private set
  var ember = 0f
    private set
  var swell = 0f
    private set
  var halo = 0f
    private set
  var wisp = 0f
    private set
  /** Seconds since the flame was snuffed, for the smoke's rise. */
  var wispAge = 0f
    private set
  /** 1 just after the wick catches, fading: a new flame flickers more until it settles. */
  var unsettled = 0f
    private set
  /** Calibration progress, 0..1 (1 when there is none or it is done). */
  var calibration = 1f

  private var emberIn = 0f
  /** Seconds since the wick caught, or negative while it hasn't. */
  private var caughtAge = -1f
  /** 0..1: how far the caught flame has grown beyond its first small size. */
  private var grown = 0f
  private var sinceReturnSec = Float.MAX_VALUE
  private val returns = ReturnWatch()
  private var snuffAge = -1f
  private var flameAtSnuff = 0f

  /** True while the snuffing still moves: the scene keeps animating after the session ends. */
  val snuffing: Boolean get() = snuffAge >= 0f && snuffAge < SNUFF_SEC

  /** One step of a running session, given the eased [steadiness], [smoke] and [desaturation]. */
  fun burn(dt: Float, input: NeuroInput, steadiness: Float, smoke: Float, desaturation: Float) {
    snuffAge = -1f
    wisp = 0f
    emberIn = minOf(1f, emberIn + dt / EMBER_IN_SEC)
    if (caughtAge < 0f && calibration >= CATCH_FROM) caughtAge = 0f
    if (caughtAge >= 0f) {
      caughtAge += dt
      // Calibration's progress comes in steps; easing towards it turns them into steady growth.
      val target = smooth(CATCH_FROM, 1f, calibration)
      grown += (target - grown) * (1f - exp(-dt / GROW_SEC))
      if (target - grown < 0.005f) grown = target
      val caught = CATCH_LEVEL * (1f - exp(-caughtAge / CATCH_SEC))
      flame = (caught + (1f - CATCH_LEVEL) * grown + FLARE * flare(caughtAge)).coerceAtMost(1f)
      if (grown >= 1f && caughtAge > CATCH_SEC * 8) flame = 1f
      unsettled = exp(-caughtAge / UNSETTLED_SEC)
    } else {
      flame = 0f
      unsettled = 0f
    }
    // The ember brightens as calibration goes on, and gives way to the flame as it catches.
    ember = emberIn * (0.55f + 0.45f * calibration) * (1f - smooth(0f, 0.3f, flame))

    if (returns.update(input)) sinceReturnSec = 0f
    if (sinceReturnSec < Float.MAX_VALUE) sinceReturnSec += dt
    swell = returnSwell(sinceReturnSec)

    val calm = if (input.quality == SignalQuality.LOST) 0f else smooth(HALO_FROM, HALO_FULL, steadiness)
    // Smoke dims the halo harder than linearly, so a guttering flame reads clearly as contaminated.
    val veil = (1f - smoke) * (1f - smoke)
    val haloTarget = calm * veil * (1f - desaturation) * smooth(0.5f, 1f, flame)
    val tau = if (haloTarget > halo) HALO_RISE_SEC else HALO_FALL_SEC
    halo += (haloTarget - halo) * (1f - exp(-dt / tau))
  }

  /** The session has ended: snuff the flame, if it was burning. */
  fun snuff() {
    if (flame < 0.01f && ember < 0.01f) return
    snuffAge = 0f
    flameAtSnuff = flame
    relight()
  }

  /** The next session's flame catches afresh. */
  private fun relight() {
    caughtAge = -1f
    grown = 0f
    unsettled = 0f
  }

  /** Out at once, with no snuffing: for a session that ended while nobody watched the flame. */
  fun extinguish() {
    snuffAge = -1f
    flame = 0f
    ember = 0f
    swell = 0f
    halo = 0f
    wisp = 0f
    relight()
  }

  /** One step after the session ended, while [snuffing]. */
  fun settle(dt: Float) {
    if (snuffAge < 0f) return
    snuffAge += dt
    val age = snuffAge
    flame = flameAtSnuff * (1f - smooth(0f, 0.3f, age))
    // The wick glows on a moment after the flame dies, then cools.
    ember = smooth(0f, 0.12f, age) * (1f - smooth(0.25f, 2.2f, age)) * flameAtSnuff
    wisp = smooth(0.15f, 0.6f, age) * (1f - smooth(3f, SNUFF_SEC, age)) * flameAtSnuff
    wispAge = age
    swell = 0f
    halo *= exp(-dt / HALO_FALL_SEC)
  }

  companion object {
    const val EMBER_IN_SEC = 1f
    /** Calibration progress at which the flame catches from the ember. */
    const val CATCH_FROM = 0.7f
    /** The small flame the wick catches into (of full), and how quickly (time constant). */
    const val CATCH_LEVEL = 0.3f
    const val CATCH_SEC = 0.18f
    /** A brief flare as it catches: its height (of full), rising and falling within a second or so. */
    const val FLARE = 0.12f
    const val FLARE_RISE_SEC = 0.1f
    const val FLARE_FADE_SEC = 0.6f
    /** How smoothly it grows from there (time constant), and how long the new flame flickers more. */
    const val GROW_SEC = 1.6f
    const val UNSETTLED_SEC = 1.8f
    /** Steadiness over which the halo gathers, and how slowly it builds and how fast it fades. */
    const val HALO_FROM = 0.72f
    const val HALO_FULL = 0.9f
    const val HALO_RISE_SEC = 12f
    const val HALO_FALL_SEC = 2.5f
    /** A return's swell: rises in about half a second, fades over a few. */
    const val SWELL_RISE_SEC = 0.5f
    const val SWELL_FADE_SEC = 3.5f
    const val SNUFF_SEC = 5.5f

    private val SWELL_PEAK: Float = run {
      val t = SWELL_RISE_SEC * kotlin.math.ln(1f + SWELL_FADE_SEC / SWELL_RISE_SEC)
      (1f - exp(-t / SWELL_RISE_SEC)) * exp(-t / SWELL_FADE_SEC)
    }

    private val FLARE_PEAK: Float = run {
      val t = FLARE_RISE_SEC * kotlin.math.ln(1f + FLARE_FADE_SEC / FLARE_RISE_SEC)
      (1f - exp(-t / FLARE_RISE_SEC)) * exp(-t / FLARE_FADE_SEC)
    }

    /** The flare's shape, 0..1, [age] seconds after catching. */
    fun flare(age: Float): Float = (1f - exp(-age / FLARE_RISE_SEC)) * exp(-age / FLARE_FADE_SEC) / FLARE_PEAK

    fun returnSwell(sinceSec: Float): Float {
      if (sinceSec > SWELL_FADE_SEC * 6) return 0f
      return ((1f - exp(-sinceSec / SWELL_RISE_SEC)) * exp(-sinceSec / SWELL_FADE_SEC) / SWELL_PEAK).coerceIn(0f, 1f)
    }

    fun smooth(edge0: Float, edge1: Float, x: Float): Float {
      val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
      return t * t * (3f - 2f * t)
    }
  }
}
