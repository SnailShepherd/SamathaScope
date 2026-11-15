package com.mordin.samathascope

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object BellSoundPlayer {
  /** A fuller three-partial chime: calibration finished. */
  fun playCalibrationComplete() = play(
    durationSeconds = 0.9,
    decayPerSecond = 4.2,
    gain = 0.18f,
    partials = listOf(660.0 to 1.0, 990.0 to 0.45, 1320.0 to 0.20),
  )

  /** A short, soft single chime: the next artefact-calibration task starts now. */
  fun playCue() = play(
    durationSeconds = 0.45,
    decayPerSecond = 7.0,
    gain = 0.12f,
    partials = listOf(784.0 to 1.0, 1568.0 to 0.25),
  )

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
