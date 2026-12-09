package com.mordin.samathascope

import kotlin.math.exp
import kotlin.math.ln

// What one scored analysis window turns into: session statistics, plot history, the feedback value,
// the recorded CSV row and the dashboard state. Pure functions, so the ViewModel only sequences them.

/** Running session summary: the average Meditation Proxy and the time spent at or above 80%. */
internal class SessionStats {
  private var sum = 0f
  private var count = 0
  private var timeOver80Ms = 0L
  private var lastWindowAtMs = NO_WINDOW
  private var settledMs = 0L
  private var drifted = false

  /** Times the mind came back: a settled window after mind wandering or sinking. */
  var returns = 0
    private set

  /** Time spent in the settled state, seconds. */
  val secondsSettled: Int get() = (settledMs / 1000L).toInt()

  val averageMeditationProxy: Float get() = if (count == 0) 0f else sum / count
  val secondsOver80: Int get() = (timeOver80Ms / 1000L).toInt()

  fun reset() {
    sum = 0f
    count = 0
    timeOver80Ms = 0L
    lastWindowAtMs = NO_WINDOW
    settledMs = 0L
    drifted = false
    returns = 0
  }

  /** Call on resume: the paused stretch must not count towards the time over 80%. */
  fun markGap() {
    lastWindowAtMs = NO_WINDOW
  }

  fun add(meditationProxy: Float, atMs: Long, state: StateLabel = StateLabel.UNCERTAIN) {
    sum += meditationProxy
    count++
    val step = if (lastWindowAtMs != NO_WINDOW) (atMs - lastWindowAtMs).coerceAtLeast(0L) else 0L
    if (meditationProxy >= OVER_THRESHOLD) timeOver80Ms += step
    when (state) {
      StateLabel.SETTLED -> {
        settledMs += step
        if (drifted) {
          returns++
          drifted = false
        }
      }
      StateLabel.MIND_WANDERING, StateLabel.SINKING, StateLabel.OFF_OBJECT -> drifted = true
      else -> Unit
    }
    lastWindowAtMs = atMs
  }

  private companion object {
    const val NO_WINDOW = Long.MIN_VALUE
    const val OVER_THRESHOLD = 0.80f
  }
}

/** The value each plotted metric gets for this window (0..1, eSense 0..100). */
internal fun SmoothedOutput.metricHistorySample(eSenseMeditation: Int, eSenseAttention: Int): Map<PlotType, Float> =
  mapOf(
    PlotType.MEDITATION_PROXY to meditationProxy,
    PlotType.SETTLEDNESS to settledness,
    PlotType.CONTROL to control,
    PlotType.ALERTNESS to alertness,
    PlotType.DRIFT_SCORE to probabilities.drift,
    PlotType.SINKING_SCORE to displayedSinkingScore,
    PlotType.ARTEFACT_SCORE to artefactScore,
    PlotType.QUALITY_CONFIDENCE to qualityConfidence,
    PlotType.FRONTAL_TENSION to frontalTension,
    PlotType.MIND_WANDERING_SCORE to probabilities.mindWandering,
    PlotType.ESENSE_MEDITATION to eSenseMeditation.toFloat(),
    PlotType.ESENSE_ATTENTION to eSenseAttention.toFloat(),
  )

/** The audio feedback value for the chosen source; 0 for metrics that aren't feedback sources. */
internal fun SmoothedOutput.feedbackValue(source: PlotType): Float = when (source) {
  PlotType.MEDITATION_PROXY -> meditationProxy
  PlotType.SETTLEDNESS -> settledness
  PlotType.ALERTNESS -> alertness
  else -> 0f
}

/**
 * The threshold curve applied to the feedback value before it drives the sound and the scenes,
 * so both always respond the same way. 0% is the identity; higher thresholds dampen small
 * readings without ever silencing them, so the sound never clicks and never goes fully quiet.
 */
