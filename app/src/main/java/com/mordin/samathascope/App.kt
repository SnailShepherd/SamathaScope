package com.mordin.samathascope

import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.mordin.samathascope.practice.PracticeTab
import com.mordin.samathascope.ui.theme.BackgroundDarkBottom
import com.mordin.samathascope.ui.theme.BackgroundDarkTop
import com.mordin.samathascope.ui.theme.BackgroundLightBottom
import com.mordin.samathascope.ui.theme.BackgroundLightTop

// App root: tabs, permissions and app-level actions (sharing).

@Composable
fun App(vm: MainViewModel) {
  MainScreen(vm)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(vm: MainViewModel) {
  val ui by vm.ui.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val permissions = remember { arrayOf(Manifest.permission.BLUETOOTH_CONNECT) }

  val shareFailedMessage = stringResource(R.string.share_failed)
  val shareChooserTitle = stringResource(R.string.share_chooser_title)
  val shareLatestSession: () -> Unit = {
    scope.launch {
      val zip = vm.exportLatestSession()
      if (zip == null) {
        Toast.makeText(context, shareFailedMessage, Toast.LENGTH_LONG).show()
        return@launch
      }
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", zip)
      val send = Intent(Intent.ACTION_SEND)
        .setType("application/zip")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      // ClipData carries the read grant through the chooser to the app the user picks.
      send.clipData = ClipData.newRawUri(zip.name, uri)
      context.startActivity(Intent.createChooser(send, shareChooserTitle))
    }
  }

  val permissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestMultiplePermissions()
  ) { result ->
    vm.onPermissionsResult(result)
  }

  // Android 13+ hides the "Session running" notification without this permission. It is asked for
  // when a session starts, where the reason is obvious, and the session starts whatever the answer.
  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { _ -> vm.startSession() }
  val startSession: () -> Unit = {
    val needsNotificationPermission =
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
      PackageManager.PERMISSION_GRANTED
    if (needsNotificationPermission) {
      // After a permanent denial the system answers at once, so this never blocks starting.
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      vm.startSession()
    }
  }
  // Practice scenes are watched with open eyes, so their sessions use the eyes-open baseline.
  val startPracticeSession: () -> Unit = {
    vm.setSessionMode(SessionMode.EYES_OPEN)
    startSession()
  }

  // No title bar: the screen goes to content. The signal dot in the tab row shows quality from every tab.
  val snackbarHost = remember { SnackbarHostState() }
  CompositionLocalProvider(LocalSnackbarHost provides snackbarHost) {
    Scaffold(snackbarHost = { SnackbarHost(snackbarHost) }) { padding ->
      // A slow vertical wash behind everything, so the flat palette gets a little depth.
      val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
      val wash = if (dark) {
        listOf(BackgroundDarkTop, BackgroundDarkBottom)
      } else {
        listOf(BackgroundLightTop, BackgroundLightBottom)
      }
      Column(
        modifier = Modifier
          .padding(padding)
          .fillMaxSize()
          .background(Brush.verticalGradient(wash))
      ) {
        // The tab row sits straight on the wash, separated by a hairline rather than a filled strip.
        Row(
          verticalAlignment = Alignment.CenterVertically,
        ) {
          SignalDot(ui = ui, onClick = { vm.selectTab(AppTab.DASHBOARD) })
          PrimaryTabRow(
            selectedTabIndex = ui.selectedTab.ordinal,
            containerColor = Color.Transparent,
            modifier = Modifier.weight(1f),
          ) {
            AppTab.entries.forEach { tab ->
              // Content-slot tabs with slim side padding, so all four labels fit at one size (the
              // text slot's 16 dp padding squeezed "Dashboard" smaller than the rest). The label
              // still shrinks to fit at large font sizes.
              Tab(
                selected = ui.selectedTab == tab,
                onClick = { vm.selectTab(tab) },
              ) {
                FittedLabel(tabLabel(tab), modifier = Modifier.padding(horizontal = 2.dp, vertical = 16.dp))
              }
            }
          }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

        when (ui.selectedTab) {
          AppTab.DASHBOARD -> DashboardTab(
            ui = ui,
            rawPreview = vm.rawPreview,
            onGrantPermissions = { permissionLauncher.launch(permissions) },
            onRefreshDevices = vm::refreshBondedDevices,
            onSelectDevice = vm::selectDevice,
            onConnectToggle = { if (ui.connected) vm.disconnect() else vm.connect() },
            onDebugRawLoopEnabledChange = vm::setDebugRawLoopEnabled,
            onStartSession = startSession,
            onSessionModeChange = vm::setSessionMode,
            onAutoEyesModeChange = vm::setAutoEyesMode,
            onSkipCalibration = vm::skipCalibration,
            onTogglePause = vm::togglePause,
            onStopSession = vm::stopSession,
            onToggleMetric = vm::toggleVisibleMetric,
            onFocusMetricInfo = vm::focusMetricInfo,
            onPanRawPlot = vm::panRawPlotBy,
            onResetRawPlot = vm::resetRawPlotToLatest,
            onPanMetricPlot = vm::panMetricPlotBy,
            onMetricWindowChange = vm::setMetricWindowSeconds,
            onDismissSummary = vm::dismissSessionSummary,
            onResetMetricPlot = vm::resetMetricPlotToLatest,
            onStartArtefactCalibration = vm::startArtefactCalibration,
            onLaterArtefactCalibration = vm::dismissArtefactCalibrationOffer,
            onSkipArtefactCalibration = vm::skipArtefactCalibration,
          )

          AppTab.PRACTICE -> PracticeTab(
            ui = ui,
            neuroInput = vm.neuroInput,
            generation = vm.practiceGeneration,
            scenes = vm.practiceScenes,
            onSelectScene = vm::setPracticeScene,
            onStartSession = startPracticeSession,
            onTogglePause = vm::togglePause,
            onStopSession = vm::stopSession,
            onSkipCalibration = vm::skipCalibration,
            onStartArtefactCalibration = vm::startArtefactCalibration,
            onSkipArtefactCalibration = vm::skipArtefactCalibration,
            onSceneEvents = vm::recordPracticeEvents,
          )

          AppTab.SETTINGS -> SettingsTab(
            ui = ui,
            onAudioEnabledChange = vm::setAudioEnabled,
            onSoundscapeChange = vm::setSoundscape,
            onSetFeedbackMetric = vm::setFeedbackMetric,
            onGMaxDbChange = vm::setGMaxDb,
            onToggleSoundPreview = vm::toggleSoundPreview,
            onSoundPreviewValueChange = vm::setSoundPreviewValue,
            onRecordingChange = vm::setRecordingEnabled,
            onShareLatestSession = shareLatestSession,
            onThemeModeChange = vm::setThemeMode,
            onDeveloperOptionsChange = vm::setDeveloperOptionsEnabled,
            onNotch50Change = vm::setNotch50Enabled,
            onStartDebugRawLoopCapture = vm::startDebugRawLoopCapture,
            onCancelDebugRawLoopCapture = vm::cancelDebugRawLoopCapture,
          )

          AppTab.LEARN -> LearnTab()
        }
      }
    }
  }
}

@Composable
private fun tabLabel(tab: AppTab): String {
  return when (tab) {
    AppTab.DASHBOARD -> stringResource(R.string.tab_dashboard)
    AppTab.PRACTICE -> stringResource(R.string.tab_practice)
    AppTab.SETTINGS -> stringResource(R.string.tab_settings)
    AppTab.LEARN -> stringResource(R.string.tab_learn)
  }
}
