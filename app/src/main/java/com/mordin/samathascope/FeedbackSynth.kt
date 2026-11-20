package com.mordin.samathascope

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import kotlin.math.exp
import kotlin.math.pow

/** A feedback sound generator. Calls come from the ViewModel's thread; audio runs on its own thread. */
internal interface FeedbackSynth {
  /** The current feedback-driven level in dB, for diagnostics. */
  val debugBaseDb: Float

  fun start()

  /** Fades out and releases the audio track without blocking. The synth cannot be restarted. */
  fun stop()

  fun beginFadeIn()

  fun setMuted(value: Boolean)

  fun update(feedbackValue: Float, settings: FeedbackAudioSettings)
}

internal fun dbToAmp(db: Float): Float = 10.0.pow(db / 20.0).toFloat()

/**
 * Streams stereo 16-bit PCM from [render] to an [AudioTrack] on a dedicated thread, and handles what
 * every feedback sound shares: mute (eased), fade-in on request, a short fade-out on [stop], and
 * handing the latest feedback value and settings to the audio thread.
 */
internal abstract class PcmStreamEngine(
  protected val sampleRate: Int = 48_000,
  private val frameSize: Int = 480,
) : FeedbackSynth {

  private var track: AudioTrack? = null
  private var thread: Thread? = null

  // Written by the caller's thread, read by the audio thread.
  @Volatile private var fadeInRequested = false
  @Volatile private var stopRequested = false
  @Volatile private var running = false
  @Volatile private var muted = true
  @Volatile protected var targetFeedback: Float = 0f
    private set
  @Volatile protected var settings: FeedbackAudioSettings = FeedbackAudioSettings.DEFAULT
    private set

  @Volatile final override var debugBaseDb: Float = -120f
    protected set

  // Audio thread only.
  private var fadeIn = 0f
  private var fading = false
  private var masterAudibility = 0f
  private var fadeOut = 1f
  private var lastUnderruns = 0
  private val stats = AudioThreadStats()

  /**
   * Fills [out] with [frames] interleaved stereo samples in -1..1, before mute and fades. [dt] is the
   * length of the block in seconds. Runs on the audio thread.
   */
  protected abstract fun render(out: FloatArray, frames: Int, dt: Float)

  final override fun start() {
    if (running) return
    running = true
    stopRequested = false

    val minBuffer = AudioTrack.getMinBufferSize(
      sampleRate,
      AudioFormat.CHANNEL_OUT_STEREO,
      AudioFormat.ENCODING_PCM_16BIT,
    // About 200 ms of headroom: the feedback changes once a second, so latency doesn't matter, but a
    // short buffer runs dry (audible as cracks) whenever the UI or GC briefly delays this thread.
    ).coerceAtLeast(sampleRate / 5 * 2 * 2)

    val ownTrack = AudioTrack.Builder()
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build()
      )
      .setAudioFormat(
        AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(sampleRate)
          .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
          .build()
      )
      .setTransferMode(AudioTrack.MODE_STREAM)
      .setBufferSizeInBytes(minBuffer)
      .build()
    track = ownTrack
    ownTrack.play()
    ownTrack.setVolume(1f)
    thread = Thread({
      try {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
        audioLoop(ownTrack)
      } finally {
        // The audio thread owns the track's shutdown, so stop() never blocks the caller.
        try { ownTrack.stop() } catch (_: Throwable) {}
        try { ownTrack.release() } catch (_: Throwable) {}
      }
    }, "FeedbackAudio").apply {
      isDaemon = true
      start()
    }
  }

  final override fun stop() {
    stopRequested = true
    thread = null
    track = null
  }

  final override fun beginFadeIn() {
    fadeInRequested = true
  }

  final override fun setMuted(value: Boolean) {
    muted = value
  }

  final override fun update(feedbackValue: Float, settings: FeedbackAudioSettings) {
    targetFeedback = feedbackValue.coerceIn(0f, 1f)
    this.settings = settings
  }

  // Its own method, not inline in the endless loop below: the JIT compiles methods by call count, so
  // per-sample work in a loop that never returns would stay interpreted.
  private fun toPcm(samples: FloatArray, pcm: ShortArray, master: Float) {
    for (i in samples.indices) {
      pcm[i] = ((samples[i] * master).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
    }
  }

  private fun audioLoop(track: AudioTrack) {
    val samples = FloatArray(frameSize * 2)
    val pcm = ShortArray(frameSize * 2)
    val dt = frameSize.toFloat() / sampleRate.toFloat()

    while (running) {
      if (fadeInRequested) {
        fadeInRequested = false
        fading = true
        fadeIn = 0f
      }
      if (stopRequested) {
        fadeOut -= dt / FADE_OUT_SECONDS
        if (fadeOut <= 0f) {
          running = false
          break
        }
      }
      if (fading) {
        fadeIn += dt / FADE_IN_SECONDS
        if (fadeIn >= 1f) {
          fadeIn = 1f
          fading = false
        }
      }
      val masterTarget = if (muted) 0f else 1f
      val masterTau = if (masterTarget < masterAudibility) 0.45f else 0.12f
      masterAudibility += (1f - exp(-dt / masterTau)) * (masterTarget - masterAudibility)
      val master = masterAudibility * (if (fading) fadeIn else 1f) * fadeOut

      val renderStart = System.nanoTime()
      render(samples, frameSize, dt)
      val renderNs = System.nanoTime() - renderStart
      toPcm(samples, pcm, master)
      track.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
      stats.block(renderNs, System.nanoTime(), dt)
      val underruns = track.underrunCount
      if (underruns > lastUnderruns) {
        Log.w(TAG, "Audio underrun: track ran dry ${underruns - lastUnderruns} time(s), $underruns in total. ${stats.summary()}")
        lastUnderruns = underruns
      }
      if (stats.due()) Log.i(TAG, stats.summaryAndReset())
    }
  }

  private companion object {
    const val FADE_OUT_SECONDS = 0.6f
    const val FADE_IN_SECONDS = 0.8f
    const val TAG = "FeedbackAudio"
  }
}

