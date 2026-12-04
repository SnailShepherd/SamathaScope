package com.mordin.samathascope

import kotlin.math.exp
import kotlin.math.sqrt

enum class StateLabel {
  SIGNAL_CONTAMINATED,
  MIND_WANDERING,
  SINKING,
  OFF_OBJECT,
  SETTLED,
  UNCERTAIN,
}

data class QualityMetrics(
  val poorSignal: Int,
  val contact: Float,
  val lineNoise: Float,
  val emg: Float,
  val blink: Float,
  val clip: Float,
  val stall: Float,
  val artefactScore: Float,
  val qualityConfidence: Float,
  val hfRatio: Float,
  val blinkRateHz: Float,
  val clipFraction: Float,
  val signalGapMs: Long,
  val isContaminated: Boolean,
  val isCalibrationClean: Boolean,
)

data class ArtefactCalibrationProfile(
  val blinkNormalizationHz: Float = 1.0f,
  val emgNormalizationHfRatio: Float = 0.35f,
  val eyeMotionBlinkPeakHz: Float = 0f,
  val jawClenchHfPeakRatio: Float = 0f,
  val frownHfPeakRatio: Float = 0f,
  /** Peak blink rate during the deliberate-blink task; 0 if that task gave no sample. */
  val blinkTaskPeakHz: Float = 0f,
  /** Peak muscle ratio while squeezing the eyes shut. */
  val eyeSqueezeHfPeakRatio: Float = 0f,
  /**
   * Typical height of this person's deliberate blinks (raw units); 0 if unknown. It can lower the blink
   * detector's threshold in very blinky windows. ([blinkNormalizationHz] is kept for the recording only.)
   */
  val blinkAmplitude: Float = 0f,
)

