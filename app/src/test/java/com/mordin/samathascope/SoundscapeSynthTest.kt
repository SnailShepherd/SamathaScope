package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Test

class SoundscapeSynthTest {

  private val rate = 48_000

  private fun renderSeconds(synth: SoundscapeSynth, seconds: Int, feedback: Float, levelDb: Float = 0f): FloatArray {
    val block = FloatArray(480 * 2)
    val all = FloatArray(rate * seconds * 2)
    var offset = 0
    repeat(rate * seconds / 480) {
      synth.render(block, 480, feedback, levelDb)
      block.copyInto(all, offset)
      offset += block.size
    }
    return all
  }

  @Test
  fun tenSecondsAtBothExtremes_neverClip() {
    for (feedback in listOf(0f, 1f)) {
      val samples = renderSeconds(SoundscapeSynth(rate, Random(1)), 10, feedback, levelDb = 0f)
      assertThat(samples.maxOf { abs(it) }).isAtMost(1f)
      assertThat(samples.any { it.isNaN() }).isFalse()
      assertThat(samples.maxOf { abs(it) }).isGreaterThan(0.05f) // And it is actually audible.
    }
  }

  @Test
  fun settling_thinsTheNoiseAndDrops_andResolvesTheDrone() {
    val d = SoundscapeSettings()
    assertThat(SoundscapeSynth.bedLevelDb(1f, d.bedCurve, d.bedSettledDropDb)).isLessThan(-14f)
    assertThat(SoundscapeSynth.bedLevelDb(0f, d.bedCurve, d.bedSettledDropDb)).isWithin(1e-4f).of(0f)
    assertThat(SoundscapeSynth.dropletRate(1f)).isLessThan(SoundscapeSynth.dropletRate(0f) / 5f)
    assertThat(SoundscapeSynth.droneDetune(1f)).isEqualTo(0.0)
    assertThat(SoundscapeSynth.droneDetune(0f)).isGreaterThan(0.005)
  }

  @Test
  fun restlessSoundscape_hasMoreSeaAndDrops() {
    // The drone gets fuller as you settle, so compare the noise bed and drops on their own.
    val tuning = SoundscapeSettings(droneLevel = 0f, bellLevel = 0f)
    fun rms(feedback: Float): Double {
      val synth = SoundscapeSynth(rate, Random(7))
      val block = FloatArray(960)
      var sum = 0.0
      var n = 0
      repeat(rate * 12 / 480) { b ->
        synth.render(block, 480, feedback, levelDb = -6f, tuning = tuning)
        if (b >= rate * 6 / 480) for (v in block) { sum += v.toDouble() * v; n++ } // After the easing settles.
      }
      return kotlin.math.sqrt(sum / n)
    }
    assertThat(rms(0f)).isGreaterThan(rms(1f) * 3)
  }

  @Test
  fun drops_areAtLeastAnOctaveBelowTheOldPings() {
    // The old drops were 1.8-6 kHz sine pings.
    assertThat(WaterDrops.DROP_MIN_HZ).isAtMost(1_800.0 / 2)
    assertThat(WaterDrops.DROP_MAX_HZ).isAtMost(6_000.0 / 2)
  }

  @Test
  fun everyDropKind_isComparablyLoud_andDark() {
    val loudness = DropKind.entries.associateWith { kind ->
      val drops = WaterDrops(rate, Random(31))
      var energy = 0.0
      var diff = 0.0
      var peakSum = 0.0
      repeat(30) {
        drops.trigger(kind, DroneRoot.A2.hz)
        var peak = 0f
        var previous = 0f
        repeat(rate) {
          drops.tick()
          val v = drops.left + drops.right
          peak = maxOf(peak, abs(v))
          energy += (v * v).toDouble()
          diff += ((v - previous) * (v - previous)).toDouble()
          previous = v
        }
        peakSum += peak
      }
      println("drop $kind: mean peak=${peakSum / 30} energy=$energy brightness=${diff / energy}")
      assertThat(diff / energy).isLessThan(0.067) // Darker than a 2 kHz tone.
      // Loudness of a drop: between its peak and its energy (a long ring sounds louder than its peak).
      kotlin.math.sqrt(peakSum / 30 * kotlin.math.sqrt(energy / 30 / (rate * 0.05)))
    }
    println("drop loudness: $loudness")
    val values = loudness.values
    assertThat(values.max() / values.min()).isLessThan(1.6) // Within about 4 dB.
  }

