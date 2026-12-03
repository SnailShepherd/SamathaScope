package com.mordin.samathascope

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * The one calibration chime: a short, soft tone that marks every step of both calibrations (the
 * switch between eyes open and closed, each artefact task) and their end, plus the softer movement
 * cues inside artefact tasks ([playTask]). [level] scales them (1 = default, 0 = silent).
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

  /** A movement cue inside an artefact task, in seconds from the task's start. */
  sealed interface Mark {
    /** One look, or one blink. */
    data class Tick(val at: Double) : Mark

    /** A squeeze, clench or frown held for as long as the tone lasts. */
    data class Hold(val from: Double, val until: Double) : Mark
  }

  /**
   * An artefact task's sounds in one buffer, so they keep exact time: the chime that announces the
   * task, then [marks] in a lower, muffled voice (an octave below the chime, at about the same
   * loudness): a short tick per movement, a held tone for a held tension.
   */
  fun playTask(level: Float, marks: List<Mark>) {
    stopTask()
    if (level <= 0f) return
    val token = synchronized(taskLock) { taskToken }
    val end = marks.maxOfOrNull { if (it is Mark.Hold) it.until + 0.4 else (it as Mark.Tick).at + 0.5 } ?: 0.45
    Thread {
      try {
        val pcm = renderTask(SAMPLE_RATE, maxOf(0.45, end), level.coerceAtMost(2f), marks)
        // Register the track so stopTask can cut it; a stop that came while rendering cancels it.
        playPcm(pcm, pcm.size.toDouble() / SAMPLE_RATE) { track ->
          synchronized(taskLock) {
            if (token != taskToken) {
              false
            } else {
              taskTrack = track
              true
            }
          }
        }
      } catch (_: Throwable) {
      } finally {
        synchronized(taskLock) { if (token == taskToken) taskTrack = null }
      }
    }.start()
  }

  private val taskLock = Any()
  private var taskTrack: AudioTrack? = null
  /** Bumped by every stop, so a task rendered before it never starts. */
  private var taskToken = 0

  /**
   * Cuts the current artefact task's sounds short (the task was stopped, skipped or paused). Safe
   * from any thread; does nothing when none is playing.
   */
  fun stopTask() {
    val track = synchronized(taskLock) {
      taskToken++
      taskTrack.also { taskTrack = null }
    }
    try { track?.stop() } catch (_: Throwable) {}
  }

  /** Renders the chime plus [marks]; pure, so it is tested on the JVM. */
  internal fun renderTask(sampleRate: Int, seconds: Double, level: Float, marks: List<Mark>): ShortArray {
    val n = (sampleRate * seconds).toInt()
    val out = FloatArray(n)
    // The chime at the start.
    for (i in 0 until minOf(n, (sampleRate * 0.45).toInt())) {
      val t = i / sampleRate.toDouble()
      val env = exp(-7.0 * t) * minOf(1.0, t / 0.005)
      out[i] += (0.12f * level * env * (sin(2 * PI * 784.0 * t) + 0.25 * sin(2 * PI * 1568.0 * t))).toFloat()
    }
    // The marks: 392 Hz with a touch of its octave, through a gentle low-pass, so they sound softer
    // and rounder than the chime; slightly more gain makes up for the lower pitch.
    val voice = FloatArray(n)
    for (mark in marks) {
      when (mark) {
        is Mark.Tick -> {
          val start = (mark.at * sampleRate).toInt()
          for (i in 0 until (0.4 * sampleRate).toInt()) {
            val k = start + i
            if (k !in 0 until n) continue
            val t = i / sampleRate.toDouble()
            val env = exp(-9.0 * t) * minOf(1.0, t / 0.008)
            voice[k] += (env * markTone(t)).toFloat()
          }
        }
        is Mark.Hold -> {
          val start = (mark.from * sampleRate).toInt()
          val length = ((mark.until - mark.from) * sampleRate).toInt()
          val release = (0.25 * sampleRate).toInt()
          for (i in 0 until length + release) {
            val k = start + i
            if (k !in 0 until n) continue
            val t = i / sampleRate.toDouble()
            val attack = minOf(1.0, t / 0.06)
            val sustain = 0.75 * exp(-0.12 * t) // Settles a little so a long tone never feels harsh.
            val fade = if (i < length) 1.0 else 1.0 - (i - length).toDouble() / release
            voice[k] += (attack * sustain * fade * markTone(t)).toFloat()
          }
        }
      }
    }
    var lp = 0f
    val a = (1 - exp(-2 * PI * 900.0 / sampleRate)).toFloat()
    for (i in 0 until n) {
      lp += a * (voice[i] - lp)
      out[i] += lp * 0.16f * level
    }
    return ShortArray(n) { (out[it].coerceIn(-1f, 1f) * 32767f).toInt().toShort() }
  }

  private fun markTone(t: Double): Double = sin(2 * PI * 392.0 * t) + 0.2 * sin(2 * PI * 784.0 * t)

  private const val SAMPLE_RATE = 24_000

  private fun play(durationSeconds: Double, decayPerSecond: Double, gain: Float, partials: List<Pair<Double, Double>>) {
    Thread {
      try {
        val sampleRate = SAMPLE_RATE
        val sampleCount = (sampleRate * durationSeconds).toInt()
        val pcm = ShortArray(sampleCount)

        for (i in 0 until sampleCount) {
          val time = i / sampleRate.toDouble()
          // A 5 ms attack so the chime starts without a click.
          val envelope = (exp(-decayPerSecond * time) * minOf(1.0, time / 0.005)).toFloat()
          val tone = partials.sumOf { (hz, amp) -> amp * sin(2.0 * PI * hz * time) }.toFloat()
          pcm[i] = (tone * envelope * gain * 32767f).toInt().toShort()
        }
        playPcm(pcm, durationSeconds)
      } catch (_: Throwable) {
      }
    }.start()
  }

  /**
   * Plays [pcm] once and waits for it to finish; call off the main thread. [register] sees the track
   * before it plays and may cancel it by returning false.
   */
  private fun playPcm(pcm: ShortArray, durationSeconds: Double, register: (AudioTrack) -> Boolean = { true }) {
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
          .setSampleRate(SAMPLE_RATE)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build()
      )
      .setBufferSizeInBytes(pcm.size * 2)
      .setTransferMode(AudioTrack.MODE_STATIC)
      .build()
    try {
      track.write(pcm, 0, pcm.size)
      if (!register(track)) return
      track.play()
      Thread.sleep((durationSeconds * 1000).toLong() + 150L)
      // A stopTask may have stopped it already.
      try { track.stop() } catch (_: IllegalStateException) {}
    } finally {
      track.release()
    }
  }
}
