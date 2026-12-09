package com.mordin.samathascope

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mordin.samathascope.practice.PracticeTab
import com.mordin.samathascope.ui.theme.BackgroundDarkBottom
import com.mordin.samathascope.ui.theme.BackgroundDarkMid
import com.mordin.samathascope.ui.theme.BackgroundDarkTop
import com.mordin.samathascope.ui.theme.BackgroundLightBottom
import com.mordin.samathascope.ui.theme.BackgroundLightMid
import com.mordin.samathascope.ui.theme.BackgroundLightTop
import com.mordin.samathascope.ui.theme.BloomDark
import com.mordin.samathascope.ui.theme.BloomLight
import kotlinx.coroutines.launch
import androidx.compose.ui.text.font.FontWeight

// App root: tabs, permissions and app-level actions (sharing).

@Composable
fun App(vm: MainViewModel) {
  ReduceMotionProvider { MainScreen(vm) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainScreen(vm: MainViewModel) {
  val ui by vm.ui.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val scope = rememberCoroutineScope()

  val permissions = remember { arrayOf(Manifest.permission.BLUETOOTH_CONNECT) }

  // Back during a sit (or with the headset linked) leaves the app the way Home does. Finishing the
  // activity would clear the view model and end the sit and the link with it. Android already does
  // this when the app was opened from its launcher icon, but not when it was opened another way
  // (Assistant, App info, a development install).
  val activity = LocalActivity.current
  BackHandler(enabled = ui.sessionRunning || ui.connected) { activity?.moveTaskToBack(true) }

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
  // The eyes state asked for by the start that is waiting on the permission answer (null: the remembered one).
  val pendingStartMode = remember { arrayOfNulls<SessionMode>(1) }
  val notificationPermissionLauncher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
  ) { _ -> vm.startSession(pendingStartMode[0]) }
  val startSessionIn: (SessionMode?) -> Unit = { mode ->
    val needsNotificationPermission =
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
      PackageManager.PERMISSION_GRANTED
    if (needsNotificationPermission) {
      pendingStartMode[0] = mode
      // After a permanent denial the system answers at once, so this never blocks starting.
      notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    } else {
      vm.startSession(mode)
    }
  }
  val startSession: () -> Unit = { startSessionIn(null) }
  // Practice scenes are watched with open eyes, so their sessions use the eyes-open baseline, for
  // this session only: the remembered eyes state is left as it is.
  val startPracticeSession: () -> Unit = { startSessionIn(SessionMode.EYES_OPEN) }

  // Tapping the tab already shown takes it back to its top, as on most Android apps; another tab
  // just opens (at its top).
  var reselect by remember { mutableIntStateOf(0) }
  val selectTab: (AppTab) -> Unit = { tab -> if (tab == ui.selectedTab) reselect++ else vm.selectTab(tab) }

  // Learn's page and chosen metric, and the Settings view, outlast a visit to another tab: coming
  // back finds the page you left, at its top. A fresh start opens on the first.
  var learnPage by rememberSaveable { mutableStateOf(LearnPage.FOUNDATIONS) }
  var learnMetric by rememberSaveable { mutableStateOf(PlotType.MEDITATION_PROXY) }
  var settingsView by rememberSaveable { mutableStateOf(SettingsView.GENERAL) }

  // The selected tab, laid out for the area it gets (beside the rail, or under the tab row).
  val tabContent: @Composable (Modifier) -> Unit = { modifier ->
    BoxWithConstraints(modifier = modifier) {
      val layout = LayoutClass.of(maxWidth, maxHeight, LocalDensity.current.fontScale)
      CompositionLocalProvider(LocalLayoutClass provides layout, LocalTabReselect provides reselect) {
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
            onEyesChoiceChange = vm::setEyesChoice,
            onSkipCalibration = vm::skipCalibration,
            onTogglePause = vm::togglePause,
            onStopSession = vm::requestStop,
            onUndoStop = vm::undoStop,
            onToggleMetric = vm::toggleVisibleMetric,
            onFocusMetricInfo = vm::focusMetricInfo,
            onOtherMetricsOpenChange = vm::setOtherMetricsOpen,
            onPanRawPlot = vm::panRawPlotBy,
            onResetRawPlot = vm::resetRawPlotToLatest,
            onPanMetricPlot = vm::panMetricPlotBy,
            onMetricWindowChange = vm::setMetricWindowSeconds,
            onDismissSummary = vm::dismissSessionSummary,
            onResetMetricPlot = vm::resetMetricPlotToLatest,
            onArtefactCaptureChange = vm::setArtefactCaptureOn,
            onCancelArtefactCapture = vm::cancelArtefactCapture,
            onDismissBaselineDrowsy = vm::dismissBaselineDrowsyNotice,
            onRecalibrateBaseline = vm::recalibrateBaseline,
          )

          AppTab.PRACTICE -> PracticeTab(
            ui = ui,
            neuroInput = vm.neuroInput,
            generation = vm.practiceGeneration,
            scenes = vm.practiceScenes,
            onSelectScene = vm::setPracticeScene,
            onStartSession = startPracticeSession,
            onTogglePause = vm::togglePause,
            onStopSession = vm::requestStop,
            onUndoStop = vm::undoStop,
            onDismissSummary = vm::dismissSessionSummary,
            onSkipCalibration = vm::skipCalibration,
            onCancelArtefactCapture = vm::cancelArtefactCapture,
            onOpenDashboard = { vm.selectTab(AppTab.DASHBOARD) },
            onSceneEvents = vm::recordPracticeEvents,
            onFadeHintSeen = vm::markPracticeFadeHintSeen,
          )

          AppTab.SETTINGS -> SettingsTab(
            ui = ui,
            onAudioEnabledChange = vm::setAudioEnabled,
            onSoundscapeChange = vm::setSoundscape,
            onSetFeedbackMetric = vm::setFeedbackMetric,
            onSensitivityChange = vm::setSensitivity,
            onGMaxDbChange = vm::setGMaxDb,
            onToggleSoundPreview = vm::toggleSoundPreview,
            onSoundPreviewValueChange = vm::setSoundPreviewValue,
            onRecordingChange = vm::setRecordingEnabled,
            onShareLatestSession = shareLatestSession,
            onThemeModeChange = vm::setThemeMode,
            onFontChoiceChange = vm::setFontChoice,
            onDeveloperOptionsChange = vm::setDeveloperOptionsEnabled,
            onNotch50Change = vm::setNotch50Enabled,
            onStartDebugRawLoopCapture = vm::startDebugRawLoopCapture,
            onCancelDebugRawLoopCapture = vm::cancelDebugRawLoopCapture,
            view = settingsView,
            onViewChange = { settingsView = it },
          )

          AppTab.LEARN -> LearnTab(
            page = learnPage,
            onPageChange = { learnPage = it },
            metric = learnMetric,
            onMetricChange = { learnMetric = it },
          )
        }
      }
    }
  }

  // No title bar: the screen goes to content. The signal dot beside the tabs shows quality from every tab.
  val snackbarHost = remember { SnackbarHostState() }
  CompositionLocalProvider(LocalSnackbarHost provides snackbarHost) {
    // Safe drawing, not just the system bars: on a phone held sideways the camera cutout sits at
    // one side, and nothing may hide under it.
    Scaffold(
      snackbarHost = { SnackbarHost(snackbarHost) },
      contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
      // A slow vertical wash behind everything, so the flat palette gets a little depth.
      val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
      val wash = if (dark) {
        listOf(BackgroundDarkTop, BackgroundDarkMid, BackgroundDarkBottom)
      } else {
        listOf(BackgroundLightTop, BackgroundLightMid, BackgroundLightBottom)
      }
      val bloom = if (dark) BloomDark else BloomLight
      val divider = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
      BoxWithConstraints(
        modifier = Modifier
          .padding(padding)
          .fillMaxSize()
          .background(Brush.verticalGradient(wash))
          // A soft bloom of lighter teal behind the top edge, like lamplight on the wash: it
          // gives the background a direction instead of a flat ramp.
          .drawBehind {
            drawRect(
              Brush.radialGradient(
                colors = listOf(bloom, bloom.copy(alpha = 0f)),
                center = Offset(size.width / 2f, -size.height * 0.18f),
                radius = size.width * 1.25f,
              ),
            )
          }
      ) {
        val window = LayoutClass.of(maxWidth, maxHeight, LocalDensity.current.fontScale)
        if (usesNavigationRail(window)) {
          // Tablets, unfolded foldables and phones on their side: a rail at the side gives the
          // content the full height, which a sideways phone cannot spare for a tab row.
          Row(modifier = Modifier.fillMaxSize()) {
            AppRail(ui = ui, onSelect = selectTab, window = window)
            VerticalDivider(color = divider)
            tabContent(Modifier.weight(1f).fillMaxHeight())
          }
        } else {
          Column(modifier = Modifier.fillMaxSize()) {
            // The tab row sits straight on the wash: no indicator, no divider, just the labels
            // (decided 7 December 2026).
            AppTabRow(ui = ui, largeFont = window.largeFont, onSelect = selectTab)
            tabContent(Modifier.weight(1f).fillMaxWidth())
          }
        }
      }
    }
  }
}

