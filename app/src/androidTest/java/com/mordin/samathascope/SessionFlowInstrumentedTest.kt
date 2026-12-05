package com.mordin.samathascope

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Sits run on the saved debug loop: the notification's buttons, and what the closing card counts.
 * Skipped on a device with no saved loop (a fresh install has none).
 */
class SessionFlowInstrumentedTest {

  @Test
  fun notificationButtons_pauseResumeStopAndUndo() {
    val vm = runningLoopSit()
    try {
      SessionControl.send(SessionCommand.PAUSE)
      waitFor { vm.ui.value.sessionPaused && SessionControl.notice.value.paused }
      assertTrue(vm.ui.value.sessionPaused)
      assertTrue(SessionControl.notice.value.paused)

      // A Pause from a notification a moment behind the app changes nothing: it is a state, not a toggle.
      SessionControl.send(SessionCommand.PAUSE)
      Thread.sleep(300)
      assertTrue(vm.ui.value.sessionPaused)

      SessionControl.send(SessionCommand.RESUME)
      waitFor { !vm.ui.value.sessionPaused }
      assertFalse(vm.ui.value.sessionPaused)

      SessionControl.send(SessionCommand.STOP)
      waitFor { vm.ui.value.stopUndoUntilMs != null && SessionControl.notice.value.stopPending }
      assertTrue(SessionControl.notice.value.stopPending)

      SessionControl.send(SessionCommand.UNDO_STOP)
      waitFor { vm.ui.value.stopUndoUntilMs == null }
      assertNull(vm.ui.value.stopUndoUntilMs)
      assertTrue(vm.ui.value.sessionRunning)
      assertFalse(vm.ui.value.sessionPaused)
    } finally {
      vm.stopSession()
    }
    waitFor { !SessionControl.notice.value.running }
    assertEquals(SessionNotice(), SessionControl.notice.value)
  }

  @Test
  fun closingCard_countsPracticeTime_notCalibration() {
    val vm = runningLoopSit()
    // Some calibration first, which is not practice.
    Thread.sleep(4_000)
    vm.skipCalibration()
    waitFor(timeoutMs = 10_000) { vm.ui.value.hasScore }
    assumeTrue("no scored window from the loop", vm.ui.value.hasScore)
    val practiceFrom = vm.ui.value.sessionElapsedSec

    Thread.sleep(35_000)
    val total = vm.ui.value.sessionElapsedSec
    vm.stopSession()

    val summary = vm.ui.value.sessionSummary
    assertNotNull(summary)
    assertTrue("practice ${summary!!.durationSec} s of $total s", summary.durationSec < total)
    assertTrue(summary.durationSec >= total - practiceFrom - 1)
    assertTrue(summary.durationSec <= total - practiceFrom + 1)
  }

  /** A sit on the saved loop, past its start; artefact capture off so scoring follows calibration. */
  private fun runningLoopSit(): MainViewModel {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val vm = MainViewModel(app)
    // The loop loads off the main thread.
    waitFor(timeoutMs = 5_000) { vm.ui.value.debugRawLoopAvailable }
    assumeTrue("needs a saved debug loop on the device", vm.ui.value.debugRawLoopAvailable)
    vm.setDeveloperOptionsEnabled(true)
    vm.setArtefactCaptureOn(false)
    vm.setDebugRawLoopEnabled(true)
    // Start unlocks after a full 2 s rate window.
    waitFor(timeoutMs = 8_000) { vm.ui.value.eegStreamReady }
    assertTrue(vm.ui.value.eegStreamReady)
    vm.startSession()
    waitFor { vm.ui.value.sessionRunning }
    assertTrue(vm.ui.value.sessionRunning)
    return vm
  }

  private fun waitFor(timeoutMs: Long = 2_000, condition: () -> Boolean) {
    val until = System.currentTimeMillis() + timeoutMs
    while (!condition() && System.currentTimeMillis() < until) Thread.sleep(50)
  }
}