  @Test
  fun tunedDrops_ringOnTheDronesChord() {
    for (ratio in WaterDrops.TUNED_RATIOS) {
      val semitones = 12 * kotlin.math.ln(ratio) / kotlin.math.ln(2.0)
      // Octaves and fifths only: 0 or 7 semitones above some octave.
      assertThat(Math.floorMod(Math.round(semitones).toInt(), 12)).isIn(listOf(0, 7))
    }
  }

  @Test
  fun aDrop_isShort_audible_andDark() {
    val drops = WaterDrops(rate, Random(21))
    val peaks = ArrayList<Float>()
    var highEnergy = 0.0
    var total = 0.0
    repeat(40) {
      drops.trigger()
      var peak = 0f
      var previous = 0f
      repeat((0.25f * rate).toInt()) { i ->
        drops.tick()
        val v = drops.left + drops.right
        peak = maxOf(peak, abs(v))
        // First differences emphasise highs: a crude brightness measure.
        highEnergy += ((v - previous) * (v - previous)).toDouble()
        total += (v * v).toDouble()
        previous = v
        if (i == (0.2f * rate).toInt()) assertThat(abs(v)).isLessThan(1e-3f) // Gone within 0.2 s.
      }
      peaks += peak
    }
    println("drop peaks: min=${peaks.min()} max=${peaks.max()} brightness=${highEnergy / total}")
    assertThat(peaks.min()).isGreaterThan(0.01f)
    assertThat(peaks.max()).isLessThan(0.2f)
    // Ratio of difference energy to energy is (2 sin(pi f / fs))^2 for a tone at f: 0.067 at 2 kHz.
    assertThat(highEnergy / total).isLessThan(0.067)
  }

  @Test
  fun level_scalesOutput() {
    val loud = renderSeconds(SoundscapeSynth(rate, Random(3)), 2, 0.5f, levelDb = -6f).maxOf { abs(it) }
    val quiet = renderSeconds(SoundscapeSynth(rate, Random(3)), 2, 0.5f, levelDb = -26f).maxOf { abs(it) }
    assertThat(quiet).isLessThan(loud / 5f)
  }
}

/** The noise bed on its own: colours, the high cut and the moving textures. */
class NoiseBedTest {

  private val rate = 48_000

  private fun bed(color: NoiseColor, texture: NoiseTexture, seconds: Int = 20, calm: Float = 0.3f, seed: Int = 4): FloatArray {
    val bed = NoiseBed(rate, Random(seed))
    val out = FloatArray(rate * seconds)
    var i = 0
    repeat(rate * seconds / 480) {
      bed.prepare(0.01f, calm, color, texture)
      repeat(480) { out[i++] = bed.left() }
    }
    return out.copyOfRange(rate, out.size) // Skip the filters' start-up.
  }

  private fun rms(x: FloatArray) = sqrt(x.sumOf { it.toDouble() * it } / x.size)

  /** Loudness as the bed estimates it: halfway in dB between the A-weighted and the plain level. */
  private fun heard(x: FloatArray): Double {
    val weight = AWeighting(rate)
    val weighted = FloatArray(x.size) { weight.process(x[it]) }.copyOfRange(rate / 2, x.size)
    return sqrt(rms(weighted) * rms(x.copyOfRange(rate / 2, x.size)))
  }

  /** Power at [hz] by the Goertzel algorithm, Hann-windowed so strong lows don't leak into the bin. */
  private fun power(x: FloatArray, hz: Double): Double {
    val w = 2 * PI * hz / rate
    val c = 2 * cos(w)
    var s1 = 0.0
    var s2 = 0.0
    for ((n, v) in x.withIndex()) {
      val hann = 0.5 - 0.5 * cos(2 * PI * n / (x.size - 1))
      val s0 = v * hann + c * s1 - s2
      s2 = s1
      s1 = s0
    }
    return s1 * s1 + s2 * s2 - c * s1 * s2
  }

