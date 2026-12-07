package com.mordin.samathascope.practice

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import com.mordin.samathascope.LocalReduceMotion
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext

/** Something a scene reports for the session recording, e.g. a stone dropped or lost. */
data class SceneEvent(val name: String, val value: Float = 0f)

/**
 * A practice scene. Scenes are plain Kotlin objects driven by [SceneCanvas]: [step] advances the
 * simulation by one fixed step, [draw] renders the current state. Both run on the main thread, so a
 * scene needs no locking. A scene never sees Android framework state beyond the [DrawScope].
 */
interface PracticeScene {
  /** Simulation step length. Physics scenes use smaller steps than ambient ones. */
  val stepSec: Float get() = 1f / 60f

  /** Render rate cap. Ambient scenes draw at 30 fps to save battery over a long session. */
  val maxFps: Int get() = 60

  /** Colour of the veil drawn while the signal is held; pick one that reads as mist on this scene. */
  val mistColor: Color get() = Color(0xFFE8ECEB)

  /** False when the scene shows a held signal its own way (the flame smokes instead). */
  val usesMist: Boolean get() = true

  /**
   * True while the scene still moves on its own outside a running session (the candle being
   * snuffed after Stop): the host keeps stepping and drawing it until this is false.
   */
  val animating: Boolean get() = false

  fun step(dt: Float, input: NeuroInput)

  /**
   * [alpha] is how far render time is past the last step (0..1), for interpolating poses. [active]
   * is false outside a session: the scene shows its still, resting form (the candle is unlit).
   */
  fun DrawScope.draw(alpha: Float, input: NeuroInput, active: Boolean)

  /** The app's light or dark theme; called before every draw, on the main thread. */
  fun applyTheme(dark: Boolean) {}

  /**
   * How far the session's baseline calibration has come, 0..1: 1 once it is done or skipped, and
   * outside a session. Called on the main thread whenever it changes.
   */
  fun onCalibration(progress: Float) {}

  /**
   * The host has just put the scene on screen; [active] says whether a session runs. A session that
   * ended while the scene was off screen ended long ago, so its scene should not play the ending now.
   */
  fun onShown(active: Boolean) {}

  /** Events since the last call; the host records them. */
  fun drainEvents(): List<SceneEvent> = emptyList()
}

/**
 * Hosts a [PracticeScene]: steps it on the frame clock with a fixed timestep, feeds it the
 * interpolated [NeuroInput], and redraws at most [PracticeScene.maxFps] times a second. Redraws
 * invalidate only the draw phase, never recomposition.
 *
 * Scenes only move during a session: [active] says a session runs, [running] that it is also not
 * paused. Outside a session the scene is drawn once, still, and the frame loop costs nothing.
 * While the signal is held, a soft veil drifts over the scene, so contamination reads as weather.
 */
