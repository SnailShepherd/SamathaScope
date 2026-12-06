package com.mordin.samathascope

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What the session notification shows. The view model writes one each time the sit changes in a way
 * the notification shows (not every tick); [SessionKeepAliveService] redraws the notification from it.
 */
internal data class SessionNotice(
  val running: Boolean = false,
  val paused: Boolean = false,
  val calibrating: Boolean = false,
  /** The artefact capture runs, after the baseline. */
  val capturing: Boolean = false,
  val stopPending: Boolean = false,
  /** The practice clock (from the first scored window, pauses left out) at [atWallMs]; null before practice. */
  val practiceElapsedMs: Long? = null,
  /** While calibrating or capturing: when that phase ends if not paused (wall clock). */
  val phaseEndsAtWallMs: Long? = null,
  val atWallMs: Long = 0L,
  /** While a dropped headset link is waited for: when the sit ends if it hasn't come back (wall clock). */
  val linkHoldEndsAtWallMs: Long? = null,
)

/** A button pressed on the session notification. */
internal enum class SessionCommand { PAUSE, RESUME, STOP, UNDO_STOP }

/**
 * The line between the session notification and the view model, both in the one process: no
 * Application class or bound service needed. Commands sent while no sit runs are simply dropped.
 */
internal object SessionControl {
  private val _notice = MutableStateFlow(SessionNotice())
  val notice: StateFlow<SessionNotice> = _notice.asStateFlow()

  private val _commands = MutableSharedFlow<SessionCommand>(extraBufferCapacity = 8)
  val commands: SharedFlow<SessionCommand> = _commands.asSharedFlow()

  fun publish(notice: SessionNotice) {
    _notice.value = notice
  }

  fun send(command: SessionCommand) {
    _commands.tryEmit(command)
  }
}

/** Receives the notification's buttons; not exported, so only this app's own intents reach it. */
class SessionActionReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val command = SessionCommand.entries.firstOrNull { actionFor(it) == intent.action } ?: return
    SessionControl.send(command)
  }

  companion object {
    internal fun actionFor(command: SessionCommand): String = "com.mordin.samathascope.session.${command.name}"
  }
}
