package com.mordin.samathascope

enum class PlotType {
  RAW,
  MEDITATION_PROXY,
  SETTLEDNESS,
  CONTROL,
  ALERTNESS,
  DRIFT_SCORE,
  SINKING_SCORE,
  ARTEFACT_SCORE,
  QUALITY_CONFIDENCE,
  FRONTAL_TENSION,
  MIND_WANDERING_SCORE,
  ESENSE_MEDITATION,
  ESENSE_ATTENTION,
}

enum class AppTab {
  DASHBOARD,
  PRACTICE,
  SETTINGS,
  LEARN,
}

/** The pages of the Practice tab: the guide, then the visual scenes. */
enum class PracticeSceneKind(val storageValue: String) {
  /** How each scene responds to the signal. Not a scene. */
  GUIDE("guide"),
  KASINA("kasina"),
  FERN("fern"),
  TOWER("tower");

  val isScene: Boolean get() = this != GUIDE

  companion object {
    fun fromStorage(value: String?): PracticeSceneKind =
      // "tree" was the fern's name before v0.82; keep a saved choice working.
      if (value == "tree") FERN else entries.firstOrNull { it.storageValue == value } ?: GUIDE
  }
}

enum class EegStreamStatus {
  DISCONNECTED,
  WAITING_FOR_RAW,
  CONFIRMING,
  LIVE,
  DEBUG_REPLAY,
  STALLED,
  /** Samples arrive, but not at the expected 512 per second. */
  WRONG_RATE,
}

enum class ThemeMode(val storageValue: String) {
  SYSTEM("system"),
  LIGHT("light"),
  DARK("dark");

  companion object {
    fun fromStorage(value: String?): ThemeMode = entries.firstOrNull { it.storageValue == value } ?: SYSTEM
  }
}

/**
 * The app's font. [READABLE] is Atkinson Hyperlegible, chosen for readers with dyslexia and low
 * vision; [SYSTEM] is the platform default (Roboto). Both run with the same relaxed line heights.
 */
enum class FontChoice(val storageValue: String) {

  READABLE("readable"),
  SYSTEM("system");

  companion object {

    fun fromStorage(value: String?): FontChoice = entries.firstOrNull { it.storageValue == value } ?: READABLE
  }
}

/**
 * How quietly the sound and scenes answer small changes in the feedback source: the [threshold]
 * percent of the 0–1 reading that the response curve dampens. 0 answers every change; 80 keeps
 * small changes very quiet and lets peaks through. Nothing is ever fully silent. One value drives
 * both the sound and the scenes, so they always agree. Legacy stored levels ("30"/"50"/"70"/"90",
 * where 90 meant a 40% cutoff) migrate to the nearest threshold.
 */
enum class SensitivityLevel(val threshold: Int, val storageValue: String) {

  T0(0, "0"),
  T20(20, "20"),
  T40(40, "40"),
  T60(60, "60"),
  T80(80, "80");

  companion object {

    /** The level whose stop is nearest [percent] on the 0–80 slider. */
    fun fromThreshold(percent: Int): SensitivityLevel = entries.minBy { kotlin.math.abs(it.threshold - percent) }

    fun fromStorage(value: String?): SensitivityLevel {
      // Levels stored before the slider: "50" was the identity (now 0), "70" a 20% cutoff,
      // "90" a 40% cutoff; "30" answered early and has no threshold equivalent, so it maps to 0.
      val legacy = mapOf("30" to T0, "50" to T0, "70" to T20, "90" to T40)
      return legacy[value] ?: entries.firstOrNull { it.storageValue == value } ?: T0
    }
  }
}

/** Whether the eyes stay open or closed during the session; picks the matching calibration baseline. */
enum class SessionMode(val storageValue: String) {
  EYES_CLOSED("eyes_closed"),
  EYES_OPEN("eyes_open");

  companion object {
    fun fromStorage(value: String?): SessionMode = entries.firstOrNull { it.storageValue == value } ?: EYES_CLOSED
  }
}

/**
 * The Eyes control: [AUTO] follows the app's visibility (open on screen, closed off it); [OPEN] and
 * [CLOSED] hold one state for the whole sit. Stored as the auto flag plus the fixed [SessionMode].
 */
