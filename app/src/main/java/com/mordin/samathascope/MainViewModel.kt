package com.mordin.samathascope

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.NeuroSignalAdapter
import com.mordin.samathascope.practice.PracticeSceneCache
import com.mordin.samathascope.practice.SceneEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.LinkedHashSet
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Threading model: raw samples arrive on the Bluetooth reader thread (or the debug-replay coroutine),
 * the session/monitor loops run on [Dispatchers.Default], and user actions arrive on Main. All mutable
 * signal-processing state (processor, calibration, scorer, smoothers, recorder, audio engine, counters)
 * is only touched while holding [lock], so those three threads never interleave inside it.
 */
class MainViewModel(app: Application) : AndroidViewModel(app) {

  // The application context (never an Activity), read through AndroidViewModel instead of a stored field.
  private val ctx: Context get() = getApplication()
  private val lock = Any()
  private val rawSampleRateHz = DEBUG_RAW_LOOP_SAMPLE_RATE_HZ
  private val plotSettingsStore = createPlotSettingsStore(ctx)
  private val deviceSelectionStore = createDeviceSelectionStore(ctx)
  private val sessionModeStore = createSessionModeStore(ctx)
  private val userSettingsStore = createUserSettingsStore(ctx)
  private val initialSettings = userSettingsStore.load()
  /**
   * The Eyes choice a sit starts with, as set outside a sit. A change during a sit lives only in
   * [UiState.eyesChoice] and is dropped when the sit ends.
   */
  private var rememberedEyesChoice = EyesChoice.of(initialSettings.autoEyesMode, sessionModeStore.load())
  private val debugRawLoopStore = createDebugRawLoopStore(ctx)
  /** Loaded off the main thread in init; null until then or if there is none. */
  private var debugRawLoopRecord: DebugRawLoopRecord? = null
  private val debugRawLoopCapture = DebugRawLoopCapture(rawSampleRateHz * DEBUG_RAW_LOOP_DURATION_SECONDS)

  private val _ui = MutableStateFlow(
    UiState(
      plotSettings = plotSettingsStore.load(),
      selectedDeviceMac = deviceSelectionStore.load(),
      sessionMode = sessionModeStore.load(),
      audioEnabled = initialSettings.audioEnabled,
      gMaxDb = initialSettings.gMaxDb,
      notch50Enabled = initialSettings.notch50Enabled,
      recordingEnabled = initialSettings.recordingEnabled,
      feedbackMetric = initialSettings.feedbackMetric,
      sensitivity = initialSettings.sensitivity,
      visibleMetrics = initialSettings.visibleMetrics,
      selectedMetricInfo = initialSettings.feedbackMetric,
      themeMode = initialSettings.themeMode,
      fontChoice = initialSettings.fontChoice,
      developerOptionsEnabled = initialSettings.developerOptionsEnabled,
      practiceScene = initialSettings.practiceScene,
      practiceFadeHintSeen = initialSettings.practiceFadeHintSeen,
      eyesChoice = rememberedEyesChoice,
      artefactCaptureOn = initialSettings.artefactCaptureAfterBaseline,
      soundscape = initialSettings.soundscape,
    )
  )
  val ui: StateFlow<UiState> = _ui

  /** The theme setting alone, so the activity root recomposes only when it changes. */
  val themeMode: StateFlow<ThemeMode> = _ui
    .map { it.themeMode }
    .stateIn(viewModelScope, SharingStarted.Eagerly, _ui.value.themeMode)

  /** The font choice alone, so the activity root recomposes only when it changes. */
  val fontChoice: StateFlow<FontChoice> = _ui
    .map { it.fontChoice }
    .stateIn(viewModelScope, SharingStarted.Eagerly, _ui.value.fontChoice)

  // The raw preview changes ~16 times a second, so it has its own flow: only the raw plot recomposes.
  private val _rawPreview = MutableStateFlow(IntArray(0))
  val rawPreview: StateFlow<IntArray> = _rawPreview

  // Practice scenes read the rescaled signal from its own flow (one value per scored window), so a
  // scene never recomposes the rest of the UI. Null when no scored window exists yet.
  private val _neuroInput = MutableStateFlow<NeuroInput?>(null)
  val neuroInput: StateFlow<NeuroInput?> = _neuroInput
  private val neuroAdapter = NeuroSignalAdapter()

  /** Bumped when a session starts, so Practice scenes begin fresh (a new tower, a new fern). */
  private val _practiceGeneration = MutableStateFlow(0)
  val practiceGeneration: StateFlow<Int> = _practiceGeneration

  /** The live Practice scenes; touched only from the main thread by the Practice tab. */
  internal val practiceScenes = PracticeSceneCache()

  private val feedbackAudio = FeedbackAudio(ctx) { onAudioFocusLost() }
  /** Whether the app is on screen (started); drives automatic eyes mode. */
  private var appVisible = true
  /** When the current headset link came up (0 = not connected), and quiet reconnects left for it. */
  private var connectedAtMs = 0L
  private var earlyDropRetriesLeft = 0
  private var reconnectJob: Job? = null
  /** Contamination of the last [RECENT_WINDOWS] scored windows, for the signal level. */
  private val recentContamination = ArrayDeque<Boolean>(RECENT_WINDOWS)
  private var autoEyesJob: Job? = null
  /** Ends the sit when a pending [requestStop] runs out; null when no stop is pending. */
  private var stopJob: Job? = null
  /** Whether the sit was already paused when Stop was pressed, so Undo leaves it that way. */
  private var pausedBeforeStop = false
  /** A sit's wait for a dropped headset link, and the loop that retries and decides it. */
  private val linkHold = LinkHold()
  private var linkHoldJob: Job? = null
  /** The Settings preview's own sound, separate from the session's. */
  private var previewAudio: FeedbackAudio? = null

  private fun persistUserSettings() {
    val state = _ui.value
    userSettingsStore.save(
      UserSettings(
        audioEnabled = state.audioEnabled,
        gMaxDb = state.gMaxDb,
        notch50Enabled = state.notch50Enabled,
        recordingEnabled = state.recordingEnabled,
        feedbackMetric = state.feedbackMetric,
        sensitivity = state.sensitivity,
        visibleMetrics = state.visibleMetrics,
        themeMode = state.themeMode,
        fontChoice = state.fontChoice,
        developerOptionsEnabled = state.developerOptionsEnabled,
        practiceScene = state.practiceScene,
        autoEyesMode = rememberedEyesChoice == EyesChoice.AUTO,
        artefactCaptureAfterBaseline = state.artefactCaptureOn,
        soundscape = state.soundscape,
        debugRawLoopOn = state.debugRawLoopEnabled,
        practiceFadeHintSeen = state.practiceFadeHintSeen,
      )
    )
  }

  private val btAdapter: BluetoothAdapter? by lazy {
    val mgr = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    mgr.adapter
  }

  private var client: BluetoothMindWaveClient? = null

  private val eegProcessor = EegProcessor(sampleRateHz = rawSampleRateHz)
  // All internal timing (sample arrival, session clock, calibration) uses elapsedRealtime: monotonic,
  // unaffected by wall-clock changes. Wall-clock time is used only for recorded timestamps.
  private val calibration = CalibrationManager(calibrationSeconds = CALIBRATION_SECONDS, nowMs = SystemClock::elapsedRealtime)
  /** The calibration baseline for this session's mode, or null if calibration produced none. */
  private var sessionBaseline: Calibration? = null
  private val scorer = ScoreModel()
  // Six hours: enough for a whole long session, which the plot can show at once.
  private val metricHistory = MetricHistory(maxSeconds = 6 * 60 * 60, pointsPerSecond = 1)


  private val outputSmoother = OutputSmoother()

  private val artefactPromptOrder = listOf(
    ArtefactPrompt.LOOK_LEFT_RIGHT,
    ArtefactPrompt.LOOK_UP_DOWN,
    ArtefactPrompt.BLINK,
    ArtefactPrompt.EYE_SQUEEZE,
    ArtefactPrompt.JAW_CLENCH,
    ArtefactPrompt.FROWN,
    ArtefactPrompt.RELAX,
  )

  private val sessionStats = SessionStats()

  private var sessionStartMs: Long = 0L
  private var pausedAtMs: Long = 0L
  private var pausedAccumMs: Long = 0L
  private var sessionJob: Job? = null
  private var streamMonitorJob: Job? = null
  private var rawPreviewJob: Job? = null

  private var recorder: SessionRecorder? = null
  private var debugRawReplayJob: Job? = null

  private var lastRawValue = 0
  private var rawCountThisSecond = 0
  private var lastRateTickMs: Long = 0L
  private var lastMeasuredSamplesPerSecond = 0f
  private var lastRawSampleAtMs: Long = 0L
  private var rawPreviewDirty = false

  private var lastAdaptiveCalibrationUpdateMs = 0L
  private var calibrationRawCount = 0
  private var calibrationRawMean = 0.0
  private var calibrationRawM2 = 0.0
  private var secondHalfCuePlayed = false
  private var artefactPromptIndex = 0
  private var artefactPromptStartMs = 0L
  private var artefactCalibrationProfile = ArtefactCalibrationProfile()

  init {
    eegProcessor.setNotchEnabled(_ui.value.notch50Enabled)
    scorer.setArtefactCalibrationProfile(artefactCalibrationProfile)
    if (hasBluetoothConnectPermission()) {
      _ui.update { it.copy(btPermissionGranted = true) }
      refreshBondedDevices()
    }
    refreshRawPreview()
    refreshMetricPlotSeries()
    startStreamMonitor()
    startRawPreviewTicker()
    loadStoredDataInBackground()
    startNotificationBridge()
  }

  /**
   * The session notification's two-way line: its buttons arrive here as commands, and each change it
   * shows (pause, stop pending, a dropped link; not every tick) goes out as a [SessionNotice].
   */
  private fun startNotificationBridge() {
    viewModelScope.launch {
      SessionControl.commands.collect { command ->
        when (command) {
          SessionCommand.PAUSE -> setPaused(true)
          SessionCommand.RESUME -> setPaused(false)
          SessionCommand.STOP -> requestStop()
          SessionCommand.UNDO_STOP -> undoStop()
        }
      }
    }
    viewModelScope.launch {
      _ui
        .map {
          listOf(
            it.sessionRunning,
            it.sessionPaused,
            it.calibrating,
            it.artefactCalibrationState.running,
            it.practiceStartSec != null,
            it.stopUndoUntilMs != null,
            it.linkHoldUntilMs,
          )
        }
        .distinctUntilChanged()
        .collect { SessionControl.publish(synchronized(lock) { sessionNoticeLocked() }) }
    }
  }

