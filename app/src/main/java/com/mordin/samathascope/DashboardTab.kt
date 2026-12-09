package com.mordin.samathascope

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import com.mordin.samathascope.ui.theme.Teal700
import com.mordin.samathascope.practice.tower.InkRidges
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.LaunchedEffect
import java.util.Locale
import kotlin.math.roundToInt
import com.mordin.samathascope.ui.theme.AppButtonShape
import com.mordin.samathascope.ui.theme.AppPanelShape
import com.mordin.samathascope.AppButton
import com.mordin.samathascope.AppOutlinedButton
import com.mordin.samathascope.AppTextButton
import com.mordin.samathascope.AppFilledTonalButton

// Dashboard tab: headset, raw EEG, session, metric explorer and diagnostics.

@Composable
internal fun DashboardTab(
  ui: UiState,
  rawPreview: StateFlow<IntArray>,
  onGrantPermissions: () -> Unit,
  onRefreshDevices: () -> Unit,
  onSelectDevice: (String) -> Unit,
  onConnectToggle: () -> Unit,
  onDebugRawLoopEnabledChange: (Boolean) -> Unit,
  onStartSession: () -> Unit,
  onEyesChoiceChange: (EyesChoice) -> Unit,
  onSkipCalibration: () -> Unit,
  onTogglePause: () -> Unit,
  onStopSession: () -> Unit,
  onUndoStop: () -> Unit,
  onToggleMetric: (PlotType) -> Unit,
  onFocusMetricInfo: (PlotType) -> Unit,
  onOtherMetricsOpenChange: (Boolean) -> Unit,
  onPanRawPlot: (Int) -> Unit,
  onResetRawPlot: () -> Unit,
  onPanMetricPlot: (Int) -> Unit,
  onMetricWindowChange: (Int) -> Unit,
  onResetMetricPlot: () -> Unit,
  onArtefactCaptureChange: (Boolean) -> Unit,
  onCancelArtefactCapture: () -> Unit,
  onDismissSummary: () -> Unit,
  onDismissBaselineDrowsy: () -> Unit,
  onRecalibrateBaseline: () -> Unit,
) {
  val layout = LocalLayoutClass.current
  val sitCard: @Composable () -> Unit = {
    SitCard(
      ui = ui,
      onStartSession = onStartSession,
      onEyesChoiceChange = onEyesChoiceChange,
      onSkipCalibration = onSkipCalibration,
      onTogglePause = onTogglePause,
      onStopSession = onStopSession,
      onUndoStop = onUndoStop,
      onArtefactCaptureChange = onArtefactCaptureChange,
      onCancelArtefactCapture = onCancelArtefactCapture,
      onDismissSummary = onDismissSummary,
      onDismissBaselineDrowsy = onDismissBaselineDrowsy,
      onRecalibrateBaseline = onRecalibrateBaseline,
      onGrantPermissions = onGrantPermissions,
      onConnect = onConnectToggle,
    )
  }
  val headset: @Composable () -> Unit = {
    HeadsetSection(
      ui = ui,
      onGrantPermissions = onGrantPermissions,
      onRefreshDevices = onRefreshDevices,
      onSelectDevice = onSelectDevice,
      onConnectToggle = onConnectToggle,
      onDebugRawLoopEnabledChange = onDebugRawLoopEnabledChange,
    )
  }
  val metrics: @Composable () -> Unit = {
    MetricExplorerSection(
      ui = ui,
      onToggleMetric = onToggleMetric,
      onFocusMetricInfo = onFocusMetricInfo,
      onOtherMetricsOpenChange = onOtherMetricsOpenChange,
      onPanPlot = onPanMetricPlot,
      onWindowChange = onMetricWindowChange,
      onResetToLatest = onResetMetricPlot,
    )
  }
  val signal: @Composable () -> Unit = {
    SignalDetails(ui = ui, rawPreview = rawPreview, onPanRaw = onPanRawPlot, onResetRaw = onResetRawPlot)
  }

  LazyColumn(
    state = rememberTabLazyListState(),
    modifier = Modifier
      .fillMaxSize()
      .padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    if (layout.sideBySide && layout.shortHeight) {
      // A phone on its side: the sit and the headset on the left, the plot on the right, so Start,
      // Pause and Stop stay in view beside what the session is showing. (sideBySide already
      // excludes short-but-narrow panes, where two columns would be unreadably narrow.)
      item {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.cappedWidth(TWO_COLUMN_MAX_WIDTH)) {
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            sitCard()
            headset()
          }
          Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            metrics()
            signal()
          }
        }
      }
    } else if (layout.width == WidthClass.EXPANDED) {
      item {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.cappedWidth(TWO_COLUMN_MAX_WIDTH)) {
          Column(modifier = Modifier.weight(1.35f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            sitCard()
            headset()
            metrics()
          }
          Column(modifier = Modifier.weight(0.95f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            signal()
          }
        }
      }
    } else {
      // The sit first: it is what this screen is for. The headset folds to one line once it works,
      // and the technical readings wait behind "Signal details". On a tablet held upright each
      // card keeps a readable width instead of stretching.
      item { Box(modifier = Modifier.cappedWidth(COLUMN_MAX_WIDTH)) { sitCard() } }
      item { Box(modifier = Modifier.cappedWidth(COLUMN_MAX_WIDTH)) { headset() } }
      item { Box(modifier = Modifier.cappedWidth(COLUMN_MAX_WIDTH)) { metrics() } }
      item { Box(modifier = Modifier.cappedWidth(COLUMN_MAX_WIDTH)) { signal() } }
    }
  }
}

@Composable
private fun HeadsetSection(
  ui: UiState,
  onGrantPermissions: () -> Unit,
  onRefreshDevices: () -> Unit,
  onSelectDevice: (String) -> Unit,
  onConnectToggle: () -> Unit,
  onDebugRawLoopEnabledChange: (Boolean) -> Unit,
) {
  // Once the signal is flowing there is nothing to do here, so the card folds to one line, and
  // stays folded when the stream flickers (Bluetooth delivery with audio sharing is bursty), so
  // the Dashboard never jumps under the user's eyes. The one line itself reports the status.
  var manage by rememberSaveable { mutableStateOf(false) }
  var wasWorking by rememberSaveable { mutableStateOf(false) }
  // The debug loop needs no Bluetooth, so a missing permission doesn't hold the card open.
  val working = ui.eegStreamReady && ui.connectionError == null && (ui.btPermissionGranted || ui.debugRawLoopEnabled)
  SideEffect { if (working) wasWorking = true }
  if (wasWorking && !manage) {
    Panel {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (working) {
          Text(
            stringResource(if (ui.debugRawLoopEnabled) R.string.debug_raw_replay_title else R.string.headset_compact_live),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
          )
        } else {
          // Transient trouble, inline and still one line: the error if there is one, otherwise what
          // the stream is doing, in the words the open card would use. Only real trouble is red.
          val trouble = ui.connectionError != null || ui.eegStreamStatus in TROUBLE_STATES
          Text(
            ui.connectionError ?: stringResource(headsetHelper(ui) ?: R.string.connecting),
            style = MaterialTheme.typography.bodyMedium,
            color = if (trouble) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
              .weight(1f)
              .testTag("dashboard_headset_compact_trouble"),
          )
        }
        AppTextButton(onClick = { manage = true }, modifier = Modifier.testTag("dashboard_headset_manage")) {
          Text(stringResource(R.string.headset_manage))
        }
      }
    }
    return
  }
  Panel {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.section_headset), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).appHeading())
      if (working) {
        AppTextButton(onClick = { manage = false }) { Text(stringResource(R.string.headset_hide)) }
      }
    }
    // Ticking the loop starts a stream, which would fold the card from under the finger: it stays
    // open, the box where it was, until Hide.
    val onLoopChange: (Boolean) -> Unit = { enabled ->
      manage = true
      onDebugRawLoopEnabledChange(enabled)
    }
    if (ui.debugRawLoopEnabled) {
      // The loop stands in for the headset, so the switch is the one thing left to change here; the
      // rows, picker and buttons come back when it is unticked.
      DebugReplayToggle(ui = ui, onDebugRawLoopEnabledChange = onLoopChange)
    } else {
      HeadsetControls(ui, onGrantPermissions, onRefreshDevices, onSelectDevice, onConnectToggle)
      if (ui.developerOptionsEnabled) {
        DebugReplayToggle(ui = ui, onDebugRawLoopEnabledChange = onLoopChange)
      }
    }
  }
}