internal fun applySensitivity(value: Float, thresholdPercent: Int): Float {
  // Power curve, not a cutoff: 0% is the identity, higher thresholds dampen small readings
  // (0.5 reads as ~0.05 at 80%) but never silence them; the response is full at a reading of 1.
  val p = 1f + thresholdPercent / 25f
  val x = value.coerceIn(0f, 1f).toDouble()
  // exp(p * ln(x)); x = 0 gives ln = -inf, exp = 0, which is the correct silence at zero reading.
  return exp(p * ln(x)).toFloat()
}

/**
 * The features.csv row for this window. Times arrive on the monotonic clock; [wallClockOffsetMs]
 * turns them into wall-clock times for the recording.
 */
internal fun recordedFeatureRow(
  features: EegFeatures,
  output: ClassifierOutput,
  smoothed: SmoothedOutput,
  atMs: Long,
  wallClockOffsetMs: Long,
  poorSignal: Int,
  state: UiState,
  artefactProfile: ArtefactCalibrationProfile,
  feedbackValue: Float,
) = RecordedFeatureRow(
  timestampMs = atMs + wallClockOffsetMs,
  poorSignal = poorSignal,
  notch50Enabled = state.notch50Enabled,
  features = features.copy(
    windowStartMs = features.windowStartMs + wallClockOffsetMs,
    windowEndMs = features.windowEndMs + wallClockOffsetMs,
  ),
  zScores = output.zScores,
  quality = output.quality,
  artefactCalibrationProfile = artefactProfile,
  rawProbabilities = output.probabilities,
  smoothedProbabilities = smoothed.probabilities,
  rawStateLabel = output.rawStateLabel,
  displayedStateLabel = smoothed.displayedState,
  driftEvidence = output.driftEvidence,
  displayedSinkingScore = smoothed.displayedSinkingScore,
  alertness = smoothed.alertness,
  control = smoothed.control,
  settledness = smoothed.settledness,
  meditationProxy = smoothed.meditationProxy,
  feedbackMetric = state.feedbackMetric,
  feedbackValue = feedbackValue,
  eyesMode = state.sessionMode,
)

/** The dashboard state after scoring one window. */
internal fun UiState.withWindowScore(
  output: ClassifierOutput,
  smoothed: SmoothedOutput,
  stats: SessionStats,
  artefactProfile: ArtefactCalibrationProfile,
  audioAudible: Boolean,
  audioBaseDb: Float?,
): UiState = copy(
  meditationProxy = smoothed.meditationProxy,
  settledness = smoothed.settledness,
  control = smoothed.control,
  alertness = smoothed.alertness,
  sinkingScore = smoothed.displayedSinkingScore,
  artefactScore = smoothed.artefactScore,
  qualityConfidence = smoothed.qualityConfidence,
  driftScore = smoothed.probabilities.drift,
  mindWanderingScore = smoothed.probabilities.mindWandering,
  frontalTension = smoothed.frontalTension,
  displayedStateLabel = smoothed.displayedState,
  driftTermZTheta = output.driftEvidence.zTheta,
  driftTermZAlpha = output.driftEvidence.zAlpha,
  driftTermZBetaLow = output.driftEvidence.zBetaLow,
  driftTermZAlphaCentroid = output.driftEvidence.zAlphaCentroid,
  driftTermDrift = output.driftEvidence.drift,
  driftTermMindWandering = output.driftEvidence.mindWandering,
  driftTermSinking = output.driftEvidence.sinking,
  driftTermSettled = output.driftEvidence.settled,
  avgMeditationProxy = stats.averageMeditationProxy,
  timeMeditationProxyOver80Seconds = stats.secondsOver80,
  artefactContact = output.quality.contact,
  artefactLine = output.quality.lineNoise,
  artefactEmg = output.quality.emg,
  artefactBlink = output.quality.blink,
  artefactClip = output.quality.clip,
  artefactStall = output.quality.stall,
  artefactBlinkNormalizationHz = artefactProfile.blinkNormalizationHz,
  artefactEmgNormalizationHfRatio = artefactProfile.emgNormalizationHfRatio,
  audioRunning = audioAudible,
  audioMuted = !audioAudible,
  audioBaseDb = audioBaseDb ?: this.audioBaseDb,
)
