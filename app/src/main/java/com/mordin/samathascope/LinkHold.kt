package com.mordin.samathascope

/** How long a sit waits, paused, for a dropped headset link to come back before it ends. */
internal const val LINK_HOLD_MS = 60_000L

/**
 * A sit's wait for a dropped headset link. A Bluetooth blip (the headset bumped, its battery
 * reseated, the phone carried a few metres) shouldn't end a long sit, so the sit is held, paused,
 * while the app reconnects; only a link gone for [holdMs] ends it.
 *
 * Pure, so its rules are tested without Bluetooth: the view model does the pausing, the retrying
 * and the ending this decides on.
 */
internal class LinkHold(private val holdMs: Long = LINK_HOLD_MS) {

  /** What a returning link does to the sit. */
  enum class Return { RESUME, STAY_PAUSED }

  private var droppedAtMs: Long? = null
  /** Whether the drop made the pause; a sit the user had paused stays paused when the link returns. */
  private var madeThePause = false

  val holding: Boolean get() = droppedAtMs != null

  /** When the sit ends if the link isn't back, or null when nothing is held. */
  val endsAtMs: Long? get() = droppedAtMs?.plus(holdMs)

  /**
   * The link dropped. Returns whether the sit should pause now: not if it already was. A drop while
   * already holding (a reconnect that failed or fell over again) keeps the first drop's clock.
   */
  fun drop(nowMs: Long, alreadyPaused: Boolean): Boolean {
    if (droppedAtMs != null) return false
    droppedAtMs = nowMs
    madeThePause = !alreadyPaused
    return madeThePause
  }

  /** Whether the wait has run out, so the sit ends. */
  fun expired(nowMs: Long): Boolean = droppedAtMs?.let { nowMs - it >= holdMs } ?: false

  /** The link is back and streaming: the sit resumes only if the drop is what paused it. */
  fun linkBack(): Return {
    val back = if (madeThePause) Return.RESUME else Return.STAY_PAUSED
    clear()
    return back
  }

  fun clear() {
    droppedAtMs = null
    madeThePause = false
  }
}
