package com.mordin.samathascope

import android.Manifest
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.FileInputStream
import kotlin.random.Random

/**
 * Not a pass/fail test: measures the app on a real device and logs the numbers under the tag
 * "PerfProbe" (`adb logcat -s PerfProbe`). Runs a session on the shipped debug raw loop (no headset),
 * with the feedback sound off so the phone stays quiet, and for each screen records the frames
 * (dumpsys gfxinfo) and the process's CPU time. Then times the soundscape synth on its own.
 *
 * The user's own settings (sound, recording, scene, tab) are put back afterwards.
 *
 * Skipped unless asked for with `-e perf true`, so it never slows the normal test run. Measure the
 * benchmark build (release settings, installed beside the normal app as ".benchmark"):
 *
 *   gradlew :app:installBenchmark :app:installBenchmarkAndroidTest -Psamathascope.testBuildType=benchmark
 *   adb shell am instrument -w -e perf true -e class com.mordin.samathascope.PerformanceProbeTest#probe  *     com.mordin.samathascope.benchmark.test/androidx.test.runner.AndroidJUnitRunner
 *   adb logcat -d -s PerfProbe
 *
 * Add `-e only practice_fern,practice_tower` to measure some screens only. [hold] keeps one screen
 * running for a profiler: `-e screen fern -e seconds 45`, then `simpleperf record --app <package>`.
 */
class PerformanceProbeTest {
  private lateinit var scenario: ActivityScenario<MainActivity>
  private lateinit var vm: MainViewModel
  private var saved: UiState? = null

  @Before
  fun setUp() {
    assumeTrue("performance probe: pass -e perf true", InstrumentationRegistry.getArguments().getString("perf") == "true")
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    instrumentation.uiAutomation.grantRuntimePermission(
      instrumentation.targetContext.packageName,
      Manifest.permission.POST_NOTIFICATIONS,
    )
    scenario = ActivityScenario.launch(MainActivity::class.java)
    scenario.onActivity { activity ->
      vm = ViewModelProvider(activity)[MainViewModel::class.java]
      saved = vm.ui.value
      vm.setAudioEnabled(false)
      // No recording: the probe's session must not replace the user's last recorded one.
      vm.setRecordingEnabled(false)
    }
  }

  @After
  fun tearDown() {
    if (!::scenario.isInitialized) return
    scenario.onActivity {
      vm.stopSession()
      vm.dismissSessionSummary()
      vm.setDebugRawLoopEnabled(false)
      saved?.let { s ->
        vm.setAudioEnabled(s.audioEnabled)
        vm.setRecordingEnabled(s.recordingEnabled)
        vm.setPracticeScene(s.practiceScene)
        vm.selectTab(s.selectedTab)
      }
    }
    scenario.close()
  }

  @Test
  fun probe() {
    log("device ${android.os.Build.MODEL}, sdk ${android.os.Build.VERSION.SDK_INT}")
    poll(5_000) { vm.ui.value.debugRawLoopAvailable }
    scenario.onActivity {
      vm.selectTab(AppTab.DASHBOARD)
      vm.setDebugRawLoopEnabled(true)
    }
    poll(10_000) { vm.ui.value.eegStreamReady }
    measure("dashboard_streaming_no_session")

    scenario.onActivity { vm.startSession(SessionMode.EYES_OPEN) }
    poll(5_000) { vm.ui.value.sessionRunning }
    scenario.onActivity { vm.skipCalibration() }
    poll(15_000) { vm.neuroInput.value != null }
    measure("dashboard_session")

    scenario.onActivity { vm.selectTab(AppTab.PRACTICE) }
    for (scene in listOf(PracticeSceneKind.KASINA, PracticeSceneKind.FERN, PracticeSceneKind.TOWER)) {
      scenario.onActivity { vm.setPracticeScene(scene) }
      measure("practice_${scene.storageValue}")
    }
    scenario.onActivity { vm.selectTab(AppTab.SETTINGS) }
    measure("settings_session")

    if (InstrumentationRegistry.getArguments().getString("only") == null) synthCost()
  }

