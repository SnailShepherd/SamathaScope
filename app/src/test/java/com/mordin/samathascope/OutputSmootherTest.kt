package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class OutputSmootherTest {

  @Test
  fun firstUpdate_passesValuesThroughThenSmooths() {
    val smoother = OutputSmoother()

    val first = smoother.update(output(settledness = 0.2f))
    val second = smoother.update(output(settledness = 1.0f))

    assertThat(first.settledness).isWithin(1e-6f).of(0.2f)
    // alpha 0.3: 0.3 * 1.0 + 0.7 * 0.2
    assertThat(second.settledness).isWithin(1e-6f).of(0.44f)
  }

  @Test
  fun frontalTension_smoothsTheShownEighthsValue() {
    val smoother = OutputSmoother()

    val first = smoother.update(output(frontalTensionZ = 0f))
    val second = smoother.update(output(frontalTensionZ = 4f))

    // z = 0 shows as (0 + 4) / 8 = 0.5; the next window eases towards (4 + 4) / 8 = 1.
    assertThat(first.frontalTension).isWithin(1e-6f).of(0.5f)
    assertThat(second.frontalTension).isWithin(1e-6f).of(0.65f)
  }

  @Test
  fun sinkingLabel_needsFiveSinkingWindowsUnlessStrong() {
    val smoother = OutputSmoother()
    val shown = (1..5).map { smoother.update(output(label = StateLabel.SINKING, sinking = 0.70f)).displayedState }

    assertThat(shown.take(4)).doesNotContain(StateLabel.SINKING)
    assertThat(shown.last()).isEqualTo(StateLabel.SINKING)
  }

  @Test
  fun strongSinking_needsBothHighDriftAndSlowAlpha() {
    val smoother = OutputSmoother()

    // High drift alone (alpha at baseline) is not enough any more.
    val driftOnly = smoother.update(output(label = StateLabel.SINKING, sinking = 0.95f, drift = 0.95f, zAlphaCentroid = 0f))
    assertThat(driftOnly.displayedState).isNotEqualTo(StateLabel.SINKING)

    val withSlowAlpha = smoother.update(output(label = StateLabel.SINKING, sinking = 0.95f, drift = 0.95f, zAlphaCentroid = -0.8f))
    assertThat(withSlowAlpha.displayedState).isEqualTo(StateLabel.SINKING)
  }

  @Test
  fun strongSinking_afterFiveWindowsAlsoShowsWithoutSlowAlpha() {
    val smoother = OutputSmoother()
    val shown = (1..5).map { smoother.update(output(label = StateLabel.SINKING, sinking = 0.95f, drift = 0.95f, zAlphaCentroid = 0f)).displayedState }

    assertThat(shown.last()).isEqualTo(StateLabel.SINKING)
  }

  @Test
  fun displayedSinking_isCappedInCleanWindowsSettledAboveSevenTenths() {
    val smoother = OutputSmoother()

    val calm = smoother.update(output(sinking = 0.9f, settledness = 0.75f))

    assertThat(calm.displayedSinkingScore).isWithin(1e-6f).of(0.45f)
  }

  @Test
  fun displayedSinking_isNotCappedBelowSevenTenthsSettledness() {
    val smoother = OutputSmoother()

    val lessSettled = smoother.update(output(sinking = 0.9f, settledness = 0.65f))

    assertThat(lessSettled.displayedSinkingScore).isWithin(1e-4f).of(0.9f)
  }

  @Test
  fun labels_needThreeWindowsOrASmoothedProbabilityOfSevenTenths() {
    val smoother = OutputSmoother()

    // Settledness just under the immediate threshold: the label must win three windows in a row.
    val first = smoother.update(output(label = StateLabel.SETTLED, settledProbability = 0.65f, settledness = 0.7f))
    val second = smoother.update(output(label = StateLabel.SETTLED, settledProbability = 0.65f, settledness = 0.7f))
    val third = smoother.update(output(label = StateLabel.SETTLED, settledProbability = 0.65f, settledness = 0.7f))

    assertThat(first.displayedState).isEqualTo(StateLabel.UNCERTAIN)
    assertThat(second.displayedState).isEqualTo(StateLabel.UNCERTAIN)
    assertThat(third.displayedState).isEqualTo(StateLabel.SETTLED)

    // A smoothed probability of at least 0.70 shows at once (here: mind wandering).
    val immediateSmoother = OutputSmoother()
    val immediate = immediateSmoother.update(output(label = StateLabel.MIND_WANDERING, mindWandering = 0.75f))
    assertThat(immediate.displayedState).isEqualTo(StateLabel.MIND_WANDERING)
  }

  @Test
  fun offObject_usesDriftAsItsHoldProbability() {
    val smoother = OutputSmoother()

    // Drift well above 0.70 smoothed, so OFF_OBJECT shows on the first window.
    val shown = smoother.update(output(label = StateLabel.OFF_OBJECT, drift = 0.90f))
    assertThat(shown.displayedState).isEqualTo(StateLabel.OFF_OBJECT)

    // A weak drift cannot show OFF_OBJECT at once.
    val weaker = OutputSmoother()
    val notYet = weaker.update(output(label = StateLabel.OFF_OBJECT, drift = 0.55f))
    assertThat(notYet.displayedState).isEqualTo(StateLabel.UNCERTAIN)
  }

  @Test
  fun reset_forgetsHistory() {
    val smoother = OutputSmoother()
    repeat(4) { smoother.update(output(label = StateLabel.SINKING, sinking = 0.70f, settledness = 0.1f)) }

    smoother.reset()
    val afterReset = smoother.update(output(label = StateLabel.SINKING, sinking = 0.70f, settledness = 0.9f))

    assertThat(afterReset.displayedState).isNotEqualTo(StateLabel.SINKING)
    assertThat(afterReset.settledness).isWithin(1e-6f).of(0.9f)
  }

  private fun output(
    label: StateLabel = StateLabel.SETTLED,
    sinking: Float = 0.2f,
    sinkingProbability: Float = sinking,
    drift: Float = 0.3f,
    settledness: Float = 0.5f,
    settledProbability: Float = settledness,
    mindWandering: Float = 0.1f,
    qualityConfidence: Float = 0.9f,
    frontalTensionZ: Float = 0f,
    zAlphaCentroid: Float = 0f,
  ): ClassifierOutput {
    val quality = QualityMetrics(
      poorSignal = 0, contact = 0f, lineNoise = 0f, emg = 0f, blink = 0f, clip = 0f, stall = 0f,
      artefactScore = 1f - qualityConfidence, qualityConfidence = qualityConfidence, hfRatio = 0.1f,
      blinkRateHz = 0f, clipFraction = 0f, signalGapMs = 0L, isContaminated = false, isCalibrationClean = true,
    )
    return ClassifierOutput(
      rawStateLabel = label,
      quality = quality,
      zScores = FeatureZScores(
        zTheta = 0f, zAlpha = 0f, zBetaLow = 0f, zAlphaCentroid = zAlphaCentroid,
        zTbr = 0f, zTar = 0f, zAbr = 0f, zEntropy = 0f, zEmg = 0f,
      ),
      probabilities = StateProbabilities(
        contaminated = 0f,
        drift = drift,
        mindWandering = mindWandering,
        sinking = sinkingProbability,
        settled = settledProbability,
        uncertain = 0.1f,
      ),
      driftEvidence = DriftEvidence(0f, 0f, 0f, zAlphaCentroid, drift, 0.1f, sinking, settledProbability),
      alertness = 1f - sinking,
      control = 0.5f,
      settledness = settledness,
      frontalTension = frontalTensionZ,
      qualityConfidence = qualityConfidence,
      meditationProxy = 0.5f,
    )
  }
}