@Composable
fun SceneCanvas(
  scene: PracticeScene,
  input: StateFlow<NeuroInput?>,
  active: Boolean,
  running: Boolean,
  onEvents: (List<SceneEvent>) -> Unit,
  modifier: Modifier = Modifier,
) {
  val interpolator = remember(scene) { NeuroInterpolator() }
  val clock = remember(scene) { FixedStepClock(scene.stepSec) }
  var frameTick by remember(scene) { mutableLongStateOf(0L) }
  // Plain holders, not Compose state: they change every frame, and only [frameTick] may trigger a
  // redraw, so the fps cap holds.
  val frame = remember(scene) { FrameState() }
  val isRunning by rememberUpdatedState(running)
  val isActive by rememberUpdatedState(active)

  // Runs once the scene is on screen, before it is first drawn.
  DisposableEffect(scene) {
    scene.onShown(active)
    onDispose {}
  }

  val eventSink by rememberUpdatedState(onEvents)
  val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val reduceMotion by rememberUpdatedState(LocalReduceMotion.current)

  LaunchedEffect(scene) {
    var lastFrameNs = 0L
    var lastDrawNs = 0L
    var lastSubmitted: NeuroInput? = null
    // A still scene needs one redraw whenever its state changes (start, pause, stop), none otherwise.
    var lastDrawnState: Pair<Boolean, Boolean>? = null
    val drawIntervalNs = 1_000_000_000L / scene.maxFps
    val minDrawIntervalNs = drawIntervalNs * 9 / 10
    // The display's frame period, from the shortest gap seen between two frames.
    var vsyncNs = 16_666_667L
    while (coroutineContext.isActive) {
      // Nothing moves outside a session (once the still picture for the current state is drawn):
      // sleep until a session starts, pauses or stops, instead of waking at every display frame.
      if (!isRunning && !scene.animating && lastDrawnState == (isActive to isRunning)) {
        snapshotFlow { isActive to isRunning }.first { it != lastDrawnState }
        lastFrameNs = 0L
      }
      withFrameNanos { nowNs ->
        val nowMs = nowNs / 1_000_000L
        val latest = input.value ?: NeuroInput.IDLE
        if (latest != lastSubmitted) {
          interpolator.submit(latest, nowMs)
          lastSubmitted = latest
        }
        val frameDt = if (lastFrameNs == 0L) 0f else (nowNs - lastFrameNs) / 1e9f
        if (lastFrameNs != 0L && nowNs - lastFrameNs in 4_000_000L until vsyncNs) vsyncNs = nowNs - lastFrameNs
        lastFrameNs = nowNs
        // With the system's animations removed the scene holds still: a change of state redraws it
        // at once, but nothing drifts, flickers or settles over time (8 December 2026).
        val dt = if (reduceMotion) 0f else frameDt
        val sample = interpolator.current(nowMs)
        val settling = !isRunning && scene.animating
        if (isRunning || settling) {
          repeat(clock.advance(dt)) { scene.step(clock.stepSec, sample) }
        }
        if (isRunning) {
          val mistTarget = if (scene.usesMist && sample.quality == SignalQuality.HELD) MIST_HELD else 0f
          frame.mist += (mistTarget - frame.mist) * (dt / MIST_EASE_SEC).coerceIn(0f, 1f)
        }
        frame.input = sample
        frame.active = isActive
        if (!isActive) frame.mist = 0f
        val state = isActive to isRunning
        val stateChanged = state != lastDrawnState
        if (stateChanged || ((isRunning || settling) && nowNs - lastDrawNs >= minDrawIntervalNs)) {
          lastDrawNs = nowNs
          lastDrawnState = state
          frameTick = nowNs
        }
        val events = scene.drainEvents()
        if (events.isNotEmpty()) eventSink(events)
      }
      // A scene capped below the display's rate draws on every second or third display frame. Each
      // wake-up is a whole Compose frame, so it sleeps through the ones in between, until half a
      // display frame before the next one it draws on: it then wakes on that frame, every time.
      if ((isRunning || scene.animating) && drawIntervalNs >= vsyncNs * 3 / 2) {
        val wakeNs = lastDrawNs + drawIntervalNs - vsyncNs / 2
        val sleepMs = (wakeNs - System.nanoTime()) / 1_000_000L
        if (sleepMs > 1) delay(sleepMs)
      }
    }
  }

  Canvas(modifier = modifier) {
    // Reading the tick here ties redraws to the frame loop without recomposing.
    @Suppress("UNUSED_EXPRESSION") frameTick
    scene.applyTheme(darkTheme)
    with(scene) { draw(clock.alpha, frame.input, frame.active) }
    if (frame.mist > 0.01f) drawRect(color = scene.mistColor.copy(alpha = frame.mist))
  }
}

private class FrameState {
  var input: NeuroInput = NeuroInput.IDLE
  var mist: Float = 0f
  var active: Boolean = false
}

private const val MIST_HELD = 0.45f
private const val MIST_EASE_SEC = 1.5f
