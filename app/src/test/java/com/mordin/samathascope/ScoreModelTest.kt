package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Test

class ScoreModelTest {

  @Test
  fun quality_includesLineNoiseInTotalArtefact() {
    val scorer = ScoreModel()
    val baseFeatures = feature(lineNoiseRatio = 0.02f)
    val highLineFeatures = feature(lineNoiseRatio = 0.40f)

    val base = scorer.quality(poorSignal = 10, features = baseFeatures)
    val highLine = scorer.quality(poorSignal = 10, features = highLineFeatures)

    assertThat(highLine.lineNoise).isGreaterThan(base.lineNoise)
    assertThat(highLine.artefactScore).isGreaterThan(base.artefactScore)
  }

  @Test
  fun classify_marksContaminatedWindowsAndSuppressesProxy() {
    val scorer = ScoreModel()
    scorer.setCalibration(calibration())

    val output = scorer.classify(
      poorSignal = 40,
      features = feature(hfRatio = 0.50f, blinkRateHz = 0.9f, blinkFraction = 0.6f, clipFraction = 0.02f),
    )

    assertThat(output.rawStateLabel).isEqualTo(StateLabel.SIGNAL_CONTAMINATED)
    assertThat(output.quality.isContaminated).isTrue()
    assertThat(output.meditationProxy).isLessThan(0.2f)
    // All state probabilities are zeroed in a contaminated window.
    assertThat(output.probabilities.drift).isEqualTo(0f)
    assertThat(output.probabilities.mindWandering).isEqualTo(0f)
    assertThat(output.probabilities.sinking).isEqualTo(0f)
    assertThat(output.probabilities.settled).isEqualTo(0f)
    assertThat(output.probabilities.uncertain).isEqualTo(0f)
  }

  @Test
  fun classify_atZeroZScores_readsEvenSplitAtHalf() {
    val scorer = ScoreModel()
    scorer.setCalibration(calibration())

    // Every feature at its baseline median: all z-scores are zero.
    val output = scorer.classify(poorSignal = 0, features = feature(), eyesClosed = true)

    assertThat(output.probabilities.drift).isWithin(0.01f).of(0.5f)
    assertThat(output.probabilities.settled).isWithin(0.01f).of(0.5f)
    assertThat(output.probabilities.mindWandering).isWithin(0.01f).of(0.25f)
    assertThat(output.probabilities.sinking).isWithin(0.01f).of(0.25f)
    assertThat(output.alertness).isWithin(0.01f).of(0.75f)
    // MP = sqrt(0.5 * 0.75) * QC = about 0.612 x QC.
    assertThat(output.meditationProxy).isWithin(0.01f).of(0.6124f * output.qualityConfidence)
  }

  @Test
  fun driftSplit_wanderingPlusSinkingAlwaysEqualsDrift() {
    val scorer = ScoreModel()
    scorer.setCalibration(calibration())
    val random = Random(seed = 42)

    repeat(100) {
      val features = feature(
        logTheta = random.nextFloat() * 4f - 2f,
        logAlpha = random.nextFloat() * 4f - 2f,
        logBetaLow = random.nextFloat() * 4f - 2f,
        alphaCentroidHz = 10f + random.nextFloat() * 2f - 1f,
      )
      val output = scorer.classify(poorSignal = 0, features = features, eyesClosed = random.nextBoolean())

      val w = output.probabilities.mindWandering.toDouble()
      val sk = output.probabilities.sinking.toDouble()
      val dr = output.probabilities.drift.toDouble()
      assertThat(abs(w + sk - dr)).isLessThan(1e-4)
    }
  }

  @Test
  fun alphaSign_eyesClosedRaisesAlphaLowersDriftAndRaisesSettled() {
    val scorer = ScoreModel()
    scorer.setCalibration(calibration())

    val lowAlpha = scorer.classify(poorSignal = 0, features = feature(logAlpha = -0.5f), eyesClosed = true)
    val highAlpha = scorer.classify(poorSignal = 0, features = feature(logAlpha = 0.5f), eyesClosed = true)

    assertThat(highAlpha.probabilities.drift).isLessThan(lowAlpha.probabilities.drift)
    assertThat(highAlpha.probabilities.settled).isGreaterThan(lowAlpha.probabilities.settled)
  }

