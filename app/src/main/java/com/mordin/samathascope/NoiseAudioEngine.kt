package com.mordin.samathascope

import kotlin.math.exp
import kotlin.math.pow
import kotlin.random.Random

/**
 * Noise level for a feedback value in [0, 1]. By default better feedback is quieter: feedback 1 gives
 * [gMinDb] and 0 gives [gMaxDb]; [invertReward] flips that. [gamma] shapes the curve in between.
 */
internal fun feedbackBaseDb(feedback: Float, invertReward: Boolean, gamma: Float, gMinDb: Int, gMaxDb: Int): Float {
  val signal = feedback.coerceIn(0f, 1f)
  val mapped = if (invertReward) signal else 1f - signal
  return gMinDb + mapped.pow(gamma) * (gMaxDb - gMinDb)
}

/** Coloured noise whose level follows the feedback value (see [feedbackBaseDb]). */
internal class NoiseAudioEngine : PcmStreamEngine() {
  private data class NoiseState(
    var brown: Float = 0f,
    var lastWhite: Float = 0f,
    var blueMemory: Float = 0f,
    var pink0: Float = 0f,
    var pink1: Float = 0f,
    var pink2: Float = 0f,
    var pink3: Float = 0f,
    var pink4: Float = 0f,
    var pink5: Float = 0f,
    var pink6: Float = 0f,
  )

  // Audio thread only.
  private val leftNoise = NoiseState()
  private val rightNoise = NoiseState()
  private var baseAmp = 0f

  override fun render(out: FloatArray, frames: Int, dt: Float) {
    val s = settings
    val baseDb = feedbackBaseDb(targetFeedback, s.invertReward, s.gamma, s.gMinDb, s.gMaxDb)
    debugBaseDb = baseDb
    val targetAmp = dbToAmp(baseDb)
    val tau = if (targetAmp > baseAmp) ATTACK_SECONDS else RELEASE_SECONDS
    baseAmp += (1f - exp(-dt / tau)) * (targetAmp - baseAmp)

    var cursor = 0
    repeat(frames) {
      out[cursor++] = sampleNoise(leftNoise, s.noiseColor) * baseAmp
      out[cursor++] = sampleNoise(rightNoise, s.noiseColor) * baseAmp
    }
  }

  private companion object {
    const val ATTACK_SECONDS = 0.3f
    const val RELEASE_SECONDS = 1.5f
  }

  private fun sampleNoise(state: NoiseState, color: NoiseColor): Float {
    val white = (Random.nextFloat() * 2f) - 1f
    return when (color) {
      NoiseColor.WHITE -> white
      NoiseColor.PINK -> samplePink(state, white)
      NoiseColor.BROWN -> sampleBrown(state, white)
      NoiseColor.BLUE -> sampleBlue(state, white)
    }.coerceIn(-1f, 1f)
  }

  private fun samplePink(state: NoiseState, white: Float): Float {
    state.pink0 = (0.99886f * state.pink0) + (white * 0.0555179f)
    state.pink1 = (0.99332f * state.pink1) + (white * 0.0750759f)
    state.pink2 = (0.96900f * state.pink2) + (white * 0.1538520f)
    state.pink3 = (0.86650f * state.pink3) + (white * 0.3104856f)
    state.pink4 = (0.55000f * state.pink4) + (white * 0.5329522f)
    state.pink5 = (-0.7616f * state.pink5) - (white * 0.0168980f)
    val pink = (
      state.pink0 +
        state.pink1 +
        state.pink2 +
        state.pink3 +
        state.pink4 +
        state.pink5 +
        state.pink6 +
        (white * 0.5362f)
      ) * 0.18f
    state.pink6 = white * 0.115926f
    return pink
  }

  private fun sampleBrown(state: NoiseState, white: Float): Float {
    state.brown = ((state.brown + (white * 0.08f)) * 0.985f).coerceIn(-1.2f, 1.2f)
    return (state.brown * 2.6f).coerceIn(-1f, 1f)
  }

  private fun sampleBlue(state: NoiseState, white: Float): Float {
    val differentiated = white - state.lastWhite
    state.lastWhite = white
    state.blueMemory = (state.blueMemory * 0.22f) + differentiated
    return (state.blueMemory * 1.6f).coerceIn(-1f, 1f)
  }
}
