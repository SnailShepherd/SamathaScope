package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ReadyStepTest {

  private val headset = BondedDevice(mac = "00:11:22:33:44:55", display = "MindWave Mobile")
  private val firstLaunch = UiState(btPermissionGranted = false)

  @Test
  fun firstLaunch_asksForBluetoothFirst() {
    assertThat(readyStep(firstLaunch)).isEqualTo(ReadyStep.ALLOW_BLUETOOTH)
    assertThat(ReadyStep.ALLOW_BLUETOOTH.action).isEqualTo(ReadyAction.GRANT_PERMISSIONS)
  }

  @Test
  fun nothingPaired_sendsToBluetoothSettings() {
    val ui = UiState(btPermissionGranted = true, bondedDevices = emptyList())
    assertThat(readyStep(ui)).isEqualTo(ReadyStep.PAIR)
    assertThat(ReadyStep.PAIR.action).isEqualTo(ReadyAction.BLUETOOTH_SETTINGS)
  }

  @Test
  fun pairedButNoneChosen_saysChoose() {
    val ui = UiState(btPermissionGranted = true, bondedDevices = listOf(headset), selectedDeviceMac = null)
    assertThat(readyStep(ui)).isEqualTo(ReadyStep.CHOOSE)
    assertThat(ReadyStep.CHOOSE.action).isNull()
  }

  @Test
  fun chosenButNotConnected_offersConnect() {
    val ui = UiState(btPermissionGranted = true, bondedDevices = listOf(headset), selectedDeviceMac = headset.mac)
    assertThat(readyStep(ui)).isEqualTo(ReadyStep.CONNECT)
    assertThat(ReadyStep.CONNECT.action).isEqualTo(ReadyAction.CONNECT)
  }

  @Test
  fun connecting_thenWaiting_thenReady() {
    val paired = UiState(btPermissionGranted = true, bondedDevices = listOf(headset), selectedDeviceMac = headset.mac)
    assertThat(readyStep(paired.copy(headsetConnecting = true))).isEqualTo(ReadyStep.CONNECTING)
    assertThat(readyStep(paired.copy(connected = true, eegStreamReady = false))).isEqualTo(ReadyStep.WAITING_FOR_STREAM)
    assertThat(readyStep(paired.copy(connected = true, eegStreamStatus = EegStreamStatus.WRONG_RATE))).isEqualTo(ReadyStep.WRONG_RATE)
    assertThat(readyStep(paired.copy(connected = true, eegStreamReady = true))).isEqualTo(ReadyStep.READY)
  }

  @Test
  fun debugLoop_needsNoHeadsetOrPermission() {
    assertThat(readyStep(firstLaunch.copy(debugRawLoopEnabled = true))).isEqualTo(ReadyStep.DEBUG_LOOP_WAITING)
    assertThat(readyStep(firstLaunch.copy(debugRawLoopEnabled = true, eegStreamReady = true))).isEqualTo(ReadyStep.DEBUG_LOOP_READY)
  }
}
