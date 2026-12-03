package com.mordin.samathascope

import kotlin.math.exp
import kotlin.math.sqrt

enum class StateLabel {
  SIGNAL_CONTAMINATED,
  SINKING,
  SETTLED,
  EFFORTFUL_FOCUS,
  MIND_WANDERING,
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
  val logBeta: Float,
  val tbr: Float,
  val tar: Float,
  val abr: Float,
  val entropy: Float,
  val emg: Float,
) {
  companion object {
    fun zero(): FeatureZScores = FeatureZScores(0f, 0f, 0f, 0f, 0f, 0f)
  }
}

data class StateProbabilities(
  val contaminated: Float,
  val sinking: Float,
  val settled: Float,
  val effortfulFocus: Float,
  val mindWandering: Float,
  val uncertain: Float,
) {
  fun valueFor(label: StateLabel): Float {
    return when (label) {
      StateLabel.SIGNAL_CONTAMINATED -> contaminated
      StateLabel.SINKING -> sinking
      StateLabel.SETTLED -> settled
      StateLabel.EFFORTFUL_FOCUS -> effortfulFocus
      StateLabel.MIND_WANDERING -> mindWandering
      StateLabel.UNCERTAIN -> uncertain
    }
  }
}

data class ClassifierOutput(
  val rawStateLabel: StateLabel,
  val quality: QualityMetrics,
  val zScores: FeatureZScores,
  val probabilities: StateProbabilities,
  val sinkingEvidence: SinkingEvidence,
  val sinkingScore: Float,
  val settledScore: Float,
  val effortfulFocusScore: Float,
  val mindWanderingScore: Float,
  val alertness: Float,
  val control: Float,
  val settledness: Float,
  val qualityConfidence: Float,
  val meditationProxy: Float,
)

data class SinkingEvidence(
  val tarContribution: Float,
  val tbrContribution: Float,
  val entropyContribution: Float,
  val abrContribution: Float,
  val logit: Float,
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

  fun classify(poorSignal: Int, features: EegFeatures): ClassifierOutput {
    val quality = quality(poorSignal = poorSignal, features = features)
    val z = zScores(features)

    val tarContribution = 1.3f * z.tar
    val tbrContribution = 0.9f * z.tbr
    val entropyContribution = -0.7f * z.entropy
    val abrContribution = -0.4f * z.abr
    val sinkingLogit = tarContribution + tbrContribution + entropyContribution + abrContribution
    val d = sigmoid(sinkingLogit)
    val m = sigmoid((1.0f * z.abr) - (0.6f * z.tar) + (0.4f * z.entropy) - (0.3f * z.emg))
    val f = sigmoid((-0.9f * z.abr) - (0.7f * z.tbr) + (0.4f * z.logBeta) - (0.2f * z.entropy))
    val w = sigmoid((0.9f * z.tbr) - (0.4f * z.abr) - (0.2f * z.entropy))

    val cleanProbabilities = StateProbabilities(
      contaminated = if (quality.isContaminated) 1f else quality.artefactScore,
      sinking = if (quality.isContaminated) 0f else d,
      settled = if (quality.isContaminated || d > 0.65f) 0f else m,
      effortfulFocus = if (quality.isContaminated || d > 0.65f) 0f else f,
      mindWandering = if (quality.isContaminated || d > 0.65f) 0f else w,
      uncertain = if (quality.isContaminated || d > 0.65f) 0f else 1f - ((maxOf(m, f, w) / 0.55f).coerceIn(0f, 1f)),
    )

    val rawStateLabel = when {
      quality.isContaminated -> StateLabel.SIGNAL_CONTAMINATED
      d > 0.65f -> StateLabel.SINKING
      m >= f && m >= w && m > 0.55f -> StateLabel.SETTLED
      f >= m && f >= w && f > 0.55f -> StateLabel.EFFORTFUL_FOCUS
      w > 0.55f -> StateLabel.MIND_WANDERING
      else -> StateLabel.UNCERTAIN
    }

    val alertness = clamp01(1f - d)
    val control = sigmoid(-z.tbr)
    // Settledness aims for relaxed-but-awake balance rather than theta-heavy sinking.
    val settledness = sigmoid(z.abr - (0.5f * z.tar))
    // Geometric mean, so a neutral baseline (both factors at 0.5) reads 50% before quality weighting,
    // and a high reading needs both settledness and alertness high together.
    val meditationProxy = clamp01(sqrt(settledness * alertness) * quality.qualityConfidence)

    return ClassifierOutput(
      rawStateLabel = rawStateLabel,
      quality = quality,
      zScores = z,
      probabilities = cleanProbabilities,
      sinkingEvidence = SinkingEvidence(
        tarContribution = tarContribution,
        tbrContribution = tbrContribution,
        entropyContribution = entropyContribution,
        abrContribution = abrContribution,
        logit = sinkingLogit,
      ),
      sinkingScore = d,
      settledScore = m,
      effortfulFocusScore = f,
      mindWanderingScore = w,
      alertness = alertness,
      control = control,
      settledness = settledness,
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
