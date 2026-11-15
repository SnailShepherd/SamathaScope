package com.mordin.samathascope

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** The drone's root note. Bells are tuned to the minor pentatonic two octaves above it. */
enum class DroneRoot(val storageValue: String, val noteName: String, val hz: Double) {
  E2("e2", "E", 82.41),
  G2("g2", "G", 98.00),
  A2("a2", "A", 110.00),
  C3("c3", "C", 130.81),
  D3("d3", "D", 146.83);

  companion object {
    fun fromStorage(value: String?): DroneRoot = entries.firstOrNull { it.storageValue == value } ?: A2
  }
}

/**
 * Soundscape tuning. Levels are multipliers (1 = default, 0 = silent). [bellThreshold] is the eased
 * value bells need to stay above; [responseSec] is how quickly the soundscape follows the value.
 */
data class SoundscapeSettings(
  val rainLevel: Float = 1f,
  val droneLevel: Float = 1f,
  val bellLevel: Float = 1f,
  val droneRoot: DroneRoot = DroneRoot.A2,
  val bellThreshold: Float = 0.65f,
  val responseSec: Float = 3f,
) {
  companion object {
    val LEVEL_RANGE = 0f..1.5f
    val BELL_THRESHOLD_RANGE = 0.4f..0.9f
    val RESPONSE_RANGE = 1f..10f
  }
}

/** The eyes-closed soundscape as a [FeedbackSynth]: [SoundscapeSynth] on the shared PCM streamer. */
internal class SoundscapeEngine : PcmStreamEngine() {
  private val synth = SoundscapeSynth(sampleRate = sampleRate)

  override fun render(out: FloatArray, frames: Int, dt: Float) {
    val s = settings
    debugBaseDb = s.gMaxDb.toFloat()
    synth.render(out, frames, feedback = targetFeedback, levelDb = s.gMaxDb.toFloat(), tuning = s.soundscape)
  }
}

/**
 * A generated soundscape that resolves as the feedback value rises. No audio assets: everything is
 * synthesised, so it is small and endlessly non-repeating.
 *
 * - Rain: filtered noise plus droplet grains. Restless → dense rain; settled → a light drizzle.
 * - Drone: a root, fifth and octave. Restless → detuned, slowly beating; settled → a pure fifth.
 * - Bells: rare, soft temple-like bells that only ring after the value has stayed high for a while.
 *
 * Pure and single-threaded (the audio thread), so it is tested on the JVM.
 */
