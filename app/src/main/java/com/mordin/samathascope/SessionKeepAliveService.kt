package com.mordin.samathascope

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Keeps the process and CPU alive while a session runs, so turning the screen off during an
 * eyes-closed session doesn't freeze the Bluetooth reader, the session loop or the audio feedback.
 *
 * It holds no session state: [MainViewModel] still does all the work. The service only marks the
 * process as foreground (with the required notification) and holds a partial wake lock.
 */
class SessionKeepAliveService : Service() {

  private var wakeLock: PowerManager.WakeLock? = null
  /** Redraws the notification whenever the sit changes; lives as long as the service. */
  private var noticeScope: CoroutineScope? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onCreate() {
    super.onCreate()
    noticeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate).also { scope ->
      scope.launch {
        SessionControl.notice.collect { notice ->
          // Only while this service holds the notification: a notify after the stop would leave a
          // stale one behind that nothing removes.
          val holding = synchronized(stateLock) { state == State.RUNNING }
          if (holding && notice.running) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(NOTIFICATION_ID, buildNotification(notice))
          }
        }
      }
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    // startForeground first, always: it is the promise made by startForegroundService, and breaking
    // it (stopping before calling it) crashes the app.
    val inForeground = enterForeground()
    val keepRunning = synchronized(stateLock) {
      val stopWasRequested = pendingStop
      pendingStop = false
      state = if (inForeground && !stopWasRequested) State.RUNNING else State.IDLE
      state == State.RUNNING
    }
    if (!keepRunning) {
      // The session already ended while the service was starting (or it couldn't go foreground).
      if (inForeground) stopForeground(STOP_FOREGROUND_REMOVE)
      stopSelf()
      return START_NOT_STICKY
    }
    if (wakeLock == null) {
      val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
      wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, WAKE_LOCK_TAG).apply {
        setReferenceCounted(false)
        acquire(MAX_SESSION_MS)
      }
    }
    // Not sticky: if the process dies the session is gone, so there is nothing to restart.
    return START_NOT_STICKY
  }

  override fun onDestroy() {
    // If the system ended the service, let the next session start it again. A start already in
    // flight (STARTING) belongs to a new instance and is left alone.
    synchronized(stateLock) {
      if (state == State.RUNNING) state = State.IDLE
    }
    noticeScope?.cancel()
    noticeScope = null
    wakeLock?.let { if (it.isHeld) it.release() }
    wakeLock = null
    super.onDestroy()
  }

  /**
   * Calls startForeground, trying each allowed service type in turn. Once started with
   * startForegroundService, a service that stops without ever calling startForeground crashes the
   * app, so a refused type must not end the attempt: the next type is tried instead.
   */
  private fun enterForeground(): Boolean {
    val notification = buildNotification(SessionControl.notice.value)
    return foregroundServiceTypes().any { type ->
      tryStartForeground { startForeground(NOTIFICATION_ID, notification, type) }
    }
  }

  private inline fun tryStartForeground(start: () -> Unit): Boolean {
    return try {
      start()
      true
    } catch (e: Exception) {
      Log.w(TAG, "Could not keep the session in the foreground", e)
      false
    }
  }

  /**
   * The headset link is the main reason to stay alive; the audio feedback is the fallback, e.g. for
   * a debug-replay session without the Bluetooth permission that connectedDevice requires.
   */
  private fun foregroundServiceTypes(): List<Int> {
    val hasBluetoothConnect =
      checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    return buildList {
      if (hasBluetoothConnect) add(ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
      add(ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
    }
  }

  /**
   * The sit, as the shade and the lock screen show it: a running clock and the same Pause, Stop and
   * Undo as the app, so a sit with the screen off can be paused or ended without unlocking.
   */
  private fun buildNotification(notice: SessionNotice): Notification {
    val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    manager.createNotificationChannel(
      NotificationChannel(
        CHANNEL_ID,
        getString(R.string.session_notification_channel),
        NotificationManager.IMPORTANCE_LOW,
      )
    )
    val openApp = packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
      PendingIntent.getActivity(this, 0, launch, PendingIntent.FLAG_IMMUTABLE)
    }
    val builder = Notification.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_session_notification)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setCategory(Notification.CATEGORY_STOPWATCH)
      // Holds nothing private: a clock and the controls, readable without unlocking.
      .setVisibility(Notification.VISIBILITY_PUBLIC)
      .setContentIntent(openApp)
    val holdEnds = notice.linkHoldEndsAtWallMs
    when {
      notice.stopPending -> builder
        .setContentTitle(getString(R.string.stop_pending))
        .setShowWhen(false)
        .addAction(action(SessionCommand.UNDO_STOP, R.string.undo))
      holdEnds != null -> builder
        .setContentTitle(getString(R.string.session_notification_link_lost))
        .setContentText(getString(R.string.session_notification_link_lost_text))
        // Counts down to the end of the wait.
        .setShowWhen(true)
        .setUsesChronometer(true)
        .setChronometerCountDown(true)
        .setWhen(holdEnds)
        .addAction(action(SessionCommand.STOP, R.string.stop_session))
      notice.paused -> builder
        .setContentTitle(
          notice.practiceElapsedMs?.let { getString(R.string.session_notification_paused, clock((it / 1000L).toInt())) }
            ?: getString(R.string.sit_paused)
        )
        .setShowWhen(false)
        .addAction(action(SessionCommand.RESUME, R.string.resume_session))
        .addAction(action(SessionCommand.STOP, R.string.stop_session))
      else -> {
        builder
          .setContentTitle(getString(runningTitle(notice)))
          .addAction(action(SessionCommand.PAUSE, R.string.pause_session))
          .addAction(action(SessionCommand.STOP, R.string.stop_session))
        // The app's own clock, running on in the shade without an update every second: a countdown
        // through calibration and the capture, then practice time from 0:00.
        val phaseEnds = notice.phaseEndsAtWallMs
        val practiceMs = notice.practiceElapsedMs
        when {
          phaseEnds != null -> builder.setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true).setWhen(phaseEnds)
          practiceMs != null -> builder.setShowWhen(true).setUsesChronometer(true).setWhen(notice.atWallMs - practiceMs)
          // Between the end of the lead-in and the first scored window: no clock yet.
          else -> builder.setShowWhen(false)
        }
      }
    }
    return builder.build()
  }

  private fun runningTitle(notice: SessionNotice): Int = when {
    notice.calibrating -> R.string.session_notification_calibrating
    notice.capturing -> R.string.artifact_calibration_title
    else -> R.string.sit_sitting
  }

  private fun action(command: SessionCommand, label: Int): Notification.Action {
    val intent = Intent(this, SessionActionReceiver::class.java).setAction(SessionActionReceiver.actionFor(command))
    val pending = PendingIntent.getBroadcast(
      this,
      command.ordinal + 1,
      intent,
      PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
    return Notification.Action.Builder(null as Icon?, getString(label), pending).build()
  }

  companion object {
    private const val TAG = "SessionKeepAlive"
    private const val CHANNEL_ID = "session"
    private const val NOTIFICATION_ID = 1
    private const val WAKE_LOCK_TAG = "SamathaScope:session"
    // Safety net so a lost stop() can't drain the battery indefinitely.
    private const val MAX_SESSION_MS = 4L * 60L * 60L * 1000L

    // Start/stop requests come from the main and Bluetooth threads; onStartCommand runs on main.
    private enum class State { IDLE, STARTING, RUNNING }
    private val stateLock = Any()
    private var state = State.IDLE
    /** A stop that arrived while the service was still starting; honoured once it has gone foreground. */
    private var pendingStop = false

    fun start(context: Context) = synchronized(stateLock) {
      when (state) {
        State.RUNNING -> return@synchronized
        State.STARTING -> {
          // Started, stopped and started again before the service ran: just keep it.
          pendingStop = false
          return@synchronized
        }
        State.IDLE -> Unit
      }
      try {
        context.startForegroundService(Intent(context, SessionKeepAliveService::class.java))
        state = State.STARTING
        pendingStop = false
      } catch (e: Exception) {
        // E.g. started from the background on Android 12+. The session still runs while visible.
        Log.w(TAG, "Could not start the session keep-alive service", e)
      }
    }

    /**
     * Never stops the service before it has called startForeground: a stop during start-up is
     * deferred to [onStartCommand].
     */
    fun stop(context: Context) = synchronized(stateLock) {
      when (state) {
        State.IDLE -> Unit
        State.STARTING -> pendingStop = true
        State.RUNNING -> {
          state = State.IDLE
          context.stopService(Intent(context, SessionKeepAliveService::class.java))
        }
      }
    }
  }
}