  /**
   * Holds a session on one screen for a profiler outside the test (simpleperf). Arguments:
   * `screen` (dashboard, or a scene's storage value) and `seconds`.
   */
  @Test
  fun hold() {
    val args = InstrumentationRegistry.getArguments()
    val screen = args.getString("screen") ?: return
    val seconds = args.getString("seconds")?.toLongOrNull() ?: 30L
    poll(5_000) { vm.ui.value.debugRawLoopAvailable }
    scenario.onActivity { vm.setDebugRawLoopEnabled(true) }
    poll(10_000) { vm.ui.value.eegStreamReady }
    scenario.onActivity { vm.startSession(SessionMode.EYES_OPEN) }
    poll(5_000) { vm.ui.value.sessionRunning }
    scenario.onActivity { vm.skipCalibration() }
    poll(15_000) { vm.neuroInput.value != null }
    scenario.onActivity {
      val scene = PracticeSceneKind.fromStorage(screen)
      if (screen == "dashboard" || !scene.isScene) {
        vm.selectTab(AppTab.DASHBOARD)
      } else {
        vm.setPracticeScene(scene)
        vm.selectTab(AppTab.PRACTICE)
      }
    }
    log("holding $screen for $seconds s")
    Thread.sleep(seconds * 1000)
  }

  /** Lets the screen settle, then records [SECONDS] of frames and CPU on it. */
  private fun measure(name: String) {
    // `-e only practice_fern,dashboard_session` measures just those screens.
    val only = InstrumentationRegistry.getArguments().getString("only")?.split(',')
    if (only != null && name !in only) return
    Thread.sleep(WARMUP_MS)
    val pkg = InstrumentationRegistry.getInstrumentation().targetContext.packageName
    shell("dumpsys gfxinfo $pkg reset")
    val cpu0 = Process.getElapsedCpuTime()
    val wall0 = SystemClock.elapsedRealtime()
    Thread.sleep(SECONDS * 1000L)
    val cpuMs = Process.getElapsedCpuTime() - cpu0
    val wallMs = SystemClock.elapsedRealtime() - wall0
    val stats = shell("dumpsys gfxinfo $pkg")
    val wanted = listOf(
      "Total frames rendered", "Janky frames:", "50th percentile", "90th percentile", "95th percentile",
      "99th percentile", "Number Missed Vsync", "Number High input latency", "Number Slow UI thread",
      "Number Slow bitmap uploads", "Number Slow issue draw commands", "Number Frame deadline missed",
      "50th gpu percentile", "90th gpu percentile", "99th gpu percentile",
    )
    val lines = stats.lineSequence().map { it.trim() }.filter { line -> wanted.any { line.startsWith(it) } }.distinct()
    log("[$name] cpu ${"%.1f".format(cpuMs * 100.0 / wallMs)}% of one core over ${wallMs / 1000}s; " + lines.joinToString("; "))
  }

  /** Render cost of the soundscape alone, per second of audio, for each bed texture and drop kind. */
  private fun synthCost() {
    val rate = SoundscapeEngine.SAMPLE_RATE
    val frames = rate / 100
    val out = FloatArray(frames * 2)
    for (texture in NoiseTexture.entries) {
      for (drops in DropKind.entries) {
        val synth = SoundscapeSynth(rate, Random(1))
        val tuning = SoundscapeSettings(texture = texture, dropKind = drops)
        // Warm up the JIT, then time 20 s of audio at a restless value (most drops).
        repeat(300) { synth.render(out, frames, feedback = 0.2f, levelDb = -3f, tuning = tuning) }
        val t0 = System.nanoTime()
        val blocks = 2_000
        repeat(blocks) { synth.render(out, frames, feedback = 0.2f, levelDb = -3f, tuning = tuning) }
        val ms = (System.nanoTime() - t0) / 1e6
        val audioSec = blocks * frames / rate.toDouble()
        log("[synth ${texture.storageValue}/${drops.storageValue}] ${"%.2f".format(ms / audioSec)} ms per audio second (${"%.2f".format(ms / audioSec / 10)}% of real time)")
      }
    }
  }

  private fun shell(command: String): String {
    val pfd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
    return FileInputStream(pfd.fileDescriptor).use { it.readBytes().toString(Charsets.UTF_8) }.also { pfd.close() }
  }

  private fun poll(timeoutMs: Long, condition: () -> Boolean) {
    val deadline = SystemClock.elapsedRealtime() + timeoutMs
    while (!condition()) {
      check(SystemClock.elapsedRealtime() < deadline) { "condition not met within $timeoutMs ms" }
      Thread.sleep(50)
    }
  }

  private fun log(text: String) = Log.i(TAG, text)

  private companion object {
    const val TAG = "PerfProbe"
    const val WARMUP_MS = 4_000L
    const val SECONDS = 20
  }
}