  @Test
  fun alphaSign_eyesOpenRaisesAlphaRaisesDriftAndLowersSettled() {
    val scorer = ScoreModel()
    scorer.setCalibration(calibration())

    val lowAlpha = scorer.classify(poorSignal = 0, features = feature(logAlpha = -0.5f), eyesClosed = false)
    val highAlpha = scorer.classify(poorSignal = 0, features = feature(logAlpha = 0.5f), eyesClosed = false)

    assertThat(highAlpha.probabilities.drift).isGreaterThan(lowAlpha.probabilities.drift)
    assertThat(highAlpha.probabilities.settled).isLessThan(lowAlpha.probabilities.settled)
  }

  @Test
  fun labels_followTheDecisionRuleInOrder() {
    val scorer = ScoreModel()
    scorer.setCalibration(calibration())

    // Strong drift, faster-than-baseline alpha: MIND_WANDERING.
    val wandering = scorer.classify(poorSignal = 0, features = feature(logTheta = 2f, logAlpha = 2f, alphaCentroidHz = 10.8f), eyesClosed = false)
    assertThat(wandering.rawStateLabel).isEqualTo(StateLabel.MIND_WANDERING)

    // Strong drift, slower-than-baseline alpha: SINKING.
    val sinking = scorer.classify(poorSignal = 0, features = feature(logTheta = 2f, logAlpha = 2f, alphaCentroidHz = 9.2f), eyesClosed = false)
    assertThat(sinking.rawStateLabel).isEqualTo(StateLabel.SINKING)

    // Strong drift, alpha frequency at baseline: OFF_OBJECT (direction unclear).
    val offObject = scorer.classify(poorSignal = 0, features = feature(logTheta = 2f, logAlpha = 2f, alphaCentroidHz = 10f), eyesClosed = false)
    assertThat(offObject.rawStateLabel).isEqualTo(StateLabel.OFF_OBJECT)

    // Weak drift and strong settledness: SETTLED (eyes closed: alpha up, theta down).
    val settled = scorer.classify(poorSignal = 0, features = feature(logTheta = -0.5f, logAlpha = 1f), eyesClosed = true)
    assertThat(settled.rawStateLabel).isEqualTo(StateLabel.SETTLED)

    // Everything at baseline: UNCERTAIN.
    val uncertain = scorer.classify(poorSignal = 0, features = feature(), eyesClosed = true)
    assertThat(uncertain.rawStateLabel).isEqualTo(StateLabel.UNCERTAIN)
  }

  @Test
  fun labels_driftBeatsSettledWhenBothAreStrong() {
    val scorer = ScoreModel()
    scorer.setCalibration(calibration())

    // zT = 3, zA = 2 (eyes closed): Dr = sigmoid(1) > 0.6 and S = sigmoid(0.5) > 0.6, so the
    // drift branch wins regardless of settledness; the alpha centroid picks the direction.
    val wandering = scorer.classify(poorSignal = 0, features = feature(logTheta = 3f, logAlpha = 2f, alphaCentroidHz = 10.8f), eyesClosed = true)
    val offObject = scorer.classify(poorSignal = 0, features = feature(logTheta = 3f, logAlpha = 2f, alphaCentroidHz = 10f), eyesClosed = true)

    assertThat(wandering.rawStateLabel).isEqualTo(StateLabel.MIND_WANDERING)
    assertThat(offObject.rawStateLabel).isEqualTo(StateLabel.OFF_OBJECT)
    assertThat(wandering.probabilities.settled).isGreaterThan(0.6f)
  }

  @Test
  fun uncertainProbability_fallsAsDriftOrSettlednessRises() {
    val scorer = ScoreModel()
    scorer.setCalibration(calibration())

    val baseline = scorer.classify(poorSignal = 0, features = feature(), eyesClosed = true)
    val drifting = scorer.classify(poorSignal = 0, features = feature(logTheta = 2f, logAlpha = 2f, alphaCentroidHz = 10f), eyesClosed = false)

    assertThat(baseline.probabilities.uncertain).isWithin(0.01f).of(1f - 0.5f / 0.6f)
    assertThat(drifting.probabilities.uncertain).isEqualTo(0f)
  }