  private fun sessionNoticeLocked(): SessionNotice {
    val ui = _ui.value
    if (!ui.sessionRunning) return SessionNotice()
    val now = nowMs()
    val wallNow = System.currentTimeMillis()
    val pausedFor = if (ui.sessionPaused && pausedAtMs > 0L) now - pausedAtMs else 0L
    val elapsedMs = (now - sessionStartMs - pausedAccumMs - pausedFor).coerceAtLeast(0L)
    val capturing = !ui.calibrating && ui.artefactCalibrationState.running
    // Both lead-in phases count down to their end; a pause republishes on resume, so the end moves on.
    val phaseRemainingMs = when {
      ui.calibrating -> calibration.remainingMs()
      capturing -> {
        val promptsLeft = (artefactPromptOrder.size - artefactPromptIndex).coerceAtLeast(0)
        val intoPrompt = if (ui.sessionPaused && pausedAtMs > 0L) pausedAtMs - artefactPromptStartMs else now - artefactPromptStartMs
        (promptsLeft * ARTEFACT_PROMPT_SECONDS * 1000L - intoPrompt).coerceAtLeast(0L)
      }
      else -> null
    }
    return SessionNotice(
      running = true,
      paused = ui.sessionPaused,
      calibrating = ui.calibrating,
      capturing = capturing,
      stopPending = ui.stopUndoUntilMs != null,
      practiceElapsedMs = ui.practiceStartSec?.let { (elapsedMs - it * 1000L).coerceAtLeast(0L) },
      phaseEndsAtWallMs = phaseRemainingMs?.let { wallNow + it },
      atWallMs = wallNow,
      linkHoldEndsAtWallMs = ui.linkHoldUntilMs?.let { wallNow + (it - now) },
    )
  }

  /** Disk reads that would otherwise block the main thread while the app starts. */
  private fun loadStoredDataInBackground() {
    viewModelScope.launch(Dispatchers.IO) {
      val hasRecordedSession = latestSessionDir(ctx) != null
      val loop = debugRawLoopStore.load(rawSampleRateHz * DEBUG_RAW_LOOP_DURATION_SECONDS)
      synchronized(lock) {
        // A loop captured in the meantime is newer than the stored one.
        if (debugRawLoopRecord == null) debugRawLoopRecord = loop
        _ui.update {
          it.copy(
            recordedSessionAvailable = it.recordedSessionAvailable || hasRecordedSession,
            debugRawLoopAvailable = debugRawLoopRecord != null,
          )
        }
        // The loop was the EEG source when the app last ran: play it again, as it was left, unless
        // the user has reached for the headset in the meantime.
        val ui = _ui.value
        if (initialSettings.debugRawLoopOn && ui.developerOptionsEnabled && debugRawLoopRecord != null &&
          !ui.sessionRunning && !ui.connected && !ui.headsetConnecting
        ) {
          setDebugRawLoopEnabled(true)
        }
      }
    }
  }

  private fun hasBluetoothConnectPermission(): Boolean {
    return ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
  }

  fun onPermissionsResult(result: Map<String, Boolean>) {
    val ok = result[Manifest.permission.BLUETOOTH_CONNECT] == true
    _ui.update { it.copy(btPermissionGranted = ok) }
    if (ok) refreshBondedDevices()
  }

  fun refreshBondedDevices() {
    val adapter = btAdapter
    if (adapter == null) {
      _ui.update { it.copy(connectionError = ctx.getString(R.string.bt_error_unavailable)) }
      return
    }
    if (!_ui.value.btPermissionGranted) return
    // A refresh is the user's way to retry, so it replaces any earlier message.
    val offMessage = if (adapter.isEnabled) null else ctx.getString(R.string.bt_error_off)
    _ui.update { it.copy(connectionError = offMessage) }

    val bonded = try {
      adapter.bondedDevices?.map {
        BondedDevice(mac = it.address, display = "${it.name ?: "Unknown"} (${it.address})")
      } ?: emptyList()
    } catch (e: SecurityException) {
      Log.w(TAG, "Bluetooth permission missing while listing bonded devices", e)
      emptyList()
    }

    val remembered = deviceSelectionStore.load()
    _ui.update { state ->
      state.copy(
        bondedDevices = bonded,
        selectedDeviceMac = resolveSelectedDeviceMac(
          current = state.selectedDeviceMac,
          remembered = remembered,
          bonded = bonded.map { it.mac },
        ),
      )
    }
  }

  fun selectDevice(mac: String) {
    _ui.update { it.copy(selectedDeviceMac = mac) }
    deviceSelectionStore.save(mac)
  }

  private fun nowMs(): Long = SystemClock.elapsedRealtime()

  /**
   * The Eyes control. Outside a sit: the choice the next sit starts with, remembered. During a sit:
   * that sit's choice only; Open or Closed switches now, scoring against the matching baseline from
   * then on, and Auto follows the app's visibility again. Ignored while calibrating, which records
   * both states itself.
   */
  fun setEyesChoice(choice: EyesChoice) = synchronized(lock) {
    val ui = _ui.value
    if (!ui.sessionRunning) {
      rememberedEyesChoice = choice
      choice.fixedMode?.let { mode ->
        sessionModeStore.save(mode)
        _ui.update { it.copy(sessionMode = mode) }
      }
      _ui.update { it.copy(eyesChoice = choice) }
      persistUserSettings()
      return@synchronized
    }
    // On hold while calibrating, and while a stop can be undone: the sit card dims the row then.
    if (ui.calibrating || ui.stopUndoUntilMs != null) return@synchronized
    _ui.update { it.copy(eyesChoice = choice) }
    choice.fixedMode?.let { switchSessionMode(it, automatic = false) }
    scheduleAutoEyesMode()
  }

  /** Called by the activity when the app comes on screen or leaves it (including the screen going off). */
  fun onAppVisibilityChanged(visible: Boolean) = synchronized(lock) {
    appVisible = visible
    // The preview has no session service behind it: off screen, Android treats the app as a cached
    // background app, confines it to the little cores and starves its audio (it breaks up badly,
    // worst while a screen recorder competes). So the preview only plays while the app is visible.
    if (!visible) stopSoundPreview()
    // Back from Android's Bluetooth settings with no headset listed: pick up a newly paired one
    // without a Refresh. Only then, so a connect error on screen is not wiped by a glance away.
    val state = _ui.value
    if (visible && state.btPermissionGranted && state.bondedDevices.isEmpty() && !state.sessionRunning) {
      refreshBondedDevices()
    }
    scheduleAutoEyesMode()
  }

  /**
   * With automatic eyes mode, a running session follows the app's visibility: eyes open on screen,
   * eyes closed off screen, once the change has lasted [AUTO_EYES_DELAY_MS] (a glance doesn't count).
   * Called with [lock] held.
   */
  private fun scheduleAutoEyesMode() {
    autoEyesJob?.cancel()
    autoEyesJob = null
    val ui = _ui.value
    if (ui.eyesChoice != EyesChoice.AUTO || !ui.sessionRunning || ui.calibrating) return
    val target = if (appVisible) SessionMode.EYES_OPEN else SessionMode.EYES_CLOSED
    if (ui.sessionMode == target) return
    autoEyesJob = viewModelScope.launch {
      delay(AUTO_EYES_DELAY_MS)
      synchronized(lock) {
        val stillWanted = if (appVisible) SessionMode.EYES_OPEN else SessionMode.EYES_CLOSED
        if (stillWanted == target) switchSessionMode(target, automatic = true)
      }
    }
  }

  /**
   * Switches a running session's eyes state: the score uses that state's calibration baseline (and
   * its own adaptive pool) from the next window. Not during calibration, which records both states
   * itself. Called with [lock] held.
   */
  private fun switchSessionMode(mode: SessionMode, automatic: Boolean) {
    val ui = _ui.value
    if (!ui.sessionRunning || ui.calibrating || ui.sessionMode == mode) return
    sessionBaseline = calibration.baselineFor(mode)
    val baseline = calibration.buildAdaptiveCalibration(prior = sessionBaseline, mode = mode) ?: sessionBaseline
    // No baseline for this state yet: score uncalibrated (neutral) rather than against the other state's.
    if (baseline != null) scorer.setCalibration(baseline) else scorer.clearCalibration()
    _ui.update { it.copy(sessionMode = mode, baselineProvisional = baseline == null) }
    writeRecorderSafely {
      it.appendMeta(
        mapOf(
          "eyes_mode_switch" to "${System.currentTimeMillis()} ${mode.storageValue} ${if (automatic) "auto" else "manual"}",
        )
      )
    }
  }

  fun setPracticeScene(kind: PracticeSceneKind) {
    _ui.update { it.copy(practiceScene = kind) }
    persistUserSettings()
  }

  /** Writes what the current Practice scene reported to practice_events.csv, if recording. */
  fun recordPracticeEvents(kind: PracticeSceneKind, events: List<SceneEvent>) {
    // Called from a scene's frame loop: the file write (and the lock the Bluetooth reader holds per
    // window) stay off the main thread. One writer at a time keeps the rows in order.
    val atWallMs = System.currentTimeMillis()
    val generation = _practiceGeneration.value
    viewModelScope.launch(practiceEventsDispatcher) {
      synchronized(lock) {
        // Events from a session that has since ended belong to no recording.
        if (_practiceGeneration.value != generation || !_ui.value.sessionRunning) return@synchronized
        writeRecorderSafely { recorder ->
          events.forEach { recorder.appendPracticeEvent(atWallMs, kind.storageValue, it.name, it.value) }
        }
      }
    }
  }

  private val practiceEventsDispatcher = Dispatchers.IO.limitedParallelism(1)

  fun selectTab(tab: AppTab) {
    if (tab != AppTab.SETTINGS) stopSoundPreview()
    _ui.update { it.copy(selectedTab = tab) }
  }

  /** The user's connect: allows a couple of quiet reconnects if the fresh link drops early. */
  fun connect() {
    earlyDropRetriesLeft = EARLY_DROP_RETRIES
    connectAttempt()
  }

