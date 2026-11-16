package com.mordin.samathascope

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * The one calibration chime: a short, soft tone that marks every step of both calibrations (eyes
 * open to eyes closed, each artefact task) and their end. [level] scales it (1 = default, 0 = silent).
 */
object BellSoundPlayer {
  fun playCue(level: Float = 1f) {
    if (level <= 0f) return
    play(
      durationSeconds = 0.45,
      decayPerSecond = 7.0,
      gain = 0.12f * level.coerceAtMost(2f),
      partials = listOf(784.0 to 1.0, 1568.0 to 0.25),
    )
  }

  private fun play(durationSeconds: Double, decayPerSecond: Double, gain: Float, partials: List<Pair<Double, Double>>) {
    Thread {
      try {
        val sampleRate = 24_000
        val sampleCount = (sampleRate * durationSeconds).toInt()
        val pcm = ShortArray(sampleCount)

        for (i in 0 until sampleCount) {
          val time = i / sampleRate.toDouble()
          // A 5 ms attack so the chime starts without a click.
          val envelope = (exp(-decayPerSecond * time) * minOf(1.0, time / 0.005)).toFloat()
          val tone = partials.sumOf { (hz, amp) -> amp * sin(2.0 * PI * hz * time) }.toFloat()
          pcm[i] = (tone * envelope * gain * 32767f).toInt().toShort()
        }

        val track = AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRate)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setBufferSizeInBytes(pcm.size * 2)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()

        track.write(pcm, 0, pcm.size)
        track.play()
        Thread.sleep((durationSeconds * 1000).toLong() + 150L)
        track.stop()
        track.release()
      } catch (_: Throwable) {
      }
    }.start()
  }
}