/** The open Headset card with a real headset: the link, the stream, the device and Connect. */
@Composable
private fun HeadsetControls(
  ui: UiState,
  onGrantPermissions: () -> Unit,
  onRefreshDevices: () -> Unit,
  onSelectDevice: (String) -> Unit,
  onConnectToggle: () -> Unit,
) {
  if (!ui.btPermissionGranted) {
    AppOutlinedButton(onClick = onGrantPermissions) {
      Text(stringResource(R.string.grant_permissions))
    }
  }

  Spacer(Modifier.height(6.dp))
  HudRow(
    label = stringResource(R.string.headset_link_label),
    value = stringResource(
      when {
        ui.headsetConnecting -> R.string.connecting
        ui.connected -> R.string.headset_connected
        else -> R.string.headset_disconnected
      }
    ),
  )
  HudRow(
    label = stringResource(R.string.headset_stream_label),
    value = stringResource(eegStreamStatusLabel(ui.eegStreamStatus)),
  )
  // Fixed room, as tall as the longest line it may show: the text changes with the stream state,
  // and a changing height would move the plots below while you read them. Nothing while
  // connecting: the button and the sit card already say so.
  ReservedSlot(
    reserve = {
      HEADSET_HELPER_LINES.forEach { line ->
        Text(stringResource(line), style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
      }
    },
  ) {
    headsetHelper(ui)?.let { line ->
      Text(text = stringResource(line), style = MaterialTheme.typography.bodySmall)
    }
  }

  ui.connectionError?.let { message ->
    Text(
      text = message,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.error,
      modifier = Modifier.testTag("dashboard_connection_error"),
    )
  }

  Spacer(Modifier.height(6.dp))
  if (ui.btPermissionGranted && ui.bondedDevices.isEmpty()) {
    // An empty list to choose from helps no one: say what is missing and where to fix it.
    val context = LocalContext.current
    Text(stringResource(R.string.ready_step_pair), style = MaterialTheme.typography.bodyMedium)
    AppOutlinedButton(
      onClick = { openBluetoothSettings(context) },
      modifier = Modifier
        .fillMaxWidth()
        .height(48.dp)
        .testTag("dashboard_bluetooth_settings"),
    ) {
      Text(stringResource(R.string.ready_action_bluetooth_settings))
    }
  } else {
    DevicePicker(
      devices = ui.bondedDevices,
      selectedMac = ui.selectedDeviceMac,
      enabled = ui.btPermissionGranted && !ui.connected && !ui.headsetConnecting,
      onSelect = onSelectDevice,
    )
  }

  Spacer(Modifier.height(8.dp))
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    CompactActionButton(
      label = stringResource(
        when {
          ui.headsetConnecting -> R.string.connecting
          ui.connected -> R.string.disconnect
          else -> R.string.connect
        }
      ),
      enabled = ui.btPermissionGranted && ui.selectedDeviceMac != null && !ui.headsetConnecting,
      filled = true,
      onClick = onConnectToggle,
      modifier = Modifier.weight(1f),
    )
    CompactActionButton(
      label = stringResource(R.string.refresh_devices),
      enabled = ui.btPermissionGranted && !ui.headsetConnecting,
      filled = false,
      onClick = onRefreshDevices,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun DebugReplayToggle(ui: UiState, onDebugRawLoopEnabledChange: (Boolean) -> Unit) {
  Column {
    Spacer(Modifier.height(8.dp))
    if (ui.debugRawLoopAvailable) {
      LabeledCheckbox(
        checked = ui.debugRawLoopEnabled,
        label = stringResource(R.string.debug_raw_replay_use_saved),
        enabled = !ui.sessionRunning && !ui.debugRawLoopCapturing,
        modifier = Modifier.testTag("dashboard_debug_raw_replay_toggle"),
        onCheckedChange = onDebugRawLoopEnabledChange,
      )
      Text(
        text = if (ui.debugRawLoopEnabled) {
          stringResource(R.string.debug_raw_replay_status_active)
        } else {
          stringResource(R.string.debug_raw_replay_status_ready)
        },
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("dashboard_debug_loop_status"),
      )
    } else {
      Text(
        stringResource(R.string.debug_raw_replay_headset_missing),
        style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

/**
 * The sit card: what this screen is for, in the Practice tower's ink-wash teal. Start is the one
 * large action before a session; Pause and Stop appear only while one runs (so there are no greyed
 * buttons to puzzle over); after a session it becomes a short closing card.
 */
@Composable
internal fun SitCard(
  ui: UiState,
  onStartSession: () -> Unit,
  onEyesChoiceChange: (EyesChoice) -> Unit,
  onSkipCalibration: () -> Unit,
  onTogglePause: () -> Unit,
  onStopSession: () -> Unit,
  onUndoStop: () -> Unit,
  onArtefactCaptureChange: (Boolean) -> Unit,
  onCancelArtefactCapture: () -> Unit,
  onDismissSummary: () -> Unit,
  onDismissBaselineDrowsy: () -> Unit,
  onRecalibrateBaseline: () -> Unit,
  onGrantPermissions: () -> Unit,
  onConnect: () -> Unit,
) {
  InkWashCard {
    val summary = ui.sessionSummary
    if (summary != null && !ui.sessionRunning) {
      SessionClosing(summary, onDone = onDismissSummary, doneTag = "dashboard_summary_done")
      return@InkWashCard
    }
    val stopUndoUntil = ui.stopUndoUntilMs
    // While a stop can still be undone, "Sit ending" by the buttons is the card's one message: no
    // pause word, no reading or instruction, and the clock (or the countdown) dimmed.
    val ending = stopUndoUntil != null
    // A pause must read at a glance, from across the room: the word large and in teal.
    val pausedHeadline: Int? = when {
      !ui.sessionRunning || !ui.sessionPaused || ending -> null
      ui.linkHoldUntilMs != null -> R.string.sit_link_lost
      else -> R.string.sit_paused
    }

    // What is happening, in one glance. During a sit every line above Pause and Stop sits in a slot
    // that keeps its height whatever it shows, so the buttons never move under a finger reaching for
    // them with half-open eyes: not for a pause, a disturbed signal, a note or the Eyes line.
    when {
      ui.calibrating -> {
        SitHeadline(
          quiet = stringResource(R.string.calibrating_countdown, ui.calibrationRemainingSec),
          // The same titleLarge as every other lead line of the sit card (8 December 2026).
          quietStyle = MaterialTheme.typography.titleLarge,
          quietColor = MaterialTheme.colorScheme.onSurface,
          headline = pausedHeadline,
          dimmed = ending,
        )
        // Frozen while paused, so the bar still says how far the baseline got.
        PlainProgressBar(
          progress = { (CALIBRATION_SECONDS - ui.calibrationRemainingSec).coerceIn(0, CALIBRATION_SECONDS) / CALIBRATION_SECONDS.toFloat() },
          modifier = Modifier.fillMaxWidth(),
        )
        CalibrationStatusSlot(ui = ui, paused = pausedHeadline != null, ending = ending)
      }
      ui.sessionRunning -> {
        // The artefact capture counts down in the clock's place; practice then counts up from 0:00,
        // the same time the closing card reports.
        val capturing = ui.artefactCalibrationState.running
        SitHeadline(
          quiet = when {
            ending -> null
            ui.sessionPaused -> stringResource(R.string.sit_paused)
            capturing -> stringResource(R.string.artifact_calibration_title)
            else -> stringResource(R.string.sit_sitting)
          },
          quietStyle = MaterialTheme.typography.labelLarge,
          quietColor = MaterialTheme.colorScheme.onSurfaceVariant,
          headline = pausedHeadline,
        )
        Text(
          clock(if (capturing) ui.artefactCalibrationState.totalRemainingSec else ui.practiceElapsedSec ?: 0),
          // Tabular figures, so the counting clock never changes width (Atkinson ships tnum).
          style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"),
          // The stopped clock, dimmed under "Paused": large enough that half strength still clears 3:1.
          modifier = Modifier
            .testTag("sit_clock")
            .then(if (ui.sessionPaused) Modifier.alpha(DIMMED_ALPHA) else Modifier),
        )
        ReadingSlot(ui, ending = ending)
      }
      else -> {
        // Not ready: the one next step, and the button that takes it.
        val step = readyStep(ui)
        val context = LocalContext.current
        Text(
          stringResource(if (ui.eegStreamReady) R.string.sit_ready else R.string.sit_not_ready),
          // The same titleLarge as every panel and card heading in the app (8 December 2026).
          style = MaterialTheme.typography.titleLarge,
          modifier = Modifier.appHeading(),
        )
        Text(
          text = stringResource(step.line),
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.testTag("dashboard_ready_line"),
        )
        step.action?.let { action ->
          AppFilledTonalButton(
            onClick = {
              when (action) {
                ReadyAction.GRANT_PERMISSIONS -> onGrantPermissions()
                ReadyAction.BLUETOOTH_SETTINGS -> openBluetoothSettings(context)
                ReadyAction.CONNECT -> onConnect()
              }
            },
            colors = ButtonDefaults.filledTonalButtonColors(
              containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
              contentColor = MaterialTheme.colorScheme.onSurface,
            ),
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("dashboard_next_step"),
          ) {
            Text(stringResource(action.label))
          }
        }
      }
    }

    // Eyes: chosen before the sit, switchable during it, with one line that says what the choice does
    // now. While calibrating, and while a stop can be undone, the row is on hold: dimmed and
    // untappable, at its full height, so nothing below moves.
    val eyesLocked = ui.calibrating || ending
    Column(
      verticalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("dashboard_eyes_row")
        .then(if (eyesLocked) Modifier.alpha(DIMMED_ALPHA) else Modifier),
    ) {
      Text(stringResource(R.string.eyes_label), style = MaterialTheme.typography.labelLarge)
      ChoiceRow(EyesChoice.entries) { choice, itemModifier ->
        ChoiceButton(
          label = stringResource(
            when (choice) {
              EyesChoice.AUTO -> R.string.eyes_auto
              EyesChoice.OPEN -> R.string.session_mode_eyes_open
              EyesChoice.CLOSED -> R.string.session_mode_eyes_closed
            }
          ),
          selected = ui.eyesChoice == choice,
          enabled = !eyesLocked,
          onClick = { onEyesChoiceChange(choice) },
          modifier = itemModifier.testTag("dashboard_eyes_${choice.storageKey}"),
        )
      }
      // Held at the height of its longest line, so a change of choice, or the app leaving the screen
      // under Auto, moves nothing below.
      ReservedSlot(
        reserve = {
          EYES_LINES.forEach { line ->
            Text(stringResource(line), style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
          }
        },
      ) {
        // A fixed choice needs no line: the buttons themselves show it, and stay live during the sit.
        val line = when {
          ending -> null
          ui.calibrating -> R.string.eyes_line_calibrating
          ui.eyesChoice != EyesChoice.AUTO -> null
          !ui.sessionRunning -> R.string.eyes_line_auto
          ui.sessionMode == SessionMode.EYES_OPEN -> R.string.eyes_line_auto_now_open
          else -> R.string.eyes_line_auto_now_closed
        }
        line?.let {
          Text(
            stringResource(it),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("dashboard_eyes_line"),
          )
        }
      }
    }

    // The artefact capture is decided here, before the sit, so nothing asks for it while settling.
    if (!ui.sessionRunning) {
      Column(modifier = Modifier.fillMaxWidth()) {
        LabeledCheckbox(
          checked = ui.artefactCaptureOn,
          label = stringResource(
            R.string.artefact_capture_switch,
            ui.artefactCalibrationState.totalPrompts * ARTEFACT_PROMPT_SECONDS,
          ),
          onCheckedChange = onArtefactCaptureChange,
          modifier = Modifier.testTag("dashboard_artefact_capture"),
        )
        Text(
          stringResource(R.string.artefact_capture_switch_line),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          // Under the label, past the box (24 dp) and its gap (12 dp).
          modifier = Modifier.padding(start = 36.dp),
        )
      }
    }

    // The actions.
    if (!ui.sessionRunning) {
      AppButton(
        onClick = onStartSession,
        enabled = ui.eegStreamReady,
        colors = washButtonColors(),
        modifier = Modifier
          .fillMaxWidth()
          .height(56.dp)
          .testTag("dashboard_start_session"),
      ) {
        Text(stringResource(R.string.start_session), style = MaterialTheme.typography.titleMedium)
      }
    } else {
      if (ui.calibrating) {
        if (stopUndoUntil == null) {
          AppOutlinedButton(
            onClick = onSkipCalibration,
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("dashboard_skip_calibration"),
          ) {
            Text(stringResource(R.string.skip_calibration))
          }
        } else {
          // Skip's place stays while a stop is pending, so Undo comes up where Stop was pressed.
          Spacer(Modifier.fillMaxWidth().height(48.dp))
        }
      }
      if (stopUndoUntil != null) {
        StopUndoRow(untilMs = stopUndoUntil, onUndo = onUndoStop)
      } else {
        PauseStopRow(ui = ui, onTogglePause = onTogglePause, onStopSession = onStopSession)
      }
    }

    // Below the buttons: what can come and go without moving them.
    if (stopUndoUntil == null) {
      ArtefactCalibrationCallout(ui = ui, onCancel = onCancelArtefactCapture)
    }
    if (ui.sessionRunning && !ui.calibrating) {
      BaselineNotes(ui = ui, onRecalibrateBaseline = onRecalibrateBaseline, onDismissBaselineDrowsy = onDismissBaselineDrowsy)
    }
  }
}

/** Pause (or Resume) and Stop, side by side: the sit's two controls. */
@Composable
private fun PauseStopRow(ui: UiState, onTogglePause: () -> Unit, onStopSession: () -> Unit) {
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    // Teal tonal, from the app's own palette (the theme's secondary is an off-palette mauve).
    AppFilledTonalButton(
      onClick = onTogglePause,
      // Nothing to resume into while the headset is away; the sit resumes when it returns.
      enabled = ui.linkHoldUntilMs == null,
      colors = ButtonDefaults.filledTonalButtonColors(
        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        disabledContentColor = disabledContent(),
      ),
      modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_pause_session"),
    ) {
      Text(stringResource(if (ui.sessionPaused) R.string.resume_session else R.string.pause_session))
    }
    AppOutlinedButton(onClick = onStopSession, modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_stop_session")) {
      Text(stringResource(R.string.stop_session))
    }
  }
}

/** Every line the Eyes block may show; its slot keeps the height of the longest. */
private val EYES_LINES = listOf(
  R.string.eyes_line_calibrating,
  R.string.eyes_line_auto,
  R.string.eyes_line_auto_now_open,
  R.string.eyes_line_auto_now_closed,
)

/**
 * The line over the clock (or the calibration bar): [quiet] in its own style, or while paused the
 * large teal word, [headline]. The slot always keeps the large word's height, and the quiet line
 * sits at its foot, by the clock; so a pause moves nothing below. A null [quiet] leaves the slot
 * empty; [dimmed] fades it as the stopped clock is faded.
 */
@Composable
private fun SitHeadline(
  quiet: String?,
  quietStyle: TextStyle,
  quietColor: Color,
  headline: Int?,
  dimmed: Boolean = false,
) {
  val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val headlineStyle = MaterialTheme.typography.headlineMedium
  ReservedSlot(
    contentAlignment = Alignment.BottomStart,
    reserve = {
      Text(quiet.orEmpty(), style = quietStyle, modifier = Modifier.fillMaxWidth())
      Text(stringResource(R.string.sit_paused), style = headlineStyle, modifier = Modifier.fillMaxWidth())
      Text(stringResource(R.string.sit_link_lost), style = headlineStyle, modifier = Modifier.fillMaxWidth())
    },
  ) {
    if (headline != null) {
      Text(
        stringResource(headline),
        style = headlineStyle,
        // Teal 500 is under 4.5:1 on the light wash; the deeper teal holds it.
        color = if (dark) MaterialTheme.colorScheme.primary else Teal700,
        modifier = Modifier
          .semantics { liveRegion = LiveRegionMode.Polite }
          .testTag("dashboard_paused_headline"),
      )
    } else if (quiet != null) {
      Text(
        quiet,
        style = quietStyle,
        color = quietColor,
        modifier = if (dimmed) Modifier.alpha(DIMMED_ALPHA) else Modifier,
      )
    }
  }
}

/**
 * Why a sit is paused, when it wasn't by hand, in the slot under the clock or the calibration bar:
 * the headset link (what is happening, then what to do) or another app's sound. Nothing for a pause
 * by hand: the headline says it. Not a live region, as the link line counts down every second.
 */
@Composable
private fun PauseReason(ui: UiState) {
  val linkHoldUntil = ui.linkHoldUntilMs
  if (linkHoldUntil != null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
      Text(
        stringResource(R.string.link_hold_status, secondsUntil(linkHoldUntil)),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag("dashboard_link_hold_line"),
      )
      Text(
        stringResource(R.string.link_hold_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  } else if (ui.pausedByAudioFocus) {
    // Another app playing sound is no error: the helper colour, not the error one.
    Text(
      stringResource(R.string.session_paused_audio_focus),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.testTag("dashboard_audio_focus_reason"),
    )
  }
}

/** What [PauseReason] may show, for a slot to keep room for. */
@Composable
private fun PauseReasonReserve() {
  Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
    Text(stringResource(R.string.link_hold_status, 60), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
    Text(stringResource(R.string.link_hold_hint), style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth())
  }
  Text(stringResource(R.string.session_paused_audio_focus), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth())
}

/**
 * Under the calibration bar: what to do now, or while paused where the baseline stopped (dimmed),
 * or why it paused.
 */
@Composable
private fun CalibrationStatusSlot(ui: UiState, paused: Boolean, ending: Boolean) {
  val bodyMedium = MaterialTheme.typography.bodyMedium
  ReservedSlot(
    reserve = {
      CALIBRATION_INSTRUCTIONS.forEach { line ->
        Text(stringResource(line, 9), style = bodyMedium, modifier = Modifier.fillMaxWidth())
      }
      Text(ui.calibrationInstruction, style = bodyMedium, modifier = Modifier.fillMaxWidth())
      Text(stringResource(R.string.calibrating_countdown, CALIBRATION_SECONDS), style = bodyMedium, modifier = Modifier.fillMaxWidth())
      PauseReasonReserve()
    },
  ) {
    when {
      // No instruction for a sit that is ending.
      ending -> Unit
      !paused -> Text(ui.calibrationInstruction, style = bodyMedium)
      ui.linkHoldUntilMs != null || ui.pausedByAudioFocus -> PauseReason(ui)
      else -> Text(
        stringResource(R.string.calibrating_countdown, ui.calibrationRemainingSec),
        style = bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/** Every instruction the calibration may give (a countdown digit fills the one that takes it). */

/**
 * Under the clock, one reading in the meditator's words: what the mind seems to be doing now, as one
 * phrase, and under it what to do when the signal is disturbed (blank otherwise). No running score to
 * watch; the average waits in Signal details. When the model can't tell ("Uncertain") it says
 * nothing: that doubt is the model's, not the sitter's, and Signal details still names it. While
 * paused nothing is being read, so the slot says why the sit paused instead, or nothing; and nothing
 * while the sit is [ending]. It keeps the height of the tallest of these throughout.
 */
@Composable
private fun ReadingSlot(ui: UiState, ending: Boolean) {
  val readingStyle = MaterialTheme.typography.titleMedium
  val hintStyle = MaterialTheme.typography.bodySmall
  ReservedSlot(
    reserve = {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth()) {
          Text(stringResource(R.string.session_reading, "—"), style = readingStyle, modifier = Modifier.fillMaxWidth())
          StateLabel.entries.forEach { label ->
            Text(stringResource(R.string.session_reading, stateLabelLabel(label)), style = readingStyle, modifier = Modifier.fillMaxWidth())
          }
        }
        Text(stringResource(R.string.state_contaminated_hint), style = hintStyle, modifier = Modifier.fillMaxWidth())
      }
      PauseReasonReserve()
    },
  ) {
    when {
      ending -> Unit
      ui.sessionPaused -> PauseReason(ui)
      ui.hasScore && ui.displayedStateLabel == StateLabel.UNCERTAIN -> Unit
      else -> Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.fillMaxWidth()) {
        Text(
          stringResource(R.string.session_reading, if (ui.hasScore) stateLabelLabel(ui.displayedStateLabel) else "—"),
          style = readingStyle,
          modifier = Modifier.testTag("dashboard_reading"),
        )
        // The hint asks for the headset's fit, so not while the debug loop stands in for it.
        if (ui.hasScore && ui.displayedStateLabel == StateLabel.SIGNAL_CONTAMINATED && !ui.debugRawLoopEnabled) {
          Text(
            stringResource(R.string.state_contaminated_hint),
            style = hintStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("dashboard_contaminated_hint"),
          )
        }
      }
    }
  }
}

/**
 * Notes on the baseline, under the buttons so their coming and going never moves them: a drowsy
 * baseline (scoring against it understates sinking, so a fresh calibration is offered) and a
 * calibration too short to give one.
 */
@Composable
private fun BaselineNotes(ui: UiState, onRecalibrateBaseline: () -> Unit, onDismissBaselineDrowsy: () -> Unit) {
  if (ui.baselineDrowsy) {
    Text(
      stringResource(R.string.calibration_drowsy_baseline),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.testTag("dashboard_drowsy_baseline"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      CompactActionButton(
        label = stringResource(R.string.calibration_drowsy_recalibrate),
        enabled = true,
        filled = true,
        onClick = onRecalibrateBaseline,
        modifier = Modifier.weight(1f),
      )
      CompactActionButton(
        label = stringResource(R.string.calibration_drowsy_keep),
        enabled = true,
        filled = false,
        onClick = onDismissBaselineDrowsy,
        modifier = Modifier.weight(1f),
      )
    }
  }
  if (ui.baselineProvisional) {
    Text(
      stringResource(R.string.calibration_provisional_baseline),
      style = MaterialTheme.typography.bodySmall,
      modifier = Modifier.testTag("dashboard_provisional_baseline"),
    )
  }
}

/** Elapsed time as a clock, m:ss (h:mm:ss past an hour). Also the paused notification's. */
internal fun clock(seconds: Int): String {
  val h = seconds / 3600
  val m = (seconds % 3600) / 60
  val sec = seconds % 60
  return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%d:%02d", m, sec)
}

/**
 * The ink-wash surface of the sit card: the teal wash of the Practice tower with four ridge lines
 * climbing across it, deep in the dark theme and pale in the light one. The ridges are drawn bold
 * on purpose (7 December 2026, taller with a fourth layer 8 December 2026); the card's buttons are
 * translucent so the wash reads through them.
 */
@Composable
private fun InkWashCard(content: @Composable ColumnScope.() -> Unit) {
  val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val wash = if (dark) listOf(Color(0xFF0A2226), Color(0xFF14383C)) else listOf(Color(0xFFAFDFD6), Color(0xFFEDF7F5))
  val ridgeTop = if (dark) Color(0x1A3E5A66) else Color(0x1A7FA89B)
  val ridgeFar = if (dark) Color(0x2E4A8A90) else Color(0x2E8FB8B0)
  val ridgeMid = if (dark) Color(0x4D3A7A7C) else Color(0x4D4E9E96)
  val ridgeNear = if (dark) Color(0x8A2C4A52) else Color(0x8A39756F)
  val top = remember { InkRidges.heights(seed = 53L, peaks = 2, samples = 48) }
  val far = remember { InkRidges.heights(seed = 23L, peaks = 3, samples = 48) }
  val mid = remember { InkRidges.heights(seed = 11L, peaks = 3, samples = 48) }
  val near = remember { InkRidges.heights(seed = 37L, peaks = 4, samples = 48) }
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .clip(AppPanelShape)
      .background(Brush.verticalGradient(wash)),
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      fun ridge(heights: FloatArray, base: Float, amp: Float, color: Color) {
        val path = Path()
        path.moveTo(0f, size.height)
        heights.forEachIndexed { k, v ->
          path.lineTo(size.width * k / (heights.size - 1), size.height * (base - amp * v))
        }
        path.lineTo(size.width, size.height)
        path.close()
        drawPath(path, color)
      }
      ridge(top, 0.68f, 0.34f, ridgeTop)
      ridge(far, 0.80f, 0.32f, ridgeFar)
      ridge(mid, 0.92f, 0.24f, ridgeMid)
      ridge(near, 1.02f, 0.12f, ridgeNear)
    }
    Column(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      content = content,
    )
  }
}

/** The Start button's colours on the ink wash: solid teal, so its label keeps 4.5:1 in both themes
 *  (white on primary measured 3.6:1 at the old 0.82 alpha in the light theme, 8 December 2026). */
@Composable
private fun washButtonColors() = ButtonDefaults.buttonColors(
  containerColor = MaterialTheme.colorScheme.primary,
  contentColor = MaterialTheme.colorScheme.onPrimary,
  disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
  disabledContentColor = disabledContent(),
)

/**
 * The technical readings for anyone checking contact or digging into the model, one tap away: the
 * live waveform and every diagnostic. Folded by default; the fold is remembered.
 */
@Composable
private fun SignalDetails(
  ui: UiState,
  rawPreview: StateFlow<IntArray>,
  onPanRaw: (Int) -> Unit,
  onResetRaw: () -> Unit,
) {
  var open by rememberSaveable { mutableStateOf(false) }
  Panel {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clickable { open = !open }
        .testTag("dashboard_signal_details"),
    ) {
      Text(stringResource(R.string.signal_details_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).appHeading())
      Text(
        stringResource(if (open) R.string.details_hide else R.string.details_show),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
    }
    if (open) {
      RawEegSection(ui, rawPreview, onPanRaw, onResetRaw)
      Spacer(Modifier.height(12.dp))
      DiagnosticsSection(ui)
    }
  }
}

@Composable
private fun RawEegSection(
  ui: UiState,
  rawPreview: StateFlow<IntArray>,
  onPan: (Int) -> Unit,
  onResetToLatest: () -> Unit,
) {
  val settings = ui.plotSettings.getValue(PlotType.RAW)
  Column {
    Text(stringResource(R.string.section_raw_eeg), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(6.dp))
    WaveformPlot(
      samples = rawPreview.collectAsStateWithLifecycle().value,
      yMin = settings.yMin,
      yMax = settings.yMax,
      heightDp = 120.dp,
      pannable = !ui.sessionRunning || ui.sessionPaused,
      windowSeconds = settings.windowSeconds,
      onPan = onPan,
    )
    if (ui.rawPlotOffsetSeconds > 0) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        AppTextButton(onClick = onResetToLatest) {
          Text(stringResource(R.string.plot_latest))
        }
      }
    }
  }
}

@Composable
private fun MetricExplorerSection(
  ui: UiState,
  onToggleMetric: (PlotType) -> Unit,
  onFocusMetricInfo: (PlotType) -> Unit,
  onOtherMetricsOpenChange: (Boolean) -> Unit,
  onPanPlot: (Int) -> Unit,
  onWindowChange: (Int) -> Unit,
  onResetToLatest: () -> Unit,
) {
  // Six chips; with developer options, five more behind the Other measures fold. A metric whose chip
  // is out of view never has its card here, so the explainer falls back to the feedback source's
  // (the artefact capture asks for Artefact score's).
  val chips = MetricGlossary.dashboardMetrics(ui.developerOptionsEnabled, ui.otherMetricsOpen)
  val explained = ui.selectedMetricInfo.takeIf { it in chips } ?: ui.feedbackMetric
  val infoEntry = MetricGlossary.entryFor(explained)
  val bringIntoViewRequester = remember { BringIntoViewRequester() }
  val coroutineScope = rememberCoroutineScope()
  val hasLines = ui.metricPlotSeries.values.any { it.isNotEmpty() }

  Panel {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp)) {
      Text(stringResource(R.string.section_live_plot), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).appHeading())
      // The gestures are easy to miss, so the ⓘ says them out loud (critique of 8 December 2026, F1).
      InfoButton(stringResource(R.string.section_live_plot), stringResource(R.string.metric_explorer_info), Modifier.overhang(8.dp))
    }
    // The gestures do nothing until there is a line, so the hint waits for one; its line is kept so
    // the chips below don't move when it comes.
    val hintStyle = MaterialTheme.typography.bodySmall
    ReservedSlot(reserve = { Text(stringResource(R.string.metric_explorer_hint), style = hintStyle, modifier = Modifier.fillMaxWidth()) }) {
      if (hasLines) {
        Text(stringResource(R.string.metric_explorer_hint), style = hintStyle, modifier = Modifier.testTag("dashboard_explorer_hint"))
      }
    }
    Spacer(Modifier.height(6.dp))
    // How much of the session the plot shows, right where it matters.
    val window = ui.plotSettings.getValue(PlotType.MEDITATION_PROXY).windowSeconds
    val whole = window == WHOLE_SESSION_WINDOW
    // Drag sideways to look back, also while a session runs; not needed when the whole session shows.
    // A fixed window keeps its time axis: early in a sit the lines fill only its right-hand part.
    MultiMetricPlot(
      series = ui.metricPlotSeries,
      pannable = !whole,
      windowSeconds = window,
      slots = if (whole) null else window,
      spanSeconds = ui.metricPlotSpanSeconds,
      endSecondsAgo = ui.metricPlotOffsetSeconds,
      onPan = onPanPlot,
    )
    // Rhythm: the plot is one block, the window choices and chips another, separated more widely.
    Spacer(Modifier.height(12.dp))
    // Five choices, in one row on a 360 dp phone: the widest label, "10 min", needs about 53 dp with
    // the button's padding. With large text they wrap to three and two.
    ChoiceRow(METRIC_WINDOW_OPTIONS, spacing = 4.dp, minItemWidth = 52.dp) { seconds, itemModifier ->
      ChoiceButton(
        label = plotWindowLabel(seconds),
        selected = seconds == window,
        onClick = { onWindowChange(seconds) },
        modifier = itemModifier.testTag("dashboard_plot_window_$seconds"),
      )
    }
    if (ui.metricPlotOffsetSeconds > 0) {
      Spacer(Modifier.height(4.dp))
      AppTextButton(onClick = onResetToLatest) {
        Text(stringResource(if (ui.sessionRunning) R.string.plot_back_to_live else R.string.plot_latest))
      }
    }
    Spacer(Modifier.height(8.dp))
    // A tap only shows or hides the line; holding a name explains it just below (the hint says so).
    val chipRow: @Composable (List<PlotType>) -> Unit = { options ->
      MetricChipRow(
        options = options,
        visibleMetrics = ui.shownMetrics,
        explained = explained,
        onTap = onToggleMetric,
        onLongPress = {
          onFocusMetricInfo(it)
          coroutineScope.launch { bringIntoViewRequester.bringIntoView() }
        },
      )
    }
    chipRow(MetricGlossary.coreMetrics())
    // The other five wait behind a fold, as in Learn. Folded, their lines leave the plot too, and
    // come back with them.
    if (ui.developerOptionsEnabled) {
      FoldRow(
        title = stringResource(R.string.metrics_other),
        open = ui.otherMetricsOpen,
        onToggle = { onOtherMetricsOpenChange(!ui.otherMetricsOpen) },
        modifier = Modifier.testTag("dashboard_other_measures"),
      )
      if (ui.otherMetricsOpen) chipRow(MetricGlossary.dashboardOthers())
    }
    Spacer(Modifier.height(4.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    Spacer(Modifier.height(4.dp))
    MetricExplainer(
      entry = infoEntry,
      modifier = Modifier.bringIntoViewRequester(bringIntoViewRequester),
    )
  }
}

/**
 * What the signal is doing, for when the plot looks wrong. The scores themselves are on the chips
 * above, so they aren't repeated here. Before a sit is scored there is nothing to read but the
 * stream itself: the heading's one waiting line, the headset's numbers, and the last sit's average.
 */
@Composable
private fun DiagnosticsSection(ui: UiState) {
  // Readings only mean something once the running sit has scored a window.
  val measured = ui.sessionRunning && ui.hasScore
  // The sit's average lives here rather than on the sit card: during the sit, then the last sit's
  // value while its closing lines are up.
  val lastAverage = ui.sessionSummary?.takeIf { !ui.sessionRunning }?.avgMeditationProxy
  Column {
    Text(stringResource(R.string.section_diagnostics), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(4.dp))
    ReliabilityBadge(ui, measured)
    Spacer(Modifier.height(8.dp))
    if (measured) {
      HudRow(label = stringResource(R.string.state_label), value = stateLabelLabel(ui.displayedStateLabel))
    }
    val average = if (measured) ui.avgMeditationProxy else lastAverage
    if (average != null) {
      HudRow(label = stringResource(R.string.session_avg_proxy_label), value = "${(average * 100).roundToInt()}%")
    }
    HudRow(label = stringResource(R.string.telemetry_poor_signal), value = "${ui.poorSignal}")
    HudRow(label = stringResource(R.string.telemetry_samples_per_second), value = "${ui.samplesPerSecond.roundToInt()}")
    HudRow(label = stringResource(R.string.telemetry_stall_ms), value = "${ui.streamStallMs}\u00A0ms")
    if (ui.batteryPercent != null) {
      HudRow(label = stringResource(R.string.battery_label), value = "${ui.batteryPercent}%")
    }
    if (!measured) return@Column

    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.drift_contributors_title), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
    SignedValueRow(label = stringResource(R.string.drift_term_z_theta), value = ui.driftTermZTheta, measured = true)
    SignedValueRow(label = stringResource(R.string.drift_term_z_alpha), value = ui.driftTermZAlpha, measured = true)
    SignedValueRow(label = stringResource(R.string.drift_term_z_beta_low), value = ui.driftTermZBetaLow, measured = true)
    SignedValueRow(label = stringResource(R.string.drift_term_z_centroid), value = ui.driftTermZAlphaCentroid, measured = true)
    SignedValueRow(label = stringResource(R.string.drift_term_drift), value = ui.driftTermDrift, measured = true)
    SignedValueRow(label = stringResource(R.string.drift_term_mind_wandering), value = ui.driftTermMindWandering, measured = true)
    SignedValueRow(label = stringResource(R.string.drift_term_sinking), value = ui.driftTermSinking, measured = true)
    SignedValueRow(label = stringResource(R.string.drift_term_settled), value = ui.driftTermSettled, measured = true)

    Spacer(Modifier.height(8.dp))
    // These count what spoils the signal: 0 is clean.
    Text(
      stringResource(R.string.diagnostic_artefacts_caption),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    MetricBar(stringResource(R.string.diagnostic_contact), ui.artefactContact, measured = true)
    MetricBar(stringResource(R.string.diagnostic_line), ui.artefactLine, measured = true)
    MetricBar(stringResource(R.string.diagnostic_emg), ui.artefactEmg, measured = true)
    MetricBar(stringResource(R.string.diagnostic_blink), ui.artefactBlink, measured = true)
    MetricBar(stringResource(R.string.diagnostic_clip), ui.artefactClip, measured = true)
    MetricBar(stringResource(R.string.diagnostic_stall), ui.artefactStall, measured = true)
    MetricBar(stringResource(R.string.diagnostic_total), ui.artefactScore, emphasise = true, measured = true)
    // Personal references exist only after the artefact capture; before it, say so plainly.
    val personal = ui.artefactCalibrationState.completed
    HudRow(
      label = stringResource(R.string.personalized_blink_label),
      value = if (personal) "${String.format(Locale.US, "%.2f", ui.artefactBlinkNormalizationHz)}\u00A0Hz" else stringResource(R.string.reference_not_captured),
    )
    HudRow(
      label = stringResource(R.string.personalized_emg_label),
      value = if (personal) {
        String.format(Locale.US, "%.2f", ui.artefactEmgNormalizationHfRatio)
      } else {
        stringResource(R.string.reference_default, String.format(Locale.US, "%.2f", ui.artefactEmgNormalizationHfRatio))
      },
    )
  }
}

@Composable
private fun ReliabilityBadge(ui: UiState, measured: Boolean) {
  // Before the session scores anything there is no confidence to report: say that, without a number.
  if (!measured) {
    Card(
      colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
      ),
      shape = AppPanelShape,
    ) {
      Text(
        stringResource(R.string.reliability_waiting_message),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
      )
    }
    return
  }
  val confidencePercent = (ui.qualityConfidence * 100f).roundToInt().coerceIn(0, 100)
  // The same scale and words as the signal dot shown on every tab; the percentage is the quality
  // confidence, named only on its own card in Learn.
  val level = signalLevel(ui)
  val title = when (level) {
    SignalLevel.HIGH -> stringResource(R.string.reliability_good, confidencePercent)
    SignalLevel.MEDIUM -> stringResource(R.string.reliability_fair, confidencePercent)
    SignalLevel.LOW -> stringResource(R.string.reliability_poor, confidencePercent)
    SignalLevel.CONTAMINATED -> stringResource(R.string.reliability_contaminated, confidencePercent)
    SignalLevel.NONE -> stringResource(R.string.reliability_message_none)
  }
  // Good needs no second line: the heading says it.
  val message = when (level) {
    SignalLevel.MEDIUM -> stringResource(R.string.reliability_message_medium)
    SignalLevel.LOW -> stringResource(R.string.reliability_message_low)
    SignalLevel.CONTAMINATED -> stringResource(R.string.reliability_message_contaminated)
    SignalLevel.HIGH, SignalLevel.NONE -> null
  }

  val containerColor = when (level) {
    SignalLevel.HIGH -> MaterialTheme.colorScheme.primaryContainer
    SignalLevel.MEDIUM -> MaterialTheme.colorScheme.secondaryContainer
    SignalLevel.LOW, SignalLevel.CONTAMINATED, SignalLevel.NONE -> MaterialTheme.colorScheme.errorContainer
  }
  val contentColor = when (level) {
    SignalLevel.HIGH -> MaterialTheme.colorScheme.onPrimaryContainer
    SignalLevel.MEDIUM -> MaterialTheme.colorScheme.onSecondaryContainer
    SignalLevel.LOW, SignalLevel.CONTAMINATED, SignalLevel.NONE -> MaterialTheme.colorScheme.onErrorContainer
  }

  Card(
    colors = CardDefaults.cardColors(
      containerColor = containerColor,
      contentColor = contentColor,
    ),
    shape = AppPanelShape,
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.testTag("dashboard_reliability"),
      )
      if (message != null) {
        Spacer(Modifier.height(2.dp))
        Text(
          text = message,
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }
  }
}

/**
 * The artefact capture while it runs (the task, how far, and Cancel), then a short "saved" line that
 * fades after a few seconds. It is chosen before the sit, so there is no offer here.
 */
@Composable
private fun ArtefactCalibrationCallout(ui: UiState, onCancel: () -> Unit) {
  val artefact = ui.artefactCalibrationState
  if (ui.calibrating) return

  if (artefact.running) {
    // No heading: the line over the clock already says "Artefact capture".
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
      Text(artefact.promptLabel, style = MaterialTheme.typography.titleMedium)
      PlainProgressBar(progress = { artefact.progress }, modifier = Modifier.fillMaxWidth())
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
          stringResource(R.string.artefact_task_progress, artefact.completedPrompts + 1, artefact.totalPrompts, artefact.remainingSec),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        AppTextButton(onClick = onCancel, modifier = Modifier.testTag("artefact_cancel")) {
          Text(stringResource(R.string.artefact_cancel))
        }
      }
    }
    return
  }

  // "Saved" says the capture worked, then gets out of the way.
  val until = artefact.savedNoticeUntilMs
  var showSaved by remember(until) { mutableStateOf(until != null && SystemClock.elapsedRealtime() < until) }
  LaunchedEffect(until) {
    if (until != null) {
      delay((until - SystemClock.elapsedRealtime()).coerceAtLeast(0L))
      showSaved = false
    }
  }
  AnimatedVisibility(visible = showSaved, enter = fadeIn(), exit = fadeOut(tween(durationMillis = 600))) {
    Text(
      stringResource(R.string.artifact_calibration_complete),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.testTag("artefact_saved"),
    )
  }
}

/**
 * One chip per metric: a shown metric has a filled dot and a tinted fill, a hidden one a hollow ring,
 * so the state never rests on colour alone. A tap shows or hides the line; a long press explains it,
 * and the explained chip's name is underlined. Each chip is a checkbox to accessibility services.
 *
 * The chips carry no numbers: changing values beside the plot drew the eye from it (decided
 * 7 December 2026). With nothing changing inside them, the row never re-wraps during a sit.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MetricChipRow(
  options: List<PlotType>,
  visibleMetrics: Set<PlotType>,
  explained: PlotType,
  onTap: (PlotType) -> Unit,
  onLongPress: (PlotType) -> Unit,
) {
  val explainLabel = stringResource(R.string.metric_explain_action)
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp)
  ) {
    options.forEach { option ->
      val entry = MetricGlossary.entryFor(option)
      val isVisible = visibleMetrics.contains(option)
      val color = metricColorFor(option)
      Box(
        modifier = Modifier
          .heightIn(min = MIN_TOUCH)
          .border(
            width = if (isVisible) 2.dp else 1.dp,
            color = if (isVisible) color else MaterialTheme.colorScheme.outline,
            shape = AppButtonShape,
          )
          .background(
            color = if (isVisible) color.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
            shape = AppButtonShape,
          )
          .clip(AppButtonShape)
          .combinedClickable(
            role = Role.Checkbox,
            onClick = { onTap(option) },
            onLongClickLabel = explainLabel,
            onLongClick = { onLongPress(option) },
          )
          .semantics { toggleableState = ToggleableState(isVisible) }
          .testTag("metric_chip_${option.name}")
          .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          Canvas(modifier = Modifier.size(10.dp)) {
            if (isVisible) {
              drawCircle(color = color)
            } else {
              val stroke = 1.5.dp.toPx()
              drawCircle(color = color, radius = size.minDimension / 2 - stroke / 2, style = Stroke(width = stroke))
            }
          }
          Text(
            stringResource(entry.plainName),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (option == explained) FontWeight.Bold else null,
            textDecoration = if (option == explained) TextDecoration.Underline else null,
          )
        }
      }
    }
  }
}

@Composable
internal fun FeedbackSourceDropdown(
  options: List<PlotType>,
  selected: PlotType,
  onSelect: (PlotType) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }

  Box(modifier = Modifier.fillMaxWidth()) {
    AppOutlinedButton(
      onClick = { expanded = true },
      shape = AppPanelShape,
      modifier = Modifier
        .fillMaxWidth()
        .height(52.dp),
      border = BorderStroke(1.5.dp, if (expanded) metricColorFor(selected) else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
    ) {
      // A leading dot in the metric's own colour and a trailing arrow: a list to choose from, not an action.
      Canvas(modifier = Modifier.width(10.dp).height(10.dp)) {
        drawCircle(metricColorFor(selected))
      }
      Spacer(Modifier.width(8.dp))
      Text(stringResource(MetricGlossary.entryFor(selected).plainName), modifier = Modifier.weight(1f))
      DropdownArrow(MaterialTheme.colorScheme.primary)
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier = Modifier.fillMaxWidth(),
    ) {
      options.forEach { option ->
        DropdownMenuItem(
          text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              Canvas(modifier = Modifier.width(10.dp).height(10.dp)) {
                drawCircle(metricColorFor(option))
              }
              Text(stringResource(MetricGlossary.entryFor(option).plainName))
            }
          },
          onClick = {
            onSelect(option)
            expanded = false
          }
        )
      }
    }
  }
}

@Composable
private fun DevicePicker(
  devices: List<BondedDevice>,
  selectedMac: String?,
  enabled: Boolean,
  onSelect: (String) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val selectedName = devices.firstOrNull { it.mac == selectedMac }?.display
    ?: stringResource(R.string.select_device)

  Box(modifier = Modifier.fillMaxWidth()) {
    AppOutlinedButton(
      onClick = { if (enabled) expanded = true },
      enabled = enabled,
      shape = AppPanelShape,
      border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = if (expanded) 1f else 0.7f)),
      modifier = Modifier
        .fillMaxWidth()
        .height(48.dp)
    ) {
      Text(selectedName, maxLines = 1, modifier = Modifier.weight(1f))
      DropdownArrow(MaterialTheme.colorScheme.primary)
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier = Modifier.fillMaxWidth()
    ) {
      devices.forEach { device ->
        DropdownMenuItem(
          text = { Text(device.display) },
          onClick = {
            onSelect(device.mac)
            expanded = false
          }
        )
      }
    }
  }
}

@Composable
private fun stateLabelLabel(state: StateLabel): String {
  return when (state) {
    StateLabel.SIGNAL_CONTAMINATED -> stringResource(R.string.state_signal_contaminated)
    StateLabel.SINKING -> stringResource(R.string.state_sinking)
    StateLabel.SETTLED -> stringResource(R.string.state_settled)
    StateLabel.OFF_OBJECT -> stringResource(R.string.state_off_object)
    StateLabel.MIND_WANDERING -> stringResource(R.string.state_mind_wandering)
    StateLabel.UNCERTAIN -> stringResource(R.string.state_uncertain)
  }
}

/** The stream row's value: short, since the row's label already says "Live signal stream". */
private fun eegStreamStatusLabel(status: EegStreamStatus): Int {
  return when (status) {
    EegStreamStatus.DISCONNECTED -> R.string.eeg_stream_disconnected
    EegStreamStatus.WAITING_FOR_RAW -> R.string.eeg_stream_waiting_for_raw
    EegStreamStatus.CONFIRMING -> R.string.eeg_stream_confirming
    EegStreamStatus.LIVE -> R.string.eeg_stream_live
    EegStreamStatus.DEBUG_REPLAY -> R.string.debug_raw_replay_title
    EegStreamStatus.STALLED -> R.string.eeg_stream_stalled
    EegStreamStatus.WRONG_RATE -> R.string.eeg_stream_wrong_rate
  }
}

/** Stream states that need the user, shown in the warning colour on the folded card. */
private val TROUBLE_STATES = setOf(EegStreamStatus.DISCONNECTED, EegStreamStatus.STALLED, EegStreamStatus.WRONG_RATE)

/** Every line under the Headset card's two rows; its slot keeps the height of the longest. */
private val HEADSET_HELPER_LINES = listOf(
  R.string.headset_status_helper_disconnected,
  R.string.headset_status_helper_waiting_for_raw,
  R.string.headset_status_helper_confirming,
  R.string.headset_status_helper_live,
  R.string.headset_status_helper_live_in_session,
  R.string.headset_status_helper_wrong_rate,
  R.string.headset_status_helper_stalled,
)

/**
 * The Headset card's line for the stream state, or null while connecting (the button and the sit
 * card say "Connecting…"). The debug loop starting is said on the sit card.
 */
private fun headsetHelper(ui: UiState): Int? = when {
  ui.debugRawLoopEnabled && !ui.eegStreamReady -> R.string.session_start_blocked_debug_replay_waiting
  ui.headsetConnecting -> null
  ui.sessionRunning && ui.eegStreamStatus == EegStreamStatus.LIVE -> R.string.headset_status_helper_live_in_session
  else -> when (ui.eegStreamStatus) {
    EegStreamStatus.DISCONNECTED -> R.string.headset_status_helper_disconnected
    EegStreamStatus.WAITING_FOR_RAW -> R.string.headset_status_helper_waiting_for_raw
    EegStreamStatus.CONFIRMING -> R.string.headset_status_helper_confirming
    EegStreamStatus.LIVE, EegStreamStatus.DEBUG_REPLAY -> R.string.headset_status_helper_live
    EegStreamStatus.STALLED -> R.string.headset_status_helper_stalled
    EegStreamStatus.WRONG_RATE -> R.string.headset_status_helper_wrong_rate
  }
}

/** A plot window choice as shown on its button: seconds, or "Whole" for the whole session. */
@Composable
internal fun plotWindowLabel(seconds: Int): String = when {
  seconds == WHOLE_SESSION_WINDOW -> stringResource(R.string.plot_window_whole)
  // Minutes, as people say it.
  seconds % 60 == 0 -> stringResource(R.string.minutes_value, seconds / 60)
  else -> stringResource(R.string.seconds_value, seconds)
}

