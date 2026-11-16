package com.mordin.samathascope

import android.content.Context

/** The user's audio-feedback settings: the overall volume and the soundscape. */
internal data class FeedbackAudioSettings(
  val gMaxDb: Int,
  val soundscape: SoundscapeSettings = SoundscapeSettings(),
) {
  companion object {
    val DEFAULT = FeedbackAudioSettings(gMaxDb = -3)
  }
}

internal fun UiState.feedbackAudioSettings() = FeedbackAudioSettings(gMaxDb = gMaxDb, soundscape = soundscape)

/**
 * The session's feedback sound (the soundscape) and the audio focus it holds, created and released
 * together. Not thread-safe; [MainViewModel] calls it with its lock held, so the engine can never be
 * created twice or outlive the session.
 */
internal class FeedbackAudio(context: Context, onFocusLost: () -> Unit) {
  private val focus = FeedbackAudioFocus(context, onFocusLost)
  private var engine: FeedbackSynth? = null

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
    engine?.update(feedbackValue, settings)
  }

  private fun createSynth(settings: FeedbackAudioSettings, feedbackValue: Float): FeedbackSynth =
    SoundscapeEngine().apply {
      update(feedbackValue, settings)
      start()
      setMuted(true)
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
  }
}