  private fun connectAttempt() {
    if (_ui.value.connected || _ui.value.headsetConnecting || _ui.value.debugRawLoopEnabled) return
    val mac = _ui.value.selectedDeviceMac ?: return
    val adapter = btAdapter
    if (adapter == null) {
      _ui.update { it.copy(connectionError = ctx.getString(R.string.bt_error_unavailable)) }
      return
    }
    if (!adapter.isEnabled) {
      _ui.update { it.copy(connectionError = ctx.getString(R.string.bt_error_off)) }
      return
    }
    val device = try {
      adapter.getRemoteDevice(mac)
    } catch (e: IllegalArgumentException) {
      Log.w(TAG, "Invalid Bluetooth address $mac", e)
      _ui.update { it.copy(connectionError = ctx.getString(R.string.bt_error_invalid_address)) }
      return
    }
    deviceSelectionStore.save(mac)

    val newClient = BluetoothMindWaveClient(device)
    synchronized(lock) {
      client?.close()
      client = newClient
      resetStreamTracking()
    }
    _ui.update {
      it.copy(
        headsetConnecting = true,
        connectionError = null,
        connected = false,
        eegStreamStatus = EegStreamStatus.DISCONNECTED,
        eegStreamReady = false,
        streamStallMs = 0,
        samplesPerSecond = 0f,
        batteryPercent = null,
      )
    }

    // Callbacks from a client we have since replaced or closed are ignored, so a late disconnect from
    // an old socket can never reset the state of a newer connection attempt.
    newClient.connect(
      onConnected = {
        synchronized(lock) {
          if (client !== newClient) return@synchronized
          connectedAtMs = nowMs()
          _ui.update {
            it.copy(
              headsetConnecting = false,
              connected = true,
              eegStreamStatus = EegStreamStatus.WAITING_FOR_RAW,
              eegStreamReady = false,
            )
          }
        }
      },
      onDisconnected = { error ->
        synchronized(lock) {
          if (client !== newClient) return@synchronized
          if (error != null) Log.w(TAG, "Headset connection ended", error)
          // A headset just switched on (or re-attaching after a stale link) is idle at first; the phone
          // then puts the link into power-saving mode, which the MindWave doesn't survive, and the link
          // drops within seconds. Reconnecting then works, so do it quietly instead of failing.
          val earlyDrop = connectedAtMs > 0L && nowMs() - connectedAtMs < EARLY_DROP_WINDOW_MS
          if (earlyDrop && earlyDropRetriesLeft > 0 && !_ui.value.sessionRunning) {
            earlyDropRetriesLeft--
            Log.i(TAG, "Fresh headset link dropped early; reconnecting ($earlyDropRetriesLeft retries left)")
            client = null
            connectedAtMs = 0L
            resetStreamTracking()
            _ui.update {
              it.copy(
                headsetConnecting = false,
                connected = false,
                eegStreamStatus = EegStreamStatus.DISCONNECTED,
                eegStreamReady = false,
              )
            }
            reconnectJob = viewModelScope.launch {
              delay(EARLY_DROP_RECONNECT_DELAY_MS)
              _ui.update { it.copy(headsetConnecting = false) }
              connectAttempt()
            }
            _ui.update { it.copy(headsetConnecting = true, connectionError = null) }
            return@synchronized
          }
          connectedAtMs = 0L
          val wasConnected = _ui.value.connected
          client = null
          cancelDebugRawLoopCaptureLocked()
          resetStreamTracking()
          // A sit isn't ended by a dropped link: it is held, paused, while the app reconnects, and
          // ends only if the link stays away for a minute. A reconnect that fails keeps the hold.
          if (_ui.value.sessionRunning && (wasConnected || linkHold.holding)) {
            holdSitForLinkLocked()
            return@synchronized
          }
          val message = ctx.getString(if (wasConnected) R.string.bt_error_connection_lost else R.string.bt_error_connect_failed)
          stopSessionLocked()
          _ui.update {
            it.copy(
              headsetConnecting = false,
              connectionError = message,
              connected = false,
              eegStreamStatus = EegStreamStatus.DISCONNECTED,
              eegStreamReady = false,
              streamStallMs = 0,
              samplesPerSecond = 0f,
              batteryPercent = null,
            )
          }
        }
      },
      onData = { data ->
        synchronized(lock) {
          if (client === newClient) handleThinkGearData(data)
        }
      },
    )
  }

  fun disconnect() = synchronized(lock) {
    reconnectJob?.cancel()
    reconnectJob = null
    earlyDropRetriesLeft = 0
    connectedAtMs = 0L
    cancelDebugRawLoopCaptureLocked()
    stopSessionLocked()
    client?.close()
    client = null
    resetStreamTracking()
    _ui.update {
      it.copy(
        headsetConnecting = false,
        connected = false,
        eegStreamStatus = EegStreamStatus.DISCONNECTED,
        eegStreamReady = false,
        streamStallMs = 0,
        samplesPerSecond = 0f,
        batteryPercent = null,
      )
    }
  }

  /**
   * [mode] is the eyes state for this session only (Practice uses eyes open); null starts as the
   * remembered Eyes choice says (Auto starts open, the app being on screen). It is never saved.
   */
  fun startSession(mode: SessionMode? = null) {
    stopSoundPreview()
    synchronized(lock) {
      if (_ui.value.sessionRunning || !_ui.value.eegStreamReady) return

      eegProcessor.reset()
      eegProcessor.setNotchEnabled(_ui.value.notch50Enabled)
      // Calibrate the eyes state the session will use first, so a skip after that half is enough.
      // The session starts in that state too, so calibration finishes with its baseline.
      val firstHalf = mode ?: rememberedEyesChoice.startingState(appVisible)
      // The sit's own choice: the remembered one, unless a fixed state was overridden for this sit
      // (Practice starting open), so the Eyes control shows the state really in use. Auto stays Auto.
      val sitEyesChoice = if (rememberedEyesChoice == EyesChoice.AUTO) EyesChoice.AUTO else EyesChoice.of(firstHalf)
      calibration.reset(firstHalf)
      val firstPhase = calibrationPhaseOf(firstHalf)
      scorer.reset()
      artefactCalibrationProfile = ArtefactCalibrationProfile()
      scorer.setArtefactCalibrationProfile(artefactCalibrationProfile)
      eegProcessor.setPersonalBlinkAmplitude(0f)
      recentContamination.clear()
      metricHistory.reset()
      resetRawCalibrationStats()
      outputSmoother.reset()
      neuroAdapter.reset()
      _neuroInput.value = null
      calibration.resetArtefactCapture()
      sessionBaseline = null

      sessionStats.reset()
      lastAdaptiveCalibrationUpdateMs = 0L
      secondHalfCuePlayed = false
      artefactPromptIndex = 0
      artefactPromptStartMs = 0L

      sessionStartMs = nowMs()
      pausedAtMs = 0L
      pausedAccumMs = 0L

      if (!_ui.value.plotSettings.getValue(PlotType.RAW).isUserLocked) {
        val (yMin, yMax) = PlotMath.defaultRawRange()
        updatePlotSettings(
          type = PlotType.RAW,
          newSettings = _ui.value.plotSettings.getValue(PlotType.RAW).copy(
            yMin = yMin,
            yMax = yMax,
            isUserLocked = false,
          ),
          persist = true,
        )
      }

      recorder = if (_ui.value.recordingEnabled) startRecorderOrNull() else null
      _ui.update {
        it.copy(
          lastRecordingPath = recorder?.sessionDir?.absolutePath,
          recordingActive = recorder != null,
          pausedByAudioFocus = false,
        )
      }

      _ui.update {
        it.copy(
          sessionRunning = true,
          sessionPaused = false,
          stopUndoUntilMs = null,
          sessionMode = firstHalf,
          eyesChoice = sitEyesChoice,
          calibrating = true,
          calibrationPhase = firstPhase,
          calibrationInstruction = calibrationInstructionFor(firstPhase, calibration.calibrationSeconds),
          calibrationRemainingSec = calibration.calibrationSeconds,
          artefactCalibrationState = ArtefactCalibrationUiState(),
          baselineProvisional = false,
          baselineDrowsy = false,
          sessionElapsedSec = 0,
          practiceStartSec = null,
          meditationProxy = 0f,
          settledness = 0f,
          control = 0f,
          alertness = 0f,
          sinkingScore = 0f,
          artefactScore = 0f,
          qualityConfidence = 0f,
          driftScore = 0f,
          mindWanderingScore = 0f,
          frontalTension = 0f,
          displayedStateLabel = StateLabel.UNCERTAIN,
          driftTermZTheta = 0f,
          driftTermZAlpha = 0f,
          driftTermZBetaLow = 0f,
          driftTermZAlphaCentroid = 0f,
          driftTermDrift = 0f,
          driftTermMindWandering = 0f,
          driftTermSinking = 0f,
          driftTermSettled = 0f,
          avgMeditationProxy = 0f,
          timeMeditationProxyOver80Seconds = 0,
          hasScore = false,
          sessionSummary = null,
          audioRunning = feedbackAudio.isActive && it.audioEnabled,
          audioMuted = true,
          metricPlotSeries = emptyMap(),
          rawPlotOffsetSeconds = 0,
          metricPlotOffsetSeconds = 0,
        )
      }

      refreshRawPreview()
      refreshMetricPlotSeries()
      ensureSessionAudioEngine(fadeIn = false)
      syncFeedbackAudioState()
    }

    // Reached only when the session actually started (the guard above returns from startSession).
    SessionKeepAliveService.start(ctx)
    _practiceGeneration.update { it + 1 }

    sessionJob?.cancel()
    sessionJob = viewModelScope.launch(Dispatchers.Default) {
      while (_ui.value.sessionRunning) {
        synchronized(lock) { tickSession(nowMs()) }
        delay(200)
      }
    }
  }

  private fun tickSession(now: Long) {
    if (!_ui.value.sessionRunning) return
    val elapsedMs = now - sessionStartMs - pausedAccumMs - if (_ui.value.sessionPaused) (now - pausedAtMs) else 0L
    val elapsedSec = (elapsedMs / 1000L).toInt().coerceAtLeast(0)

    if (_ui.value.calibrating) {
      val rem = calibration.remainingSeconds()
      val phase = calibrationPhaseOf(calibration.currentPhase())
      // A chime marks the switch to the second half, whichever way round: the eyes may be closed.
      if (calibration.currentPhase() != calibration.firstHalf && !secondHalfCuePlayed) {
        secondHalfCuePlayed = true
        playCalibrationCue()
      }
      _ui.update {
        it.copy(
          calibrationRemainingSec = rem,
          calibrationPhase = phase,
          calibrationInstruction = calibrationInstructionFor(phase, rem),
          sessionElapsedSec = elapsedSec,
        )
      }
      // Finish when the timer runs out even if a stalled stream left too few windows: the half
      // matching the session then yields no baseline, and scoring continues on a provisional one
      // instead of the countdown sitting at 0 s.
      if (rem <= 0) {
        finishCleanCalibration(now)
      }
    } else if (_ui.value.artefactCalibrationState.running) {
      updateArtefactCaptureUi(now, elapsedSec)
    } else {
      _ui.update { it.copy(sessionElapsedSec = elapsedSec) }
    }
  }

