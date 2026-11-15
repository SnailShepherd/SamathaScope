package com.mordin.samathascope

import android.content.Context

/** The user's audio-feedback settings that shape the noise. */
internal data class FeedbackAudioSettings(
  val invertReward: Boolean,
  val noiseColor: NoiseColor,
  val gamma: Float,
  val gMinDb: Int,
  val gMaxDb: Int,
  val sound: FeedbackSound = FeedbackSound.NOISE,
  val soundscape: SoundscapeSettings = SoundscapeSettings(),
) {
  companion object {
    val DEFAULT = FeedbackAudioSettings(
      invertReward = false,
      noiseColor = NoiseColor.WHITE,
      gamma = 1.6f,
      gMinDb = -30,
      gMaxDb = -3,
    )
  }
}

internal fun UiState.feedbackAudioSettings() = FeedbackAudioSettings(
  invertReward = invertReward,
  noiseColor = noiseColor,
  gamma = gamma,
  gMinDb = gMinDb,
  gMaxDb = gMaxDb,
  sound = feedbackSound,
  soundscape = soundscape,
)

/**
 * The session's feedback sound: the [FeedbackSynth] for the chosen [FeedbackSound] and the audio
 * focus it holds, created and released together. Switching the sound mid-session cross-fades to a
 * new synth. Not thread-safe; [MainViewModel] calls it with its lock held, so the engine can
 * never be created twice or outlive the session.
 */
internal class FeedbackAudio(context: Context, onFocusLost: () -> Unit) {
  private val focus = FeedbackAudioFocus(context, onFocusLost)
  private var engine: FeedbackSynth? = null
  private var engineSound: FeedbackSound? = null

  val isActive: Boolean get() = engine != null

  /** The engine's current base level, for diagnostics; null when no engine runs. */
  val baseDb: Float? get() = engine?.debugBaseDb

  /** Starts the engine muted if it isn't running; optionally restarts its fade-in. */
  fun ensureStarted(settings: FeedbackAudioSettings, fadeIn: Boolean) {
    if (engine == null) {
      focus.request()
      engine = createSynth(settings, feedbackValue = 0f)
    }
    if (fadeIn) engine?.beginFadeIn()
  }

  fun update(feedbackValue: Float, settings: FeedbackAudioSettings) {
    val running = engine ?: return
    if (engineSound != settings.sound) {
      // The old synth fades itself out; the new one starts muted, takes the old one's mute state
      // on the next setMuted call, and fades in.
      running.stop()
      engine = createSynth(settings, feedbackValue).apply {
        setMuted(false)
        beginFadeIn()
      }
      return
    }
    running.update(feedbackValue, settings)
  }

  private fun createSynth(settings: FeedbackAudioSettings, feedbackValue: Float): FeedbackSynth {
    engineSound = settings.sound
    val synth: FeedbackSynth = when (settings.sound) {
      FeedbackSound.NOISE -> NoiseAudioEngine()
      FeedbackSound.SOUNDSCAPE -> SoundscapeEngine()
    }
    return synth.apply {
      update(feedbackValue, settings)
      start()
      setMuted(true)
    }
  }

  fun setMuted(muted: Boolean) {
    engine?.setMuted(muted)
  }

  /** Takes audio focus back after another app had it, e.g. when a paused session resumes. */
  fun reacquireFocus() {
    if (engine != null) focus.request()
  }

  /** Fades the noise out, releases the engine and gives up audio focus. */
  fun shutdown() {
    val running = engine ?: return
    focus.abandon()
    running.setMuted(true)
    running.stop()
    engine = null
    engineSound = null
  }
}
