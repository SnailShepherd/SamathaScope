package com.mordin.samathascope

/** Length of the clean-baseline calibration: the first half eyes open, the second eyes closed. */
internal const val CALIBRATION_SECONDS = 60

/** Length of each guided artefact-calibration prompt (look left/right, jaw clench, ...). */
/**
 * Each artefact task lasts this long. Analysis windows are [ANALYSIS_WINDOW_SECONDS] long, so a task
 * must outlast the reaction time plus [ARTEFACT_MIN_OVERLAP_MS] to yield samples of its own.
 */
internal const val ARTEFACT_PROMPT_SECONDS = 6

/** Time to react to the chime that announces a task; windows before it don't count. */
internal const val ARTEFACT_REACTION_MS = 500L

/** A window counts towards a task only with at least this much of it inside the task. */
internal const val ARTEFACT_MIN_OVERLAP_MS = 2_500L

/**
 * True when an analysis window ([windowStartMs]..[windowEndMs]) mostly shows the task that started at
 * [promptStartMs]: at least [ARTEFACT_MIN_OVERLAP_MS] of it lies after the task began (plus the
 * reaction time). Without this, a window would mix the end of one task with the start of the next.
 */
internal fun artefactWindowCounts(windowStartMs: Long, windowEndMs: Long, promptStartMs: Long): Boolean {
  val insideMs = windowEndMs - maxOf(windowStartMs, promptStartMs + ARTEFACT_REACTION_MS)
  return insideMs >= ARTEFACT_MIN_OVERLAP_MS
}

data class RobustBaselineStat(
  val median: Float,
  val mad: Float,
  val floor: Float,
) {
  fun z(value: Float): Float {
    val denominator = maxOf(mad, floor)
    return (0.6745f * (value - median) / denominator).coerceIn(-4f, 4f)
  }

  /** Linear blend: [weight] 0 keeps this stat, 1 gives [other]. */
  fun blend(other: RobustBaselineStat, weight: Float): RobustBaselineStat {
    val w = weight.coerceIn(0f, 1f)
    return RobustBaselineStat(
      median = median + w * (other.median - median),
      mad = mad + w * (other.mad - mad),
      floor = floor,
    )
  }
}

data class Calibration(
  // The features the scores are built from.
  val lnTheta: RobustBaselineStat,
  val lnAlpha: RobustBaselineStat,
  val lnBetaLow: RobustBaselineStat,
  val alphaCentroid: RobustBaselineStat,
  val emg: RobustBaselineStat,
  // Recorded diagnostics; the scores never read them.
  val tbr: RobustBaselineStat,
  val tar: RobustBaselineStat,
  val abr: RobustBaselineStat,
  val entropy: RobustBaselineStat,
) {
  fun zScores(features: EegFeatures): FeatureZScores {
    return FeatureZScores(
      zTheta = lnTheta.z(features.logTheta),
      zAlpha = lnAlpha.z(features.logAlpha),
      zBetaLow = lnBetaLow.z(features.logBetaLow),
      zAlphaCentroid = alphaCentroid.z(features.alphaCentroidHz),
      zTbr = tbr.z(features.tbr),
      zTar = tar.z(features.tar),
      zAbr = abr.z(features.abr),
      zEntropy = entropy.z(features.spectralEntropy),
      zEmg = emg.z(features.emg),
    )
  }

  fun blend(other: Calibration, weight: Float): Calibration {
    return Calibration(
      lnTheta = lnTheta.blend(other.lnTheta, weight),
      lnAlpha = lnAlpha.blend(other.lnAlpha, weight),
      lnBetaLow = lnBetaLow.blend(other.lnBetaLow, weight),
      alphaCentroid = alphaCentroid.blend(other.alphaCentroid, weight),
      emg = emg.blend(other.emg, weight),
      tbr = tbr.blend(other.tbr, weight),
      tar = tar.blend(other.tar, weight),
      abr = abr.blend(other.abr, weight),
      entropy = entropy.blend(other.entropy, weight),
    )
  }
}