enum class EyesChoice(val storageKey: String, val fixedMode: SessionMode?) {
  AUTO("auto", null),
  OPEN("open", SessionMode.EYES_OPEN),
  CLOSED("closed", SessionMode.EYES_CLOSED);

  /** The eyes state a sit starts in. Auto starts open while the app is on screen, as it always is at Start. */
  fun startingState(appVisible: Boolean): SessionMode =
    fixedMode ?: if (appVisible) SessionMode.EYES_OPEN else SessionMode.EYES_CLOSED

  companion object {
    fun of(auto: Boolean, mode: SessionMode): EyesChoice = when {
      auto -> AUTO
      mode == SessionMode.EYES_OPEN -> OPEN
      else -> CLOSED
    }

    fun of(mode: SessionMode): EyesChoice = of(auto = false, mode = mode)
  }
}

enum class CalibrationPhase {
  EYES_OPEN,
  EYES_CLOSED,
  BASELINE_COMPLETE,
}

enum class ArtefactPrompt {
  LOOK_LEFT_RIGHT,
  LOOK_UP_DOWN,
  BLINK,
  EYE_SQUEEZE,
  JAW_CLENCH,
  FROWN,
  RELAX,
}

data class PlotSettings(
  val windowSeconds: Int,
  val yMin: Float,
  val yMax: Float,
  val isUserLocked: Boolean = false,
)

data class BondedDevice(
  val mac: String,
  val display: String,
)

/**
 * The optional artefact capture, run after the baseline when [UiState.artefactCaptureOn] is set.
 * [savedNoticeUntilMs] (elapsedRealtime) is how long "saved" stays in view after it completes.
 */
