package com.mordin.samathascope

import android.app.Application
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Drives a whole session on the shipped debug raw loop: stream confirmation, start, calibration skip,
 * pause/resume and stop. No headset needed.
 */
class SessionLifecycleInstrumentedTest {

  private lateinit var vm: MainViewModel

  @Before
  fun setUp() {
    vm = MainViewModel(ApplicationProvider.getApplicationContext<Application>())
    vm.setAudioEnabled(false) // Keeps the test silent and independent of audio focus.
  }

  @After
  fun tearDown() {
    vm.stopSession()
    vm.setDebugRawLoopEnabled(false)
  }

  @Test
  fun debugReplaySession_startsCalibratesPausesAndStops() {
    // The stored loop is loaded off the main thread at startup; the shipped asset guarantees one.
    waitUntil(timeoutMs = 3_000) { vm.ui.value.debugRawLoopAvailable }

    vm.setDebugRawLoopEnabled(true)
    // The stream needs one full 2 s rate window at ~512 samples/s before a session may start.
    waitUntil(timeoutMs = 8_000) { vm.ui.value.eegStreamReady }
    assertTrue(vm.ui.value.eegStreamStatus == EegStreamStatus.DEBUG_REPLAY)

    vm.startSession()
    assertTrue(vm.ui.value.sessionRunning)
    assertTrue(vm.ui.value.calibrating)

    // Skipping right away leaves too few windows in the matching half: provisional baseline.
    vm.skipCalibration()
    assertFalse(vm.ui.value.calibrating)
    assertTrue(vm.ui.value.baselineProvisional)

    vm.togglePause()
    assertTrue(vm.ui.value.sessionPaused)
    vm.togglePause()
    assertFalse(vm.ui.value.sessionPaused)

    vm.stopSession()
    assertFalse(vm.ui.value.sessionRunning)
    assertFalse(vm.ui.value.recordingActive)
  }

  @Test
  fun stop_pausesAtOnceAndCanBeUndone() {
    startReplaySession()
    vm.skipCalibration()

    vm.requestStop()
    assertTrue(vm.ui.value.sessionRunning)
    assertTrue(vm.ui.value.sessionPaused)
    assertNotNull(vm.ui.value.stopUndoUntilMs)

    vm.undoStop()
    assertTrue(vm.ui.value.sessionRunning)
    assertFalse(vm.ui.value.sessionPaused)
    assertNull(vm.ui.value.stopUndoUntilMs)
  }

  @Test
  fun stop_endsTheSitWhenNotUndone() {
    startReplaySession()
    vm.requestStop()
    waitUntil(timeoutMs = STOP_UNDO_MS + 2_000) { !vm.ui.value.sessionRunning }
    assertNull(vm.ui.value.stopUndoUntilMs)
  }

  @Test
  fun eyesChoice_closedStartsClosedAndAChangeDuringTheSitIsNotKept() {
    val before = vm.ui.value.eyesChoice
    try {
      vm.setEyesChoice(EyesChoice.CLOSED)
      startReplaySession()
      assertEquals(SessionMode.EYES_CLOSED, vm.ui.value.sessionMode)

      vm.skipCalibration()
      vm.setEyesChoice(EyesChoice.OPEN)
      assertEquals(SessionMode.EYES_OPEN, vm.ui.value.sessionMode)

      vm.stopSession()
      assertEquals(EyesChoice.CLOSED, vm.ui.value.eyesChoice)
    } finally {
      vm.stopSession()
      vm.setEyesChoice(before)
    }
  }

  @Test
  fun artefactCapture_switchedOn_followsTheBaselineAndCanBeCancelled() {
    val before = vm.ui.value.artefactCaptureOn
    try {
      vm.setArtefactCaptureOn(true)
      startReplaySession()
      vm.skipCalibration()
      assertTrue(vm.ui.value.artefactCalibrationState.running)

      vm.cancelArtefactCapture()
      assertFalse(vm.ui.value.artefactCalibrationState.running)
      assertFalse(vm.ui.value.artefactCalibrationState.completed)
    } finally {
      vm.stopSession()
      vm.setArtefactCaptureOn(before)
    }
  }

  @Test
  fun artefactCapture_switchedOff_isNotOffered() {
    val before = vm.ui.value.artefactCaptureOn
    try {
      vm.setArtefactCaptureOn(false)
      startReplaySession()
      vm.skipCalibration()
      assertFalse(vm.ui.value.artefactCalibrationState.running)
    } finally {
      vm.stopSession()
      vm.setArtefactCaptureOn(before)
    }
  }

  private fun startReplaySession() {
    waitUntil(timeoutMs = 3_000) { vm.ui.value.debugRawLoopAvailable }
    vm.setDebugRawLoopEnabled(true)
    waitUntil(timeoutMs = 8_000) { vm.ui.value.eegStreamReady }
    vm.startSession()
    assertTrue(vm.ui.value.sessionRunning)
  }

  private fun waitUntil(timeoutMs: Long, condition: () -> Boolean) {
    val deadline = SystemClock.elapsedRealtime() + timeoutMs
    while (!condition()) {
      check(SystemClock.elapsedRealtime() < deadline) { "condition not met within $timeoutMs ms" }
      Thread.sleep(50)
    }
  }
}