  /** Ends the sit now, with no chance to undo: for code paths and tests. The Stop button uses [requestStop]. */
  fun stopSession() = synchronized(lock) { stopSessionLocked() }

  /**
   * The Stop button: the sit pauses at once (the sound fades, the scene stills) and ends after
   * [STOP_UNDO_MS] unless [undoStop] comes first, so a stray tap cannot end a long sit.
   */
  fun requestStop() = synchronized(lock) {
    val ui = _ui.value
    if (!ui.sessionRunning || ui.stopUndoUntilMs != null) return@synchronized
    pausedBeforeStop = ui.sessionPaused
    if (!ui.sessionPaused) pauseLocked()
    _ui.update { it.copy(stopUndoUntilMs = nowMs() + STOP_UNDO_MS) }
    stopJob = viewModelScope.launch {
      delay(STOP_UNDO_MS)
      synchronized(lock) {
        stopJob = null
        if (_ui.value.stopUndoUntilMs != null) stopSessionLocked()
      }
    }
  }

  /** Takes back a pending [requestStop]: the sit carries on, paused only if it was paused before. */
  fun undoStop() = synchronized(lock) {
    if (_ui.value.stopUndoUntilMs == null) return@synchronized
    stopJob?.cancel()
    stopJob = null
    _ui.update { it.copy(stopUndoUntilMs = null) }
    if (!pausedBeforeStop && _ui.value.sessionRunning) resumeLocked()
  }

  /** Closes the drowsy-baseline note shown after a calibration that measured slow alpha. */
  fun dismissBaselineDrowsyNotice() = synchronized(lock) {
    _ui.update { it.copy(baselineDrowsy = false) }
  }

  /**
   * Starts the session over, so its baseline is calibrated afresh: for the note that says the
   * current baseline is too drowsy to score sinking against. The interrupted sit gets no summary.
   */
  fun recalibrateBaseline() {
    stopSession()
    dismissSessionSummary()
    startSession()
  }

  /** Closes the end-of-sit card. */
  fun dismissSessionSummary() {
    _ui.update { it.copy(sessionSummary = null) }
  }

  private fun stopSessionLocked() {
    // The closing card, for a sit long enough to have one.
    val ran = _ui.value.sessionRunning
    // Practice time: from the first scored window, so the baseline and the artefact capture don't
    // count as practice. Pauses are already left out. The same count the sit card's clock shows.
    val practiced = _ui.value.practiceElapsedSec ?: 0
    // Only for a sit with enough practice after calibration to say something about.
    val summary = if (ran && practiced >= SUMMARY_MIN_SECONDS && _ui.value.hasScore) {
      SessionSummary(
        durationSec = practiced,
        settledSec = sessionStats.secondsSettled,
        returns = sessionStats.returns,
        avgMeditationProxy = _ui.value.avgMeditationProxy,
      )
    } else {
      null
    }
    sessionJob?.cancel()
    sessionJob = null
    stopJob?.cancel()
    stopJob = null
    linkHoldJob?.cancel()
    linkHoldJob = null
    linkHold.clear()
    if (_ui.value.sessionRunning) SessionKeepAliveService.stop(ctx)

    BellSoundPlayer.stopTask()
    shutdownAudioEngine()

    if (recorder != null) {
      writeRecorderSafely {
        it.appendMeta(sessionEndMetadata(endedAtWallMs = System.currentTimeMillis(), durationMs = nowMs() - sessionStartMs))
      }
      recorder?.stop()
      _ui.update { it.copy(recordedSessionAvailable = true) }
    }
    recorder = null
    _neuroInput.value = null
    autoEyesJob?.cancel()
    autoEyesJob = null
    calibration.resetArtefactCapture()
    secondHalfCuePlayed = false
    artefactPromptIndex = 0
    artefactPromptStartMs = 0L

    _ui.update {
      it.copy(
        sessionRunning = false,
        sessionPaused = false,
        stopUndoUntilMs = null,
        linkHoldUntilMs = null,
        pausedByAudioFocus = false,
        // Switches during the session don't change the remembered starting state or choice.
        sessionMode = sessionModeStore.load(),
        eyesChoice = rememberedEyesChoice,
        recordingActive = false,
        calibrating = false,
        calibrationPhase = null,
        calibrationInstruction = "",
        calibrationRemainingSec = 0,
        artefactCalibrationState = ArtefactCalibrationUiState(),
        baselineProvisional = false,
        baselineDrowsy = false,
        sessionElapsedSec = 0,
        practiceStartSec = null,
        hasScore = false,
        sessionSummary = summary ?: it.sessionSummary,
        audioRunning = false,
        audioMuted = true,
      )
    }
  }

  fun togglePause() = synchronized(lock) {
    // While a stop is pending, Undo is the only way back.
    if (!_ui.value.sessionRunning || _ui.value.stopUndoUntilMs != null) return@synchronized
    // Nothing to resume into while the headset is away: the sit resumes by itself when it returns.
    if (linkHold.holding && _ui.value.sessionPaused) return@synchronized
    if (_ui.value.sessionPaused) resumeLocked() else pauseLocked()
  }

  /**
   * Pause or Resume as a state, not a toggle: for the notification, whose button may be a moment
   * behind the app's own.
   */
  private fun setPaused(paused: Boolean) = synchronized(lock) {
    if (!_ui.value.sessionRunning || _ui.value.stopUndoUntilMs != null) return@synchronized
    if (paused != _ui.value.sessionPaused) togglePause()
  }

  /** Another app took the audio output: pause, as if the user pressed Pause. They resume manually. */
  private fun onAudioFocusLost() = synchronized(lock) {
    if (!_ui.value.sessionRunning || _ui.value.sessionPaused) return@synchronized
    pauseLocked()
    _ui.update { it.copy(pausedByAudioFocus = true) }
  }

  /**
   * The link dropped during a sit: pause it (unless it already was), chime so a sitter with closed
   * eyes knows, and start retrying. A further drop while held only updates the headset state.
   */
  private fun holdSitForLinkLocked() {
    if (!linkHold.holding) {
      if (linkHold.drop(nowMs(), alreadyPaused = _ui.value.sessionPaused)) pauseLocked()
      playCalibrationCue()
      writeRecorderSafely { it.appendMeta(mapOf("link_lost" to "${System.currentTimeMillis()}")) }
      startLinkHoldWatchLocked()
    }
    _ui.update {
      it.copy(
        headsetConnecting = false,
        connected = false,
        connectionError = null,
        eegStreamStatus = EegStreamStatus.DISCONNECTED,
        eegStreamReady = false,
        streamStallMs = 0,
        samplesPerSecond = 0f,
        batteryPercent = null,
        linkHoldUntilMs = linkHold.endsAtMs,
      )
    }
  }

  /** Retries the saved headset every few seconds until the stream is back or the minute is up. */
  private fun startLinkHoldWatchLocked() {
    linkHoldJob?.cancel()
    linkHoldJob = viewModelScope.launch {
      var lastAttemptMs = 0L
      while (true) {
        delay(LINK_HOLD_POLL_MS)
        val settled = synchronized(lock) {
          val ui = _ui.value
          val now = nowMs()
          when {
            !ui.sessionRunning || !linkHold.holding -> true
            ui.connected && ui.eegStreamReady -> {
              linkBackLocked()
              true
            }
            linkHold.expired(now) -> {
              writeRecorderSafely { it.appendMeta(mapOf("link_hold_expired" to "${System.currentTimeMillis()}")) }
              linkHoldJob = null
              stopSessionLocked()
              _ui.update { it.copy(connectionError = ctx.getString(R.string.bt_error_connection_lost_sit_ended)) }
              true
            }
            else -> {
              if (!ui.connected && !ui.headsetConnecting && now - lastAttemptMs >= LINK_RETRY_MS) {
                lastAttemptMs = now
                connectAttempt()
              }
              false
            }
          }
        }
        if (settled) break
      }
    }
  }

  /** The stream is back: chime, and carry on the sit if the drop is what paused it. */
  private fun linkBackLocked() {
    linkHoldJob = null
    val back = linkHold.linkBack()
    writeRecorderSafely { it.appendMeta(mapOf("link_restored" to "${System.currentTimeMillis()}")) }
    playCalibrationCue()
    _ui.update { it.copy(linkHoldUntilMs = null) }
    if (back == LinkHold.Return.RESUME) {
      // Stop was pressed while waiting: leave the ending to its Undo, which now carries the sit on.
      if (_ui.value.stopUndoUntilMs != null) pausedBeforeStop = false
      else if (_ui.value.sessionPaused) resumeLocked()
    }
  }

  private fun pauseLocked() {
    pausedAtMs = nowMs()
    // Calibration and the artefact prompts are timed tasks; their clocks stop while paused.
    calibration.pause()
    // An artefact task's ticks or held tone must not run on while its clock is stopped.
    BellSoundPlayer.stopTask()
    _ui.update { it.copy(sessionPaused = true, audioMuted = true) }
    syncFeedbackAudioState()
  }

  private fun resumeLocked() {
    val now = nowMs()
    // Focus may have gone to another app while paused; take it back for the feedback noise.
    feedbackAudio.reacquireFocus()
    val pausedForMs = (now - pausedAtMs).coerceAtLeast(0L)
    pausedAccumMs += pausedForMs
    pausedAtMs = 0L
    calibration.resume()
    if (_ui.value.artefactCalibrationState.running) artefactPromptStartMs += pausedForMs
    // The paused stretch must not count towards "time over 80%".
    sessionStats.markGap()
    _ui.update {
      it.copy(sessionPaused = false, pausedByAudioFocus = false, rawPlotOffsetSeconds = 0, metricPlotOffsetSeconds = 0)
    }
    refreshRawPreview()
    refreshMetricPlotSeries()
    syncFeedbackAudioState()
  }

