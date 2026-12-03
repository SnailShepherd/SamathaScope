package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class ArtefactCueTest {
  private val rate = 24_000

  private fun rms(pcm: ShortArray, from: Double, to: Double): Double {
    val a = (from * rate).toInt()
    val b = (to * rate).toInt().coerceAtMost(pcm.size)
    var sum = 0.0
    for (i in a until b) sum += pcm[i].toDouble() * pcm[i]
    return sqrt(sum / (b - a))
  }

  @Test
  fun lookAndBlinkTasks_tickOncePerMovement() {
    val pcm = BellSoundPlayer.renderTask(rate, 5.0, 1f, artefactMarks(ArtefactPrompt.LOOK_UP_DOWN))
    // Sound right after each tick at 1, 2, 3 and 4 s; near silence just before each.
    for (t in listOf(1.0, 2.0, 3.0, 4.0)) {
      assertThat(rms(pcm, t, t + 0.1)).isGreaterThan(8 * rms(pcm, t - 0.15, t - 0.02))
    }
    // About as loud as the chime (within a factor of two), and never clipping.
    val chime = rms(pcm, 0.0, 0.1)
    val tick = rms(pcm, 1.0, 1.1)
    assertThat(tick / chime).isWithin(1.0).of(1.0)
    assertThat(pcm.maxOf { abs(it.toInt()) }).isLessThan(32_000)
  }

  @Test
  fun heldTensions_soundThroughoutTheHold_thenStop() {
    val pcm = BellSoundPlayer.renderTask(rate, 5.2, 1f, artefactMarks(ArtefactPrompt.EYE_SQUEEZE))
    val early = rms(pcm, 1.2, 1.5)
    val late = rms(pcm, 4.0, 4.4)
    assertThat(late).isGreaterThan(0.5 * early) // Still sounding near the end of the hold.
    assertThat(rms(pcm, 4.9, 5.2)).isLessThan(0.05 * early) // And gone after it.
    assertThat(artefactMarks(ArtefactPrompt.RELAX)).isEmpty()
  }
}