data class ArtefactCalibrationUiState(
  val running: Boolean = false,
  val completed: Boolean = false,
  val savedNoticeUntilMs: Long? = null,
  val prompt: ArtefactPrompt? = null,
  val promptLabel: String = "",
  val remainingSec: Int = 0,
  val completedPrompts: Int = 0,
  val totalPrompts: Int = ArtefactPrompt.entries.size,
) {
  /** How far through the whole capture, 0 to 1. */
  val progress: Float
    get() = ((completedPrompts * ARTEFACT_PROMPT_SECONDS) + (ARTEFACT_PROMPT_SECONDS - remainingSec)) /
      (totalPrompts * ARTEFACT_PROMPT_SECONDS).toFloat()

  /** Seconds left in the whole capture while it runs: the sit card's countdown in the clock's place. */
  val totalRemainingSec: Int
    get() = if (!running) 0 else (totalPrompts - completedPrompts - 1).coerceAtLeast(0) * ARTEFACT_PROMPT_SECONDS + remainingSec
}
data class UiState(
  val selectedTab: AppTab = AppTab.DASHBOARD,

  val btPermissionGranted: Boolean = false,
  val bondedDevices: List<BondedDevice> = emptyList(),
  val selectedDeviceMac: String? = null,
  val headsetConnecting: Boolean = false,
  /** Last connection problem to show under the headset controls, or null. */
  val connectionError: String? = null,
  val connected: Boolean = false,
  val eegStreamStatus: EegStreamStatus = EegStreamStatus.DISCONNECTED,
  val eegStreamReady: Boolean = false,
  val debugRawLoopAvailable: Boolean = false,
  val debugRawLoopEnabled: Boolean = false,
  val debugRawLoopCapturing: Boolean = false,
  val debugRawLoopCapturedSeconds: Int = 0,

  val poorSignal: Int = 255,
  val attention: Int = 0,
  val meditation: Int = 0,
  val samplesPerSecond: Float = 0f,
  val streamStallMs: Long = 0,
  val batteryPercent: Int? = null,

  val visibleMetrics: Set<PlotType> = defaultVisibleMetrics(),
  val selectedMetricInfo: PlotType = PlotType.MEDITATION_PROXY,
  val metricPlotSeries: Map<PlotType, List<Float>> = emptyMap(),
  /** Seconds the metric plot spans: the chosen window, or the whole session so far. */
  val metricPlotSpanSeconds: Int = 0,
  val plotSettings: Map<PlotType, PlotSettings> = defaultPlotSettings(),
  val rawPlotOffsetSeconds: Int = 0,
  val metricPlotOffsetSeconds: Int = 0,

  /** During a sit, the eyes state scored against; outside one, the remembered fixed state. */
  val sessionMode: SessionMode = SessionMode.EYES_CLOSED,
  val sessionRunning: Boolean = false,
  val sessionPaused: Boolean = false,
  /**
   * Stop was pressed: the sit is paused and ends at this time (elapsedRealtime, ms) unless Undo is
   * pressed first. Null when no stop is pending.
   */
  val stopUndoUntilMs: Long? = null,
  /**
   * The headset link dropped during the sit: it is held, paused, and ends at this time
   * (elapsedRealtime, ms) unless the link comes back first. Null while the link is up.
   */
  val linkHoldUntilMs: Long? = null,
  /** True when the session was paused because another app took the audio output. */
  val pausedByAudioFocus: Boolean = false,
  val calibrating: Boolean = false,
  val calibrationPhase: CalibrationPhase? = null,
  val calibrationInstruction: String = "",
  val calibrationRemainingSec: Int = 0,
  val artefactCalibrationState: ArtefactCalibrationUiState = ArtefactCalibrationUiState(),
  /** Run the artefact capture straight after each sit's baseline (a remembered choice). */
  val artefactCaptureOn: Boolean = false,
  /** True after an early calibration skip, until the adaptive window has enough clean windows for a baseline. */
  val baselineProvisional: Boolean = false,
  /**
   * The calibration just measured a drowsy baseline (slow alpha centroid): scores against it will
   * understate sinking until the next calibration. Shown as a dismissible note; cleared on dismiss,
   * on a new calibration and when the session ends.
   */
  val baselineDrowsy: Boolean = false,
  /** The sit's clock from Start, pauses left out, calibration and the capture included. */
  val sessionElapsedSec: Int = 0,
  /**
   * [sessionElapsedSec] at the sit's first scored window, where practice begins (after the baseline
   * and any artefact capture). Null until then.
   */
  val practiceStartSec: Int? = null,
  /** True once the running session has scored a window; until then measured values show as dashes. */
  val hasScore: Boolean = false,
  /** The closing card after a session ends, until dismissed or a new session starts. */
  val sessionSummary: SessionSummary? = null,

  val meditationProxy: Float = 0f,
  val settledness: Float = 0f,
  val control: Float = 0f,
  val alertness: Float = 0f,
  val sinkingScore: Float = 0f,
  val artefactScore: Float = 0f,
  val qualityConfidence: Float = 0f,
  val driftScore: Float = 0f,
  val mindWanderingScore: Float = 0f,
  /** Face tension shown as (z + 4) / 8, so 0..1. */
  val frontalTension: Float = 0f,
  val displayedStateLabel: StateLabel = StateLabel.UNCERTAIN,
  // The drift model's per-window terms: z-scores in, Dr/W/Sk/S out.
  val driftTermZTheta: Float = 0f,
  val driftTermZAlpha: Float = 0f,
  val driftTermZBetaLow: Float = 0f,
  val driftTermZAlphaCentroid: Float = 0f,
  val driftTermDrift: Float = 0f,
  val driftTermMindWandering: Float = 0f,
  val driftTermSinking: Float = 0f,
  val driftTermSettled: Float = 0f,

  val avgMeditationProxy: Float = 0f,
  val timeMeditationProxyOver80Seconds: Int = 0,

  val artefactContact: Float = 0f,
  val artefactLine: Float = 0f,
  val artefactEmg: Float = 0f,
  val artefactBlink: Float = 0f,
  val artefactClip: Float = 0f,
  val artefactStall: Float = 0f,
  val artefactBlinkNormalizationHz: Float = 1f,
  // The muscle limit used until an artefact capture personalises it (DEFAULT_EMG_GATE).
  val artefactEmgNormalizationHfRatio: Float = 0.45f,

  val feedbackMetric: PlotType = PlotType.MEDITATION_PROXY,
  val sensitivity: SensitivityLevel = SensitivityLevel.T0,

  val audioEnabled: Boolean = true,
  val soundscape: SoundscapeSettings = SoundscapeSettings(),
  /** Overall feedback volume, dB. */
  val gMaxDb: Int = -3,
  /**
   * The Eyes control's choice: the remembered one outside a sit, that sit's own during one (a change
   * during a sit lasts for that sit only). [sessionMode] is the eyes state in use.
   */
  val eyesChoice: EyesChoice = EyesChoice.AUTO,
  val notch50Enabled: Boolean = false,

  val audioRunning: Boolean = false,
  val audioMuted: Boolean = true,
  val audioBaseDb: Float = -120f,

  val recordingEnabled: Boolean = false,
  /** True while the running session is being written to disk. */
  val recordingActive: Boolean = false,
  val lastRecordingPath: String? = null,
  /** True when at least one recorded session exists on the device to share. */
  val recordedSessionAvailable: Boolean = false,

  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val fontChoice: FontChoice = FontChoice.READABLE,
  val practiceScene: PracticeSceneKind = PracticeSceneKind.GUIDE,
  /** The one-time "Tap to show the controls" over a scene has been shown (remembered per install). */
  val practiceFadeHintSeen: Boolean = false,
  /** Share of the last few windows (see RECENT_WINDOWS) that were contaminated, during a session. */
  val recentContaminatedShare: Float = 0f,
  /** Settings preview of the feedback sound: playing, and the value it plays at (0 restless, 1 settled). */
  val soundPreviewPlaying: Boolean = false,
  val soundPreviewValue: Float = 0.3f,
  /** Shows the debug loop controls. */
  val developerOptionsEnabled: Boolean = false,
  /** The Dashboard's Other measures fold. Folded at each start, like Signal details. */
  val otherMetricsOpen: Boolean = false,
) {
  /**
   * The practice clock: seconds since the first scored window, pauses left out. Null before it, while
   * the baseline and any artefact capture run. The sit card, Practice, the notification and the
   * closing card all count from here, so they agree.
   */
  val practiceElapsedSec: Int?
    get() = practiceStartSec?.let { (sessionElapsedSec - it).coerceAtLeast(0) }

  /**
   * The lines the plot draws: the chosen ones whose chip is in view. A line chosen among the other
   * measures stays chosen while they are folded away or developer options are off, but isn't drawn
   * until its chip is back.
   */
  val shownMetrics: Set<PlotType>
    get() {
      val chips = MetricGlossary.dashboardMetrics(developerOptionsEnabled, otherMetricsOpen)
      return visibleMetrics.filterTo(LinkedHashSet()) { it in chips }
    }
}

