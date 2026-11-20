package com.mordin.samathascope

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

/** The drone's root note. The bell rings an octave above it. */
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

/** The character of the drops. */
enum class DropKind(val storageValue: String) {
  /** A short "plip" of a drop on still water. */
  WATER("water"),

  /** Very short, soft, dry ticks with almost no ring: light rain on leaves. */
  LEAVES("leaves"),

  /** Ringing drops pitched on the drone's chord, so the rain is always in tune with it. */
  TUNED("tuned");

  companion object {
    fun fromStorage(value: String?): DropKind = entries.firstOrNull { it.storageValue == value } ?: WATER
  }
}

/** Where the bell sits above the drone's root. */
enum class BellPitch(val storageValue: String, val ratio: Double) {
  ONE_OCTAVE("octave", 2.0),
  TWO_OCTAVES("two_octaves", 4.0);

  companion object {
    fun fromStorage(value: String?): BellPitch = entries.firstOrNull { it.storageValue == value } ?: ONE_OCTAVE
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
 * The feedback sound's settings, in two kinds:
 *
 * - Levels (how loud each sound is): [noiseLevel], [dropsLevel], [droneLevel], [bellLevel] and the
 *   calibration [chimeLevel] are multipliers (1 = default, 0 = off), shown in dB.
 * - Responses (how the sound follows you): [bedSettledDropDb] and [bedCurve] say how far and when the
 *   sea or wind quiets as you settle, [bellThreshold] is the eased value bells need to stay above, and
 *   [responseSec] is how quickly the soundscape follows the value.
 */
data class SoundscapeSettings(
  val noiseLevel: Float = 1f,
  val noiseColor: NoiseColor = NoiseColor.BROWN,
  val texture: NoiseTexture = NoiseTexture.WAVES,
  val dropsLevel: Float = 0.3f,
  val dropKind: DropKind = DropKind.WATER,
  val bellPitch: BellPitch = BellPitch.ONE_OCTAVE,
  val droneLevel: Float = 1f,
  val bellLevel: Float = 1f,
  val chimeLevel: Float = 1f,
  val droneRoot: DroneRoot = DroneRoot.A2,
  val bellThreshold: Float = BELLS_STEADY,
  val responseSec: Float = RESPONSE_GENTLE,
  val bedSettledDropDb: Float = 22f,
  val bedCurve: Float = 1.3f,
) {
  companion object {
    /** Level multipliers: off, or -40..+6 dB. */
    val LEVEL_RANGE = 0f..2f
    const val LEVEL_MIN_DB = -40f
    const val LEVEL_MAX_DB = 6f
    val BED_DROP_RANGE = 0f..40f
    /** Curve exponents: below 1 the sea quiets late (only when clearly settled), above 1 early. */
    val CURVE_RANGE = 0.6f..3f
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

/**
 * The feedback sound as a [FeedbackSynth]: [SoundscapeSynth] on the shared PCM streamer.
 *
 * Rendered at 24 kHz: everything above 2.8 kHz is filtered out except the bells' top overtones (under
 * 4.5 kHz), so 48 kHz would only double the work. Android resamples to the speaker's rate natively.
 */
internal class SoundscapeEngine : PcmStreamEngine(sampleRate = SAMPLE_RATE, frameSize = SAMPLE_RATE / 100) {
  private val synth = SoundscapeSynth(sampleRate = sampleRate)

  override fun render(out: FloatArray, frames: Int, dt: Float) {
    val s = settings
    debugBaseDb = s.gMaxDb.toFloat()
    synth.render(out, frames, feedback = targetFeedback, levelDb = s.gMaxDb.toFloat(), tuning = s.soundscape)
  }

  companion object {
    const val SAMPLE_RATE = 24_000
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
  // A seeded Random is pure Kotlin. Not Random.Default: on Android it goes through
  // ThreadLocalRandom, a native call per number, and drops and noise draw one per sample. That once
  // cost 70% of the audio thread and broke the sound whenever another app needed the CPU.
  private val random: Random = Random(System.nanoTime()),
) {
  private val dt = 1f / sampleRate

  // The feedback value eased over a few seconds, so the scene drifts rather than jumps.
  private var calm = 0.5f
  private var level = 0f

  private val bed = NoiseBed(sampleRate, random)
  private val drops = WaterDrops(sampleRate, random)

  // Drone: phases (in cycles) per partial and channel, the frequencies for this block, and slow
  // shimmer phases (radians; once per block).
  private val dronePhase = DoubleArray(DRONE_RATIOS.size * 2)
  private val droneFreq = DoubleArray(DRONE_RATIOS.size * 2)
  private val droneGains = FloatArray(DRONE_RATIOS.size)
  private val shimmerPhase = DoubleArray(DRONE_RATIOS.size) { it * 1.7 }
  private var droneLfo = 0.0
  /** 0..1: how far the settled drone's upper harmonics have opened. */
  private var bloom = 0f

  private var root = DroneRoot.A2.hz
  private var bellGain = 1f
  private var bellRatio = BellPitch.ONE_OCTAVE.ratio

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
    bellRatio = tuning.bellPitch.ratio

    if (tuning.bellLevel > 0f && bellScheduler.tick(blockSec, calm, tuning.bellThreshold)) strikeBell()

    bed.prepare(blockSec, calm, tuning.noiseColor, tuning.texture)
    val bedDb = bedLevelDb(calm, tuning.bedCurve, tuning.bedSettledDropDb)
    val bedGain = dbToAmp(bedDb) * tuning.noiseLevel
    val dropletsPerSecond = if (tuning.dropsLevel > 0f) dropletRate(calm) else 0f
    // Drops thin out as you settle and also soften, by half as many dB as the sea.
    val dropGain = tuning.dropsLevel * dbToAmp(bedDb * 0.5f)
    val detune = droneDetune(calm)
    val droneGain = (0.10f + 0.08f * calm) * tuning.droneLevel
    // The upper harmonics open slowly once you settle: the chord grows fuller, not louder at once.
    bloom += (droneBloom(calm) - bloom) * (1f - exp(-blockSec / BLOOM_EASE_SEC))
    for (p in DRONE_RATIOS.indices) {
      val ratio = DRONE_RATIOS[p]
      droneFreq[p] = root * ratio * (1 + detune * DRONE_DETUNE_L[p])
      droneFreq[p + DRONE_RATIOS.size] = root * ratio * (1 + detune * DRONE_DETUNE_R[p] + DRONE_CHORUS[p])
      shimmerPhase[p] = (shimmerPhase[p] + 2 * PI * DRONE_SHIMMER_HZ[p] * blockSec) % (2 * PI)
      val shimmer = (1.0 - DRONE_SHIMMER_DEPTH * (0.5 + 0.5 * sin(shimmerPhase[p]))).toFloat()
      droneGains[p] = (DRONE_BASE[p] + DRONE_BLOOM[p] * bloom) * shimmer * droneGain
    }
    val n = DRONE_RATIOS.size

    var cursor = 0
    for (i in 0 until frames) {
      var left = 0f
      var right = 0f
      if (bedGain > 0f) {
        left += bed.left() * bedGain
        right += bed.right() * bedGain
      }

      if (dropletsPerSecond > 0f && random.nextFloat() < dropletsPerSecond * dt) drops.trigger(tuning.dropKind, root)
      if (drops.tick()) {
        left += drops.left * dropGain
        right += drops.right * dropGain
      }

      droneLfo = wrap(droneLfo + DRONE_LFO_HZ * dt)
      val breathe = 0.8f + 0.2f * SineTable.at(droneLfo)
      if (droneGain > 0f) {
        for (p in 0 until n) {
          val g = droneGains[p] * breathe
          left += SineTable.at(dronePhase[p]) * g
          right += SineTable.at(dronePhase[p + n]) * g
          dronePhase[p] = wrap(dronePhase[p] + droneFreq[p] * dt)
          dronePhase[p + n] = wrap(dronePhase[p + n] + droneFreq[p + n] * dt)
        }
      }

      for (b in bells) {
        if (!b.active) continue
        var v = 0f
        for (k in BELL_RATIOS.indices) {
          v += SineTable.at(b.phases[k]) * b.amps[k]
          b.phases[k] = wrap(b.phases[k] + b.steps[k])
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
    // Always the same note above the drone's root: a bell has one meaning (you stayed settled), so it
    // has one voice.
    val fundamental = root * bellRatio
    for (k in BELL_RATIOS.indices) {
      bell.phases[k] = 0.0
      bell.steps[k] = fundamental * BELL_RATIOS[k] / sampleRate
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
    // A tenth of the first version's amplitude (-20 dB): a bell is a quiet acknowledgement in the
    // background, not an alarm. The bell level slider sits on top of this.
    val BELL_GAINS = floatArrayOf(0.016f, 0.007f, 0.0035f, 0.0015f)

    /**
     * The sea or wind's level in dB below its restless level: 0 when restless, -[settledDropDb] when
     * fully settled. [curve] above 1 makes it quiet early, below 1 only when clearly settled.
     */
    fun bedLevelDb(calm: Float, curve: Float, settledDropDb: Float): Float =
      -settledDropDb * (1f - (1f - calm.coerceIn(0f, 1f)).pow(curve.coerceIn(0.3f, 4f)))

    /** How far the drone's upper harmonics are open for a calm value: none below 0.35, all from 0.9. */
    fun droneBloom(calm: Float): Float {
      val t = ((calm - 0.35f) / 0.55f).coerceIn(0f, 1f)
      return t * t * (3 - 2 * t)
    }

    // The drone: root, fifth and octave always; the twelfth, double octave and the fifth above it
    // (all fifths and octaves, so always consonant with the bell) open up as you settle.
    val DRONE_RATIOS = doubleArrayOf(1.0, 1.5, 2.0, 3.0, 4.0, 6.0)
    val DRONE_BASE = floatArrayOf(1f, 0.55f, 0.25f, 0.04f, 0f, 0f)
    val DRONE_BLOOM = floatArrayOf(0f, 0.05f, 0.12f, 0.20f, 0.13f, 0.07f)
    // Restless detuning per partial (left, right): beating that settles to pure intervals.
    val DRONE_DETUNE_L = doubleArrayOf(0.0, 1.0, -0.5, 0.8, -0.6, 0.5)
    val DRONE_DETUNE_R = doubleArrayOf(0.0, 1.3, -0.3, -0.7, 0.9, -0.4)
    // A constant hair of detuning between the channels: a slow, wide chorus even when settled.
    val DRONE_CHORUS = doubleArrayOf(0.0007, 0.0, 0.0004, 0.0003, -0.0003, 0.0002)
    // Each partial breathes on its own slow cycle, so the chord shimmers instead of standing still.
    val DRONE_SHIMMER_HZ = doubleArrayOf(0.031, 0.047, 0.059, 0.071, 0.089, 0.113)
    const val DRONE_SHIMMER_DEPTH = 0.3
    const val BLOOM_EASE_SEC = 4f

    /** Drops per second. */
    fun dropletRate(calm: Float): Float = 1.5f + 22f * (1f - calm.coerceIn(0f, 1f))

    /** Relative detuning of the fifth and octave: audible beating when restless, none when settled. */
    fun droneDetune(calm: Float): Double = 0.012 * (1.0 - calm.coerceIn(0f, 1f))

    /** Keeps peaks inside -1..1 smoothly instead of hard clipping. */
    fun softClip(x: Float): Float = if (abs(x) <= 0.8f) x else (x / (1f + abs(x) - 0.8f)).coerceIn(-1f, 1f)
  }
}

/**
 * Drops, in three characters ([DropKind]). Each drop is a short burst of noise that rings one or two
 * damped resonances at a fixed pitch, plus a little of the burst itself for the tap. No pitch glide
 * (a gliding sine is what makes synthesised drops sound like lasers). The sum goes through a gentle
 * low-pass, so nothing reaches the bright range that tires the ear.
 *
 * - [DropKind.WATER]: 500-1600 Hz, a short ring: a drop on still water.
 * - [DropKind.LEAVES]: 300-900 Hz, almost no ring, a dry tap: light rain on leaves.
 * - [DropKind.TUNED]: rings for about half a second on a note of the drone's chord (3, 4, 6 or 8
 *   times its root: fifths and octaves), like a soft kalimba, so it is always in tune.
 *
 * Call [trigger] to start a drop and [tick] once per sample; [left] and [right] then hold the output.
 */
internal class WaterDrops(private val sampleRate: Int, private val random: Random) {
  // The same noise power per hertz at any sample rate, so the resonators ring equally loud.
  private val noiseScale = ColoredNoise.whiteNoiseScale(sampleRate)
  private val voices = Array(MAX_VOICES) { Voice() }
  private val toneL = Svf().apply { set(OUTPUT_CUT_HZ, 0.6, sampleRate) }
  private val toneR = Svf().apply { set(OUTPUT_CUT_HZ, 0.6, sampleRate) }
  private var active = 0

  var left = 0f
    private set
  var right = 0f
    private set

  fun trigger(kind: DropKind = DropKind.WATER, rootHz: Double = DroneRoot.A2.hz) {
    val voice = voices.firstOrNull { !it.active } ?: return
    voice.body.reset()
    voice.upper.reset()
    voice.tap.reset()
    val burstSec: Float
    val seconds: Float
    when (kind) {
      DropKind.WATER -> {
        val body = DROP_MIN_HZ + random.nextDouble() * (DROP_MAX_HZ - DROP_MIN_HZ)
        voice.body.set(body, 18.0 + random.nextDouble() * 14.0, sampleRate)
        voice.upper.set(minOf(body * (2.2 + random.nextDouble() * 0.5), UPPER_MAX_HZ), 9.0, sampleRate)
        voice.tap.set(1_400.0, 0.7, sampleRate)
        voice.bodyGain = 1f
        voice.upperGain = 0.3f
        voice.tapGain = 0.12f
        voice.gain = WATER_GAIN
        burstSec = 0.002f + random.nextFloat() * 0.003f
        seconds = 0.18f
      }
      DropKind.LEAVES -> {
        val body = 300.0 + random.nextDouble() * 600.0
        voice.body.set(body, 2.5 + random.nextDouble() * 2.5, sampleRate)
        voice.tap.set(900.0, 0.7, sampleRate)
        voice.bodyGain = 1f
        voice.upperGain = 0f
        voice.tapGain = 0.5f
        voice.gain = LEAVES_GAIN
        burstSec = 0.0008f + random.nextFloat() * 0.0007f
        seconds = 0.06f
      }
      DropKind.TUNED -> {
        val body = rootHz * TUNED_RATIOS[random.nextInt(TUNED_RATIOS.size)]
        voice.body.set(body, 70.0 + random.nextDouble() * 40.0, sampleRate)
        // A kalimba tine's first overtone sits near 5.4 times the fundamental (not harmonic).
        val upper = body * 5.4
        voice.upper.set(minOf(upper, UPPER_MAX_HZ), 30.0, sampleRate)
        voice.tap.set(1_200.0, 0.7, sampleRate)
        voice.bodyGain = 1f
        voice.upperGain = if (upper <= UPPER_MAX_HZ) 0.08f else 0f
        voice.tapGain = 0.04f
        voice.gain = TUNED_GAIN
        burstSec = 0.001f + random.nextFloat() * 0.001f
        seconds = 0.8f
      }
    }
    voice.burst = (0.6f + random.nextFloat() * 0.4f) * voice.gain
    voice.burstDecay = exp(-1f / (burstSec * sampleRate))
    voice.samplesLeft = (seconds * sampleRate).toInt()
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
      val excitation = (random.nextFloat() * 2f - 1f) * v.burst * noiseScale
      v.burst *= v.burstDecay
      var y = v.body.bandNormalized(excitation) * v.bodyGain + v.tap.low(excitation) * v.tapGain
      if (v.upperGain > 0f) y += v.upper.bandNormalized(excitation) * v.upperGain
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
    var bodyGain = 1f
    var upperGain = 0f
    var tapGain = 0f
    var gain = 1f
    var burst = 0f
    var burstDecay = 0f
    var samplesLeft = 0
    var pan = 0.5f
  }

  internal companion object {
    const val MAX_VOICES = 12
    /** Water-drop pitches, at least an octave below the old 1.8-6 kHz pings. */
    const val DROP_MIN_HZ = 500.0
    const val DROP_MAX_HZ = 1_600.0
    const val UPPER_MAX_HZ = 2_600.0
    const val OUTPUT_CUT_HZ = 2_800.0
    /** Tuned drops: fifths and octaves of the drone root, consonant with the drone and the bell. */
    val TUNED_RATIOS = doubleArrayOf(3.0, 4.0, 6.0, 8.0)
    // Per-kind loudness so switching kind keeps the drops about equally loud (see SoundscapeSynthTest).
    const val WATER_GAIN = 1.1f
    const val LEAVES_GAIN = 0.55f
    const val TUNED_GAIN = 5.2f
  }
}

/**
 * The soundscape's noise bed: coloured noise with the highs cut, then shaped by a texture. Filter
 * settings and modulators change once per block (10 ms), far faster than anything they follow.
 * Both channels share the modulation (one wind, one sea) but have independent noise, for width.
 *
 * Loudness is held steady by a slow automatic level control ([LEVEL_TIME_SEC]): the moving filters
 * would otherwise swing the level by 15-25 dB (more on brown noise, whose energy sits low). The level
 * is a loudness estimate: halfway (in dB) between the plain level and the A-weighted one. Plain RMS
 * makes brown noise sound far quieter than white at the same reading; full A-weighting (made for very
 * quiet sounds) overcorrects and would boost brown by about 20 dB. Halfway matches how lows are heard
 * at moderate listening levels, so colours and textures sound alike rather than merely measuring equal. The texture then adds only a gentle swell ([SWELL_DEPTH]), so waves and
 * wind are heard as movement in colour rather than as the sound fading in and out.
 */
internal class NoiseBed(private val sampleRate: Int, private val random: Random) {
  private val colorL = ColoredNoise(sampleRate)
  private val colorR = ColoredNoise(sampleRate)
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
  /** Gentle loudness envelope of the texture, about 1 (0.84..1 for waves and gusts). */
  private var swell = 1f
  // Level control: mean square of the shaped (pre-gain) signal per channel, and the gains from it.
  private var meanSquareL = 0.0
  private var meanSquareR = 0.0
  private var blockSumL = 0.0
  private var blockSumR = 0.0
  private var flatSumL = 0.0
  private var flatSumR = 0.0
  private var flatSquareL = 0.0
  private var flatSquareR = 0.0
  private var blockCount = 0
  private var primed = false
  private var gainL = 1f
  private val weightL = AWeighting(sampleRate)
  private val weightR = AWeighting(sampleRate)
  /** Expected-loudness correction applied before the level is measured (waves only). */
  private var compensation = 1f
  private var formantGain1 = 1f
  private var formantGain2 = 1f
  private var bodyGain = 0.1f
  private var gainR = 1f
  private var wavePhase = 0.0
  private var wavePeriod = 10.0

  init {
    for (f in listOf(cutL1, cutL2, cutR1, cutR2)) f.set(HIGH_CUT_HZ, 0.707, sampleRate)
  }

  /** Advances the modulators by one block of [blockSec] and sets the filters for it. */
  fun prepare(blockSec: Float, calm: Float, color: NoiseColor, texture: NoiseTexture) {
    if (texture != this.texture || color != this.color) primed = false // Re-measure for the new sound.
    this.color = color
    this.texture = texture
    updateLevel(blockSec)
    compensation = 1f
    val restless = 1f - calm.coerceIn(0f, 1f)
    when (texture) {
      NoiseTexture.STEADY -> {
        breathe.advance(blockSec, 1f)
        // Restless: an open, airy hush; settled: a warm, dark one. Loudness stays matched.
        val cutoff = STEADY_RESTLESS_HZ + (STEADY_SETTLED_HZ - STEADY_RESTLESS_HZ) * (1.0 - restless)
        shapeL.set(cutoff, 0.6, sampleRate)
        shapeR.set(cutoff, 0.6, sampleRate)
        swell = 1f - 0.5f * SWELL_DEPTH * (1f - breathe.value)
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
        // A resonance of fixed Q passes a band that widens with frequency, while brown and pink noise
        // get quieter towards the highs. Correct for both so each resonance stays equally present
        // wherever it drifts, which is what makes the movement audible: amplitude goes as f^(0.5 - 2*tilt).
        val tilt = colorTilt(color) * 2 - 0.5
        formantGain1 = (f1 / WIND_REFERENCE_HZ).pow(tilt).toFloat()
        formantGain2 = (f2 / WIND_REFERENCE_HZ).pow(tilt).toFloat()
        bodyGain = when (color) {
          NoiseColor.BROWN -> 0.04f
          NoiseColor.PINK -> 0.1f
          else -> 0.2f
        }
        shapeL.set(300.0, 0.6, sampleRate)
        shapeR.set(300.0, 0.6, sampleRate)
        // Restlessness deepens the gusts a little; the level control keeps them gentle.
        val depth = SWELL_DEPTH * (0.6f + 0.4f * restless)
        swell = 1f - depth * (1f - gust.value)
      }
      NoiseTexture.WAVES -> {
        // Restless seas come faster; settled ones roll in slowly.
        wavePhase += blockSec / wavePeriod
        if (wavePhase >= 1.0) {
          wavePhase -= 1.0
          val base = 6.5 + 6.0 * (1.0 - restless)
          wavePeriod = base * (0.85 + 0.3 * random.nextDouble())
        }
        val crest = waveEnvelope(wavePhase)
        // The filter opening at each crest is what makes it a wave; the level barely moves.
        val cutoff = 350.0 + 1_150.0 * crest.pow(1.4)
        shapeL.set(cutoff, 0.8, sampleRate)
        shapeR.set(cutoff * 0.96, 0.8, sampleRate)
        // Opening the filter adds power (4x for white noise from trough to crest); cancel the
        // expected change up front so the slow level control only has the remainder to absorb.
        val tilt = when (color) {
          NoiseColor.WHITE, NoiseColor.BLUE -> 0.5
          NoiseColor.PINK -> 0.25
          NoiseColor.BROWN -> 0.08
        }
        val openingCompensation = (WAVE_REFERENCE_HZ / cutoff).pow(tilt)
        compensation = openingCompensation.toFloat()
        swell = 1f - SWELL_DEPTH * (1f - crest.toFloat())
      }
    }
  }

  fun left(): Float {
    val x = shape(cutL2.low(cutL1.low(colorL.next(random, color))), shapeL, formantL, formant2L) * compensation
    val heardL = weightL.process(x)
    blockSumL += heardL.toDouble() * heardL
    flatSumL += x.toDouble() * x
    blockCount++
    return x * gainL * swell
  }

  fun right(): Float {
    val x = shape(cutR2.low(cutR1.low(colorR.next(random, color))), shapeR, formantR, formant2R) * compensation
    val heardR = weightR.process(x)
    blockSumR += heardR.toDouble() * heardR
    flatSumR += x.toDouble() * x
    return x * gainR * swell
  }

  private fun shape(x: Float, lowpass: Svf, f1: Svf, f2: Svf): Float = when (texture) {
    NoiseTexture.STEADY, NoiseTexture.WAVES -> lowpass.low(x)
    // The body is kept small: in brown noise nearly all the energy is below 300 Hz and would bury the
    // moving resonances.
    NoiseTexture.WIND -> 0.7f * formantGain1 * f1.bandNormalized(x) + 0.45f * formantGain2 * f2.bandNormalized(x) + bodyGain * lowpass.low(x)
  }

  /** Folds the last block's power into the slow level estimate and sets the gains for the next block. */
  private fun updateLevel(blockSec: Float) {
    if (blockCount > 0) {
      val blockL = blockSumL / blockCount
      val blockR = blockSumR / blockCount
      val flatL = flatSumL / blockCount
      val flatR = flatSumR / blockCount
      if (!primed) {
        meanSquareL = blockL
        meanSquareR = blockR
        flatSquareL = flatL
        flatSquareR = flatR
        primed = true
      } else {
        val k = 1.0 - kotlin.math.exp(-blockSec / LEVEL_TIME_SEC)
        meanSquareL += (blockL - meanSquareL) * k
        meanSquareR += (blockR - meanSquareR) * k
        flatSquareL += (flatL - flatSquareL) * k
        flatSquareR += (flatR - flatSquareR) * k
      }
    }
    blockSumL = 0.0
    blockSumR = 0.0
    flatSumL = 0.0
    flatSumR = 0.0
    blockCount = 0
    // Halfway in dB between A-weighted and plain power: the geometric mean.
    gainL = levelGain(kotlin.math.sqrt(meanSquareL * flatSquareL))
    gainR = levelGain(kotlin.math.sqrt(meanSquareR * flatSquareR))
  }

  private fun levelGain(meanSquare: Double): Float =
    if (meanSquare <= 0.0) 0f else (BED_RMS / kotlin.math.sqrt(meanSquare)).toFloat().coerceAtMost(MAX_LEVEL_GAIN)

  internal companion object {
    const val HIGH_CUT_HZ = 2_400.0
    const val STEADY_RESTLESS_HZ = 1_500.0
    const val STEADY_SETTLED_HZ = 450.0
    /** Target loudness (see the class comment) of the bed before the feedback level. */
    const val BED_RMS = 0.06f
    /** The level control's time constant: much slower than a drop, faster than a wave. */
    const val LEVEL_TIME_SEC = 1.2
    const val MAX_LEVEL_GAIN = 40f
    /** How far a wave trough or a lull between gusts dips: 0.16 is about 1.5 dB. */
    const val SWELL_DEPTH = 0.16f
    const val WAVE_REFERENCE_HZ = 750.0
    const val WIND_REFERENCE_HZ = 300.0

    /** Spectral slope of a colour in amplitude per octave, as a power of frequency (-tilt). */
    fun colorTilt(color: NoiseColor): Double = when (color) {
      NoiseColor.WHITE -> 0.0
      NoiseColor.PINK -> 0.25
      NoiseColor.BROWN -> 0.5
      NoiseColor.BLUE -> -0.25
    }

    /** One wave, 0..1 over its period: a rise over 40 %, then a long fall, never quite silent. */
    fun waveEnvelope(phase: Double): Double {
      val p = phase.coerceIn(0.0, 1.0)
      return if (p < 0.4) smooth(p / 0.4) else (1.0 - smooth((p - 0.4) / 0.6)).pow(1.6)
    }

    private fun smooth(t: Double) = t * t * (3 - 2 * t)
  }
}

/**
 * The A-weighting curve (IEC 61672) as four one-pole high-passes (20.6 Hz twice, 107.7 Hz, 737.9 Hz)
 * and two one-pole low-passes (12.2 kHz), normalised to unity at 1 kHz. Only used to measure loudness.
 */
internal class AWeighting(sampleRate: Int) {
  // Arrays, not lists: they run per sample, and a list's iterator is an allocation each time.
  private val hp = arrayOf(20.6, 20.6, 107.7, 737.9).map { OnePole(it, sampleRate, highPass = true) }.toTypedArray()
  private val lp = arrayOf(12_194.0, 12_194.0).map { OnePole(it, sampleRate, highPass = false) }.toTypedArray()
  private val norm: Float

  init {
    // Measure the chain's gain at 1 kHz once and divide it out.
    var energy = 0.0
    val n = sampleRate
    for (i in 0 until n) {
      val y = run(kotlin.math.sin(2 * PI * 1_000.0 * i / sampleRate).toFloat())
      if (i >= n / 2) energy += y.toDouble() * y
    }
    norm = (1.0 / kotlin.math.sqrt(energy / (n / 2) * 2)).toFloat()
    hp.forEach { it.reset() }
    lp.forEach { it.reset() }
  }

  fun process(x: Float): Float = run(x) * norm

  private fun run(x: Float): Float {
    var y = x
    for (f in hp) y = f.process(y)
    for (f in lp) y = f.process(y)
    return y
  }

  private class OnePole(cutoffHz: Double, sampleRate: Int, private val highPass: Boolean) {
    private val a: Double
    private var lastIn = 0.0
    private var lastOut = 0.0

    init {
      val rc = 1.0 / (2 * PI * cutoffHz)
      val dt = 1.0 / sampleRate
      a = if (highPass) rc / (rc + dt) else dt / (rc + dt)
    }

    fun process(x: Float): Float {
      lastOut = if (highPass) a * (lastOut + x - lastIn) else lastOut + a * (x - lastOut)
      lastIn = x.toDouble()
      return lastOut.toFloat()
    }

    fun reset() {
      lastIn = 0.0
      lastOut = 0.0
    }
  }
}

/** Brown, pink, white (or blue) noise, each normalised to roughly the same loudness. */
internal class ColoredNoise(sampleRate: Int = REFERENCE_RATE) {
  private var brown = 0f
  private val pink = FloatArray(7)
  private var lastWhite = 0f

  // The filters below were designed at 48 kHz. At another rate, white noise keeps its power per hertz
  // (not per sample) and each one-pole section keeps its corner frequency and gain, so every colour
  // sounds the same at any rate.
  private val ratio = REFERENCE_RATE.toFloat() / sampleRate
  private val whiteScale = whiteNoiseScale(sampleRate)
  private val pinkPoles = PINK_POLES.map { it.toDouble().pow(ratio.toDouble()).toFloat() }.toFloatArray()
  private val pinkGains = FloatArray(PINK_GAINS.size) { PINK_GAINS[it] * ratio }
  private val brownLeak = 0.998.pow(ratio.toDouble()).toFloat()
  private val brownGain = 0.02f * ratio

  fun next(random: Random, color: NoiseColor): Float {
    val white = (random.nextFloat() * 2f - 1f) * whiteScale
    return when (color) {
      NoiseColor.WHITE -> white * WHITE_GAIN
      NoiseColor.PINK -> {
        // Paul Kellet's refined pink filter.
        for (k in 0 until 5) pink[k] = pinkPoles[k] * pink[k] + white * pinkGains[k]
        pink[5] = -0.7616f * pink[5] - white * 0.0168980f
        val v = pink[0] + pink[1] + pink[2] + pink[3] + pink[4] + pink[5] + pink[6] + white * 0.5362f
        pink[6] = white * 0.115926f
        v * PINK_GAIN
      }
      NoiseColor.BROWN -> {
        // Leaky integrator: -6 dB/octave above ~15 Hz, without the drift of a pure random walk.
        brown = brown * brownLeak + white * brownGain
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
    const val REFERENCE_RATE = 48_000
    private val PINK_POLES = floatArrayOf(0.99886f, 0.99332f, 0.96900f, 0.86650f, 0.55000f)
    private val PINK_GAINS = floatArrayOf(0.0555179f, 0.0750759f, 0.1538520f, 0.3104856f, 0.5329522f)

    /** Scales white noise so its power per hertz is the same as at 48 kHz. */
    fun whiteNoiseScale(sampleRate: Int): Float = kotlin.math.sqrt(sampleRate.toFloat() / REFERENCE_RATE)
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

/** Keeps an oscillator phase in cycles within 0..1. */
internal fun wrap(cycles: Double): Double = if (cycles >= 1.0) cycles - cycles.toLong() else cycles

/**
 * sin(2 pi * cycles) by table lookup with linear interpolation (error under 1e-6). The drone and bells
 * need a dozen sines per sample, and on Android Math.sin is a native call: in a debuggable build each
 * one goes through a slow generic trampoline.
 */
internal object SineTable {
  private const val SIZE = 4_096
  private val table = FloatArray(SIZE + 1) { kotlin.math.sin(2 * PI * it / SIZE).toFloat() }

  /** [cycles] in 0..1. */
  fun at(cycles: Double): Float {
    val x = cycles * SIZE
    val i = x.toInt().coerceIn(0, SIZE - 1)
    val a = table[i]
    return a + (table[i + 1] - a) * (x - i).toFloat()
  }
}