  fun toggleVisibleMetric(type: PlotType) = synchronized(lock) {
    if (type == PlotType.RAW) return@synchronized
    val next = LinkedHashSet(_ui.value.visibleMetrics)
    if (next.contains(type)) {
      // Keep at least one line drawn: a chosen line without a chip doesn't count.
      if (_ui.value.shownMetrics.size > 1 || type !in _ui.value.shownMetrics) next.remove(type)
    } else {
      next.add(type)
    }
    _ui.update { it.copy(visibleMetrics = next) }
    persistUserSettings()
    refreshMetricPlotSeries()
  }

  fun focusMetricInfo(type: PlotType) {
    _ui.update { it.copy(selectedMetricInfo = type) }
  }

  /** Opens or folds the Dashboard's other measures; their chosen lines come and go with them. */
  fun setOtherMetricsOpen(value: Boolean) = synchronized(lock) {
    _ui.update { it.copy(otherMetricsOpen = value) }
    refreshMetricPlotSeries()
  }

  fun setSensitivity(value: SensitivityLevel) = synchronized(lock) {
    _ui.update { it.copy(sensitivity = value) }
    persistUserSettings()
  }

  fun setFeedbackMetric(value: PlotType) = synchronized(lock) {
    if (!rewardSelectableMetrics().contains(value)) return@synchronized
    _ui.update {
      it.copy(
        feedbackMetric = value,
        selectedMetricInfo = value,
      )
    }
    persistUserSettings()
    refreshMetricPlotSeries()
  }

  fun setAudioEnabled(value: Boolean) = synchronized(lock) {
    if (!value) stopSoundPreview()
    _ui.update { it.copy(audioEnabled = value) }
    persistUserSettings()
    if (!value) {
      shutdownAudioEngine()
      _ui.update { it.copy(audioRunning = false, audioMuted = true) }
    } else {
      ensureSessionAudioEngine(fadeIn = true)
      syncFeedbackAudioState()
    }
  }

  /** Soundscape tuning; the running synth picks it up with the next scored window. */
  fun setSoundscape(value: SoundscapeSettings) {
    _ui.update { it.copy(soundscape = value) }
    persistUserSettings()
    refreshSoundPreview()
  }

  fun setGMaxDb(value: Int) {
    _ui.update { it.copy(gMaxDb = value.coerceIn(-30, 0)) }
    persistUserSettings()
    refreshSoundPreview()
  }

  /** Takes effect from the next session. */
  fun setRecordingEnabled(value: Boolean) {
    _ui.update { it.copy(recordingEnabled = value) }
    persistUserSettings()
  }

  /** Turning developer options off also leaves debug replay and any capture in progress. */
  fun setDeveloperOptionsEnabled(value: Boolean) = synchronized(lock) {
    if (!value) {
      cancelDebugRawLoopCaptureLocked()
      if (_ui.value.debugRawLoopEnabled && !_ui.value.sessionRunning) setDebugRawLoopEnabled(false)
    }
    _ui.update { it.copy(developerOptionsEnabled = value) }
    persistUserSettings()
    // Developer options add or take away the other measures' fold, and their lines with it.
    refreshMetricPlotSeries()
  }

  fun setThemeMode(value: ThemeMode) {
    _ui.update { it.copy(themeMode = value) }
    persistUserSettings()
  }

  fun setFontChoice(value: FontChoice) {
    _ui.update { it.copy(fontChoice = value) }
    persistUserSettings()
  }

  /**
   * Zips the most recent recorded session for sharing, off the main thread. Returns null if there is
   * none or zipping failed. The UI disables sharing while a session is being recorded, so a
   * half-written session is never offered.
   */
  suspend fun exportLatestSession(): File? = withContext(Dispatchers.IO) {
    val dir = latestSessionDir(ctx) ?: return@withContext null
    try {
      zipSessionForSharing(ctx, dir)
    } catch (e: Exception) {
      Log.e(TAG, "Could not export session ${dir.name}", e)
      null
    }
  }

  fun startDebugRawLoopCapture() = synchronized(lock) {
    if (_ui.value.debugRawLoopEnabled || _ui.value.debugRawLoopCapturing) return@synchronized
    if (!_ui.value.connected || !_ui.value.eegStreamReady) return@synchronized
    debugRawLoopCapture.reset()
    _ui.update {
      it.copy(
        debugRawLoopCapturing = true,
        debugRawLoopCapturedSeconds = 0,
      )
    }
  }

  fun cancelDebugRawLoopCapture() = synchronized(lock) { cancelDebugRawLoopCaptureLocked() }

  private fun cancelDebugRawLoopCaptureLocked() {
    if (!_ui.value.debugRawLoopCapturing) return
    debugRawLoopCapture.reset()
    _ui.update {
      it.copy(
        debugRawLoopCapturing = false,
        debugRawLoopCapturedSeconds = 0,
      )
    }
  }

  fun setDebugRawLoopEnabled(value: Boolean) = synchronized(lock) {
    if (_ui.value.sessionRunning || value == _ui.value.debugRawLoopEnabled) return@synchronized

    if (value) {
      val loopRecord = debugRawLoopRecord ?: return@synchronized
      cancelDebugRawLoopCaptureLocked()
      if (_ui.value.connected || _ui.value.headsetConnecting) {
        disconnect()
      }
      eegProcessor.reset()
      metricHistory.reset()
      refreshRawPreview()
      refreshMetricPlotSeries()
      resetStreamTracking()
      _ui.update {
        it.copy(
          debugRawLoopEnabled = true,
          // A failed headset connect no longer applies once the loop is the source; left in place it
          // kept the Headset card open, warning under a working stream.
          connectionError = null,
          poorSignal = loopRecord.metadata.poorSignal,
          attention = loopRecord.metadata.attention,
          meditation = loopRecord.metadata.meditation,
          eegStreamStatus = EegStreamStatus.WAITING_FOR_RAW,
          eegStreamReady = false,
          samplesPerSecond = 0f,
          streamStallMs = 0L,
          rawPlotOffsetSeconds = 0,
          metricPlotOffsetSeconds = 0,
        )
      }
      startDebugRawReplay(loopRecord.samples)
      persistUserSettings()
      return@synchronized
    }

    stopDebugRawReplay()
    resetStreamTracking()
    _ui.update {
      it.copy(
        debugRawLoopEnabled = false,
        poorSignal = if (it.connected) it.poorSignal else 255,
        attention = if (it.connected) it.attention else 0,
        meditation = if (it.connected) it.meditation else 0,
        eegStreamStatus = EegStreamStatus.DISCONNECTED,
        eegStreamReady = false,
        samplesPerSecond = 0f,
        streamStallMs = 0L,
        rawPlotOffsetSeconds = 0,
        metricPlotOffsetSeconds = 0,
      )
    }
    persistUserSettings()
    refreshRawPreview()
    refreshMetricPlotSeries()
  }

  fun panRawPlotBy(deltaSeconds: Int) = synchronized(lock) {
    if (!canPanPlots()) return@synchronized
    val current = _ui.value.rawPlotOffsetSeconds
    val maxOffset = eegProcessor.maxRawHistoryOffsetSeconds(_ui.value.plotSettings.getValue(PlotType.RAW).windowSeconds)
    _ui.update { it.copy(rawPlotOffsetSeconds = (current + deltaSeconds).coerceIn(0, maxOffset)) }
    refreshRawPreview()
  }

  fun panMetricPlotBy(deltaSeconds: Int) = synchronized(lock) {
    // The metric plot can be scrolled during a session too (it then stays on that stretch).
    val windowSeconds = effectiveMetricWindowSeconds()
    val maxOffset = _ui.value.shownMetrics.maxOfOrNull { metricHistory.maxOffsetSeconds(it, windowSeconds) } ?: 0
    _ui.update { it.copy(metricPlotOffsetSeconds = (it.metricPlotOffsetSeconds + deltaSeconds).coerceIn(0, maxOffset)) }
    refreshMetricPlotSeries()
  }

  /** The metric plot's window in seconds; "whole session" is everything recorded so far. */
  private fun effectiveMetricWindowSeconds(): Int {
    val window = _ui.value.plotSettings.getValue(PlotType.MEDITATION_PROXY).windowSeconds
    return if (window == WHOLE_SESSION_WINDOW) metricHistory.lengthSeconds().coerceAtLeast(2) else window
  }

  fun resetRawPlotToLatest() = synchronized(lock) {
    _ui.update { it.copy(rawPlotOffsetSeconds = 0) }
    refreshRawPreview()
  }

  fun resetMetricPlotToLatest() = synchronized(lock) {
    _ui.update { it.copy(metricPlotOffsetSeconds = 0) }
    refreshMetricPlotSeries()
  }

  fun setNotch50Enabled(value: Boolean) = synchronized(lock) {
    eegProcessor.setNotchEnabled(value)
    _ui.update { it.copy(notch50Enabled = value) }
    persistUserSettings()
  }

  fun setMetricWindowSeconds(seconds: Int) = synchronized(lock) {
    val normalized = METRIC_WINDOW_OPTIONS.minBy { option -> kotlin.math.abs(option - seconds) }
    val updated = _ui.value.plotSettings.mapValues { (type, settings) ->
      if (type == PlotType.RAW) settings else settings.copy(windowSeconds = normalized)
    }
    _ui.update { it.copy(plotSettings = updated) }
    for ((type, settings) in updated) {
      plotSettingsStore.save(type, settings)
    }
    refreshMetricPlotSeries()
  }

  /**
   * Whether each sit runs the artefact capture straight after its baseline. Chosen before the sit and
   * remembered; a change during a sit applies when its baseline ends, if it has not yet.
   */
  fun setArtefactCaptureOn(on: Boolean) = synchronized(lock) {
    _ui.update { it.copy(artefactCaptureOn = on) }
    persistUserSettings()
  }

  /** The one-time hint over a scene ("Tap to show the controls") has shown; it won't again. */
  fun markPracticeFadeHintSeen() = synchronized(lock) {
    if (_ui.value.practiceFadeHintSeen) return@synchronized
    _ui.update { it.copy(practiceFadeHintSeen = true) }
    persistUserSettings()
  }

  /** Starts the guided artefact capture. Called with [lock] held, when the baseline ends. */
  private fun startArtefactCaptureLocked() {
    calibration.resetArtefactCapture()
    artefactPromptIndex = 0
    artefactPromptStartMs = nowMs()
    playArtefactCue()
    _ui.update {
      it.copy(
        artefactCalibrationState = ArtefactCalibrationUiState(
          running = true,
          prompt = artefactPromptOrder.first(),
          promptLabel = artefactPromptLabel(artefactPromptOrder.first()),
          remainingSec = ARTEFACT_PROMPT_SECONDS,
        ),
        selectedMetricInfo = PlotType.ARTEFACT_SCORE,
      )
    }
    syncFeedbackAudioState()
  }

