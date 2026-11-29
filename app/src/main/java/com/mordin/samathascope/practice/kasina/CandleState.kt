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
 *   goes on; the flame catches near its end ([CATCH_FROM]) and grows to full as it completes. With
 *   no calibration it catches at once and grows over [IGNITE_SEC].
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
  /** Calibration progress, 0..1 (1 when there is none or it is done). */
  var calibration = 1f

  private var emberIn = 0f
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
    val target = smooth(CATCH_FROM, 1f, calibration)
    flame += (target - flame).coerceIn(-dt / IGNITE_SEC, dt / IGNITE_SEC)
    // The ember brightens as calibration goes on, and gives way to the flame as it catches.
    ember = emberIn * (0.55f + 0.45f * calibration) * (1f - smooth(0f, 0.5f, flame))

    if (returns.update(input)) sinceReturnSec = 0f
    if (sinceReturnSec < Float.MAX_VALUE) sinceReturnSec += dt
    swell = returnSwell(sinceReturnSec)

    val calm = if (input.quality == SignalQuality.LOST) 0f else smooth(HALO_FROM, HALO_FULL, steadiness)
    val haloTarget = calm * (1f - smoke) * (1f - desaturation) * smooth(0.5f, 1f, flame)
    val tau = if (haloTarget > halo) HALO_RISE_SEC else HALO_FALL_SEC
    halo += (haloTarget - halo) * (1f - exp(-dt / tau))
  }

  /** The session has ended: snuff the flame, if it was burning. */
  fun snuff() {
    if (flame < 0.01f && ember < 0.01f) return
    snuffAge = 0f
    flameAtSnuff = flame
  }

  /** Out at once, with no snuffing: for a session that ended while nobody watched the flame. */
  fun extinguish() {
    snuffAge = -1f
    flame = 0f
    ember = 0f
    swell = 0f
    halo = 0f
    wisp = 0f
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
    /** Fastest the flame grows to full. */
    const val IGNITE_SEC = 2.5f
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