  @Test
  fun everyColourAndTexture_isAudible_balanced_andNeverClips() {
    // Every colour, movement and state (restless and settled) as the ear hears it.
    val levels = HashMap<String, Double>()
    for (color in SoundscapeSettings.BED_COLORS) for (texture in NoiseTexture.entries) for (calm in listOf(0f, 1f)) {
      val x = bed(color, texture, calm = calm)
      assertThat(x.maxOf { abs(it) }).isLessThan(1f)
      levels["$color/$texture/calm=$calm"] = heard(x)
    }
    println(levels.entries.sortedBy { it.key }.joinToString("\n") { "${it.key} rms=${"%.4f".format(it.value)}" })
    val loudest = levels.values.max()
    val quietest = levels.values.min()
    // Within about 1.5 dB of each other, so switching colour or texture needs no volume change.
    assertThat(loudest / quietest).isLessThan(1.19)
    assertThat(quietest).isGreaterThan(0.05)
  }

  @Test
  fun highsAreCut_forEveryColour() {
    for (color in SoundscapeSettings.BED_COLORS) {
      val x = bed(color, NoiseTexture.STEADY, seconds = 6)
      val low = power(x, 300.0)
      val high = power(x, 6_000.0)
      // At least 40 dB less power at 6 kHz than at 300 Hz.
      assertThat(high).isLessThan(low * 1e-4)
    }
  }

  @Test
  fun windAndWaves_move_steadyDoesNot() {
    /** Brightest against dullest 2-second stretch, by RMS frequency (derivative energy over energy). */
    fun brightnessRange(color: NoiseColor, texture: NoiseTexture): Double {
      val x = bed(color, texture, seconds = 60)
      val window = rate * 2
      val brightness = (0 until x.size / window).map { w ->
        var energy = 0.0
        var diff = 0.0
        for (i in w * window + 1 until (w + 1) * window) {
          energy += x[i].toDouble() * x[i]
          diff += (x[i] - x[i - 1]).toDouble().let { it * it }
        }
        sqrt(diff / energy)
      }
      return brightness.max() / brightness.min()
    }
    for (color in SoundscapeSettings.BED_COLORS) {
      val steady = brightnessRange(color, NoiseTexture.STEADY)
      val wind = brightnessRange(color, NoiseTexture.WIND)
      val waves = brightnessRange(color, NoiseTexture.WAVES)
      println("brightness range $color: steady=$steady wind=$wind waves=$waves")
      // Brown noise drifts in brightness by itself a little, so compare with Steady of the same colour.
      assertThat(wind).isGreaterThan(steady * 1.2)
      assertThat(waves).isGreaterThan(steady * 1.2)
    }
  }

  @Test
  fun wavesAndWind_stayWithinANarrowLoudnessRange() {
    val spreads = ArrayList<Double>()
    for (color in SoundscapeSettings.BED_COLORS) for (texture in listOf(NoiseTexture.WAVES, NoiseTexture.WIND)) {
      for (calm in listOf(0f, 1f)) {
        val x = bed(color, texture, seconds = 60, calm = calm)
        val window = rate / 2
        val levels = (2 until x.size / window).map { w -> rms(x.copyOfRange(w * window, (w + 1) * window)) }.sorted()
        val spread = levels[levels.size * 95 / 100] / levels[levels.size * 5 / 100]
        println("spread $color/$texture calm=$calm: ${"%.2f".format(20 * kotlin.math.log10(spread))} dB")
        spreads += spread
      }
    }
    // Loud moments against quiet ones (95th against 5th percentile of half-second levels): within
    // 4 dB, where the old textures swung by 15-25 dB. Part of that is the natural flutter of noise.
    assertThat(spreads.max()).isLessThan(1.585)
  }

  @Test
  fun waveEnvelope_risesThenFalls() {
    assertThat(NoiseBed.waveEnvelope(0.0)).isWithin(1e-9).of(0.0)
    assertThat(NoiseBed.waveEnvelope(0.4)).isWithin(1e-9).of(1.0)
    assertThat(NoiseBed.waveEnvelope(0.7)).isLessThan(1.0)
    assertThat(NoiseBed.waveEnvelope(1.0)).isWithin(1e-9).of(0.0)
  }
}

class BellSchedulerTest {

  @Test
  fun neverRings_belowThreshold() {
    val scheduler = BellScheduler(Random(1))
    repeat(60_000) { assertThat(scheduler.tick(0.01f, calm = 0.6f)).isFalse() }
  }

