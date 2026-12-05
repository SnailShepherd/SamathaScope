package com.mordin.samathascope

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes

// The way to "Ready to practise": one next step at a time, each with the button that takes it.

/** What the next step's button does. */
internal enum class ReadyAction(@param:StringRes val label: Int) {
  GRANT_PERMISSIONS(R.string.grant_permissions),
  BLUETOOTH_SETTINGS(R.string.ready_action_bluetooth_settings),
  CONNECT(R.string.connect),
}

/** The one thing between the user and a sit, with the line that says it and its action, if any. */
internal enum class ReadyStep(@param:StringRes val line: Int, val action: ReadyAction? = null) {
  DEBUG_LOOP_WAITING(R.string.session_start_blocked_debug_replay_waiting),
  DEBUG_LOOP_READY(R.string.session_start_ready_debug_replay),
  ALLOW_BLUETOOTH(R.string.ready_step_allow_bluetooth, ReadyAction.GRANT_PERMISSIONS),
  CONNECTING(R.string.session_start_blocked_connecting),
  PAIR(R.string.ready_step_pair, ReadyAction.BLUETOOTH_SETTINGS),
  CHOOSE(R.string.ready_step_choose),
  CONNECT(R.string.ready_step_connect, ReadyAction.CONNECT),
  WRONG_RATE(R.string.session_start_blocked_wrong_rate),
  WAITING_FOR_STREAM(R.string.session_start_blocked_waiting_for_stream),
  READY(R.string.session_start_ready),
}

/** The next step outside a sit, in the order the steps arise on a first launch. */
internal fun readyStep(ui: UiState): ReadyStep = when {
  ui.debugRawLoopEnabled -> if (ui.eegStreamReady) ReadyStep.DEBUG_LOOP_READY else ReadyStep.DEBUG_LOOP_WAITING
  !ui.btPermissionGranted -> ReadyStep.ALLOW_BLUETOOTH
  ui.headsetConnecting -> ReadyStep.CONNECTING
  ui.connected -> when {
    ui.eegStreamStatus == EegStreamStatus.WRONG_RATE -> ReadyStep.WRONG_RATE
    !ui.eegStreamReady -> ReadyStep.WAITING_FOR_STREAM
    else -> ReadyStep.READY
  }
  ui.bondedDevices.isEmpty() -> ReadyStep.PAIR
  ui.selectedDeviceMac == null -> ReadyStep.CHOOSE
  else -> ReadyStep.CONNECT
}

/** Opens Android's Bluetooth settings, where the headset is paired (and Bluetooth turned on). */
internal fun openBluetoothSettings(context: Context) {
  try {
    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
  } catch (_: ActivityNotFoundException) {
    context.startActivity(Intent(Settings.ACTION_SETTINGS))
  }
}