/** A new install plots the feedback and its two parts. */
fun defaultVisibleMetrics(): Set<PlotType> = linkedSetOf(
  PlotType.MEDITATION_PROXY,
  PlotType.SETTLEDNESS,
  PlotType.ALERTNESS,
)

fun defaultPlotSettings(): Map<PlotType, PlotSettings> {
  val defaultRaw = PlotSettings(
    windowSeconds = 5,
    yMin = -1200f,
    yMax = 1200f,
    isUserLocked = false,
  )
  val defaultMetric = PlotSettings(
    windowSeconds = 300,
    yMin = 0f,
    yMax = 100f,
    isUserLocked = false,
  )
  return mapOf(
    PlotType.RAW to defaultRaw,
    PlotType.MEDITATION_PROXY to defaultMetric,
    PlotType.SETTLEDNESS to defaultMetric,
    PlotType.CONTROL to defaultMetric,
    PlotType.ALERTNESS to defaultMetric,
    PlotType.DRIFT_SCORE to defaultMetric,
    PlotType.SINKING_SCORE to defaultMetric,
    PlotType.ARTEFACT_SCORE to defaultMetric,
    PlotType.QUALITY_CONFIDENCE to defaultMetric,
    PlotType.FRONTAL_TENSION to defaultMetric,
    PlotType.MIND_WANDERING_SCORE to defaultMetric,
    PlotType.ESENSE_MEDITATION to defaultMetric,
    PlotType.ESENSE_ATTENTION to defaultMetric,
  )
}

/**
 * What the closing card shows after a sit: how long, how long settled (exact here; the card rounds it
 * to 10 s) and how often the mind came back. [avgMeditationProxy] is not among the closing lines,
 * which carry no score; Signal details shows it after the sit.
 */
data class SessionSummary(val durationSec: Int, val settledSec: Int, val returns: Int, val avgMeditationProxy: Float? = null)