  /**
   * Stops a running artefact capture. What it gathered is dropped: the sit keeps the default blink
   * and muscle thresholds.
   */
  fun cancelArtefactCapture() = synchronized(lock) {
    if (!_ui.value.artefactCalibrationState.running) return@synchronized
    BellSoundPlayer.stopTask()
    calibration.resetArtefactCapture()
    _ui.update { it.copy(artefactCalibrationState = ArtefactCalibrationUiState()) }
    syncFeedbackAudioState()
  }

  fun skipCalibration() = synchronized(lock) {
    if (!_ui.value.sessionRunning || !_ui.value.calibrating) return@synchronized
    finishCleanCalibration(now = nowMs(), skipped = true)
  }

  /**
   * Plays the selected feedback sound with the current settings at [UiState.soundPreviewValue], so
   * changes can be heard as they are made. Only outside a session: during one, the sound is live.
   */
  fun toggleSoundPreview() = synchronized(lock) {
    if (previewAudio != null) {
      stopSoundPreview()
      return@synchronized
    }
    if (_ui.value.sessionRunning) return@synchronized
    val audio = FeedbackAudio(ctx) { stopSoundPreview() }
    previewAudio = audio
    val settings = _ui.value.feedbackAudioSettings()
    audio.ensureStarted(settings, fadeIn = true)
    audio.update(_ui.value.soundPreviewValue, settings)
    audio.setMuted(false)
    _ui.update { it.copy(soundPreviewPlaying = true) }
  }

  fun setSoundPreviewValue(value: Float) = synchronized(lock) {
    _ui.update { it.copy(soundPreviewValue = value.coerceIn(0f, 1f)) }
    refreshSoundPreview()
  }

  fun stopSoundPreview() = synchronized(lock) {
    previewAudio?.shutdown()
    previewAudio = null
    if (_ui.value.soundPreviewPlaying) _ui.update { it.copy(soundPreviewPlaying = false) }
  }

  /** Hands changed settings to a playing preview. */
  private fun refreshSoundPreview() = synchronized(lock) {
    previewAudio?.update(_ui.value.soundPreviewValue, _ui.value.feedbackAudioSettings())
  }

  private fun startRecorderOrNull(): SessionRecorder? {
    return try {
      SessionRecorder(ctx).apply {
        start(
          sampleRateHz = rawSampleRateHz,
          metadata = sessionStartMetadata(
            appVersion = appVersionName(ctx),
            startedAtWallMs = System.currentTimeMillis(),
            state = _ui.value,
          ),
        )
      }
    } catch (e: Exception) {
      Log.e(TAG, "Could not start session recording", e)
      null
    }
  }

  /** Called with [lock] held. */
  private fun appendDebugRawLoopCapture(raw: Int) {
    if (!_ui.value.debugRawLoopCapturing || debugRawLoopCapture.isFull) return
    debugRawLoopCapture.addSample(raw)

    val capturedSeconds = (debugRawLoopCapture.samplesCaptured / rawSampleRateHz)
      .coerceIn(0, DEBUG_RAW_LOOP_DURATION_SECONDS)
    if (capturedSeconds != _ui.value.debugRawLoopCapturedSeconds) {
      _ui.update { it.copy(debugRawLoopCapturedSeconds = capturedSeconds) }
    }
    if (!debugRawLoopCapture.isFull) return

    val savedRecord = debugRawLoopCapture.buildRecord(
      fallback = DebugRawLoopMetadata(
        poorSignal = _ui.value.poorSignal,
        attention = _ui.value.attention,
        meditation = _ui.value.meditation,
      )
    )
    try {
      debugRawLoopStore.save(savedRecord)
    } catch (e: Exception) {
      // Keep the loop for this run even if it can't be written; don't leave the capture stuck.
      Log.e(TAG, "Could not save the debug raw loop", e)
    }
    debugRawLoopRecord = savedRecord
    _ui.update {
      it.copy(
        debugRawLoopAvailable = true,
        debugRawLoopCapturing = false,
        debugRawLoopCapturedSeconds = DEBUG_RAW_LOOP_DURATION_SECONDS,
      )
    }
  }

  private fun startDebugRawReplay(samples: IntArray) {
    stopDebugRawReplay()
    debugRawReplayJob = viewModelScope.launch(Dispatchers.Default) {
      // Paced by the clock, not by a fixed chunk per delay: timer overshoot would otherwise drop
      // the replay below 512 samples/s and fail the stream's sample-rate check.
      var baseMs = nowMs()
      var emitted = 0L
      var sampleIndex = 0
      while (_ui.value.debugRawLoopEnabled) {
        synchronized(lock) {
          var due = (nowMs() - baseMs) * rawSampleRateHz / 1000L - emitted
          if (due > rawSampleRateHz) {
            // Fell far behind (e.g. the process was frozen): skip ahead instead of bursting.
            baseMs = nowMs()
            emitted = 0L
            due = 0L
          }
          repeat(due.toInt()) {
            if (!_ui.value.debugRawLoopEnabled) return@synchronized
            handleRawSample(
              raw = samples[sampleIndex],
              source = RawSignalSource.DEBUG_REPLAY,
              receivedAtMs = nowMs(),
              sampleTimestampMs = baseMs + emitted * 1000L / rawSampleRateHz,
            )
            sampleIndex = (sampleIndex + 1) % samples.size
            emitted++
          }
        }
        delay(DEBUG_RAW_LOOP_TICK_MS)
      }
    }
  }

  private fun stopDebugRawReplay() {
    debugRawReplayJob?.cancel()
    debugRawReplayJob = null
  }

  /** Called with [lock] held. */
  private fun handleThinkGearData(data: ThinkGearData) {
    when (data) {
      is ThinkGearData.Battery -> _ui.update { it.copy(batteryPercent = data.value.coerceIn(0, 100)) }
      is ThinkGearData.PoorSignal -> {
        if (_ui.value.debugRawLoopCapturing) debugRawLoopCapture.addPoorSignal(data.value)
        _ui.update { it.copy(poorSignal = data.value) }
      }
      is ThinkGearData.Attention -> {
        if (_ui.value.debugRawLoopCapturing) debugRawLoopCapture.addAttention(data.value)
        _ui.update { it.copy(attention = data.value) }
      }
      is ThinkGearData.Meditation -> {
        if (_ui.value.debugRawLoopCapturing) debugRawLoopCapture.addMeditation(data.value)
        _ui.update { it.copy(meditation = data.value) }
      }
      is ThinkGearData.RawSample -> handleRawSample(data.value, source = RawSignalSource.LIVE)
      is ThinkGearData.PacketLoss -> {
        // Placeholders keep the analysis window in real time and mark the loss as a signal gap.
        // More than a window's worth would only overwrite itself.
        repeat(data.lostSamples.coerceAtMost(rawSampleRateHz * ANALYSIS_WINDOW_SECONDS)) {
          handleRawSample(lastRawValue, source = RawSignalSource.LIVE, lost = true)
        }
      }
      else -> Unit
    }
  }

  /**
   * Called with [lock] held. [lost] marks a placeholder for a sample the parser reported lost: it
   * holds the last value, is written to the recording so the raw file keeps real time, but doesn't
   * count as received for the sample-rate check.
   */
  private fun handleRawSample(
    raw: Int,
    source: RawSignalSource,
    receivedAtMs: Long = nowMs(),
    sampleTimestampMs: Long = receivedAtMs,
    lost: Boolean = false,
  ) {
    val now = receivedAtMs

    if (!lost) {
      // After a stall, measure the rate afresh rather than averaging the stall into it.
      if (lastRawSampleAtMs == 0L || now - lastRawSampleAtMs > EEG_STREAM_STALE_MS) {
        rawCountThisSecond = 0
        lastRateTickMs = now
        lastMeasuredSamplesPerSecond = 0f
      }
      lastRawSampleAtMs = now
      lastRawValue = raw

      rawCountThisSecond++
      if (now - lastRateTickMs >= EEG_STREAM_RATE_WINDOW_MS) {
        lastMeasuredSamplesPerSecond = rawCountThisSecond * 1000f / max(1L, now - lastRateTickMs).toFloat()
        rawCountThisSecond = 0
        lastRateTickMs = now
      }
    }

    if (source == RawSignalSource.LIVE) {
      appendDebugRawLoopCapture(raw)
    }

    writeRecorderSafely { it.appendRaw(raw.toShort()) }

    if (!lost && _ui.value.sessionRunning && _ui.value.calibrating) addCalibrationRaw(raw)

    val features = if (lost) {
      eegProcessor.pushLost(sampleTimestampMs)
    } else {
      eegProcessor.pushRaw(raw, sampleTimestampMs)
    }
    // The preview list is rebuilt by the preview ticker, off the Bluetooth reader thread.
    rawPreviewDirty = true

    if (features == null) return
    if (!_ui.value.sessionRunning || _ui.value.sessionPaused) return

    val poorSignal = _ui.value.poorSignal
    val quality = scorer.quality(poorSignal = poorSignal, features = features)

    if (_ui.value.calibrating) {
      calibration.addSample(features = features, quality = quality)
      return
    }

    if (_ui.value.artefactCalibrationState.running) {
      _ui.value.artefactCalibrationState.prompt?.let { prompt ->
        if (artefactWindowCounts(features.windowStartMs, features.windowEndMs, artefactPromptStartMs)) {
          calibration.addArtefactSample(prompt = prompt, features = features)
        }
      }
      return
    }

    val output = scorer.classify(
      poorSignal = poorSignal,
      features = features,
      eyesClosed = _ui.value.sessionMode == SessionMode.EYES_CLOSED,
    )
    calibration.addAdaptiveSample(
      features = features,
      quality = output.quality,
      mode = _ui.value.sessionMode,
      settledScore = output.probabilities.settled,
      sinkingScore = output.probabilities.sinking,
      hasCalibrationBaseline = sessionBaseline != null,
    )
    maybeUpdateAdaptiveCalibration(now)

    val smoothed = outputSmoother.update(output)
    if (recentContamination.size >= RECENT_WINDOWS) recentContamination.removeFirst()
    recentContamination.addLast(output.quality.isContaminated)
    val contaminatedShare = recentContamination.count { it }.toFloat() / recentContamination.size
    _ui.update { it.copy(recentContaminatedShare = contaminatedShare) }
    sessionStats.add(smoothed.meditationProxy, atMs = now, state = smoothed.displayedState)
    if (!_ui.value.hasScore) {
      // Practice begins here: the clock everywhere restarts from 0:00.
      _ui.update { it.copy(hasScore = true, practiceStartSec = it.sessionElapsedSec) }
    }
    metricHistory.add(smoothed.metricHistorySample(_ui.value.meditation, _ui.value.attention))
    // Scrolled back: keep the view on the same stretch of the session while new points arrive.
    if (_ui.value.metricPlotOffsetSeconds > 0) {
      _ui.update { it.copy(metricPlotOffsetSeconds = it.metricPlotOffsetSeconds + 1) }
    }

    // One sensitivity curve shapes the value before it drives both the sound and the scenes.
    val feedback = applySensitivity(smoothed.feedbackValue(_ui.value.feedbackMetric), _ui.value.sensitivity.threshold)
    _neuroInput.value = neuroAdapter.update(
      rawMetric = feedback,
      contaminated = output.quality.isContaminated,
      state = smoothed.displayedState,
      sinking = smoothed.displayedSinkingScore,
      atMs = now,
    )
    val audible = shouldNoiseAudioBeAudible()
    if (audible) {
      ensureSessionAudioEngine()
      feedbackAudio.update(feedbackValue = feedback, settings = _ui.value.feedbackAudioSettings())
    }
    feedbackAudio.setMuted(!audible)

    writeRecorderSafely {
      it.appendFeatures(
        recordedFeatureRow(
          features = features,
          output = output,
          smoothed = smoothed,
          atMs = now,
          wallClockOffsetMs = System.currentTimeMillis() - SystemClock.elapsedRealtime(),
          poorSignal = poorSignal,
          state = _ui.value,
          artefactProfile = artefactCalibrationProfile,
          feedbackValue = feedback,
        )
      )
    }

    _ui.update {
      it.withWindowScore(
        output = output,
        smoothed = smoothed,
        stats = sessionStats,
        artefactProfile = artefactCalibrationProfile,
        audioAudible = audible,
        audioBaseDb = feedbackAudio.baseDb,
      )
    }

    refreshMetricPlotSeries()
  }