  @Test
  fun frontalTension_isZScoreOfEmgClampedAndShownAsEighths() {
    val scorer = ScoreModel()
    scorer.setCalibration(calibration())

    val atBaseline = scorer.classify(poorSignal = 0, features = feature(emg = -1f), eyesClosed = true)
    val tense = scorer.classify(poorSignal = 0, features = feature(emg = 1.5f), eyesClosed = true)
    val extreme = scorer.classify(poorSignal = 0, features = feature(emg = 20f), eyesClosed = true)

    assertThat(atBaseline.frontalTension).isWithin(0.01f).of(0f)
    assertThat(tense.frontalTension).isGreaterThan(0f)
    // The z-score is clamped to [-4, 4].
    assertThat(extreme.frontalTension).isEqualTo(4f)
  }

  private fun calibration(): Calibration {
    val stat = { median: Float -> RobustBaselineStat(median = median, mad = 0.5f, floor = 0.1f) }
    return Calibration(
      lnTheta = stat(0f),
      lnAlpha = stat(0f),
      lnBetaLow = stat(0f),
      alphaCentroid = stat(10f),
      emg = stat(-1f),
      tbr = stat(0f),
      tar = stat(0f),
      abr = stat(0.2f),
      entropy = stat(0.6f),
    )
  }

  private fun feature(
    lineNoiseRatio: Float = 0.02f,
    hfRatio: Float = 0.15f,
    blinkRateHz: Float = 0.1f,
    blinkFraction: Float = 0.05f,
    clipFraction: Float = 0f,
    logTheta: Float = 0f,
    logAlpha: Float = 0f,
    logBetaLow: Float = 0f,
    alphaCentroidHz: Float = 10f,
    spectralEntropy: Float = 0.6f,
    emg: Float = -1f,
  ): EegFeatures {
    return EegFeatures(
      windowStartMs = 0L,
      windowEndMs = 5_000L,
      pTheta = 1.5f,
      pAlpha = 2.0f,
      pBeta = 1.2f,
      pBetaLow = 0.8f,
      pHf = 0.4f,
      p4To13 = 2.4f,
      p4To30 = 4.7f,
      logTheta = logTheta,
      logAlpha = logAlpha,
      logBeta = 0.1f,
      logBetaLow = logBetaLow,
      logHf = -1.0f,
      relativeTheta = 0.3f,
      relativeAlpha = 0.4f,
      relativeBeta = 0.2f,
      relativeHf = hfRatio,
      tbr = 0f,
      tar = 0f,
      abr = 0.2f,
      thetaPeakHz = 5.5f,
      alphaPeakHz = 10f,
      alphaCentroidHz = alphaCentroidHz,
      spectralEntropy = spectralEntropy,
      emg = emg,
      hfRatio = hfRatio,
      blinkRateHz = blinkRateHz,
      clipFraction = clipFraction,
      lineNoiseRatio = lineNoiseRatio,
      signalGapMs = 20L,
      blinkFraction = blinkFraction,
    )
  }

  @Test
  fun ordinaryBlinking_isNotContamination_onlyAWindowMostlyCutOut() {
    val scorer = ScoreModel()
    // Blinks are cut out of the spectrum, so many blinks alone don't spoil a window.
    assertThat(scorer.quality(poorSignal = 0, features = feature(blinkRateHz = 0.9f, blinkFraction = 0.35f)).isContaminated).isFalse()
    assertThat(scorer.quality(poorSignal = 0, features = feature(blinkRateHz = 1.2f, blinkFraction = 0.55f)).isContaminated).isTrue()
  }

  @Test
  fun personalMuscleLimit_setsTheContaminationGate() {
    val default = ScoreModel()
    val personal = ScoreModel().apply { setArtefactCalibrationProfile(ArtefactCalibrationProfile(emgNormalizationHfRatio = 0.55f)) }
    val tense = feature(hfRatio = 0.5f)
    assertThat(default.quality(poorSignal = 0, features = tense).isContaminated).isTrue()
    assertThat(personal.quality(poorSignal = 0, features = tense).isContaminated).isFalse()
  }
}