/** The top tabs of a phone held upright, with the signal dot before them. */
@Composable
private fun AppTabRow(ui: UiState, largeFont: Boolean, onSelect: (AppTab) -> Unit) {
  val tabs: @Composable () -> Unit = {
    AppTab.entries.forEach { tab ->
      // Content-slot tabs with slim side padding, so all four labels fit at one size (the text
      // slot's 16 dp padding squeezed "Dashboard" smaller than the rest).
      Tab(
        selected = ui.selectedTab == tab,
        onClick = { onSelect(tab) },
        modifier = Modifier.testTag("tab_${tab.name.lowercase()}"),
      ) {
        FittedLabel(
          tabLabel(tab),
          // The selected tab carries the weight instead of an indicator line (Tab already tints it).
          style = MaterialTheme.typography.labelLarge.copy(
            fontWeight = if (ui.selectedTab == tab) FontWeight.Bold else FontWeight.Normal,
          ),
          modifier = Modifier.padding(horizontal = if (largeFont) 10.dp else 6.dp, vertical = 12.dp),
        )
      }
    }
  }
  Row(verticalAlignment = Alignment.CenterVertically) {
    SignalDot(ui = ui, onClick = { onSelect(AppTab.DASHBOARD) })
    if (largeFont) {
      // With large text the four labels no longer fit side by side at a readable size: they keep
      // their size and the row scrolls instead.
      PrimaryScrollableTabRow(
        selectedTabIndex = ui.selectedTab.ordinal,
        containerColor = Color.Transparent,
        // Keep a label from hugging the screen edge when the row is scrolled (8 December 2026).
        edgePadding = 12.dp,
        // No indicator line under the selected tab and no built-in divider (decided 7 December
        // 2026): the filled label already says which tab is selected, and the hairline below the
        // whole row is the only rule.
        indicator = {},
        divider = {},
        modifier = Modifier.weight(1f),
        tabs = tabs,
      )
    } else {
      PrimaryTabRow(
        selectedTabIndex = ui.selectedTab.ordinal,
        containerColor = Color.Transparent,
        indicator = {},
        divider = {},
        modifier = Modifier.weight(1f),
        tabs = tabs,
      )
    }
  }
}