  /**
   * A storage failure (disk full, card removed) stops recording for this session instead of
   * propagating into the Bluetooth reader and looking like a headset disconnect.
   */
  private inline fun writeRecorderSafely(block: (SessionRecorder) -> Unit) {
    val active = recorder ?: return
    try {
      block(active)
    } catch (e: Exception) {
      Log.e(TAG, "Session recording failed; recording stopped", e)
      active.stop()
      recorder = null
      _ui.update { it.copy(recordingActive = false, recordedSessionAvailable = true) }
    }
  }

  /** Called with [lock] held. */
  private fun finishCleanCalibration(now: Long, skipped: Boolean = false) {
    val baseline = calibration.finish(_ui.value.sessionMode)
    sessionBaseline = baseline
    writeRecorderSafely { it.appendMeta(baselineMetadata(baseline, skipped = skipped)) }
    if (baseline != null) {
      scorer.setCalibration(baseline)
    }
    // With no baseline (early skip, or too few windows in the half matching the session mode) the
    // scorer stays uncalibrated, which yields neutral z-scores instead of the saturated ones a tiny
    // baseline would produce. The adaptive window supplies a baseline once it holds enough clean
    // session windows.
    lastAdaptiveCalibrationUpdateMs = now
    applyCalibratedRawRangeIfNeeded()

    _ui.update {
      it.copy(
        calibrating = false,
        calibrationPhase = CalibrationPhase.BASELINE_COMPLETE,
        calibrationInstruction = calibrationInstructionFor(CalibrationPhase.BASELINE_COMPLETE),
        calibrationRemainingSec = 0,
        artefactCalibrationState = ArtefactCalibrationUiState(),
        baselineProvisional = baseline == null,
        baselineDrowsy = baseline != null && baseline.alphaCentroid.median < DROWSY_ALPHA_CENTROID_HZ,
      )
    }

    if (_ui.value.artefactCaptureOn) {
      // Chosen before the sit: the capture follows at once, and its first task's chime marks the change.
      startArtefactCaptureLocked()
    } else {
      if (!skipped) playCalibrationCue()
      syncFeedbackAudioState()
    }
    // Calibration ran both eyes states itself; from now on the session may follow the app's visibility.
    scheduleAutoEyesMode()
  }

  private fun updateArtefactCaptureUi(now: Long, elapsedSec: Int) {
    val elapsedPromptMs = now - artefactPromptStartMs
    if (elapsedPromptMs >= ARTEFACT_PROMPT_SECONDS * 1000L) {
      artefactPromptIndex++
      if (artefactPromptIndex >= artefactPromptOrder.size) {
        artefactCalibrationProfile = calibration.buildArtefactCalibrationProfile()
        scorer.setArtefactCalibrationProfile(artefactCalibrationProfile)
        eegProcessor.setPersonalBlinkAmplitude(artefactCalibrationProfile.blinkAmplitude)
        _ui.update {
          it.copy(
            sessionElapsedSec = elapsedSec,
            artefactCalibrationState = ArtefactCalibrationUiState(
              completed = true,
              completedPrompts = artefactPromptOrder.size,
              savedNoticeUntilMs = now + ARTEFACT_SAVED_NOTICE_MS,
            ),
            artefactBlinkNormalizationHz = artefactCalibrationProfile.blinkNormalizationHz,
            artefactEmgNormalizationHfRatio = artefactCalibrationProfile.emgNormalizationHfRatio,
          )
        }
        playCalibrationCue()
        syncFeedbackAudioState()
        return
      }
      artefactPromptStartMs = now
      playArtefactCue()
    }

    val prompt = artefactPromptOrder[artefactPromptIndex]
    val remainingSec = (ARTEFACT_PROMPT_SECONDS - (elapsedPromptMs / 1000L).toInt()).coerceIn(1, ARTEFACT_PROMPT_SECONDS)
    _ui.update {
      it.copy(
        sessionElapsedSec = elapsedSec,
        artefactCalibrationState = it.artefactCalibrationState.copy(
          running = true,
          completed = false,
          prompt = prompt,
          promptLabel = artefactPromptLabel(prompt),
          remainingSec = remainingSec,
          completedPrompts = artefactPromptIndex,
        )
      )
    }
  }

  /** The calibration chime at each artefact task change: the eyes may be busy, so the cue is a sound. */
  /**
   * The current artefact task's sounds: its chime, then a soft tick per movement (looks, blinks) or a
   * held tone showing how long to hold a squeeze, clench or frown. The eyes can stay on the task.
   */
  private fun playArtefactCue() {
    if (!_ui.value.audioEnabled) return
    val prompt = artefactPromptOrder.getOrNull(artefactPromptIndex) ?: return
    BellSoundPlayer.playTask(_ui.value.soundscape.chimeLevel, artefactMarks(prompt))
  }

  /** The one chime for every step of both calibrations and their end. */
  private fun playCalibrationCue() {
    if (_ui.value.audioEnabled) BellSoundPlayer.playCue(_ui.value.soundscape.chimeLevel)
  }

  private fun maybeUpdateAdaptiveCalibration(now: Long) {
    if (now - lastAdaptiveCalibrationUpdateMs < 1000L) return
    lastAdaptiveCalibrationUpdateMs = now
    val adaptive = calibration.buildAdaptiveCalibration(prior = sessionBaseline, mode = _ui.value.sessionMode) ?: return
    scorer.setCalibration(adaptive)
    if (_ui.value.baselineProvisional) {
      _ui.update { it.copy(baselineProvisional = false) }
    }
  }


  private fun rewardSelectableMetrics(): Set<PlotType> = MetricGlossary.feedbackSourceMetrics().toSet()

  private fun startStreamMonitor() {
    streamMonitorJob?.cancel()
    streamMonitorJob = viewModelScope.launch(Dispatchers.Default) {
      while (true) {
        synchronized(lock) {
          val snapshot = buildEegStreamSnapshot(
            connected = _ui.value.connected,
            debugReplayEnabled = _ui.value.debugRawLoopEnabled,
            nowMs = nowMs(),
            lastRawSampleAtMs = lastRawSampleAtMs,
            lastMeasuredSamplesPerSecond = lastMeasuredSamplesPerSecond,
            rawCountThisSecond = rawCountThisSecond,
            lastRateTickMs = lastRateTickMs,
          )
          _ui.update {
            it.copy(
              eegStreamStatus = snapshot.status,
              eegStreamReady = snapshot.ready,
              // Rounded as the Dashboard shows them: unrounded, they change on every tick and each
              // change recomposes the whole screen four times a second.
              samplesPerSecond = snapshot.samplesPerSecond.roundToInt().toFloat(),
              streamStallMs = snapshot.stallMs / STALL_DISPLAY_STEP_MS * STALL_DISPLAY_STEP_MS,
            )
          }
        }
        delay(250L)
      }
    }
  }

  /** Rebuilds the raw-EEG preview at ~16 Hz when new samples arrived, off the Bluetooth thread. */
  private fun startRawPreviewTicker() {
    rawPreviewJob?.cancel()
    rawPreviewJob = viewModelScope.launch(Dispatchers.Default) {
      while (true) {
        synchronized(lock) {
          // Skip the work while nothing on screen collects the preview (app in background, other
          // tab). The dirty flag stays set, so it refreshes as soon as the plot is visible again.
          val visible = _rawPreview.subscriptionCount.value > 0
          if (visible && rawPreviewDirty && !_ui.value.sessionPaused && _ui.value.rawPlotOffsetSeconds == 0) {
            rawPreviewDirty = false
            refreshRawPreview()
          }
        }
        delay(RAW_PREVIEW_REFRESH_MS)
      }
    }
  }

  private fun resetStreamTracking() {
    rawCountThisSecond = 0
    lastRateTickMs = 0L
    lastMeasuredSamplesPerSecond = 0f
    lastRawSampleAtMs = 0L
  }

  private fun shouldNoiseAudioBeAudible(): Boolean {
    return _ui.value.audioEnabled &&
      _ui.value.sessionRunning &&
      !_ui.value.sessionPaused &&
      !_ui.value.calibrating &&
      !_ui.value.artefactCalibrationState.running
  }

