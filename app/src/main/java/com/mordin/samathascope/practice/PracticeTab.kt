package com.mordin.samathascope.practice

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Surface
import com.mordin.samathascope.SessionClosing
import com.mordin.samathascope.StopUndoRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import com.mordin.samathascope.COLUMN_MAX_WIDTH
import com.mordin.samathascope.ChoiceRow
import com.mordin.samathascope.LocalLayoutClass
import com.mordin.samathascope.WidthClass
import com.mordin.samathascope.cappedWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.runtime.rememberCoroutineScope
import com.mordin.samathascope.LocalSnackbarHost
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mordin.samathascope.ARTEFACT_PROMPT_SECONDS
import com.mordin.samathascope.CALIBRATION_SECONDS
import com.mordin.samathascope.ChoiceButton
import com.mordin.samathascope.CompactActionButton
import com.mordin.samathascope.Panel
import com.mordin.samathascope.PracticeSceneKind
import com.mordin.samathascope.R
import com.mordin.samathascope.UiState
import kotlinx.coroutines.flow.StateFlow

/**
 * The Practice tab: a page picker (the guide, then the scenes), the selected page, and a compact
 * session bar with the calibration controls. Sessions started here use the eyes-open baseline,
 * because the scenes are watched with open eyes.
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
  onUndoStop: () -> Unit,
  onDismissSummary: () -> Unit,
  onSkipCalibration: () -> Unit,
  onStartArtefactCalibration: () -> Unit,
  onSkipArtefactCalibration: () -> Unit,
  onSceneEvents: (PracticeSceneKind, List<SceneEvent>) -> Unit,
) {
  val generationValue by generation.collectAsStateWithLifecycle()
  // Bumped by Reset: the current scene starts afresh while the session runs on.
  var resetCount by remember { mutableIntStateOf(0) }
  val snackbar = LocalSnackbarHost.current
  val scope = rememberCoroutineScope()
  val resetDone = stringResource(R.string.practice_scene_reset_done)
  val undoText = stringResource(R.string.undo)
  val kind = ui.practiceScene
  // The end of the last sit, shown in place of the controls until Done.
  val summary = ui.sessionSummary?.takeIf { !ui.sessionRunning }
  val stopUndoUntil = ui.stopUndoUntilMs

  val resetScene: () -> Unit = {
    val previous = scenes.reset(kind)
    val resetGeneration = generationValue
    resetCount++
    if (ui.sessionRunning) onSceneEvents(kind, listOf(SceneEvent("scene_reset")))
    // A tall tower can be lost to a stray tap, so the reset can be taken back.
    if (previous != null) {
      scope.launch {
        if (snackbar?.showSnackbar(resetDone, undoText, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
          // The generation is read now, at Undo: a session started meanwhile wins.
          if (generation.value == resetGeneration) {
            scenes.restore(kind, previous, resetGeneration)
            resetCount++
          }
        }
      }
    }
  }

  // The screen must not time out while the user watches a scene during a session.
  val view = LocalView.current
  DisposableEffect(ui.sessionRunning) {
    view.keepScreenOn = ui.sessionRunning
    onDispose { view.keepScreenOn = false }
  }

  val layout = LocalLayoutClass.current

  // The page picker: four choices, two by two when the space is narrow or the text large.
  val picker: @Composable () -> Unit = {
    ChoiceRow(PracticeSceneKind.entries) { option, itemModifier ->
      ChoiceButton(
        label = stringResource(sceneLabel(option)),
        selected = option == kind,
        onClick = { onSelectScene(option) },
        modifier = itemModifier.testTag("practice_scene_${option.storageValue}"),
      )
    }
  }

  // The scene (or the guide), filling whatever room [modifier] gives it.
  val page: @Composable (Modifier) -> Unit = { modifier ->
    if (kind.isScene) {
      val scene = remember(kind, generationValue, resetCount) { scenes.get(kind, generationValue) }
      // The fern unfurls while the baseline is calibrated.
      val calibration = if (ui.sessionRunning && ui.calibrating) {
        (CALIBRATION_SECONDS - ui.calibrationRemainingSec).coerceIn(0, CALIBRATION_SECONDS) / CALIBRATION_SECONDS.toFloat()
      } else {
        1f
      }
      SideEffect { scene.onCalibration(calibration) }
      Box(
        modifier = modifier
          .clip(RoundedCornerShape(16.dp))
          .background(Color.Black),
      ) {
        SceneCanvas(
          scene = scene,
          input = neuroInput,
          active = ui.sessionRunning,
          running = ui.sessionRunning && !ui.sessionPaused,
          onEvents = { events -> if (ui.sessionRunning) onSceneEvents(kind, events) },
          modifier = Modifier
            .fillMaxSize()
            .testTag("practice_scene_canvas"),
        )
        // The status on the left; Reset, which acts on the scene rather than the sit, on the right.
        // Neither while the closing lines show: the end of a sit stays quiet.
        if (summary == null) Row(
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier
            .align(Alignment.TopStart)
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
          Text(
            text = practiceStatus(ui),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.92f),
            modifier = Modifier
              .weight(1f, fill = false)
              .background(Color.Black.copy(alpha = 0.45f), PillShape)
              .padding(horizontal = 12.dp, vertical = 6.dp),
          )
          Surface(
            onClick = resetScene,
            shape = PillShape,
            color = Color.Black.copy(alpha = 0.45f),
            contentColor = Color.White.copy(alpha = 0.92f),
            modifier = Modifier
              .padding(start = 8.dp)
              .testTag("practice_reset_scene"),
          ) {
            Text(
              stringResource(R.string.practice_reset_scene),
              style = MaterialTheme.typography.labelLarge,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
          }
        }
      }
    } else {
      PracticeGuide(modifier = modifier)
    }
  }

  // Start alone before a sit; during one, Pause leads and Stop is the quieter, outlined choice. A
  // pending stop shows its Undo instead.
  val sessionButtons: @Composable () -> Unit = {
    when {
      !ui.sessionRunning -> CompactActionButton(
        label = stringResource(R.string.start_session),
        enabled = ui.eegStreamReady,
        filled = true,
        onClick = onStartSession,
        modifier = Modifier
          .fillMaxWidth()
          .height(48.dp)
          .testTag("practice_start_session"),
      )
      stopUndoUntil != null -> StopUndoRow(untilMs = stopUndoUntil, onUndo = onUndoStop)
      else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        CompactActionButton(
          label = stringResource(if (ui.sessionPaused) R.string.resume_session else R.string.pause_session),
          enabled = true,
          filled = true,
          onClick = onTogglePause,
          modifier = Modifier
            .weight(2f)
            .height(48.dp)
            .testTag("practice_pause_session"),
        )
        CompactActionButton(
          label = stringResource(R.string.stop_session),
          enabled = true,
          filled = false,
          onClick = onStopSession,
          modifier = Modifier
            .weight(1f)
            .height(48.dp)
            .testTag("practice_stop_session"),
        )
      }
    }
  }

  val calibrationControls: @Composable () -> Unit = {
    // Nothing to calibrate while the sit is ending.
    if (stopUndoUntil == null) {
      CalibrationControls(
        ui = ui,
        onSkipCalibration = onSkipCalibration,
        onStartArtefactCalibration = onStartArtefactCalibration,
        onSkipArtefactCalibration = onSkipArtefactCalibration,
      )
    }
  }

  // The controls in the flow (beside the scene, or under the guide), or the closing lines in their place.
  val controlsInFlow: @Composable () -> Unit = {
    if (summary != null) {
      SessionClosing(summary, onDone = onDismissSummary, doneTag = "practice_summary_done")
    } else {
      calibrationControls()
      sessionButtons()
    }
  }

  if (layout.sideBySide) {
    // A phone on its side, or a tablet: the scene takes the full height, with the picker and the
    // session controls in a column beside it, so neither squeezes the other.
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(16.dp),
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      page(Modifier.weight(1f).fillMaxHeight())
      Column(
        modifier = Modifier
          .width(if (layout.width == WidthClass.EXPANDED) SIDE_PANEL_WIDE else SIDE_PANEL_NARROW)
          .fillMaxHeight()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        picker()
        controlsInFlow()
      }
    }
  } else {
    // A phone held upright (or a tablet held upright): the scene fills the width and the whole
    // height; the calibration box and the session bar sit over its bottom edge, in a translucent
    // band from side to side, so they never take space from the scene. On the guide page they stay
    // in the flow.
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Box(modifier = Modifier.cappedWidth(COLUMN_MAX_WIDTH)) { picker() }
      if (kind.isScene) {
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            // The band follows the scene's rounded corners.
            .clip(RoundedCornerShape(16.dp)),
        ) {
          page(Modifier.fillMaxSize())
          if (summary != null) {
            // Once the scene has begun to settle (the candle snuffed), the end of the sit fades in
            // where the controls were.
            val shown = remember(summary) { MutableTransitionState(false).apply { targetState = true } }
            // Qualified: inside the Column, the ColumnScope variant would be picked and fail.
            androidx.compose.animation.AnimatedVisibility(
              visibleState = shown,
              enter = fadeIn(tween(durationMillis = 800, delayMillis = 1_500, easing = LinearOutSlowInEasing)),
              modifier = Modifier.align(Alignment.BottomCenter),
            ) {
              SceneBand(scrimAlpha = 0.55f) {
                SessionClosing(summary, onDone = onDismissSummary, doneTag = "practice_summary_done", onScene = true)
              }
            }
          } else {
            SceneBand(scrimAlpha = 0.35f, modifier = Modifier.align(Alignment.BottomCenter)) {
              calibrationControls()
              sessionButtons()
            }
          }
        }
      } else {
        page(Modifier.weight(1f).fillMaxWidth())
        Column(
          modifier = Modifier.cappedWidth(COLUMN_MAX_WIDTH),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          controlsInFlow()
        }
      }
    }
  }
}

/**
 * A translucent band across the bottom of a scene, edge to edge; on a wide screen its content keeps
 * to the column width, centred.
 */