internal class SoundscapeSynth(
  private val sampleRate: Int,
  private val random: Random = Random.Default,
) {
  private val dt = 1f / sampleRate

  // The feedback value eased over a few seconds, so the scene drifts rather than jumps.
  private var calm = 0.5f
  private var level = 0f

  // Rain.
  private var rainLow = 0f
  private var rainLowR = 0f
  private val droplets = Array(MAX_DROPLETS) { Voice() }

  // Drone: phases for root, fifth and octave, per channel.
  private val dronePhase = DoubleArray(6)
  private var droneLfo = 0.0

  private var root = DroneRoot.A2.hz
  private var bellGain = 1f

  // Bells.
  private val bells = Array(MAX_BELLS) { Bell() }
  private val bellScheduler = BellScheduler(random)

  /**
   * Fills [out] with [frames] interleaved stereo samples. [levelDb] is the overall volume; [tuning]
   * sets the layer levels, drone pitch, bell threshold and response speed.
   */
  fun render(out: FloatArray, frames: Int, feedback: Float, levelDb: Float, tuning: SoundscapeSettings = SoundscapeSettings()) {
    val blockSec = frames * dt
    calm += (feedback.coerceIn(0f, 1f) - calm) * (1f - exp(-blockSec / tuning.responseSec.coerceAtLeast(0.1f)))
    level += (dbToAmp(levelDb) - level) * (1f - exp(-blockSec / 0.2f))
    root = tuning.droneRoot.hz
    bellGain = tuning.bellLevel

    if (tuning.bellLevel > 0f && bellScheduler.tick(blockSec, calm, tuning.bellThreshold)) strikeBell()

    val rainGain = rainLevel(calm) * tuning.rainLevel
    val dropletsPerSecond = dropletRate(calm) * minOf(1f, tuning.rainLevel)
    val dropletGain = tuning.rainLevel
    val detune = droneDetune(calm)
    val droneGain = (0.10f + 0.08f * calm) * tuning.droneLevel
    val f0 = root
    val freqs = doubleArrayOf(
      f0, f0 * 1.5 * (1 + detune), f0 * 2 * (1 - detune * 0.5),
      f0 * (1 + 0.0007), f0 * 1.5 * (1 + detune * 1.3), f0 * 2 * (1 - detune * 0.3),
    )
    val partialGain = floatArrayOf(1f, 0.55f, 0.25f)

    var cursor = 0
    for (i in 0 until frames) {
      // Rain: white noise through a gentle one-pole low-pass, independent per channel for width.
      rainLow += (random.nextFloat() * 2f - 1f - rainLow) * RAIN_LOWPASS
      rainLowR += (random.nextFloat() * 2f - 1f - rainLowR) * RAIN_LOWPASS
      var left = rainLow * rainGain
      var right = rainLowR * rainGain

      if (random.nextFloat() < dropletsPerSecond * dt) startDroplet()
      for (d in droplets) {
        if (d.amp < 1e-4f) continue
        val v = sin(d.phase).toFloat() * d.amp * dropletGain
        d.phase += d.step
        d.amp *= d.decay
        left += v * (1f - d.pan)
        right += v * d.pan
      }

      droneLfo += 2 * PI * DRONE_LFO_HZ * dt
      val breathe = (0.8 + 0.2 * sin(droneLfo)).toFloat()
      for (p in 0 until 3) {
        left += sin(dronePhase[p]).toFloat() * partialGain[p] * droneGain * breathe
        right += sin(dronePhase[p + 3]).toFloat() * partialGain[p] * droneGain * breathe
        dronePhase[p] = (dronePhase[p] + 2 * PI * freqs[p] * dt) % (2 * PI)
        dronePhase[p + 3] = (dronePhase[p + 3] + 2 * PI * freqs[p + 3] * dt) % (2 * PI)
      }

      for (b in bells) {
        if (!b.active) continue
        var v = 0f
        for (k in BELL_RATIOS.indices) {
          v += sin(b.phases[k]).toFloat() * b.amps[k]
          b.phases[k] = (b.phases[k] + b.steps[k]) % (2 * PI)
          b.amps[k] *= b.decays[k]
        }
        if (b.amps[0] < 1e-4f) b.active = false
        left += v * (1f - b.pan) * bellGain
        right += v * b.pan * bellGain
      }

      out[cursor++] = softClip(left * level)
      out[cursor++] = softClip(right * level)
    }
  }

  private fun startDroplet() {
    val voice = droplets.firstOrNull { it.amp < 1e-4f } ?: return
    val freq = 1_800.0 + random.nextDouble() * 4_200.0
    val decaySec = 0.008f + random.nextFloat() * 0.02f
    voice.phase = 0.0
    voice.step = 2 * PI * freq / sampleRate
    voice.amp = 0.05f + random.nextFloat() * 0.07f
    voice.decay = exp(-dt / decaySec)
    voice.pan = random.nextFloat()
  }

  private fun strikeBell() {
    val bell = bells.firstOrNull { !it.active } ?: return
    // Minor pentatonic two octaves above the drone root: always consonant with the drone.
    val fundamental = root * 4 * BELL_SCALE[random.nextInt(BELL_SCALE.size)]
    for (k in BELL_RATIOS.indices) {
      bell.phases[k] = 0.0
      bell.steps[k] = 2 * PI * fundamental * BELL_RATIOS[k] / sampleRate
      bell.amps[k] = BELL_GAINS[k]
      // Higher partials die away faster, as in a struck bell.
      bell.decays[k] = exp(-dt * BELL_DECAY_PER_SEC * (1f + k * 0.9f))
    }
    bell.pan = 0.3f + random.nextFloat() * 0.4f
    bell.active = true
  }

  private class Voice {
    var phase = 0.0
    var step = 0.0
    var amp = 0f
    var decay = 0f
    var pan = 0.5f
  }

  private class Bell {
    var active = false
    var pan = 0.5f
    val phases = DoubleArray(BELL_RATIOS.size)
    val steps = DoubleArray(BELL_RATIOS.size)
    val amps = FloatArray(BELL_RATIOS.size)
    val decays = FloatArray(BELL_RATIOS.size)
  }

  internal companion object {
    const val CALM_EASE_SEC = 3f
    const val MAX_DROPLETS = 24
    const val MAX_BELLS = 3
    const val RAIN_LOWPASS = 0.18f
    const val DRONE_LFO_HZ = 0.07
    const val BELL_DECAY_PER_SEC = 0.7f
    // Inharmonic partials of a small bowl bell, relative to the fundamental.
    val BELL_RATIOS = floatArrayOf(1f, 2.71f, 5.18f, 8.47f)
    val BELL_GAINS = floatArrayOf(0.16f, 0.07f, 0.035f, 0.015f)
    /** Minor pentatonic ratios: root, minor third, fourth, fifth, minor seventh. */
    val BELL_SCALE = doubleArrayOf(1.0, 1.18921, 1.33484, 1.49831, 1.78180)

    /** Rain loudness: heavy when restless, a faint drizzle when settled. */
    fun rainLevel(calm: Float): Float = 0.025f + 0.30f * (1f - calm.coerceIn(0f, 1f)).pow(1.3f)

    /** Droplet grains per second. */
    fun dropletRate(calm: Float): Float = 3f + 45f * (1f - calm.coerceIn(0f, 1f))

    /** Relative detuning of the fifth and octave: audible beating when restless, none when settled. */
    fun droneDetune(calm: Float): Double = 0.012 * (1.0 - calm.coerceIn(0f, 1f))

    /** Keeps peaks inside -1..1 smoothly instead of hard clipping. */
    fun softClip(x: Float): Float = if (abs(x) <= 0.8f) x else (x / (1f + abs(x) - 0.8f)).coerceIn(-1f, 1f)
  }
}

/**
 * Decides when a bell rings: only after the value has stayed above [threshold] for [sustainSec], at
 * most once per [minGapSec], with a chance per second that grows the calmer it gets.
 */
internal class BellScheduler(
  private val random: Random,
  private val threshold: Float = 0.65f,
  private val sustainSec: Float = 8f,
  private val minGapSec: Float = 12f,
) {
  private var aboveSec = 0f
  private var sinceLastSec = Float.MAX_VALUE / 2

  /** Advances by [dtSec]; returns true when a bell should ring now. */
  fun tick(dtSec: Float, calm: Float, threshold: Float = this.threshold): Boolean {
    sinceLastSec += dtSec
    aboveSec = if (calm >= threshold) aboveSec + dtSec else 0f
    if (aboveSec < sustainSec || sinceLastSec < minGapSec) return false
    val perSecond = 0.04f + 0.12f * ((calm - threshold) / (1f - threshold)).coerceIn(0f, 1f)
    if (random.nextFloat() >= perSecond * dtSec) return false
    sinceLastSec = 0f
    return true
  }
}