/**
 * Timing of the audio thread, logged every [PERIOD_SEC] and with each underrun: how long rendering a
 * block took, and the longest gap between two blocks. A gap longer than the track's buffer is an
 * underrun; long gaps with short renders mean the thread was kept off the CPU (or paused), not slow.
 */
internal class AudioThreadStats {
  private var blocks = 0
  private var renderSumNs = 0L
  private var renderMaxNs = 0L
  private var lastEndNs = 0L
  private var gapMaxNs = 0L
  private var audioSec = 0f

  fun block(renderNs: Long, endNs: Long, dt: Float) {
    blocks++
    renderSumNs += renderNs
    renderMaxNs = maxOf(renderMaxNs, renderNs)
    if (lastEndNs != 0L) gapMaxNs = maxOf(gapMaxNs, endNs - lastEndNs)
    lastEndNs = endNs
    audioSec += dt
  }

  fun due(): Boolean = audioSec >= PERIOD_SEC

  fun summary(): String {
    val avg = if (blocks == 0) 0.0 else renderSumNs / 1e6 / blocks
    val load = if (audioSec <= 0f) 0.0 else renderSumNs / 1e9 / audioSec * 100
    return "Render avg %.2f ms, max %.1f ms (%.1f%% of real time); longest gap between blocks %.0f ms".format(
      avg, renderMaxNs / 1e6, load, gapMaxNs / 1e6,
    )
  }

  fun summaryAndReset(): String {
    val text = "Audio thread, last ${PERIOD_SEC.toInt()} s: " + summary()
    blocks = 0
    renderSumNs = 0L
    renderMaxNs = 0L
    gapMaxNs = 0L
    audioSec = 0f
    return text
  }

  private companion object {
    const val PERIOD_SEC = 30f
  }
}