/** The side rail of wider and shorter windows: the signal dot, then the four tabs. */
@Composable
private fun AppRail(ui: UiState, onSelect: (AppTab) -> Unit, window: LayoutClass) {
  // Wide windows (tablets) get a wider rail with the wordmark under the dot — the rail is the one
  // place the app names itself. Narrow rails (a phone on its side) keep 80 dp without it: the
  // wordmark never fits 80 dp and clipped at the screen edge (measured 8 December 2026).
  val wide = window.width == WidthClass.EXPANDED
  // Below this height the header plus four labelled items no longer fit and the rail scrolled
  // without a cue (measured: 360 dp clipped Learn, 400 dp fit all four): the rail goes icon-only,
  // keeping the 48 dp touch targets and an accessible name on every item.
  val compact = window.height < 390.dp
  NavigationRail(
    containerColor = Color.Transparent,
    // The scaffold has already applied the window insets.
    windowInsets = WindowInsets(0, 0, 0, 0),
    header = {
      SignalDot(ui = ui, onClick = { onSelect(AppTab.DASHBOARD) }, compact = compact)
      if (wide) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
          FittedLabel(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.titleSmall.copy(fontSize = 13.sp, lineHeight = 15.sp, letterSpacing = 0.3.sp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 12.dp),
          )
        }
      }
    },
    // A sideways phone with large text may be shorter than the rail.
    modifier = Modifier
      .width(if (wide) 112.dp else 80.dp)
      .fillMaxHeight()
      .verticalScroll(rememberScrollState()),
  ) {
    AppTab.entries.forEach { tab ->
      val label = tabLabel(tab)
      val labelContent: (@Composable () -> Unit)? =
        if (compact) null else { { FittedLabel(label, style = MaterialTheme.typography.labelLarge) } }
      NavigationRailItem(
        selected = ui.selectedTab == tab,
        onClick = { onSelect(tab) },
        icon = { TabIcon(tab) },
        label = labelContent,
        // No pill indicator behind the selected item, same as the top tab row.
        colors = NavigationRailItemDefaults.colors(indicatorColor = Color.Transparent),
        modifier = Modifier
          .testTag("tab_${tab.name.lowercase()}")
          .semantics { contentDescription = label },
      )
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
