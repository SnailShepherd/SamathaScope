package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SessionRecorderCsvTest {

  @Test
  fun header_includesDriftModelColumns() {
    val header = recordedFeatureCsvHeader()

    assertThat(header).contains("meditation_proxy")
    assertThat(header).contains("displayed_state_label")
    assertThat(header).contains("artefact_blink_norm_hz")
    assertThat(header).contains("ln_beta_low")
    assertThat(header).contains("alpha_centroid_hz")
    assertThat(header).contains("z_theta")
    assertThat(header).contains("z_alpha")
    assertThat(header).contains("z_beta_low")
    assertThat(header).contains("z_alpha_centroid")
    assertThat(header).contains("drift")
    assertThat(header).contains("mind_wandering")
    assertThat(header).contains("sinking")
    assertThat(header).contains("settled")
    assertThat(header).contains("displayed_sinking_score")
    assertThat(header).contains("feedback_value")
    assertThat(header).doesNotContain("effortful_focus")
    assertThat(header).doesNotContain("z_log_beta")
    assertThat(header).doesNotContain("d_logit")
    assertThat(header).doesNotContain("game_")
    assertThat(header).doesNotContain("scene_")
    assertThat(header.split(",").last()).isEqualTo("eyes_mode")
  }

  @Test
  fun row_serializesEnumsAndProbabilities() {
    val row = RecordedFeatureRow(
      timestampMs = 123L,
      poorSignal = 10,
      notch50Enabled = true,
      features = feature(),
      zScores = FeatureZScores(
        zTheta = 0.1f, zAlpha = 0.2f, zBetaLow = 0.3f, zAlphaCentroid = 0.4f,
        zTbr = 0.5f, zTar = 0.6f, zAbr = 0.7f, zEntropy = 0.8f, zEmg = 0.9f,
      ),
      quality = quality(),
      artefactCalibrationProfile = ArtefactCalibrationProfile(
        blinkNormalizationHz = 1.25f,
        emgNormalizationHfRatio = 0.42f,
        eyeMotionBlinkPeakHz = 2.0f,
        jawClenchHfPeakRatio = 0.7f,
        frownHfPeakRatio = 0.6f,
      ),
      rawProbabilities = StateProbabilities(
        contaminated = 0.1f, drift = 0.2f, mindWandering = 0.05f, sinking = 0.15f, settled = 0.7f, uncertain = 0.0f,
      ),
      smoothedProbabilities = StateProbabilities(
        contaminated = 0.2f, drift = 0.3f, mindWandering = 0.1f, sinking = 0.2f, settled = 0.8f, uncertain = 0.0f,
      ),
      rawStateLabel = StateLabel.SETTLED,
      displayedStateLabel = StateLabel.SETTLED,
      driftEvidence = DriftEvidence(
        zTheta = 0.1f,
        zAlpha = 0.2f,
        zBetaLow = 0.3f,
        zAlphaCentroid = 0.4f,
        drift = 0.5f,
        mindWandering = 0.2f,
        sinking = 0.3f,
        settled = 0.7f,
      ),
      displayedSinkingScore = 0.28f,
      alertness = 0.9f,
      control = 0.8f,
      settledness = 0.7f,
      meditationProxy = 0.6f,
      feedbackMetric = PlotType.MEDITATION_PROXY,
      feedbackValue = 0.55f,
    )

    val csv = row.toCsvRow()

    assertThat(csv).contains("SETTLED")
    assertThat(csv).contains("MEDITATION_PROXY")
    assertThat(csv).contains("1.250000")
    assertThat(csv).contains("0.200000")
    assertThat(csv.split(",")).hasSize(recordedFeatureCsvHeader().split(",").size)
  }

  private fun feature(): EegFeatures {
    return EegFeatures(
      windowStartMs = 0L,
      windowEndMs = 8_000L,
      pTheta = 1f,
      pAlpha = 2f,
      pBeta = 3f,
      pBetaLow = 1.5f,
      pHf = 0.5f,
      p4To13 = 4f,
      p4To30 = 5f,
      logTheta = 0.1f,
      logAlpha = 0.2f,
      logBeta = 0.3f,
      logBetaLow = 0.35f,
      logHf = -0.4f,
      relativeTheta = 0.2f,
      relativeAlpha = 0.3f,
      relativeBeta = 0.4f,
      relativeHf = 0.1f,
      tbr = 0.1f,
      tar = 0.2f,
      abr = 0.3f,
      thetaPeakHz = 5f,
      alphaPeakHz = 10f,
      alphaCentroidHz = 9.75f,
      spectralEntropy = 0.6f,
      emg = -1f,
      hfRatio = 0.1f,
      blinkRateHz = 0.1f,
      clipFraction = 0f,
      lineNoiseRatio = 0.02f,
      signalGapMs = 20L,
    )
  }

  private fun quality(): QualityMetrics {
    return QualityMetrics(
      poorSignal = 10,
      contact = 0.2f,
      lineNoise = 0.1f,
      emg = 0.1f,
      blink = 0.1f,
      clip = 0f,
      stall = 0.05f,
      artefactScore = 0.15f,
      qualityConfidence = 0.85f,
      hfRatio = 0.1f,
      blinkRateHz = 0.1f,
      clipFraction = 0f,
      signalGapMs = 20L,
      isContaminated = false,
      isCalibrationClean = true,
    )
  }
}