data class CalibrationFeatureSample(
  val features: EegFeatures,
  val quality: QualityMetrics,
  /** Calibration half the window ended in (eyes open first, then eyes closed). */
  val phase: SessionMode = SessionMode.EYES_CLOSED,
  /** True when the whole window lies inside that half, with no pause in it. */
  val pure: Boolean = true,
)

data class ArtefactCalibrationSample(
  val prompt: ArtefactPrompt,
  val features: EegFeatures,
)

/**
 * Clean-baseline calibration: [calibrationSeconds] split into two halves, one with the eyes open and
 * one with them closed, starting with [firstHalf]. Each half yields its own baseline and a session is scored against the half matching its
 * [SessionMode]. During the session the baseline adapts slowly (see [buildAdaptiveCalibration]).
 *
 * [nowMs] must be the same monotonic clock that stamps [EegFeatures.windowStartMs], so windows that
 * straddle the phase change or a pause can be recognised.
 */
class CalibrationManager(
  val calibrationSeconds: Int = CALIBRATION_SECONDS,
  private val pointsPerSecond: Int = 1,
  private val adaptiveWindowSeconds: Int = 1800,
  private val adaptivePriorWindows: Int = 600,
  private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
) {
  private var startedAtMs: Long = UNSET
  private var pausedAtMs: Long = UNSET
  private var pausedAccumMs = 0L
  private var lastResumeMs: Long = UNSET
  private var secondHalfStartMs: Long = UNSET
  private var finished = false
  private val samples = ArrayList<CalibrationFeatureSample>(calibrationSeconds * pointsPerSecond)

  private val adaptiveCapacity = (adaptiveWindowSeconds * pointsPerSecond).coerceAtLeast(20)
  // One adaptive pool per eyes state: a session can switch between them, and eyes-open windows must
  // never drift the eyes-closed baseline (or the other way round).
  private val adaptivePools = SessionMode.entries.associateWith { ArrayDeque<CalibrationFeatureSample>(adaptiveCapacity) }
  // Usable but not fully clean windows, recent ones only: they fill in a baseline when too few clean
  // windows exist yet (e.g. calibration was skipped and the person blinks a lot).
  private val backupPools = SessionMode.entries.associateWith { ArrayDeque<CalibrationFeatureSample>(BACKUP_CAPACITY) }
  private val artefactSamples = ArrayList<ArtefactCalibrationSample>(ArtefactPrompt.entries.size * 8)

  private val halfMs get() = calibrationSeconds * 1000L / 2

  /** The half calibration starts with: the session's eyes state (eyes open when it switches automatically). */
  var firstHalf: SessionMode = SessionMode.EYES_OPEN
    private set

  fun reset(first: SessionMode = SessionMode.EYES_OPEN) {
    firstHalf = first
    startedAtMs = nowMs()
    pausedAtMs = UNSET
    pausedAccumMs = 0L
    lastResumeMs = startedAtMs
    secondHalfStartMs = UNSET
    finished = false
    samples.clear()
    adaptivePools.values.forEach { it.clear() }
    backupPools.values.forEach { it.clear() }
    artefactSamples.clear()
  }

  /** Freezes the calibration timer, e.g. while the session is paused. */
  fun pause() {
    if (startedAtMs == UNSET || pausedAtMs != UNSET) return
    pausedAtMs = nowMs()
  }

  fun resume() {
    if (pausedAtMs == UNSET) return
    val now = nowMs()
    pausedAccumMs += (now - pausedAtMs).coerceAtLeast(0L)
    pausedAtMs = UNSET
    lastResumeMs = now
  }

  private fun activeElapsedMs(): Long {
    if (startedAtMs == UNSET) return 0L
    val reference = if (pausedAtMs != UNSET) pausedAtMs else nowMs()
    return (reference - startedAtMs - pausedAccumMs).coerceAtLeast(0L)
  }

  /**
   * The half of calibration currently running: [firstHalf], then the other one. Starting with the
   * session's own eyes state means a skip after the first half still leaves the baseline it needs.
   */
  fun currentPhase(): SessionMode {
    val active = activeElapsedMs()
    if (active < halfMs) return firstHalf
    if (secondHalfStartMs == UNSET) {
      val reference = if (pausedAtMs != UNSET) pausedAtMs else nowMs()
      secondHalfStartMs = reference - (active - halfMs)
    }
    return if (firstHalf == SessionMode.EYES_OPEN) SessionMode.EYES_CLOSED else SessionMode.EYES_OPEN
  }

  fun addSample(features: EegFeatures, quality: QualityMetrics) {
    if (startedAtMs == UNSET) reset()
    if (finished || isDone()) return
    val phase = currentPhase()
    val phaseStartMs = if (phase == firstHalf) startedAtMs else secondHalfStartMs
    val pure = features.windowStartMs >= maxOf(phaseStartMs, lastResumeMs)
    samples += CalibrationFeatureSample(features = features, quality = quality, phase = phase, pure = pure)
  }

  fun remainingSeconds(): Int {
    if (startedAtMs == UNSET) return calibrationSeconds
    val elapsed = (activeElapsedMs() / 1000L).toInt()
    return (calibrationSeconds - elapsed).coerceAtLeast(0)
  }

  /** Time left, to the millisecond: for the notification's countdown, which runs on by itself. */
  fun remainingMs(): Long {
    if (startedAtMs == UNSET) return calibrationSeconds * 1000L
    return (calibrationSeconds * 1000L - activeElapsedMs()).coerceAtLeast(0L)
  }

  fun isDone(): Boolean = remainingSeconds() <= 0 && samples.size >= MIN_BASELINE_SAMPLES

  /**
   * Ends the clean-calibration phase, either because the timer ran out or because the user skipped it,
   * and returns the baseline for [mode].
   *
   * It uses the windows recorded in the matching half, preferring those fully inside it. Returns null
   * when that half has too few windows for a trustworthy baseline (e.g. an early skip); the caller then
   * leaves the scorer uncalibrated (neutral z-scores) until [buildAdaptiveCalibration] has enough clean
   * session windows. The other half is never substituted: its eyes state would not match the session.
   */
  fun finish(mode: SessionMode): Calibration? {
    finished = true
    return baselineFor(mode)
  }

  /**
   * The calibration baseline for [mode] from the matching half, or null if that half has too few
   * windows. Used at the end of calibration and whenever a session switches eyes state.
   */
  fun baselineFor(mode: SessionMode): Calibration? {
    val phaseSamples = samples.filter { it.phase == mode }
    val pureSamples = phaseSamples.filter { it.pure }
    val source = when {
      pureSamples.size >= MIN_BASELINE_SAMPLES -> pureSamples
      phaseSamples.size >= MIN_BASELINE_SAMPLES -> phaseSamples
      else -> return null
    }
    return buildBaseline(preferClean(source))
  }

  /** Clean windows, backfilled with the least-contaminated others up to [MIN_BASELINE_SAMPLES]. */
  private fun preferClean(source: List<CalibrationFeatureSample>): List<CalibrationFeatureSample> {
    val clean = source.filter { it.quality.isCalibrationClean }
    if (clean.size >= MIN_BASELINE_SAMPLES) return clean
    val extrasNeeded = MIN_BASELINE_SAMPLES - clean.size
    return clean + source
      .filterNot { it.quality.isCalibrationClean }
      .sortedWith(sampleComparator())
      .take(extrasNeeded)
  }

  /**
   * Adds a session window to the adaptive pool for [mode].
   *
   * Once a calibration baseline exists ([hasCalibrationBaseline]), only clean windows that are
   * settled and not sinking ([settledScore] > 0.5, [sinkingScore] < 0.35) enter the rolling window:
   * electrode settling is followed while a sustained good state is not quickly re-centred to
   * neutral and a slow slide towards sinking is not absorbed into the baseline. Without a baseline
   * every clean window enters (the scores are neutral then, so [settledScore] would never pass).
   */
  fun addAdaptiveSample(
    features: EegFeatures,
    quality: QualityMetrics,
    mode: SessionMode = SessionMode.EYES_CLOSED,
    settledScore: Float,
    sinkingScore: Float,
    hasCalibrationBaseline: Boolean,
  ) {
    if (!finished && !isDone()) return
    if (quality.isContaminated) return
    if (hasCalibrationBaseline && !(settledScore > ADAPT_SETTLED_MIN && sinkingScore < ADAPT_SINKING_MAX)) return
    if (!quality.isCalibrationClean) {
      val backup = backupPools.getValue(mode)
      if (backup.size >= BACKUP_CAPACITY) backup.removeFirst()
      backup.addLast(CalibrationFeatureSample(features = features, quality = quality, phase = mode))
      return
    }
    val pool = adaptivePools.getValue(mode)
    if (pool.size >= adaptiveCapacity) {
      pool.removeFirst()
    }
    pool.addLast(CalibrationFeatureSample(features = features, quality = quality, phase = mode))
  }

  /**
   * The baseline to score with right now, or null if there is nothing new to apply.
   *
   * With a calibration [prior], the result blends it with the robust stats of the clean session windows
   * from the last [adaptiveWindowSeconds]: the session's weight is n / (n + [adaptivePriorWindows]), so
   * it reaches 50% after 10 minutes of clean signal and at most 75% at a full 30-minute window. Slow
   * drift (electrode settling, fatigue) is followed while a sustained good state is not quickly
   * re-centred to neutral. Without a prior (calibration skipped) the session windows are used alone.
   * While fewer than [MIN_BASELINE_SAMPLES] clean windows exist, the least contaminated of the recent
   * usable windows fill in, so a baseline forms within about 20 s of usable signal.
   */
  fun buildAdaptiveCalibration(prior: Calibration?, mode: SessionMode = SessionMode.EYES_CLOSED): Calibration? {
    val pool = adaptivePools.getValue(mode)
    // Too few clean windows: fill in with the least contaminated usable ones, as calibration does.
    val source = if (pool.size >= MIN_BASELINE_SAMPLES) {
      pool.toList()
    } else {
      val extras = backupPools.getValue(mode).sortedWith(sampleComparator()).take(MIN_BASELINE_SAMPLES - pool.size)
      pool.toList() + extras
    }
    val count = source.size
    if (count < MIN_BASELINE_SAMPLES) return null
    val session = buildBaseline(source)
    if (prior == null) return session
    val weight = count.toFloat() / (count + adaptivePriorWindows).toFloat()
    return prior.blend(session, weight)
  }

  fun adaptiveSampleCount(mode: SessionMode = SessionMode.EYES_CLOSED): Int = adaptivePools.getValue(mode).size

  fun resetArtefactCapture() {
    artefactSamples.clear()
  }

  fun addArtefactSample(prompt: ArtefactPrompt, features: EegFeatures) {
    artefactSamples += ArtefactCalibrationSample(prompt = prompt, features = features)
  }

  fun buildArtefactCalibrationProfile(): ArtefactCalibrationProfile {
    val eyeMotionBlinkPeak = artefactSamples
      .filter { it.prompt == ArtefactPrompt.LOOK_LEFT_RIGHT || it.prompt == ArtefactPrompt.LOOK_UP_DOWN }
      .maxOfOrNull { it.features.blinkRateHz }
      ?: 0f
    val blinkTaskPeak = artefactSamples
      .filter { it.prompt == ArtefactPrompt.BLINK }
      .maxOfOrNull { it.features.blinkRateHz }
      ?: 0f
    val jawPeak = artefactSamples
      .filter { it.prompt == ArtefactPrompt.JAW_CLENCH }
      .maxOfOrNull { it.features.hfRatio }
      ?: 0f
    val frownPeak = artefactSamples
      .filter { it.prompt == ArtefactPrompt.FROWN }
      .maxOfOrNull { it.features.hfRatio }
      ?: 0f
    val squeezePeak = artefactSamples
      .filter { it.prompt == ArtefactPrompt.EYE_SQUEEZE }
      .maxOfOrNull { it.features.hfRatio }
      ?: 0f
    // How tall this person's deliberate blinks are: the median of the blink heights the detector
    // found in the blink task's windows.
    val blinkHeights = artefactSamples
      .filter { it.prompt == ArtefactPrompt.BLINK && it.features.blinkAmplitude > 0f }
      .map { it.features.blinkAmplitude }
      .sorted()
    val blinkAmplitude = if (blinkHeights.isEmpty()) 0f else blinkHeights[blinkHeights.size / 2]

    return ArtefactCalibrationProfile(
      // Deliberate blinks are the best example of what a blink looks like in this person's signal;
      // eye movements stand in when the blink task gave no sample.
      blinkNormalizationHz = maxOf(1.0f, (if (blinkTaskPeak > 0f) blinkTaskPeak else eyeMotionBlinkPeak) * 0.6f),
      // The muscle limit: 60% of the strongest deliberate tension (jaw, frown, eye squeeze).
      emgNormalizationHfRatio = maxOf(DEFAULT_EMG_GATE, maxOf(jawPeak, frownPeak, squeezePeak) * 0.6f),
      eyeMotionBlinkPeakHz = eyeMotionBlinkPeak,
      jawClenchHfPeakRatio = jawPeak,
      frownHfPeakRatio = frownPeak,
      blinkTaskPeakHz = blinkTaskPeak,
      eyeSqueezeHfPeakRatio = squeezePeak,
      blinkAmplitude = blinkAmplitude,
    )
  }

  private fun buildBaseline(source: List<CalibrationFeatureSample>): Calibration {
    return Calibration(
      lnTheta = buildStat(source.map { it.features.logTheta }, LOG_POWER_MAD_FLOOR),
      lnAlpha = buildStat(source.map { it.features.logAlpha }, LOG_POWER_MAD_FLOOR),
      lnBetaLow = buildStat(source.map { it.features.logBetaLow }, LOG_POWER_MAD_FLOOR),
      alphaCentroid = buildStat(source.map { it.features.alphaCentroidHz }, ALPHA_CENTROID_MAD_FLOOR_HZ),
      emg = buildStat(source.map { it.features.emg }, 0.08f),
      tbr = buildStat(source.map { it.features.tbr }, 0.08f),
      tar = buildStat(source.map { it.features.tar }, 0.08f),
      abr = buildStat(source.map { it.features.abr }, 0.08f),
      entropy = buildStat(source.map { it.features.spectralEntropy }, 0.03f),
    )
  }

  private fun buildStat(values: List<Float>, floor: Float): RobustBaselineStat {
    if (values.isEmpty()) {
      return RobustBaselineStat(median = 0f, mad = floor, floor = floor)
    }
    val median = median(values)
    val deviations = values.map { kotlin.math.abs(it - median) }
    return RobustBaselineStat(
      median = median,
      mad = median(deviations).coerceAtLeast(floor),
      floor = floor,
    )
  }

  private fun median(values: List<Float>): Float {
    if (values.isEmpty()) return 0f
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 0) {
      (sorted[middle - 1] + sorted[middle]) / 2f
    } else {
      sorted[middle]
    }
  }

  private fun sampleComparator(): Comparator<CalibrationFeatureSample> {
    return compareBy<CalibrationFeatureSample>(
      { it.quality.artefactScore },
      { it.quality.poorSignal },
      { it.features.blinkFraction },
      { it.features.hfRatio },
      { it.features.clipFraction },
      { it.features.signalGapMs },
    )
  }

  private companion object {
    const val UNSET = Long.MIN_VALUE
    const val MIN_BASELINE_SAMPLES = 20
    /** Recent usable (not clean) windows kept for filling in a baseline: 2 minutes. */
    const val BACKUP_CAPACITY = 120
    /** The MAD floor shared by the log-power features (ln of band power). */
    const val LOG_POWER_MAD_FLOOR = 0.10f
    /** The alpha centroid's own MAD floor: it is a frequency, not a log power. */
    const val ALPHA_CENTROID_MAD_FLOOR_HZ = 0.1f
    /** With a calibration baseline, a session window adapts it only when this settled or more. */
    const val ADAPT_SETTLED_MIN = 0.5f
    /** With a calibration baseline, a session window adapts it only below this sinking score. */
    const val ADAPT_SINKING_MAX = 0.35f
  }
}