@Composable
private fun SceneBand(scrimAlpha: Float, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .background(Color.Black.copy(alpha = scrimAlpha))
      .padding(12.dp),
  ) {
    Column(
      modifier = Modifier.cappedWidth(COLUMN_MAX_WIDTH),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      content = content,
    )
  }
}

private val PillShape = RoundedCornerShape(999.dp)

/** Skip for the clean baseline, then the optional artefact capture, as on the Dashboard. */
@Composable
private fun CalibrationControls(
  ui: UiState,
  onSkipCalibration: () -> Unit,
  onStartArtefactCalibration: () -> Unit,
  onSkipArtefactCalibration: () -> Unit,
) {
  val artefact = ui.artefactCalibrationState
  when {
    !ui.sessionRunning -> Unit
    ui.calibrating -> Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        stringResource(R.string.practice_calibrating_hint),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.weight(1f),
      )
      TextButton(onClick = onSkipCalibration, modifier = Modifier.testTag("practice_skip_calibration")) {
        Text(stringResource(R.string.skip_calibration))
      }
    }
    artefact.running -> Column {
      Text(
        stringResource(R.string.practice_artefact_running, artefact.promptLabel, artefact.remainingSec),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
      )
      LinearProgressIndicator(
        progress = {
          ((artefact.completedPrompts * ARTEFACT_PROMPT_SECONDS) + (ARTEFACT_PROMPT_SECONDS - artefact.remainingSec)) /
            (artefact.totalPrompts * ARTEFACT_PROMPT_SECONDS).toFloat()
        },
        modifier = Modifier.fillMaxWidth(),
      )
    }
    artefact.available && !artefact.skipped && !artefact.completed -> Column {
      Text(stringResource(R.string.practice_artefact_offer), style = MaterialTheme.typography.bodySmall)
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
      ) {
        TextButton(onClick = onSkipArtefactCalibration) {
          Text(stringResource(R.string.artifact_calibration_skip))
        }
        OutlinedButton(onClick = onStartArtefactCalibration, modifier = Modifier.testTag("practice_run_artefact_calibration")) {
          Text(stringResource(R.string.artifact_calibration_run))
        }
      }
    }
    else -> Unit
  }
}

