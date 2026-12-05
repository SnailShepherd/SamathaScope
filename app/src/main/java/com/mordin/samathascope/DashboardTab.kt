package com.mordin.samathascope

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.pluralStringResource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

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
  onSessionModeChange: (SessionMode) -> Unit,
  onAutoEyesModeChange: (Boolean) -> Unit,
  onSkipCalibration: () -> Unit,
  onTogglePause: () -> Unit,
  onStopSession: () -> Unit,
  onToggleMetric: (PlotType) -> Unit,
  onFocusMetricInfo: (PlotType) -> Unit,
  onPanRawPlot: (Int) -> Unit,
  onResetRawPlot: () -> Unit,
  onPanMetricPlot: (Int) -> Unit,
  onMetricWindowChange: (Int) -> Unit,
  onResetMetricPlot: () -> Unit,
  onStartArtefactCalibration: () -> Unit,
  onLaterArtefactCalibration: () -> Unit,
  onSkipArtefactCalibration: () -> Unit,
  onDismissSummary: () -> Unit,
  onDismissBaselineDrowsy: () -> Unit,
  onRecalibrateBaseline: () -> Unit,
) {
  val layout = LocalLayoutClass.current
  val sitCard: @Composable () -> Unit = {
    SitCard(
      ui = ui,
      onStartSession = onStartSession,
      onSessionModeChange = onSessionModeChange,
      onAutoEyesModeChange = onAutoEyesModeChange,
      onSkipCalibration = onSkipCalibration,
      onTogglePause = onTogglePause,
      onStopSession = onStopSession,
      onStartArtefactCalibration = onStartArtefactCalibration,
      onLaterArtefactCalibration = onLaterArtefactCalibration,
      onSkipArtefactCalibration = onSkipArtefactCalibration,
      onDismissSummary = onDismissSummary,
      onDismissBaselineDrowsy = onDismissBaselineDrowsy,
      onRecalibrateBaseline = onRecalibrateBaseline,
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
      onPanPlot = onPanMetricPlot,
      onWindowChange = onMetricWindowChange,
      onResetToLatest = onResetMetricPlot,
    )
  }
  val signal: @Composable () -> Unit = {
    SignalDetails(ui = ui, rawPreview = rawPreview, onPanRaw = onPanRawPlot, onResetRaw = onResetRawPlot)
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(16.dp)
  ) {
    if (layout.shortHeight) {
      // A phone on its side: the sit and the headset on the left, the plot on the right, so Start,
      // Pause and Stop stay in view beside what the session is showing.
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
    } else if (layout.width == WidthClass.EXPANDED) {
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
    } else {
      // The sit first: it is what this screen is for. The headset folds to one line once it works,
      // and the technical readings wait behind "Signal details". On a tablet held upright the
      // column keeps a readable width instead of stretching.
      Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.cappedWidth(COLUMN_MAX_WIDTH)) {
        sitCard()
        headset()
        metrics()
        signal()
      }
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
  // Once the signal is flowing there is nothing to do here, so the card folds to one line — and
  // stays folded when the stream flickers (Bluetooth delivery with audio sharing is bursty), so
  // the Dashboard never jumps under the user's eyes. The one line itself reports the status.
  var manage by rememberSaveable { mutableStateOf(false) }
  var wasWorking by rememberSaveable { mutableStateOf(false) }
  val working = ui.eegStreamReady && ui.connectionError == null && ui.btPermissionGranted
  SideEffect { if (working) wasWorking = true }
  if (wasWorking && !manage) {
    Panel {
      Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (working) {
          Text(
            stringResource(if (ui.debugRawLoopEnabled) R.string.headset_compact_replay else R.string.headset_compact_live),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
          )
        } else {
          // Transient trouble, inline: the stream state in the app's warning colour, still one line.
          Text(
            stringResource(eegStreamStatusLabel(ui.eegStreamStatus)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier
              .weight(1f)
              .testTag("dashboard_headset_compact_trouble"),
          )
        }
        TextButton(onClick = { manage = true }, modifier = Modifier.testTag("dashboard_headset_manage")) {
          Text(stringResource(R.string.headset_manage))
        }
      }
    }
    return
  }
  Panel {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.section_headset), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
      if (working) {
        TextButton(onClick = { manage = false }) { Text(stringResource(R.string.headset_hide)) }
      }
    }
    if (!ui.btPermissionGranted) {
      OutlinedButton(onClick = onGrantPermissions) {
        Text(stringResource(R.string.grant_permissions))
      }
    }

    Spacer(Modifier.height(6.dp))
    HudRow(
      label = stringResource(R.string.headset_link_label),
      value = stringResource(
        when {
          ui.debugRawLoopEnabled -> R.string.debug_raw_replay_active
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
    Text(
      text = stringResource(
        if (ui.debugRawLoopEnabled && !ui.eegStreamReady) {
          R.string.headset_status_helper_debug_replay_waiting
        } else if (ui.headsetConnecting) {
          R.string.headset_status_helper_connecting
        } else if (ui.sessionRunning && ui.eegStreamStatus == EegStreamStatus.LIVE) {
          R.string.headset_status_helper_live_in_session
        } else {
          headsetStatusHelperText(ui.eegStreamStatus)
        }
      ),
      style = MaterialTheme.typography.bodySmall,
      // Fixed room: the text changes with the stream state, and a changing height would move the
      // plots below while you read them.
      minLines = 3,
      maxLines = 3,
    )

    ui.connectionError?.let { message ->
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.testTag("dashboard_connection_error"),
      )
    }

    Spacer(Modifier.height(6.dp))
    DevicePicker(
      devices = ui.bondedDevices,
      selectedMac = ui.selectedDeviceMac,
      enabled = ui.btPermissionGranted && !ui.connected && !ui.headsetConnecting && !ui.debugRawLoopEnabled,
      onSelect = onSelectDevice,
    )

    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      CompactActionButton(
        label = stringResource(
          when {
            ui.debugRawLoopEnabled -> R.string.debug_raw_replay_active
            ui.headsetConnecting -> R.string.connecting
            ui.connected -> R.string.disconnect
            else -> R.string.connect
          }
        ),
        enabled = ui.btPermissionGranted &&
          ui.selectedDeviceMac != null &&
          !ui.headsetConnecting &&
          !ui.debugRawLoopEnabled,
        filled = true,
        onClick = onConnectToggle,
        modifier = Modifier.weight(1f),
      )
      CompactActionButton(
        label = stringResource(R.string.refresh_devices),
        enabled = ui.btPermissionGranted && !ui.headsetConnecting && !ui.debugRawLoopEnabled,
        filled = false,
        onClick = onRefreshDevices,
        modifier = Modifier.weight(1f),
      )
    }

    if (ui.developerOptionsEnabled) {
      DebugReplayToggle(ui = ui, onDebugRawLoopEnabledChange = onDebugRawLoopEnabledChange)
    }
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
private fun SitCard(
  ui: UiState,
  onStartSession: () -> Unit,
  onSessionModeChange: (SessionMode) -> Unit,
  onAutoEyesModeChange: (Boolean) -> Unit,
  onSkipCalibration: () -> Unit,
  onTogglePause: () -> Unit,
  onStopSession: () -> Unit,
  onStartArtefactCalibration: () -> Unit,
  onLaterArtefactCalibration: () -> Unit,
  onSkipArtefactCalibration: () -> Unit,
  onDismissSummary: () -> Unit,
  onDismissBaselineDrowsy: () -> Unit,
  onRecalibrateBaseline: () -> Unit,
) {
  InkWashCard {
    val summary = ui.sessionSummary
    if (summary != null && !ui.sessionRunning) {
      SessionClosing(summary, onDismissSummary)
      return@InkWashCard
    }

    // What is happening, in one glance.
    when {
      ui.calibrating -> {
        Text(stringResource(R.string.calibrating_countdown, ui.calibrationRemainingSec), style = MaterialTheme.typography.headlineSmall)
        LinearProgressIndicator(
          progress = { (CALIBRATION_SECONDS - ui.calibrationRemainingSec).coerceIn(0, CALIBRATION_SECONDS) / CALIBRATION_SECONDS.toFloat() },
          modifier = Modifier.fillMaxWidth(),
        )
        Text(ui.calibrationInstruction, style = MaterialTheme.typography.bodyMedium)
      }
      ui.sessionRunning -> {
        Text(
          stringResource(if (ui.sessionPaused) R.string.sit_paused else R.string.sit_sitting),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(clock(ui.sessionElapsedSec), style = MaterialTheme.typography.displaySmall)
      }
      else -> {
        Text(
          stringResource(if (ui.eegStreamReady) R.string.sit_ready else R.string.sit_not_ready),
          style = MaterialTheme.typography.headlineSmall,
        )
        Text(
          text = stringResource(
            when {
              ui.debugRawLoopEnabled && !ui.eegStreamReady -> R.string.session_start_blocked_debug_replay_waiting
              ui.debugRawLoopEnabled -> R.string.session_start_ready_debug_replay
              ui.headsetConnecting -> R.string.session_start_blocked_connecting
              !ui.connected -> R.string.session_start_blocked_disconnected
              ui.eegStreamStatus == EegStreamStatus.WRONG_RATE -> R.string.session_start_blocked_wrong_rate
              !ui.eegStreamReady -> R.string.session_start_blocked_waiting_for_stream
              else -> R.string.session_start_ready
            }
          ),
          style = MaterialTheme.typography.bodyMedium,
        )
      }
    }

    // Eyes state: chosen before the sit, switchable during it (not while calibrating).
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
      Text(stringResource(R.string.session_mode_label), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
      InfoButton(stringResource(R.string.session_mode_label), stringResource(R.string.session_mode_helper))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      SessionMode.entries.forEach { mode ->
        CompactActionButton(
          label = stringResource(
            when (mode) {
              SessionMode.EYES_CLOSED -> R.string.session_mode_eyes_closed
              SessionMode.EYES_OPEN -> R.string.session_mode_eyes_open
            }
          ),
          enabled = !ui.calibrating,
          filled = ui.sessionMode == mode,
          onClick = { onSessionModeChange(mode) },
          modifier = Modifier.weight(1f),
        )
      }
    }
    LabeledCheckbox(
      checked = ui.autoEyesMode,
      label = stringResource(R.string.auto_eyes_mode),
      onCheckedChange = onAutoEyesModeChange,
      modifier = Modifier.testTag("dashboard_auto_eyes_mode"),
    )

    if (ui.sessionRunning && !ui.calibrating) {
      // A drowsy baseline: scoring against it understates sinking, so offer a fresh calibration.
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
      Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.fillMaxWidth()) {
        HudRow(
          label = stringResource(R.string.session_state_label),
          value = if (ui.hasScore) stateLabelLabel(ui.displayedStateLabel) else "—",
        )
        HudRow(
          label = stringResource(R.string.session_avg_proxy_label),
          value = if (ui.hasScore) "${(ui.avgMeditationProxy * 100).roundToInt()}%" else "—",
        )
      }
    }

    // The actions.
    if (!ui.sessionRunning) {
      Button(
        onClick = onStartSession,
        enabled = ui.eegStreamReady,
        colors = legibleButtonColors(),
        modifier = Modifier
          .fillMaxWidth()
          .height(56.dp)
          .testTag("dashboard_start_session"),
      ) {
        Text(stringResource(R.string.start_session), style = MaterialTheme.typography.titleMedium)
      }
    } else {
      if (ui.calibrating) {
        OutlinedButton(
          onClick = onSkipCalibration,
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("dashboard_skip_calibration"),
        ) {
          Text(stringResource(R.string.skip_calibration))
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Teal tonal, from the app's own palette (the theme's secondary is an off-palette mauve).
        FilledTonalButton(
          onClick = onTogglePause,
          colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
            contentColor = MaterialTheme.colorScheme.onSurface,
          ),
          modifier = Modifier.weight(1f).height(48.dp),
        ) {
          Text(stringResource(if (ui.sessionPaused) R.string.resume_session else R.string.pause_session))
        }
        OutlinedButton(onClick = onStopSession, modifier = Modifier.weight(1f).height(48.dp).testTag("dashboard_stop_session")) {
          Text(stringResource(R.string.stop_session))
        }
      }
    }

    if (ui.pausedByAudioFocus) {
      Text(
        stringResource(R.string.session_paused_audio_focus),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
      )
    }

    ArtefactCalibrationCallout(
      ui = ui,
      onStartArtefactCalibration = onStartArtefactCalibration,
      onLaterArtefactCalibration = onLaterArtefactCalibration,
      onSkipArtefactCalibration = onSkipArtefactCalibration,
    )
  }
}

/**
 * The end of a sit, remembered gently: how long, how long settled, how often the mind came back.
 * No score: the returns are the practice.
 */
@Composable
private fun ColumnScope.SessionClosing(summary: SessionSummary, onDismiss: () -> Unit) {
  Text(stringResource(R.string.summary_title, duration(summary.durationSec)), style = MaterialTheme.typography.headlineSmall)
  // Only what happened: a line saying "0" reads as a verdict on a short or restless sit.
  if (summary.settledSec > 0) {
    Text(stringResource(R.string.summary_settled, duration(summary.settledSec)), style = MaterialTheme.typography.bodyLarge)
  }
  if (summary.returns > 0) {
    Text(
      pluralStringResource(R.plurals.summary_returns, summary.returns, summary.returns),
      style = MaterialTheme.typography.bodyLarge,
    )
  }
  Text(
    stringResource(R.string.summary_note),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
  OutlinedButton(
    onClick = onDismiss,
    modifier = Modifier
      .fillMaxWidth()
      .height(48.dp)
      .testTag("dashboard_summary_done"),
  ) {
    Text(stringResource(R.string.summary_done))
  }
}

/** A sit's length as the closing card says it: seconds under a minute, then whole minutes. */
@Composable
private fun duration(seconds: Int): String =
  if (seconds < 60) {
    pluralStringResource(R.plurals.duration_seconds, seconds, seconds)
  } else {
    pluralStringResource(R.plurals.duration_minutes, seconds / 60, seconds / 60)
  }

/** Elapsed time as a clock, m:ss (h:mm:ss past an hour). */
private fun clock(seconds: Int): String {
  val h = seconds / 3600
  val m = (seconds % 3600) / 60
  val sec = seconds % 60
  return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%d:%02d", m, sec)
}

/**
 * The ink-wash surface of the sit card: the teal wash of the Practice tower with a faint ridge line
 * low across it, deep in the dark theme and pale in the light one.
 */
@Composable
private fun InkWashCard(content: @Composable ColumnScope.() -> Unit) {
  val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
  val wash = if (dark) listOf(Color(0xFF0B2428), Color(0xFF173A3E)) else listOf(Color(0xFFB9E2DB), Color(0xFFEEF7F5))
  val ridgeNear = if (dark) Color(0x332E6A6C) else Color(0x3362A09E)
  val ridgeFar = if (dark) Color(0x1F3E7E80) else Color(0x2296C6C0)
  val near = remember { InkRidges.heights(seed = 11L, peaks = 3, samples = 48) }
  val far = remember { InkRidges.heights(seed = 23L, peaks = 2, samples = 48) }
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(16.dp))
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
      ridge(far, 0.86f, 0.22f, ridgeFar)
      ridge(near, 0.97f, 0.16f, ridgeNear)
    }
    Column(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      content = content,
    )
  }
}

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
      Text(stringResource(R.string.signal_details_title), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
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
        TextButton(onClick = onResetToLatest) {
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
  onPanPlot: (Int) -> Unit,
  onWindowChange: (Int) -> Unit,
  onResetToLatest: () -> Unit,
) {
  val infoEntry = MetricGlossary.entryFor(ui.selectedMetricInfo)
  val bringIntoViewRequester = remember { BringIntoViewRequester() }
  val coroutineScope = rememberCoroutineScope()

  Panel {
    Text(stringResource(R.string.section_live_plot), fontWeight = FontWeight.SemiBold)
    Text(stringResource(R.string.metric_explorer_hint), style = MaterialTheme.typography.bodySmall)
    Spacer(Modifier.height(6.dp))
    // Drag sideways to look back, also while a session runs; not needed when the whole session shows.
    MultiMetricPlot(
      series = ui.metricPlotSeries,
      pannable = ui.plotSettings.getValue(PlotType.MEDITATION_PROXY).windowSeconds != WHOLE_SESSION_WINDOW,
      windowSeconds = ui.plotSettings.getValue(PlotType.MEDITATION_PROXY).windowSeconds,
      onPan = onPanPlot,
    )
    Spacer(Modifier.height(6.dp))
    // How much of the session the plot shows, right where it matters.
    val window = ui.plotSettings.getValue(PlotType.MEDITATION_PROXY).windowSeconds
    // Five choices: on a narrow phone or with large text they wrap to a second row.
    ChoiceRow(METRIC_WINDOW_OPTIONS, spacing = 4.dp) { seconds, itemModifier ->
      ChoiceButton(
        label = plotWindowLabel(seconds),
        selected = seconds == window,
        onClick = { onWindowChange(seconds) },
        modifier = itemModifier.testTag("dashboard_plot_window_$seconds"),
      )
    }
    Spacer(Modifier.height(8.dp))
    if (ui.metricPlotOffsetSeconds > 0) {
      TextButton(onClick = onResetToLatest) {
        Text(stringResource(if (ui.sessionRunning) R.string.plot_back_to_live else R.string.plot_latest))
      }
    }
    Spacer(Modifier.height(8.dp))
    // A tap only shows or hides the line; holding a name explains it just below (the hint says so).
    MetricChipRow(
      options = MetricGlossary.dashboardMetrics(),
      visibleMetrics = ui.visibleMetrics,
      explained = ui.selectedMetricInfo,
      onTap = onToggleMetric,
      onLongPress = {
        onFocusMetricInfo(it)
        coroutineScope.launch { bringIntoViewRequester.bringIntoView() }
      },
    )
    Spacer(Modifier.height(4.dp))
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    Spacer(Modifier.height(4.dp))
    MetricExplainer(
      entry = infoEntry,
      modifier = Modifier.bringIntoViewRequester(bringIntoViewRequester),
    )
  }
}

@Composable
private fun DiagnosticsSection(ui: UiState) {
  // Readings only mean something once the running session has scored a window.
  val measured = ui.sessionRunning && ui.hasScore
  Column {
    Text(stringResource(R.string.section_diagnostics), style = MaterialTheme.typography.titleSmall)
    Spacer(Modifier.height(4.dp))
    ReliabilityBadge(ui, measured)
    Spacer(Modifier.height(8.dp))
    HudRow(label = stringResource(R.string.state_label), value = if (measured) stateLabelLabel(ui.displayedStateLabel) else "—")
    HudRow(label = stringResource(R.string.telemetry_poor_signal), value = "${ui.poorSignal}")
    HudRow(label = stringResource(R.string.telemetry_samples_per_second), value = "${ui.samplesPerSecond.roundToInt()}")
    HudRow(label = stringResource(R.string.telemetry_stall_ms), value = "${ui.streamStallMs} ms")
    if (ui.batteryPercent != null) {
      HudRow(label = stringResource(R.string.battery_label), value = "${ui.batteryPercent}%")
    }

    Spacer(Modifier.height(8.dp))
    MetricBar(label = stringResource(MetricGlossary.entryFor(PlotType.SETTLEDNESS).plainName), value = ui.settledness, measured = measured)
    MetricBar(label = stringResource(MetricGlossary.entryFor(PlotType.CONTROL).plainName), value = ui.control, measured = measured)
    MetricBar(label = stringResource(MetricGlossary.entryFor(PlotType.ALERTNESS).plainName), value = ui.alertness, measured = measured)
    MetricBar(label = stringResource(MetricGlossary.entryFor(PlotType.DRIFT_SCORE).plainName), value = ui.driftScore, measured = measured)
    MetricBar(label = stringResource(MetricGlossary.entryFor(PlotType.SINKING_SCORE).plainName), value = ui.sinkingScore, measured = measured)
    MetricBar(label = stringResource(MetricGlossary.entryFor(PlotType.FRONTAL_TENSION).plainName), value = ui.frontalTension, measured = measured)
    MetricBar(label = stringResource(MetricGlossary.entryFor(PlotType.QUALITY_CONFIDENCE).plainName), value = ui.qualityConfidence, measured = measured)

    Spacer(Modifier.height(8.dp))
    Text(stringResource(R.string.drift_contributors_title), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
    SignedValueRow(label = stringResource(R.string.drift_term_z_theta), value = ui.driftTermZTheta, measured = measured)
    SignedValueRow(label = stringResource(R.string.drift_term_z_alpha), value = ui.driftTermZAlpha, measured = measured)
    SignedValueRow(label = stringResource(R.string.drift_term_z_beta_low), value = ui.driftTermZBetaLow, measured = measured)
    SignedValueRow(label = stringResource(R.string.drift_term_z_centroid), value = ui.driftTermZAlphaCentroid, measured = measured)
    SignedValueRow(label = stringResource(R.string.drift_term_drift), value = ui.driftTermDrift, measured = measured)
    SignedValueRow(label = stringResource(R.string.drift_term_mind_wandering), value = ui.driftTermMindWandering, measured = measured)
    SignedValueRow(label = stringResource(R.string.drift_term_sinking), value = ui.driftTermSinking, measured = measured)
    SignedValueRow(label = stringResource(R.string.drift_term_settled), value = ui.driftTermSettled, measured = measured)

    Spacer(Modifier.height(8.dp))
    MetricBar(stringResource(R.string.diagnostic_contact), ui.artefactContact, measured = measured)
    MetricBar(stringResource(R.string.diagnostic_line), ui.artefactLine, measured = measured)
    MetricBar(stringResource(R.string.diagnostic_emg), ui.artefactEmg, measured = measured)
    MetricBar(stringResource(R.string.diagnostic_blink), ui.artefactBlink, measured = measured)
    MetricBar(stringResource(R.string.diagnostic_clip), ui.artefactClip, measured = measured)
    MetricBar(stringResource(R.string.diagnostic_stall), ui.artefactStall, measured = measured)
    MetricBar(stringResource(R.string.diagnostic_total), ui.artefactScore, emphasise = true, measured = measured)
    // Personal references exist only after the artefact capture; before it, say so plainly.
    val personal = ui.artefactCalibrationState.completed
    HudRow(
      label = stringResource(R.string.personalized_blink_label),
      value = if (personal) "${String.format(Locale.US, "%.2f", ui.artefactBlinkNormalizationHz)} Hz" else stringResource(R.string.reference_not_captured),
    )
    HudRow(
      label = stringResource(R.string.personalized_emg_label),
      value = if (personal) {
        String.format(Locale.US, "%.2f", ui.artefactEmgNormalizationHfRatio)
      } else {
        stringResource(R.string.reference_default, String.format(Locale.US, "%.2f", ui.artefactEmgNormalizationHfRatio))
      },
    )

    Spacer(Modifier.height(8.dp))
    ValueText(
      stringResource(
        R.string.esense_line,
        ui.attention,
        ui.meditation,
      )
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
      shape = RoundedCornerShape(14.dp),
    ) {
      Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(stringResource(R.string.reliability_waiting_title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(stringResource(R.string.reliability_waiting_message), style = MaterialTheme.typography.bodySmall)
      }
    }
    return
  }
  val confidencePercent = (ui.qualityConfidence * 100f).roundToInt().coerceIn(0, 100)
  // The same level as the signal dot shown on every tab.
  val level = when (signalLevel(ui)) {
    SignalLevel.LOW, SignalLevel.NONE -> ReliabilityLevel.LOW
    SignalLevel.MEDIUM -> ReliabilityLevel.MEDIUM
    SignalLevel.HIGH -> ReliabilityLevel.HIGH
  }
  val title = when (level) {
    ReliabilityLevel.HIGH -> stringResource(R.string.reliability_state_high)
    ReliabilityLevel.MEDIUM -> stringResource(R.string.reliability_state_medium)
    ReliabilityLevel.LOW -> stringResource(R.string.reliability_state_low)
  }
  val message = when {
    signalLevel(ui) == SignalLevel.NONE -> stringResource(R.string.reliability_message_none)
    ui.recentContaminatedShare >= 0.5f -> stringResource(R.string.reliability_message_contaminated)
    level == ReliabilityLevel.LOW -> stringResource(R.string.reliability_message_low)
    level == ReliabilityLevel.MEDIUM -> stringResource(R.string.reliability_message_medium)
    else -> stringResource(R.string.reliability_message_high)
  }

  val containerColor = when (level) {
    ReliabilityLevel.HIGH -> MaterialTheme.colorScheme.primaryContainer
    ReliabilityLevel.MEDIUM -> MaterialTheme.colorScheme.secondaryContainer
    ReliabilityLevel.LOW -> MaterialTheme.colorScheme.errorContainer
  }
  val contentColor = when (level) {
    ReliabilityLevel.HIGH -> MaterialTheme.colorScheme.onPrimaryContainer
    ReliabilityLevel.MEDIUM -> MaterialTheme.colorScheme.onSecondaryContainer
    ReliabilityLevel.LOW -> MaterialTheme.colorScheme.onErrorContainer
  }

  Card(
    colors = CardDefaults.cardColors(
      containerColor = containerColor,
      contentColor = contentColor,
    ),
    shape = RoundedCornerShape(14.dp),
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Text(
        text = stringResource(R.string.reliability_label, title, confidencePercent),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(Modifier.height(2.dp))
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
      )
    }
  }
}

private enum class ReliabilityLevel {
  LOW,
  MEDIUM,
  HIGH,
}

@Composable
private fun ArtefactCalibrationCallout(
  ui: UiState,
  onStartArtefactCalibration: () -> Unit,
  onLaterArtefactCalibration: () -> Unit,
  onSkipArtefactCalibration: () -> Unit,
) {
  val artefact = ui.artefactCalibrationState
  if (ui.calibrating) return

  when {
    artefact.running -> {
      Spacer(Modifier.height(8.dp))
      Text(stringResource(R.string.artifact_calibration_title), fontWeight = FontWeight.SemiBold)
      Text(artefact.promptLabel, style = MaterialTheme.typography.bodySmall)
      LinearProgressIndicator(
        progress = {
          ((artefact.completedPrompts * ARTEFACT_PROMPT_SECONDS) + (ARTEFACT_PROMPT_SECONDS - artefact.remainingSec)) /
            (artefact.totalPrompts * ARTEFACT_PROMPT_SECONDS).toFloat()
        },
        modifier = Modifier.fillMaxWidth()
      )
      Text(stringResource(R.string.artifact_calibration_remaining, artefact.remainingSec), style = MaterialTheme.typography.bodySmall)
    }

    artefact.completed -> {
      Spacer(Modifier.height(8.dp))
      Text(stringResource(R.string.artifact_calibration_complete), style = MaterialTheme.typography.bodySmall)
    }

    artefact.available && !artefact.skipped -> {
      Spacer(Modifier.height(8.dp))
      Text(stringResource(R.string.artifact_calibration_prompt), style = MaterialTheme.typography.bodySmall)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onStartArtefactCalibration) {
          Text(stringResource(R.string.artifact_calibration_run))
        }
        if (!artefact.dismissed) {
          TextButton(onClick = onLaterArtefactCalibration) {
            Text(stringResource(R.string.artifact_calibration_later))
          }
          TextButton(
            onClick = onSkipArtefactCalibration,
            modifier = Modifier.testTag("dashboard_skip_artefact_calibration"),
          ) {
            Text(stringResource(R.string.artifact_calibration_skip))
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetricChipRow(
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
      Box(
        modifier = Modifier
          .border(
            width = if (isVisible) 2.dp else 1.dp,
            color = if (isVisible) metricColorFor(option) else MaterialTheme.colorScheme.outline,
            shape = RoundedCornerShape(20.dp),
          )
          .background(
            color = if (isVisible) metricColorFor(option).copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(20.dp),
          )
          .combinedClickable(
            onClick = { onTap(option) },
            onLongClickLabel = explainLabel,
            onLongClick = { onLongPress(option) },
          )
          .padding(horizontal = 12.dp, vertical = 8.dp)
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          Canvas(modifier = Modifier.width(10.dp).height(10.dp)) {
            drawCircle(color = metricColorFor(option))
          }
          Text(
            stringResource(entry.plainName),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (option == explained) FontWeight.SemiBold else null,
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
    OutlinedButton(
      onClick = { expanded = true },
      shape = RoundedCornerShape(12.dp),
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
    OutlinedButton(
      onClick = { if (enabled) expanded = true },
      enabled = enabled,
      shape = RoundedCornerShape(12.dp),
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

private fun eegStreamStatusLabel(status: EegStreamStatus): Int {
  return when (status) {
    EegStreamStatus.DISCONNECTED -> R.string.eeg_stream_disconnected
    EegStreamStatus.WAITING_FOR_RAW -> R.string.eeg_stream_waiting_for_raw
    EegStreamStatus.CONFIRMING -> R.string.eeg_stream_confirming
    EegStreamStatus.LIVE -> R.string.eeg_stream_live
    EegStreamStatus.DEBUG_REPLAY -> R.string.eeg_stream_debug_replay
    EegStreamStatus.STALLED -> R.string.eeg_stream_stalled
    EegStreamStatus.WRONG_RATE -> R.string.eeg_stream_wrong_rate
  }
}

private fun headsetStatusHelperText(status: EegStreamStatus): Int {
  return when (status) {
    EegStreamStatus.DISCONNECTED -> R.string.headset_status_helper_disconnected
    EegStreamStatus.WAITING_FOR_RAW -> R.string.headset_status_helper_waiting_for_raw
    EegStreamStatus.CONFIRMING -> R.string.headset_status_helper_confirming
    EegStreamStatus.LIVE -> R.string.headset_status_helper_live
    EegStreamStatus.DEBUG_REPLAY -> R.string.headset_status_helper_debug_replay
    EegStreamStatus.STALLED -> R.string.headset_status_helper_stalled
    EegStreamStatus.WRONG_RATE -> R.string.headset_status_helper_wrong_rate
  }
}

/** A plot window choice as shown on its button: seconds, or "Whole" for the whole session. */
@Composable
internal fun plotWindowLabel(seconds: Int): String =
  if (seconds == WHOLE_SESSION_WINDOW) stringResource(R.string.plot_window_whole) else stringResource(R.string.seconds_value, seconds)