data class FeatureZScores(
  /** z(ln theta power), 4-8 Hz. */
  val zTheta: Float,
  /** z(ln alpha power), 8-13 Hz. */
  val zAlpha: Float,
  /** z(ln low-beta power), 13-20 Hz. */
  val zBetaLow: Float,
  /** z(alpha centroid frequency), 7-14 Hz. */
  val zAlphaCentroid: Float,
  /** Recorded diagnostics, not used by the scores. */
  val zTbr: Float,
  val zTar: Float,
  val zAbr: Float,
  val zEntropy: Float,
  /** z(EMG); feeds Frontal Tension. */
  val zEmg: Float,
) {
  companion object {
    fun zero(): FeatureZScores =
      FeatureZScores(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
  }
}

data class StateProbabilities(
  val contaminated: Float,
  val drift: Float,
  val mindWandering: Float,
  val sinking: Float,
  val settled: Float,
  val uncertain: Float,
) {
  fun valueFor(label: StateLabel): Float {
    return when (label) {
      StateLabel.SIGNAL_CONTAMINATED -> contaminated
      StateLabel.MIND_WANDERING -> mindWandering
      StateLabel.SINKING -> sinking
      StateLabel.OFF_OBJECT -> drift
      StateLabel.SETTLED -> settled
      StateLabel.UNCERTAIN -> uncertain
    }
  }
}

data class ClassifierOutput(
  val rawStateLabel: StateLabel,
  val quality: QualityMetrics,
  val zScores: FeatureZScores,
  val probabilities: StateProbabilities,
  val driftEvidence: DriftEvidence,
  val alertness: Float,
  val control: Float,
  val settledness: Float,
  /** z(EMG) clamped to [-4, 4]; shown as (z + 4) / 8. */
  val frontalTension: Float,
  val qualityConfidence: Float,
  val meditationProxy: Float,
)

/** The drift model's inputs and outputs, logged per window as the "drift terms". */
data class DriftEvidence(
  val zTheta: Float,
  val zAlpha: Float,
  val zBetaLow: Float,
  val zAlphaCentroid: Float,
  val drift: Float,
  val mindWandering: Float,
  val sinking: Float,
  val settled: Float,
)

class ScoreModel {
  private var calibration: Calibration? = null
  private var artefactCalibrationProfile: ArtefactCalibrationProfile = ArtefactCalibrationProfile()

  fun reset() {
    calibration = null
    artefactCalibrationProfile = ArtefactCalibrationProfile()
  }

  fun setCalibration(calibration: Calibration) {
    this.calibration = calibration
  }

  /** Back to uncalibrated (neutral z-scores), keeping the artefact profile. */
  fun clearCalibration() {
    calibration = null
  }

  fun setArtefactCalibrationProfile(profile: ArtefactCalibrationProfile) {
    artefactCalibrationProfile = profile
  }

  fun quality(poorSignal: Int, features: EegFeatures): QualityMetrics {
    val contact = clamp01(poorSignal / 50f)
    val line = clamp01(features.lineNoiseRatio * 5f)
    val personalizedEmgUpper = emgGate(artefactCalibrationProfile)
    val personalizedEmgSpan = (personalizedEmgUpper - EMG_FLOOR).coerceAtLeast(0.15f)
    val emg = clamp01((features.hfRatio - EMG_FLOOR) / personalizedEmgSpan)
    // Blinks are cut out of the spectrum, so what matters is how much of the window had to go.
    val blink = clamp01(features.blinkFraction / BLINK_FRACTION_FULL)
    val clip = clamp01(features.clipFraction / 0.01f)
    val stall = clamp01(features.signalGapMs / 500f)
    val artefactScore = clamp01(
      (0.30f * contact) +
        (0.10f * line) +
        (0.25f * emg) +
        (0.16f * blink) +
        (0.12f * clip) +
        (0.10f * stall)
    )
    val isContaminated = poorSignal > 25 ||
      features.clipFraction >= 0.01f ||
      features.signalGapMs >= 150L ||
      features.blinkFraction >= BLINK_FRACTION_CONTAMINATED ||
      features.hfRatio >= emgGate(artefactCalibrationProfile) ||
      artefactScore > 0.45f
    val isCalibrationClean = !isContaminated &&
      poorSignal <= 25 &&
      features.hfRatio < CLEAN_EMG_SHARE * emgGate(artefactCalibrationProfile) &&
      features.blinkFraction < BLINK_FRACTION_CLEAN &&
      features.clipFraction < 0.005f &&
      features.signalGapMs < 100L &&
      artefactScore <= 0.30f

    return QualityMetrics(
      poorSignal = poorSignal,
      contact = contact,
      lineNoise = line,
      emg = emg,
      blink = blink,
      clip = clip,
      stall = stall,
      artefactScore = artefactScore,
      qualityConfidence = clamp01(1f - artefactScore),
      hfRatio = features.hfRatio,
      blinkRateHz = features.blinkRateHz,
      clipFraction = features.clipFraction,
      signalGapMs = features.signalGapMs,
      isContaminated = isContaminated,
      isCalibrationClean = isCalibrationClean,
    )
  }

  fun zScores(features: EegFeatures): FeatureZScores {
    return calibration?.zScores(features) ?: FeatureZScores.zero()
  }

  /**
   * The two-step drift model. Step 1, Drift: has attention left the object (theta up, alpha moving
   * the way that marks drifting for the eyes state, a little less beta)? Step 2, direction: is the
   * alpha frequency faster than baseline (wandering) or slower (sinking)? At baseline Dr = S = 0.5
   * and the drift splits evenly (W = Sk = 0.25), which states that its direction is unknown.
   *
   * [eyesClosed] sets the sign of the alpha term: with eyes closed higher alpha marks settled
   * attention, with eyes open it marks drifting (Practice-tab sessions run eyes open).
   */
  fun classify(poorSignal: Int, features: EegFeatures, eyesClosed: Boolean = false): ClassifierOutput {
    val quality = quality(poorSignal = poorSignal, features = features)
    val z = zScores(features)

    val s = if (eyesClosed) -1f else 1f
    val drift = sigmoid(z.zTheta + s * z.zAlpha - (0.5f * z.zBetaLow))
    val mindWandering = drift * sigmoid(z.zAlphaCentroid)
    val sinking = drift * sigmoid(-z.zAlphaCentroid)
    val settled = sigmoid(-s * z.zAlpha - (0.5f * z.zTheta))

    val cleanProbabilities = StateProbabilities(
      contaminated = if (quality.isContaminated) 1f else quality.artefactScore,
      drift = if (quality.isContaminated) 0f else drift,
      mindWandering = if (quality.isContaminated) 0f else mindWandering,
      sinking = if (quality.isContaminated) 0f else sinking,
      settled = if (quality.isContaminated) 0f else settled,
      uncertain = if (quality.isContaminated) 0f else 1f - clamp01(maxOf(drift, settled) / DRIFT_LABEL_THRESHOLD),
    )

    val rawStateLabel = when {
      quality.isContaminated -> StateLabel.SIGNAL_CONTAMINATED
      drift > DRIFT_LABEL_THRESHOLD && z.zAlphaCentroid > WANDERING_CENTROID_THRESHOLD -> StateLabel.MIND_WANDERING
      drift > DRIFT_LABEL_THRESHOLD && z.zAlphaCentroid < -WANDERING_CENTROID_THRESHOLD -> StateLabel.SINKING
      drift > DRIFT_LABEL_THRESHOLD -> StateLabel.OFF_OBJECT
      settled > SETTLED_LABEL_THRESHOLD -> StateLabel.SETTLED
      else -> StateLabel.UNCERTAIN
    }

    val alertness = clamp01(1f - sinking)
    val control = sigmoid(-(z.zTheta - z.zBetaLow))
    // Settledness is the awake-and-on-the-object score, not a meditation-depth claim.
    val settledness = settled
    // Geometric mean, so a high reading needs settledness and alertness high together. At baseline
    // Alertness is 0.75, so MP reads about 0.61 x QualityConfidence there.
    val meditationProxy = clamp01(sqrt(settledness * alertness) * quality.qualityConfidence)
    val frontalTension = z.zEmg.coerceIn(-4f, 4f)

    return ClassifierOutput(
      rawStateLabel = rawStateLabel,
      quality = quality,
      zScores = z,
      probabilities = cleanProbabilities,
      driftEvidence = DriftEvidence(
        zTheta = z.zTheta,
        zAlpha = z.zAlpha,
        zBetaLow = z.zBetaLow,
        zAlphaCentroid = z.zAlphaCentroid,
        drift = drift,
        mindWandering = mindWandering,
        sinking = sinking,
        settled = settled,
      ),
      alertness = alertness,
      control = control,
      settledness = settledness,
      frontalTension = frontalTension,
      qualityConfidence = quality.qualityConfidence,
      meditationProxy = meditationProxy,
    )
  }

  private fun clamp01(value: Float): Float = value.coerceIn(0f, 1f)

  private fun sigmoid(x: Float): Float {
    return (1f / (1f + exp(-x.toDouble()))).toFloat()
  }
}

/** Share of a window cut out around blinks at which the blink component of the artefact score is full. */
internal const val BLINK_FRACTION_FULL = 0.5f

/** A window that had to lose this much to blink cuts can't be scored. */
internal const val BLINK_FRACTION_CONTAMINATED = 0.5f

/** A window counts as clean (for baselines) only with less than this cut out. */
internal const val BLINK_FRACTION_CLEAN = 0.3f

/** Clean windows must stay below this share of the muscle (EMG) limit. */
internal const val CLEAN_EMG_SHARE = 0.7f

/**
 * The high-frequency (muscle) ratio, 20-40 Hz against 4-13 Hz, at which a window counts as
 * contaminated: [DEFAULT_EMG_GATE], or the person's own limit from the artefact calibration (60% of
 * their jaw, frown and eye-squeeze peaks), never lower. With blinks cut out of 4-13 Hz the ratio sits
 * near 0.3 at rest (replayed recordings: median 0.29, 90th percentile 0.45).
 */
internal fun emgGate(profile: ArtefactCalibrationProfile): Float = maxOf(DEFAULT_EMG_GATE, profile.emgNormalizationHfRatio)

internal const val DEFAULT_EMG_GATE = 0.45f

/** Muscle ratios below this add nothing to the artefact score. */
internal const val EMG_FLOOR = 0.2f

/** Drift above this takes the window off the object; the alpha centroid then decides where it went. */
internal const val DRIFT_LABEL_THRESHOLD = 0.60f

/** Settledness above this labels the window SETTLED. */
internal const val SETTLED_LABEL_THRESHOLD = 0.60f

/** The alpha-centroid z-score beyond which drift counts as wandering (above) or sinking (below). */
internal const val WANDERING_CENTROID_THRESHOLD = 0.5f
