package com.mordin.samathascope

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan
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

/** How the soundscape's noise bed moves. */
enum class NoiseTexture(val storageValue: String) {
  /** An even, softly filtered hush. */
  STEADY("steady"),

  /** Two resonances drifting at random through the noise, with gusts: wind through trees. */
  WIND("wind"),

  /** Slow swells whose filter opens at each crest: distant surf. */
  WAVES("waves");

  companion object {
    fun fromStorage(value: String?): NoiseTexture = entries.firstOrNull { it.storageValue == value } ?: WAVES
  }
}

/**
 * Soundscape tuning. Levels are multipliers (1 = default, 0 = off). [bellThreshold] is the eased
 * value bells need to stay above; [responseSec] is how quickly the soundscape follows the value.
 */
data class SoundscapeSettings(
  val noiseLevel: Float = 1f,
  val noiseColor: NoiseColor = NoiseColor.BROWN,
  val texture: NoiseTexture = NoiseTexture.WAVES,
  val dropsLevel: Float = 0.6f,
  val droneLevel: Float = 1f,
  val bellLevel: Float = 1f,
  val droneRoot: DroneRoot = DroneRoot.A2,
  val bellThreshold: Float = BELLS_STEADY,
  val responseSec: Float = RESPONSE_GENTLE,
) {
  companion object {
    val LEVEL_RANGE = 0f..1.5f
    val BELL_THRESHOLD_RANGE = 0.4f..0.9f
    val RESPONSE_RANGE = 1f..10f

    /** Named choices the Settings screen offers for [bellThreshold] and [responseSec]. */
    const val BELLS_LIGHT = 0.55f
    const val BELLS_STEADY = 0.65f
    const val BELLS_DEEP = 0.75f
    const val RESPONSE_QUICK = 1.5f
    const val RESPONSE_GENTLE = 3f
    const val RESPONSE_SLOW = 6f

    /** Noise colours offered for the bed; blue is too hissy for a long sit. */
    val BED_COLORS = listOf(NoiseColor.BROWN, NoiseColor.PINK, NoiseColor.WHITE)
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
 * - Noise bed: brown, pink or white noise with the highs cut, shaped as steady hush, wind or waves.
 *   Restless → louder and busier; settled → soft and slow.
 * - Drops: water drops on a still surface ([WaterDrops]). Restless → many; settled → a few.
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

  private val bed = NoiseBed(sampleRate, random)
  private val drops = WaterDrops(sampleRate, random)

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
   * sets the layers, drone pitch, bell threshold and response speed.
   */
  fun render(out: FloatArray, frames: Int, feedback: Float, levelDb: Float, tuning: SoundscapeSettings = SoundscapeSettings()) {
    val blockSec = frames * dt
    calm += (feedback.coerceIn(0f, 1f) - calm) * (1f - exp(-blockSec / tuning.responseSec.coerceAtLeast(0.1f)))
    level += (dbToAmp(levelDb) - level) * (1f - exp(-blockSec / 0.2f))
    root = tuning.droneRoot.hz
    bellGain = tuning.bellLevel

    if (tuning.bellLevel > 0f && bellScheduler.tick(blockSec, calm, tuning.bellThreshold)) strikeBell()

    bed.prepare(blockSec, calm, tuning.noiseColor, tuning.texture)
    val bedGain = noiseLevel(calm) * tuning.noiseLevel
    val dropletsPerSecond = if (tuning.dropsLevel > 0f) dropletRate(calm) else 0f
    val dropGain = tuning.dropsLevel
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
      var left = 0f
      var right = 0f
      if (bedGain > 0f) {
        left += bed.left() * bedGain
        right += bed.right() * bedGain
      }

      if (dropletsPerSecond > 0f && random.nextFloat() < dropletsPerSecond * dt) drops.trigger()
      if (drops.tick()) {
        left += drops.left * dropGain
        right += drops.right * dropGain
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

  private class Bell {
    var active = false
    var pan = 0.5f
    val phases = DoubleArray(BELL_RATIOS.size)
    val steps = DoubleArray(BELL_RATIOS.size)
    val amps = FloatArray(BELL_RATIOS.size)
    val decays = FloatArray(BELL_RATIOS.size)
  }

  internal companion object {
    const val MAX_BELLS = 3
    const val DRONE_LFO_HZ = 0.07
    const val BELL_DECAY_PER_SEC = 0.7f
    // Inharmonic partials of a small bowl bell, relative to the fundamental.
    val BELL_RATIOS = floatArrayOf(1f, 2.71f, 5.18f, 8.47f)
    val BELL_GAINS = floatArrayOf(0.16f, 0.07f, 0.035f, 0.015f)
    /** Minor pentatonic ratios: root, minor third, fourth, fifth, minor seventh. */
    val BELL_SCALE = doubleArrayOf(1.0, 1.18921, 1.33484, 1.49831, 1.78180)

    /** Noise-bed loudness: full when restless, a faint hush when settled. */
    fun noiseLevel(calm: Float): Float = 0.08f + 0.92f * (1f - calm.coerceIn(0f, 1f)).pow(1.3f)

    /** Drops per second. */
    fun dropletRate(calm: Float): Float = 1.5f + 22f * (1f - calm.coerceIn(0f, 1f))

    /** Relative detuning of the fifth and octave: audible beating when restless, none when settled. */
    fun droneDetune(calm: Float): Double = 0.012 * (1.0 - calm.coerceIn(0f, 1f))

    /** Keeps peaks inside -1..1 smoothly instead of hard clipping. */
    fun softClip(x: Float): Float = if (abs(x) <= 0.8f) x else (x / (1f + abs(x) - 0.8f)).coerceIn(-1f, 1f)
  }
}

/**
 * Water drops falling on a still surface. Each drop is a 2-5 ms burst of noise that rings two damped
 * resonances, a body and a weaker upper mode, at a fixed pitch, plus a little of the burst itself for
 * the tap. No pitch glide (a gliding sine is what makes synthesised drops sound like lasers). The
 * sum goes through a gentle low-pass, so nothing reaches the bright range that tires the ear.
 *
 * Call [trigger] to start a drop and [tick] once per sample; [left] and [right] then hold the output.
 */
internal class WaterDrops(private val sampleRate: Int, private val random: Random) {
  private val voices = Array(MAX_VOICES) { Voice() }
  private val toneL = Svf().apply { set(OUTPUT_CUT_HZ, 0.6, sampleRate) }
  private val toneR = Svf().apply { set(OUTPUT_CUT_HZ, 0.6, sampleRate) }
  private var active = 0

  var left = 0f
    private set
  var right = 0f
    private set

  fun trigger() {
    val voice = voices.firstOrNull { !it.active } ?: return
    val body = DROP_MIN_HZ + random.nextDouble() * (DROP_MAX_HZ - DROP_MIN_HZ)
    voice.body.reset()
    voice.upper.reset()
    voice.tap.reset()
    voice.body.set(body, 18.0 + random.nextDouble() * 14.0, sampleRate)
    voice.upper.set(minOf(body * (2.2 + random.nextDouble() * 0.5), UPPER_MAX_HZ), 9.0, sampleRate)
    voice.tap.set(1_400.0, 0.7, sampleRate)
    voice.burst = (0.6f + random.nextFloat() * 0.4f) * GAIN
    voice.burstDecay = exp(-1f / ((0.002f + random.nextFloat() * 0.003f) * sampleRate))
    voice.samplesLeft = (VOICE_SECONDS * sampleRate).toInt()
    voice.pan = 0.15f + random.nextFloat() * 0.7f
    voice.active = true
    active++
  }

  /** Advances one sample. Returns false (and outputs silence) when no drop is sounding. */
  fun tick(): Boolean {
    if (active == 0) {
      left = toneL.low(0f)
      right = toneR.low(0f)
      return left != 0f || right != 0f
    }
    var l = 0f
    var r = 0f
    for (v in voices) {
      if (!v.active) continue
      val excitation = (random.nextFloat() * 2f - 1f) * v.burst
      v.burst *= v.burstDecay
      val y = v.body.bandNormalized(excitation) * BODY_GAIN +
        v.upper.bandNormalized(excitation) * UPPER_GAIN +
        v.tap.low(excitation) * TAP_GAIN
      l += y * (1f - v.pan)
      r += y * v.pan
      if (--v.samplesLeft <= 0) {
        v.active = false
        active--
      }
    }
    left = toneL.low(l)
    right = toneR.low(r)
    return true
  }

  private class Voice {
    var active = false
    val body = Svf()
    val upper = Svf()
    val tap = Svf()
    var burst = 0f
    var burstDecay = 0f
    var samplesLeft = 0
    var pan = 0.5f
  }

  internal companion object {
    const val MAX_VOICES = 12
    /** Body pitches, at least an octave below the old 1.8-6 kHz pings. */
    const val DROP_MIN_HZ = 500.0
    const val DROP_MAX_HZ = 1_600.0
    const val UPPER_MAX_HZ = 2_600.0
    const val OUTPUT_CUT_HZ = 2_800.0
    /** Long enough for the most resonant body (Q 32 at 500 Hz rings ~20 ms) to die away. */
    const val VOICE_SECONDS = 0.18f
    const val BODY_GAIN = 1f
    const val UPPER_GAIN = 0.3f
    const val TAP_GAIN = 0.12f
    /** Overall drop loudness (see SoundscapeSynthTest). */
    const val GAIN = 2.2f
  }
}

/**
 * The soundscape's noise bed: coloured noise with the highs cut, then shaped by a texture. Filter
 * settings and modulators change once per block (10 ms), far faster than anything they follow.
 * Both channels share the modulation (one wind, one sea) but have independent noise, for width.
 */
internal class NoiseBed(private val sampleRate: Int, private val random: Random) {
  private val colorL = ColoredNoise()
  private val colorR = ColoredNoise()
  // Two cascaded low-passes per channel: a 24 dB/octave cut above HIGH_CUT_HZ for every colour.
  private val cutL1 = Svf()
  private val cutL2 = Svf()
  private val cutR1 = Svf()
  private val cutR2 = Svf()
  // Texture filters.
  private val shapeL = Svf()
  private val shapeR = Svf()
  private val formantL = Svf()
  private val formantR = Svf()
  private val formant2L = Svf()
  private val formant2R = Svf()

  private val formant1 = SmoothRandom(random, 2.5f, 7f)
  private val formant2 = SmoothRandom(random, 1.5f, 5f)
  private val gust = SmoothRandom(random, 1.5f, 6f)
  private val breathe = SmoothRandom(random, 4f, 10f)

  private var color = NoiseColor.BROWN
  private var texture = NoiseTexture.WAVES
  private var gain = 1f
  private var waveMix = 0.5f
  private var wavePhase = 0.0
  private var wavePeriod = 10.0

  init {
    for (f in listOf(cutL1, cutL2, cutR1, cutR2)) f.set(HIGH_CUT_HZ, 0.707, sampleRate)
  }

  /** Advances the modulators by one block of [blockSec] and sets the filters for it. */
  fun prepare(blockSec: Float, calm: Float, color: NoiseColor, texture: NoiseTexture) {
    this.color = color
    this.texture = texture
    val restless = 1f - calm.coerceIn(0f, 1f)
    when (texture) {
      NoiseTexture.STEADY -> {
        breathe.advance(blockSec, 1f)
        shapeL.set(STEADY_CUTOFF_HZ, 0.6, sampleRate)
        shapeR.set(STEADY_CUTOFF_HZ, 0.6, sampleRate)
        gain = (0.85f + 0.15f * breathe.value) * STEADY_GAIN
      }
      NoiseTexture.WIND -> {
        // Restlessness makes the wind change faster and gust harder.
        val speed = 0.6f + 1.2f * restless
        formant1.advance(blockSec, speed)
        formant2.advance(blockSec, speed)
        gust.advance(blockSec, speed)
        // Narrow, wandering resonances are what the ear hears as wind; the dry body stays low.
        val f1 = 200.0 + 900.0 * formant1.value
        val f2 = 650.0 + 1300.0 * formant2.value
        formantL.set(f1, 4.0, sampleRate)
        formantR.set(f1 * 1.03, 4.0, sampleRate)
        formant2L.set(f2, 5.0, sampleRate)
        formant2R.set(f2 * 0.97, 5.0, sampleRate)
        shapeL.set(300.0, 0.6, sampleRate)
        shapeR.set(300.0, 0.6, sampleRate)
        val depth = 0.45f + 0.45f * restless
        gain = (1f - depth + depth * gust.value) * WIND_GAIN
      }
      NoiseTexture.WAVES -> {
        // Restless seas come faster; settled ones roll in slowly.
        wavePhase += blockSec / wavePeriod
        if (wavePhase >= 1.0) {
          wavePhase -= 1.0
          val base = 6.5 + 6.0 * (1.0 - restless)
          wavePeriod = base * (0.85 + 0.3 * random.nextDouble())
        }
        val swell = waveEnvelope(wavePhase)
        waveMix = swell.toFloat()
        val cutoff = 220.0 + 1_600.0 * swell.pow(1.4)
        shapeL.set(cutoff, 0.8, sampleRate)
        shapeR.set(cutoff * 0.96, 0.8, sampleRate)
        gain = (0.18f + 0.82f * waveMix) * WAVES_GAIN
      }
    }
  }

  fun left(): Float = shape(cutL2.low(cutL1.low(colorL.next(random, color))), shapeL, formantL, formant2L)

  fun right(): Float = shape(cutR2.low(cutR1.low(colorR.next(random, color))), shapeR, formantR, formant2R)

  private fun shape(x: Float, lowpass: Svf, f1: Svf, f2: Svf): Float = when (texture) {
    NoiseTexture.STEADY, NoiseTexture.WAVES -> lowpass.low(x) * gain
    NoiseTexture.WIND -> (0.7f * f1.bandNormalized(x) + 0.4f * f2.bandNormalized(x) + 0.25f * lowpass.low(x)) * gain
  }

  internal companion object {
    const val HIGH_CUT_HZ = 2_400.0
    const val STEADY_CUTOFF_HZ = 900.0
    // Per-texture gains so the three textures are about equally loud (see SoundscapeSynthTest).
    const val STEADY_GAIN = 0.43f
    const val WIND_GAIN = 2.3f
    const val WAVES_GAIN = 0.62f

    /** One wave, 0..1 over its period: a rise over 40 %, then a long fall, never quite silent. */
    fun waveEnvelope(phase: Double): Double {
      val p = phase.coerceIn(0.0, 1.0)
      return if (p < 0.4) smooth(p / 0.4) else (1.0 - smooth((p - 0.4) / 0.6)).pow(1.6)
    }

    private fun smooth(t: Double) = t * t * (3 - 2 * t)
  }
}

/** Brown, pink, white (or blue) noise, each normalised to roughly the same loudness. */
internal class ColoredNoise {
  private var brown = 0f
  private val pink = FloatArray(7)
  private var lastWhite = 0f

  fun next(random: Random, color: NoiseColor): Float {
    val white = random.nextFloat() * 2f - 1f
    return when (color) {
      NoiseColor.WHITE -> white * WHITE_GAIN
      NoiseColor.PINK -> {
        // Paul Kellet's refined pink filter.
        pink[0] = 0.99886f * pink[0] + white * 0.0555179f
        pink[1] = 0.99332f * pink[1] + white * 0.0750759f
        pink[2] = 0.96900f * pink[2] + white * 0.1538520f
        pink[3] = 0.86650f * pink[3] + white * 0.3104856f
        pink[4] = 0.55000f * pink[4] + white * 0.5329522f
        pink[5] = -0.7616f * pink[5] - white * 0.0168980f
        val v = pink[0] + pink[1] + pink[2] + pink[3] + pink[4] + pink[5] + pink[6] + white * 0.5362f
        pink[6] = white * 0.115926f
        v * PINK_GAIN
      }
      NoiseColor.BROWN -> {
        // Leaky integrator: -6 dB/octave above ~15 Hz, without the drift of a pure random walk.
        brown = brown * 0.998f + white * 0.02f
        brown * BROWN_GAIN
      }
      NoiseColor.BLUE -> {
        val v = white - lastWhite
        lastWhite = white
        v * 0.5f * WHITE_GAIN
      }
    }
  }

  companion object {
    // Chosen so each colour has about the same RMS after the soundscape's 2.4 kHz cut.
    const val WHITE_GAIN = 1.9f
    const val PINK_GAIN = 0.16f
    const val BROWN_GAIN = 1.3f
  }
}

/**
 * Topology-preserving state-variable filter (Zavalishin): stable under fast cutoff changes, with
 * low-pass and band-pass outputs from one structure.
 */
internal class Svf {
  private var a1 = 0.0
  private var a2 = 0.0
  private var a3 = 0.0
  private var k = 1.0
  private var ic1 = 0.0
  private var ic2 = 0.0

  fun set(cutoffHz: Double, q: Double, sampleRate: Int) {
    val g = tan(PI * cutoffHz.coerceIn(10.0, sampleRate * 0.45) / sampleRate)
    k = 1.0 / q
    a1 = 1.0 / (1.0 + g * (g + k))
    a2 = g * a1
    a3 = g * a2
  }

  private var band = 0.0

  fun reset() {
    ic1 = 0.0
    ic2 = 0.0
    band = 0.0
  }

  private fun tick(x: Float): Double {
    val v3 = x - ic2
    val v1 = a1 * ic1 + a2 * v3
    val v2 = ic2 + a2 * ic1 + a3 * v3
    ic1 = 2 * v1 - ic1
    ic2 = 2 * v2 - ic2
    band = v1
    return v2
  }

  fun low(x: Float): Float = tick(x).toFloat()

  /** Band-pass with unity gain at the centre frequency. */
  fun bandNormalized(x: Float): Float {
    tick(x)
    return (band * k).toFloat()
  }
}

/**
 * A smooth random value in 0..1: it glides (cosine-eased) to a new random target every
 * [minSec]..[maxSec] seconds, scaled by the speed passed to [advance].
 */
internal class SmoothRandom(private val random: Random, private val minSec: Float, private val maxSec: Float) {
  private var from = random.nextFloat()
  private var to = random.nextFloat()
  private var t = 0f
  private var duration = pick()

  var value: Float = from
    private set

  fun advance(dtSec: Float, speed: Float) {
    t += dtSec * speed / duration
    if (t >= 1f) {
      t = 0f
      from = to
      to = random.nextFloat()
      duration = pick()
    }
    val eased = (1f - kotlin.math.cos(PI.toFloat() * t)) / 2f
    value = from + (to - from) * eased
  }

  private fun pick() = minSec + random.nextFloat() * (maxSec - minSec)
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
