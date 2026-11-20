package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import kotlin.math.log10
import kotlin.random.Random
import org.junit.Test

class SoundLevelsTest {

  @Test
  fun levelSlider_isInWholeDb_withOffAtTheFarLeft() {
    assertThat(sliderToLevel(0f)).isEqualTo(0f)
    assertThat(levelToSlider(0f)).isEqualTo(0f)
    // The default level (1 = 0 dB) maps back to itself.
    assertThat(sliderToLevel(levelToSlider(1f))).isWithin(1e-4f).of(1f)
    // Fine control at the quiet end: -30 dB is reachable, a tenth of the old 10% step.
    val quiet = sliderToLevel(levelToSlider(dbToAmp(-30f)))
    assertThat(20 * log10(quiet)).isWithin(0.5f).of(-30f)
    assertThat(sliderToLevel(1f)).isWithin(1e-3f).of(dbToAmp(SoundscapeSettings.LEVEL_MAX_DB))
  }

  @Test
  fun droneHarmonics_openOnlyWhenSettled() {
    assertThat(SoundscapeSynth.droneBloom(0.2f)).isEqualTo(0f)
    assertThat(SoundscapeSynth.droneBloom(0.95f)).isEqualTo(1f)
    // The settled drone carries more energy in its upper harmonics.
    fun upperShare(feedback: Float): Double {
      val synth = SoundscapeSynth(48_000, Random(1))
      val tuning = SoundscapeSettings(noiseLevel = 0f, dropsLevel = 0f, bellLevel = 0f)
      val block = FloatArray(960)
      var diff = 0.0
      var energy = 0.0
      repeat(48_000 * 20 / 480) { b ->
        synth.render(block, 480, feedback, levelDb = -6f, tuning = tuning)
        if (b > 48_000 * 15 / 480) for (i in 2 until block.size step 2) {
          diff += (block[i] - block[i - 2]).toDouble().let { it * it }
          energy += block[i].toDouble() * block[i]
        }
      }
      return diff / energy
    }
    assertThat(upperShare(1f)).isGreaterThan(upperShare(0.2f) * 1.3)
  }

  @Test
  fun renderingAt24kHz_soundsAsLoudAsAt48kHz() {
    // The app renders at 24 kHz to halve the work; every layer must keep its loudness.
    fun rmsDb(rate: Int, tuning: SoundscapeSettings, feedback: Float): Double {
      val synth = SoundscapeSynth(rate, Random(4))
      val frames = rate / 100
      val block = FloatArray(frames * 2)
      var sum = 0.0
      var n = 0
      repeat(100 * 30) { b ->
        synth.render(block, frames, feedback, levelDb = -6f, tuning = tuning)
        if (b >= 100 * 10) for (x in block) { sum += x.toDouble() * x; n++ }
      }
      return 10 * log10(sum / n)
    }
    val silent = SoundscapeSettings(noiseLevel = 0f, dropsLevel = 0f, droneLevel = 0f, bellLevel = 0f)
    val layers = mutableMapOf(
      "drops" to silent.copy(dropsLevel = 1f),
      "drone" to silent.copy(droneLevel = 1f),
    )
    for (color in SoundscapeSettings.BED_COLORS) for (texture in NoiseTexture.entries) {
      layers["bed $color $texture"] = silent.copy(noiseLevel = 1f, noiseColor = color, texture = texture)
    }
    for ((name, tuning) in layers) for (feedback in listOf(0.2f, 0.9f)) {
      val difference = rmsDb(24_000, tuning, feedback) - rmsDb(48_000, tuning, feedback)
      assertWithMessage("$name at $feedback").that(difference).isWithin(1.0).of(0.0)
    }
  }
}
