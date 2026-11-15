package com.mordin.samathascope.practice

import android.Manifest
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.lifecycle.ViewModelProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.mordin.samathascope.AppTab
import com.mordin.samathascope.MainActivity
import com.mordin.samathascope.MainViewModel
import com.mordin.samathascope.PracticeSceneKind
import com.mordin.samathascope.SessionMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Runs a Practice session on the shipped debug raw loop (no headset) and shows each scene with the
 * live signal. Screenshots go to /data/local/tmp/practice_<scene>.png for a visual check
 * (`adb pull`); they survive the uninstall at the end of the test run.
 */
class PracticeTabUiTest {

  // A plain ActivityScenario, not the Compose test rule: that rule drives frames from a test clock
  // that only advances while the test waits for idle, and an animating scene is never idle.
  private lateinit var scenario: ActivityScenario<MainActivity>
  private lateinit var vm: MainViewModel

  @Before
  fun setUp() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.uiAutomation.grantRuntimePermission(
      instrumentation.targetContext.packageName,
      Manifest.permission.POST_NOTIFICATIONS,
    )
    scenario = ActivityScenario.launch(MainActivity::class.java)
    scenario.onActivity { activity ->
      vm = ViewModelProvider(activity)[MainViewModel::class.java]
      vm.setAudioEnabled(false)
    }
  }

  @After
  fun tearDown() {
    scenario.onActivity {
      vm.stopSession()
      vm.setDebugRawLoopEnabled(false)
    }
    scenario.close()
  }

  @Test
  fun practiceSession_drivesEveryScene() {
    poll(5_000) { vm.ui.value.debugRawLoopAvailable }
    scenario.onActivity { vm.setDebugRawLoopEnabled(true) }
    poll(10_000) { vm.ui.value.eegStreamReady }

    // Driven through the ViewModel on the main thread, the way the Practice tab's buttons call it.
    scenario.onActivity {
      vm.selectTab(AppTab.PRACTICE)
      vm.setSessionMode(SessionMode.EYES_OPEN)
      vm.startSession()
    }
    poll(5_000) { vm.ui.value.sessionRunning }
    assertEquals(SessionMode.EYES_OPEN, vm.ui.value.sessionMode)

    scenario.onActivity { vm.skipCalibration() }
    // Scored windows reach the scenes once the first one after calibration is classified.
    poll(15_000) { vm.neuroInput.value != null }

    for ((scene, seconds) in listOf(PracticeSceneKind.KASINA to 4L, PracticeSceneKind.TREE to 8L, PracticeSceneKind.TOWER to 25L)) {
      scenario.onActivity { vm.setPracticeScene(scene) }
      Thread.sleep(seconds * 1000)
      assertEquals(scene, vm.ui.value.practiceScene)
      screenshot("practice_${scene.storageValue}")
    }
    assertTrue(vm.ui.value.sessionRunning)
  }

  private fun poll(timeoutMs: Long, condition: () -> Boolean) {
    val deadline = SystemClock.elapsedRealtime() + timeoutMs
    while (!condition()) {
      check(SystemClock.elapsedRealtime() < deadline) { "condition not met within $timeoutMs ms" }
      Thread.sleep(50)
    }
  }

  private fun screenshot(name: String) {
    InstrumentationRegistry.getInstrumentation().uiAutomation
      .executeShellCommand("screencap -p /data/local/tmp/$name.png")
      .close()
    Thread.sleep(800) // screencap runs asynchronously.
  }
}
