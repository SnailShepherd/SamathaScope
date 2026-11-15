package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import kotlin.math.abs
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
  fun settling_thinsTheRainAndResolvesTheDrone() {
    assertThat(SoundscapeSynth.rainLevel(1f)).isLessThan(SoundscapeSynth.rainLevel(0f) / 5f)
    assertThat(SoundscapeSynth.dropletRate(1f)).isLessThan(SoundscapeSynth.dropletRate(0f) / 5f)
    assertThat(SoundscapeSynth.droneDetune(1f)).isEqualTo(0.0)
    assertThat(SoundscapeSynth.droneDetune(0f)).isGreaterThan(0.005)
  }

  @Test
  fun restlessSoundscape_hasMoreHighFrequencyEnergy() {
    // Rain and droplets are the high-frequency content; sample-to-sample differences measure it.
    fun roughness(feedback: Float): Double {
      val s = renderSeconds(SoundscapeSynth(rate, Random(7)), 12, feedback, levelDb = -6f)
      val tail = s.copyOfRange(s.size / 2, s.size) // After the 3 s easing has settled.
      var sum = 0.0
      for (i in 2 until tail.size step 2) sum += abs(tail[i] - tail[i - 2])
      return sum
    }
    assertThat(roughness(0f)).isGreaterThan(roughness(1f) * 2)
  }

  @Test
  fun level_scalesOutput() {
    val loud = renderSeconds(SoundscapeSynth(rate, Random(3)), 2, 0.5f, levelDb = -6f).maxOf { abs(it) }
    val quiet = renderSeconds(SoundscapeSynth(rate, Random(3)), 2, 0.5f, levelDb = -26f).maxOf { abs(it) }
    assertThat(quiet).isLessThan(loud / 5f)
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
    assertThat(peak(SoundscapeSettings(rainLevel = 0f, droneLevel = 0f, bellLevel = 0f))).isLessThan(1e-4f)
  }

  @Test
  fun layerLevels_scaleTheOutput() {
    val quiet = peak(SoundscapeSettings(rainLevel = 0.3f, droneLevel = 0.3f))
    val loud = peak(SoundscapeSettings(rainLevel = 1.5f, droneLevel = 1.5f))
    assertThat(loud).isGreaterThan(quiet * 2)
  }

  @Test
  fun maxLevelsAtFullVolume_neverClip() {
    val synth = SoundscapeSynth(rate, Random(5))
    val block = FloatArray(960)
    val tuning = SoundscapeSettings(rainLevel = 1.5f, droneLevel = 1.5f, bellLevel = 1.5f, bellThreshold = 0.4f, responseSec = 1f)
    repeat(rate * 30 / 480) {
      synth.render(block, 480, feedback = if (it < 1500) 0f else 1f, levelDb = 0f, tuning = tuning)
      assertThat(block.maxOf { abs(it) }).isAtMost(1f)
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
