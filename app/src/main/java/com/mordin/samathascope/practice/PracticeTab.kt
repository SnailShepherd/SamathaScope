package com.mordin.samathascope.practice

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mordin.samathascope.CompactActionButton
import com.mordin.samathascope.PracticeSceneKind
import com.mordin.samathascope.R
import com.mordin.samathascope.UiState
import kotlinx.coroutines.flow.StateFlow

/**
 * The Practice tab: a scene picker, the scene itself, and a compact session bar. Sessions started
 * here use the eyes-open baseline, because the scenes are watched with open eyes.
 */
@Composable
internal fun PracticeTab(
  ui: UiState,
  neuroInput: StateFlow<NeuroInput?>,
  generation: StateFlow<Int>,
  scenes: PracticeSceneCache,
  onSelectScene: (PracticeSceneKind) -> Unit,
  onStartSession: () -> Unit,
  onTogglePause: () -> Unit,
  onStopSession: () -> Unit,
  onSceneEvents: (PracticeSceneKind, List<SceneEvent>) -> Unit,
) {
  val generationValue by generation.collectAsStateWithLifecycle()
  val kind = ui.practiceScene
  val scene = remember(kind, generationValue) { scenes.get(kind, generationValue) }

  // The screen must not time out while the user watches a scene during a session.
  val view = LocalView.current
  DisposableEffect(ui.sessionRunning) {
    view.keepScreenOn = ui.sessionRunning
    onDispose { view.keepScreenOn = false }
  }

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      PracticeSceneKind.entries.forEach { option ->
        CompactActionButton(
          label = stringResource(sceneLabel(option)),
          enabled = true,
          filled = option == kind,
          onClick = { onSelectScene(option) },
          modifier = Modifier
            .weight(1f)
            .testTag("practice_scene_${option.storageValue}"),
        )
      }
    }

    Box(
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth()
        .clip(RoundedCornerShape(6.dp))
        .background(Color.Black),
    ) {
      SceneCanvas(
        scene = scene,
        input = neuroInput,
        running = !ui.sessionPaused,
        onEvents = { events -> if (ui.sessionRunning) onSceneEvents(kind, events) },
        modifier = Modifier
          .fillMaxSize()
          .testTag("practice_scene_canvas"),
      )
      Text(
        text = practiceStatus(ui),
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.85f),
        modifier = Modifier
          .align(Alignment.TopStart)
          .padding(10.dp)
          .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(4.dp))
          .padding(horizontal = 8.dp, vertical = 4.dp),
      )
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
      CompactActionButton(
        label = stringResource(R.string.start_session),
        enabled = ui.eegStreamReady && !ui.sessionRunning,
        filled = true,
        onClick = onStartSession,
        modifier = Modifier
          .weight(1f)
          .testTag("practice_start_session"),
      )
      CompactActionButton(
        label = stringResource(if (ui.sessionPaused) R.string.resume_session else R.string.pause_session),
        enabled = ui.sessionRunning,
        filled = false,
        onClick = onTogglePause,
        modifier = Modifier.weight(1f),
      )
      CompactActionButton(
        label = stringResource(R.string.stop_session),
        enabled = ui.sessionRunning,
        filled = false,
        onClick = onStopSession,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun practiceStatus(ui: UiState): String = when {
  !ui.sessionRunning && !ui.eegStreamReady -> stringResource(R.string.practice_status_no_stream)
  !ui.sessionRunning -> stringResource(R.string.practice_status_ready)
  ui.sessionPaused -> stringResource(R.string.practice_status_paused)
  ui.calibrating -> stringResource(R.string.practice_status_calibrating, ui.calibrationRemainingSec, ui.calibrationInstruction)
  ui.artefactCalibrationState.running -> ui.artefactCalibrationState.promptLabel
  else -> stringResource(R.string.practice_status_running, ui.sessionElapsedSec / 60, ui.sessionElapsedSec % 60)
}

private fun sceneLabel(kind: PracticeSceneKind): Int = when (kind) {
  PracticeSceneKind.KASINA -> R.string.practice_scene_kasina
  PracticeSceneKind.TREE -> R.string.practice_scene_tree
  PracticeSceneKind.TOWER -> R.string.practice_scene_tower
}
