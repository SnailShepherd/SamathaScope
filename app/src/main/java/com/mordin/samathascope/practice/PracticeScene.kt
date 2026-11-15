package com.mordin.samathascope.practice

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlin.coroutines.coroutineContext

/**
 * How quickly the fern's blossom builds while you stay above your typical level. [growSec] is the
 * time from bare to full blossom with the value held well above typical; it fades half as fast.
 */
enum class BlossomSpeed(val storageValue: String, val growSec: Float) {
  SLOW("slow", 180f),
  NORMAL("normal", 90f),
  FAST("fast", 40f);

  companion object {
    fun fromStorage(value: String?): BlossomSpeed = entries.firstOrNull { it.storageValue == value } ?: NORMAL
  }
}

/** User-adjustable scene settings (Settings → Practice scenes). */
data class PracticeTuning(val blossomSpeed: BlossomSpeed = BlossomSpeed.NORMAL)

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

  fun step(dt: Float, input: NeuroInput)

  /**
   * [alpha] is how far render time is past the last step (0..1), for interpolating poses. [active]
   * is false outside a session: the scene shows its still, resting form (the candle is unlit).
   */
  fun DrawScope.draw(alpha: Float, input: NeuroInput, active: Boolean)

  /** The user's scene settings; called whenever they change, on the main thread. */
  fun applyTuning(tuning: PracticeTuning) {}

  /** The app's light or dark theme; called before every draw, on the main thread. */
  fun applyTheme(dark: Boolean) {}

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

  val eventSink by rememberUpdatedState(onEvents)
  val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f

  LaunchedEffect(scene) {
    var lastFrameNs = 0L
    var lastDrawNs = 0L
    var lastSubmitted: NeuroInput? = null
    // A still scene needs one redraw whenever its state changes (start, pause, stop), none otherwise.
    var lastDrawnState: Pair<Boolean, Boolean>? = null
    val minDrawIntervalNs = (1_000_000_000L / scene.maxFps) * 9 / 10
    while (coroutineContext.isActive) {
      withFrameNanos { nowNs ->
        val nowMs = nowNs / 1_000_000L
        val latest = input.value ?: NeuroInput.IDLE
        if (latest != lastSubmitted) {
          interpolator.submit(latest, nowMs)
          lastSubmitted = latest
        }
        val frameDt = if (lastFrameNs == 0L) 0f else (nowNs - lastFrameNs) / 1e9f
        lastFrameNs = nowNs
        val sample = interpolator.current(nowMs)
        if (isRunning) {
          repeat(clock.advance(frameDt)) { scene.step(clock.stepSec, sample) }
          val mistTarget = if (scene.usesMist && sample.quality == SignalQuality.HELD) MIST_HELD else 0f
          frame.mist += (mistTarget - frame.mist) * (frameDt / MIST_EASE_SEC).coerceIn(0f, 1f)
        }
        frame.input = sample
        frame.active = isActive
        if (!isActive) frame.mist = 0f
        val state = isActive to isRunning
        val stateChanged = state != lastDrawnState
        if (stateChanged || (isRunning && nowNs - lastDrawNs >= minDrawIntervalNs)) {
          lastDrawNs = nowNs
          lastDrawnState = state
          frameTick = nowNs
        }
        val events = scene.drainEvents()
        if (events.isNotEmpty()) eventSink(events)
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