  @Test
  fun ringsOnlyAfterSustainedCalm_andRespectsTheGap() {
    val scheduler = BellScheduler(Random(2), sustainSec = 8f, minGapSec = 12f)
    val ringTimes = ArrayList<Float>()
    var t = 0f
    repeat(100 * 600) { // 10 minutes at 100 ticks per second, fully calm.
      t += 0.01f
      if (scheduler.tick(0.01f, calm = 1f)) ringTimes += t
    }
    assertThat(ringTimes).isNotEmpty()
    assertThat(ringTimes.first()).isAtLeast(8f)
    ringTimes.zipWithNext().forEach { (a, b) -> assertThat(b - a).isAtLeast(12f) }
    // At ~0.16 per second after the gap, a bell every ~18 s on average: tens in ten minutes.
    assertThat(ringTimes.size).isIn(com.google.common.collect.Range.closed(15, 50))
  }

  @Test
  fun dippingBelowThreshold_restartsTheSustainTimer() {
    val scheduler = BellScheduler(Random(3), sustainSec = 8f, minGapSec = 0f)
    repeat(700) { assertThat(scheduler.tick(0.01f, calm = 1f)).isFalse() } // 7 s.
    scheduler.tick(0.01f, calm = 0.2f)
    repeat(700) { assertThat(scheduler.tick(0.01f, calm = 1f)).isFalse() }
  }
}

class SoundscapeTuningTest {

  private val rate = 48_000

  private fun peak(tuning: SoundscapeSettings, feedback: Float = 0.2f, seconds: Int = 3): Float {
    val synth = SoundscapeSynth(rate, Random(11))
    val block = FloatArray(960)
    var peak = 0f
    repeat(rate * seconds / 480) {
      synth.render(block, 480, feedback, levelDb = -6f, tuning = tuning)
      peak = maxOf(peak, block.maxOf { abs(it) })
    }
    return peak
  }

  @Test
  fun everyLayerAtZero_isSilent() {
    assertThat(peak(SoundscapeSettings(noiseLevel = 0f, dropsLevel = 0f, droneLevel = 0f, bellLevel = 0f))).isLessThan(1e-4f)
  }

  @Test
  fun layerLevels_scaleTheOutput() {
    val quiet = peak(SoundscapeSettings(noiseLevel = 0.3f, dropsLevel = 0.3f, droneLevel = 0.3f))
    val loud = peak(SoundscapeSettings(noiseLevel = 1.5f, dropsLevel = 1.5f, droneLevel = 1.5f))
    assertThat(loud).isGreaterThan(quiet * 2)
  }

  @Test
  fun maxLevelsAtFullVolume_neverClip() {
    val synth = SoundscapeSynth(rate, Random(5))
    val block = FloatArray(960)
    for (texture in NoiseTexture.entries) for (color in SoundscapeSettings.BED_COLORS) {
      val tuning = SoundscapeSettings(
        noiseLevel = 1.5f, noiseColor = color, texture = texture, dropsLevel = 1.5f,
        droneLevel = 1.5f, bellLevel = 1.5f, bellThreshold = 0.4f, responseSec = 1f,
      )
      repeat(rate * 30 / 480) {
        synth.render(block, 480, feedback = if (it < 1500) 0f else 1f, levelDb = 0f, tuning = tuning)
        assertThat(block.maxOf { abs(it) }).isAtMost(1f)
      }
    }
  }

  @Test
  fun bellThreshold_isRespected() {
    val scheduler = BellScheduler(Random(9), sustainSec = 1f, minGapSec = 0f)
    repeat(100 * 60) { assertThat(scheduler.tick(0.01f, calm = 0.75f, threshold = 0.8f)).isFalse() }
    var rang = false
    repeat(100 * 120) { if (scheduler.tick(0.01f, calm = 0.75f, threshold = 0.5f)) rang = true }
    assertThat(rang).isTrue()
  }

  @Test
  fun droneRoots_coverAUsableRange() {
    assertThat(DroneRoot.entries.map { it.hz }).isInOrder()
    assertThat(DroneRoot.fromStorage("nonsense")).isEqualTo(DroneRoot.A2)
  }
}