  /** Called with [lock] held, so the engine can never be created twice or after the session stopped. */
  private fun ensureSessionAudioEngine(fadeIn: Boolean = false) {
    if (!_ui.value.audioEnabled || !_ui.value.sessionRunning) return
    feedbackAudio.ensureStarted(_ui.value.feedbackAudioSettings(), fadeIn)
  }

  private fun shutdownAudioEngine() = feedbackAudio.shutdown()

  private fun syncFeedbackAudioState() {
    if (!_ui.value.audioEnabled || !_ui.value.sessionRunning) {
      shutdownAudioEngine()
      _ui.update { it.copy(audioRunning = false, audioMuted = true) }
      return
    }

    val shouldNoiseRun = shouldNoiseAudioBeAudible()
    // The fade-in belongs to the moment the sound turns on (muted until now). Re-running it while
    // the sound is already audible — as skipping the artefact offer used to — cuts it to silence
    // for a moment, heard as a burst of static.
    ensureSessionAudioEngine(fadeIn = shouldNoiseRun && _ui.value.audioMuted)
    feedbackAudio.setMuted(!shouldNoiseRun)
    _ui.update { it.copy(audioRunning = shouldNoiseRun, audioMuted = !shouldNoiseRun) }
  }

  private fun updatePlotSettings(
    type: PlotType,
    newSettings: PlotSettings,
    persist: Boolean,
  ) {
    _ui.update { state ->
      state.copy(
        plotSettings = state.plotSettings + (type to newSettings)
      )
    }
    if (persist) {
      plotSettingsStore.save(type, newSettings)
    }
  }

  private fun refreshRawPreview() {
    val setting = _ui.value.plotSettings.getValue(PlotType.RAW)
    val maxOffset = eegProcessor.maxRawHistoryOffsetSeconds(setting.windowSeconds)
    val clampedOffset = _ui.value.rawPlotOffsetSeconds.coerceIn(0, maxOffset)
    val values = if (clampedOffset == 0) {
      val sampleCount = (setting.windowSeconds * rawSampleRateHz).coerceIn(64, rawSampleRateHz * 20)
      eegProcessor.rawPreview(sampleCount)
    } else {
      val historyRate = eegProcessor.rawHistoryRateHz()
      val sampleCount = (setting.windowSeconds * historyRate).coerceAtLeast(24)
      eegProcessor.rawHistory(sampleCount, clampedOffset * historyRate)
    }
    _rawPreview.value = PlotMath.minMaxDecimate(values, RAW_PREVIEW_MAX_POINTS)
    if (_ui.value.rawPlotOffsetSeconds != clampedOffset) {
      _ui.update { it.copy(rawPlotOffsetSeconds = clampedOffset) }
    }
  }

  private fun refreshMetricPlotSeries() {
    val windowSeconds = effectiveMetricWindowSeconds()
    val maxOffset = _ui.value.shownMetrics.maxOfOrNull { metricHistory.maxOffsetSeconds(it, windowSeconds) } ?: 0
    val clampedOffset = _ui.value.metricPlotOffsetSeconds.coerceIn(0, maxOffset)
    // Only lines with a chip: one chosen under developer options waits until they are back on.
    val series = _ui.value.shownMetrics.associateWith { type ->
      val values = convertSeriesForDisplay(type, metricHistory.series(type, windowSeconds, clampedOffset))
      PlotMath.downsample(values, MAX_PLOT_POINTS)
    }
    _ui.update {
      it.copy(
        metricPlotSeries = series,
        metricPlotOffsetSeconds = clampedOffset,
        metricPlotSpanSeconds = windowSeconds,
      )
    }
  }

  private fun convertSeriesForDisplay(type: PlotType, values: List<Float>): List<Float> {
    return when (type) {
      PlotType.ESENSE_MEDITATION,
      PlotType.ESENSE_ATTENTION -> values.map { it.coerceIn(0f, 100f) }
      else -> values.map { (it * 100f).coerceIn(0f, 100f) }
    }
  }

  private fun resetRawCalibrationStats() {
    calibrationRawCount = 0
    calibrationRawMean = 0.0
    calibrationRawM2 = 0.0
  }

  private fun addCalibrationRaw(sample: Int) {
    calibrationRawCount++
    val delta = sample - calibrationRawMean
    calibrationRawMean += delta / calibrationRawCount.toDouble()
    val delta2 = sample - calibrationRawMean
    calibrationRawM2 += delta * delta2
  }

  private fun applyCalibratedRawRangeIfNeeded() {
    val current = _ui.value.plotSettings.getValue(PlotType.RAW)
    if (current.isUserLocked) return
    val variance = if (calibrationRawCount > 1) calibrationRawM2 / (calibrationRawCount - 1) else 0.0
    val sd = sqrt(variance.coerceAtLeast(1.0))
    val (yMin, yMax) = PlotMath.calibratedRawRangeFromSd(sd)
    updatePlotSettings(
      type = PlotType.RAW,
      newSettings = current.copy(yMin = yMin, yMax = yMax, isUserLocked = false),
      persist = true,
    )
    refreshRawPreview()
  }

  private fun calibrationPhaseOf(mode: SessionMode): CalibrationPhase = when (mode) {
    SessionMode.EYES_OPEN -> CalibrationPhase.EYES_OPEN
    SessionMode.EYES_CLOSED -> CalibrationPhase.EYES_CLOSED
  }

  private fun calibrationInstructionFor(phase: CalibrationPhase, remainingSeconds: Int = 0): String {
    val openFirst = calibration.firstHalf == SessionMode.EYES_OPEN
    return when (phase) {
      CalibrationPhase.EYES_OPEN -> {
        // The countdown to closing the eyes only makes sense while they are still open and readable.
        val countdown = if (openFirst) calibrationEyesClosedCountdownValue(remainingSeconds) else null
        if (countdown != null) {
          ctx.getString(R.string.calibration_phase_eyes_open_countdown, countdown)
        } else {
          ctx.getString(R.string.calibration_phase_eyes_open)
        }
      }

      CalibrationPhase.EYES_CLOSED -> {
        if (openFirst && remainingSeconds == CALIBRATION_SECONDS / 2) {
          ctx.getString(R.string.calibration_phase_eyes_closed_now)
        } else {
          ctx.getString(R.string.calibration_phase_eyes_closed)
        }
      }
      CalibrationPhase.BASELINE_COMPLETE -> ctx.getString(R.string.calibration_phase_complete)
    }
  }

  private fun artefactPromptLabel(prompt: ArtefactPrompt): String = ctx.getString(artefactPromptText(prompt))

  private fun canPanPlots(): Boolean {
    return !_ui.value.sessionRunning || _ui.value.sessionPaused
  }

  override fun onCleared() {
    stopSoundPreview()
    sessionJob?.cancel()
    streamMonitorJob?.cancel()
    rawPreviewJob?.cancel()
    debugRawReplayJob?.cancel()
    synchronized(lock) {
      shutdownAudioEngine()
      recorder?.stop()
      recorder = null
      client?.close()
      client = null
    }
    SessionKeepAliveService.stop(ctx)
    SessionControl.publish(SessionNotice())
  }

  private companion object {
    const val TAG = "SamathaScope"
  }
}

internal fun calibrationEyesClosedCountdownValue(remainingSeconds: Int): Int? {
  // Counts down the last 10 seconds of the eyes-open half.
  val half = CALIBRATION_SECONDS / 2
  return if (remainingSeconds in (half + 1)..(half + 10)) remainingSeconds - half else null
}

/** Plot window choices in seconds; [WHOLE_SESSION_WINDOW] shows everything since the session began. */
internal const val WHOLE_SESSION_WINDOW = 0
/** How long Stop waits for Undo before the sit ends. */
internal const val STOP_UNDO_MS = 5_000L
/** While a dropped link is held: how often to look for its return, and how often to try reconnecting. */
private const val LINK_HOLD_POLL_MS = 500L
private const val LINK_RETRY_MS = 3_000L
/** A sit with less practice than this (after calibration and capture) gets no closing card. */
private const val SUMMARY_MIN_SECONDS = 30
/**
 * An eyes-open calibration whose alpha centroid median falls below this (Hz) measured a drowsy
 * baseline: the user's alpha already sits as low as sinking does, so scoring against it will
 * understate sinking until the next calibration. Calm eyes-open baselines measure about
 * 9.8-10.5 Hz; drowsy ones about 8.9-9.4 Hz.
 */
internal const val DROWSY_ALPHA_CENTROID_HZ = 9.5f
internal val METRIC_WINDOW_OPTIONS = listOf(60, 180, 300, 600, WHOLE_SESSION_WINDOW)
/** Long series are averaged down to this many points for drawing. */
internal const val MAX_PLOT_POINTS = 1_200

/** How long "Artefact capture saved" stays in view after the capture ends. */
internal const val ARTEFACT_SAVED_NOTICE_MS = 5_000L

private const val RAW_PREVIEW_REFRESH_MS = 62L
/** Stream stalls are shown in steps of this size; the jitter below it means nothing. */
private const val STALL_DISPLAY_STEP_MS = 100L
// Enough for a phone-width plot; min/max pairs keep spikes visible after decimation.
private const val RAW_PREVIEW_MAX_POINTS = 800
private const val DEBUG_RAW_LOOP_TICK_MS = 20L

private enum class RawSignalSource {
  LIVE,
  DEBUG_REPLAY,
}

/** How long a change of app visibility must last before automatic eyes mode follows it. */
private const val AUTO_EYES_DELAY_MS = 5_000L

/** A fresh headset link that drops within this long is reconnected quietly (see connect). */
private const val EARLY_DROP_WINDOW_MS = 20_000L
private const val EARLY_DROP_RETRIES = 2
private const val EARLY_DROP_RECONNECT_DELAY_MS = 1_000L

/** Movement cues within an artefact task (seconds from its start): four movements, or one held tension. */
internal fun artefactMarks(prompt: ArtefactPrompt): List<BellSoundPlayer.Mark> = when (prompt) {
  ArtefactPrompt.LOOK_LEFT_RIGHT, ArtefactPrompt.LOOK_UP_DOWN, ArtefactPrompt.BLINK ->
    listOf(1.0, 2.0, 3.0, 4.0).map { BellSoundPlayer.Mark.Tick(it) }
  ArtefactPrompt.EYE_SQUEEZE, ArtefactPrompt.JAW_CLENCH, ArtefactPrompt.FROWN ->
    listOf(BellSoundPlayer.Mark.Hold(1.0, 4.5))
  ArtefactPrompt.RELAX -> emptyList()
}
