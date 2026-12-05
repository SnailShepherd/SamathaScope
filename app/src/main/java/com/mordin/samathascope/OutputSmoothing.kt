package com.mordin.samathascope

import kotlin.math.min

/** Classifier output after smoothing, plus the state label the dashboard should show. */
internal data class SmoothedOutput(
  val probabilities: StateProbabilities,
  val alertness: Float,
  val control: Float,
  val settledness: Float,
  /** Frontal tension shown as (z + 4) / 8, so 0..1. */
  val frontalTension: Float,
  val artefactScore: Float,
  val qualityConfidence: Float,
  val meditationProxy: Float,
  val displayedSinkingScore: Float,
  val displayedState: StateLabel,
)

/**
 * Smooths the per-window classifier output (one update per second) and decides the displayed state.
 * Sinking is shown more cautiously than the raw classifier: it is capped during clean, settled
 * windows and the SINKING label needs either a strong reading or several sinking windows in a row.
 */
internal class OutputSmoother {
  private val contaminated = ExponentialSmoother(alpha = BASE_ALPHA)
  private val drift = ExponentialSmoother(alpha = BASE_ALPHA)
  private val mindWandering = ExponentialSmoother(alpha = BASE_ALPHA)
  private val sinking = ExponentialSmoother(alpha = BASE_ALPHA)
  private val settled = ExponentialSmoother(alpha = BASE_ALPHA)
  private val uncertain = ExponentialSmoother(alpha = BASE_ALPHA)
  private val alertness = ExponentialSmoother(alpha = BASE_ALPHA)
  private val control = ExponentialSmoother(alpha = BASE_ALPHA)
  private val settledness = ExponentialSmoother(alpha = BASE_ALPHA)
  private val frontalTension = ExponentialSmoother(alpha = BASE_ALPHA)
  private val artefact = ExponentialSmoother(alpha = BASE_ALPHA)
  private val qualityConfidence = ExponentialSmoother(alpha = BASE_ALPHA)
  private val meditationProxy = ExponentialSmoother(alpha = BASE_ALPHA)
  private val displayedSinking = ExponentialSmoother(alpha = DISPLAYED_SINKING_ALPHA)
  private val stateHold = StateHoldSmoother()
  private var sinkingWins = 0

  fun reset() {
    listOf(
      contaminated, drift, mindWandering, sinking, settled, uncertain,
      alertness, control, settledness, frontalTension,
      artefact, qualityConfidence, meditationProxy, displayedSinking,
    ).forEach { it.reset() }
    stateHold.reset()
    sinkingWins = 0
  }

  fun update(output: ClassifierOutput): SmoothedOutput {
    val probabilities = StateProbabilities(
      contaminated = contaminated.add(output.probabilities.contaminated),
      drift = drift.add(output.probabilities.drift),
      mindWandering = mindWandering.add(output.probabilities.mindWandering),
      sinking = sinking.add(output.probabilities.sinking),
      settled = settled.add(output.probabilities.settled),
      uncertain = uncertain.add(output.probabilities.uncertain),
    )
    val gatedState = gatedDisplayState(output)
    return SmoothedOutput(
      probabilities = probabilities,
      alertness = alertness.add(output.alertness),
      control = control.add(output.control),
      settledness = settledness.add(output.settledness),
      frontalTension = frontalTension.add((output.frontalTension + 4f) / 8f),
      artefactScore = artefact.add(output.quality.artefactScore),
      qualityConfidence = qualityConfidence.add(output.qualityConfidence),
      meditationProxy = meditationProxy.add(output.meditationProxy),
      displayedSinkingScore = displayedSinking.add(cappedDisplayedSinking(output)),
      displayedState = stateHold.update(candidate = gatedState, confidence = probabilities.valueFor(gatedState)),
    )
  }

  /**
   * Displayed sinking is capped in clean, settled windows (settledness above 0.70), to reduce
   * false sleepy-looking spikes while the mind is resting on the object.
   */
  private fun cappedDisplayedSinking(output: ClassifierOutput): Float {
    val calmSettledWindow = !output.quality.isContaminated && output.settledness > CALM_SETTLED_MIN
    return if (calmSettledWindow) min(output.probabilities.sinking, CALM_SINKING_CAP) else output.probabilities.sinking
  }

  private fun gatedDisplayState(output: ClassifierOutput): StateLabel {
    if (output.rawStateLabel != StateLabel.SINKING) {
      sinkingWins = 0
      return output.rawStateLabel
    }
    if (output.quality.isContaminated) {
      sinkingWins = 0
      return StateLabel.SIGNAL_CONTAMINATED
    }
    sinkingWins++
    val strongSinking = output.probabilities.drift > STRONG_SINKING_DRIFT &&
      output.zScores.zAlphaCentroid < -STRONG_SINKING_CENTROID
    return if (strongSinking || sinkingWins >= SINKING_WINS_REQUIRED) {
      StateLabel.SINKING
    } else {
      StateLabel.UNCERTAIN
    }
  }

  private companion object {
    const val BASE_ALPHA = 0.3f
    const val DISPLAYED_SINKING_ALPHA = 0.15f
    const val CALM_SINKING_CAP = 0.45f
    /** A window this settled caps the displayed sinking score. */
    const val CALM_SETTLED_MIN = 0.70f
    /** One window this strongly drifting, with alpha this much slower than baseline, shows SINKING at once. */
    const val STRONG_SINKING_DRIFT = 0.80f
    const val STRONG_SINKING_CENTROID = 0.5f
    const val SINKING_WINS_REQUIRED = 5
  }
}