/** The Guide page: how the scenes listen, the return insight, and what drives each visual. */
@Composable
private fun PracticeGuide(
  modifier: Modifier = Modifier,
) {
  val intro: @Composable () -> Unit = {
    Panel {
      GuideTitle(R.string.practice_guide_common_title)
      Text(stringResource(R.string.practice_guide_common_body), style = MaterialTheme.typography.bodySmall)
    }
    Panel {
      GuideTitle(R.string.insight_return_title)
      Text(stringResource(R.string.insight_return_short), style = MaterialTheme.typography.bodySmall)
    }
  }
  val kasina: @Composable () -> Unit = {
    GuideScene(
      title = R.string.practice_scene_kasina_long,
      rows = listOf(
        R.string.guide_flame_ember to R.string.guide_flame_ember_why,
        R.string.guide_flame_flicker to R.string.guide_flame_flicker_why,
        R.string.guide_flame_bright to R.string.guide_flame_bright_why,
        R.string.guide_flame_swell to R.string.guide_flame_swell_why,
        R.string.guide_flame_halo to R.string.guide_flame_halo_why,
        R.string.guide_flame_grey to R.string.guide_flame_grey_why,
        R.string.guide_flame_smoke to R.string.guide_flame_smoke_why,
        R.string.guide_flame_resting to R.string.guide_flame_resting_why,
        R.string.guide_flame_unlit to R.string.guide_flame_unlit_why,
      ),
    )
  }
  val fern: @Composable () -> Unit = {
    GuideScene(
      title = R.string.practice_scene_fern_long,
      rows = listOf(
        R.string.guide_fern_unfurl to R.string.guide_fern_unfurl_why,
        R.string.guide_fern_sway to R.string.guide_fern_sway_why,
        R.string.guide_fern_leaves to R.string.guide_fern_leaves_why,
        R.string.guide_fern_blossom to R.string.guide_fern_blossom_why,
        R.string.guide_fern_return to R.string.guide_fern_return_why,
        R.string.guide_fern_grey to R.string.guide_fern_grey_why,
        R.string.guide_mist to R.string.guide_mist_why,
      ),
    )
  }
  val tower: @Composable () -> Unit = {
    GuideScene(
      title = R.string.practice_scene_tower_long,
      rows = listOf(
        R.string.guide_tower_start to R.string.guide_tower_start_why,
        R.string.guide_tower_sway to R.string.guide_tower_sway_why,
        R.string.guide_tower_stones to R.string.guide_tower_stones_why,
        R.string.guide_tower_sky to R.string.guide_tower_sky_why,
        R.string.guide_tower_line to R.string.guide_tower_line_why,
        R.string.guide_tower_moss to R.string.guide_tower_moss_why,
        R.string.guide_mist to R.string.guide_mist_why,
      ),
    )
  }

  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    val spacing = Arrangement.spacedBy(16.dp)
    val scroll = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
    if (maxWidth >= GUIDE_TWO_COLUMNS) {
      // On a tablet, two columns: the introduction and the flame, then the fern and the tower.
      Row(horizontalArrangement = spacing, modifier = scroll) {
        Column(verticalArrangement = spacing, modifier = Modifier.weight(1f)) {
          intro()
          kasina()
        }
        Column(verticalArrangement = spacing, modifier = Modifier.weight(1f)) {
          fern()
          tower()
        }
      }
    } else {
      Column(verticalArrangement = spacing, modifier = scroll) {
        intro()
        kasina()
        fern()
        tower()
      }
    }
  }
}

/** Width of the controls column beside a scene: a phone on its side, and a tablet. */
private val SIDE_PANEL_NARROW = 264.dp
private val SIDE_PANEL_WIDE = 320.dp

/** The guide splits into two columns from this width. */
private val GUIDE_TWO_COLUMNS = 720.dp

@Composable
private fun GuideScene(title: Int, rows: List<Pair<Int, Int>>, extra: @Composable () -> Unit = {}) {
  Panel {
    GuideTitle(title)
    rows.forEach { (what, why) ->
      // Each sign and its meaning is one unit: a little air between pairs, none inside them.
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
        Text(
          stringResource(what),
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.weight(0.42f),
        )
        Text(stringResource(why), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(0.58f))
      }
    }
    extra()
  }
}

@Composable
private fun GuideTitle(text: Int) {
  Text(
    stringResource(text),
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.SemiBold,
    modifier = Modifier.padding(bottom = 2.dp),
  )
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
  PracticeSceneKind.GUIDE -> R.string.practice_scene_guide
  PracticeSceneKind.KASINA -> R.string.practice_scene_kasina
  PracticeSceneKind.FERN -> R.string.practice_scene_fern
  PracticeSceneKind.TOWER -> R.string.practice_scene_tower
}
