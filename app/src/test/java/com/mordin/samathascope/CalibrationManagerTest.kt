package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class CalibrationManagerTest {

  private val W = ANALYSIS_WINDOW_SECONDS

  /** Runs a full 60 s calibration: eyes-open windows at [openLogBetaLow], eyes-closed at [closedLogBetaLow]. */
  private fun calibrate(
    manager: CalibrationManager,
    clock: LongArray,
    openLogBetaLow: Float = 0.2f,
    closedLogBetaLow: Float = 1.0f,
    straddleLogBetaLow: Float = closedLogBetaLow,
  ) {
    val scorer = ScoreModel()
    clock[0] = 0L
    manager.reset()
    // A window ending at t seconds starts at t - W.
    for (t in W..60) {
      clock[0] = t * 1_000L
      val startsInClosedHalf = t - W >= 30
      val logBetaLow = when {
        t <= 30 -> openLogBetaLow
        startsInClosedHalf -> closedLogBetaLow
        else -> straddleLogBetaLow
      }
      val features = feature(index = t - W, logBetaLow = logBetaLow)
      manager.addSample(features = features, quality = scorer.quality(poorSignal = 10, features = features))
    }
  }

  @Test
  fun finish_scoresAgainstTheHalfMatchingTheSessionMode() {
    val clock = longArrayOf(0L)
    val manager = CalibrationManager(calibrationSeconds = 60, nowMs = { clock[0] })

    // Windows straddling the switch to eyes closed carry an outlier value that must be left out.
    calibrate(manager, clock, openLogBetaLow = 0.2f, closedLogBetaLow = 1.0f, straddleLogBetaLow = 9f)

    assertThat(manager.isDone()).isTrue()
    assertThat(manager.finish(SessionMode.EYES_OPEN)!!.lnBetaLow.median).isWithin(0.01f).of(0.2f)
    val closed = manager.finish(SessionMode.EYES_CLOSED)!!
    assertThat(closed.lnBetaLow.median).isWithin(0.01f).of(1.0f)
    assertThat(closed.lnBetaLow.mad).isLessThan(0.2f)
  }

  @Test
  fun baselines_keepAlphaCentroidInHertzAndLogPowersOnTheSharedFloor() {
    val clock = longArrayOf(0L)
    val manager = CalibrationManager(calibrationSeconds = 60, nowMs = { clock[0] })
    val scorer = ScoreModel()

    manager.reset()
    for (t in W..60) {
      clock[0] = t * 1_000L
      val features = feature(index = t - W, logBetaLow = 1.0f, alphaCentroidHz = 9.6f)
      manager.addSample(features = features, quality = scorer.quality(poorSignal = 10, features = features))
    }

    val baseline = manager.finish(SessionMode.EYES_CLOSED)!!
    assertThat(baseline.alphaCentroid.median).isWithin(0.01f).of(9.6f)
    // The alpha centroid is a frequency: a tenth of a hertz is the smallest move that counts.
    assertThat(baseline.alphaCentroid.floor).isEqualTo(0.1f)
    assertThat(baseline.lnTheta.floor).isEqualTo(0.10f)
    assertThat(baseline.lnAlpha.floor).isEqualTo(0.10f)
    assertThat(baseline.lnBetaLow.floor).isEqualTo(0.10f)

    // All five scoring inputs and the four diagnostics are stored.
    assertThat(baseline.emg.median).isWithin(0.01f).of(-1.2f)
    assertThat(baseline.tbr.median).isWithin(0.005f).of(0.092f)
  }

  @Test
  fun adaptiveCalibration_withoutABaselineEveryCleanWindowEnters() {
    val clock = longArrayOf(0L)
    val manager = CalibrationManager(calibrationSeconds = 60, nowMs = { clock[0] })
    val scorer = ScoreModel()

    manager.reset()
    for (t in W..10) {
      clock[0] = t * 1_000L
      val features = feature(index = t - W, logBetaLow = 0.2f)
      manager.addSample(features = features, quality = scorer.quality(poorSignal = 10, features = features))
    }
    assertThat(manager.finish(SessionMode.EYES_CLOSED)).isNull()

    // No baseline: windows that would fail the settled/sinking filter still enter.
    repeat(20) {
      val clean = feature(index = 100 + it, logBetaLow = 1.5f)
      manager.addAdaptiveSample(
        clean, scorer.quality(poorSignal = 10, features = clean),
        settledScore = 0.2f, sinkingScore = 0.9f, hasCalibrationBaseline = false,
      )
    }
    val adaptive = manager.buildAdaptiveCalibration(prior = null)
    assertThat(adaptive).isNotNull()
    assertThat(adaptive!!.lnBetaLow.median).isWithin(0.01f).of(1.5f)
  }

  @Test
  fun adaptiveCalibration_withABaselineOnlySettledAwakeWindowsEnter() {
    val clock = longArrayOf(0L)
    val manager = CalibrationManager(calibrationSeconds = 60, nowMs = { clock[0] })
    val scorer = ScoreModel()
    calibrate(manager, clock, closedLogBetaLow = 1.0f)
    val prior = manager.finish(SessionMode.EYES_CLOSED)!!

    // Drifting or sinking windows must not move the baseline.
    repeat(20) {
      val drifting = feature(index = 200 + it, logBetaLow = 3f)
      manager.addAdaptiveSample(
        drifting, scorer.quality(poorSignal = 10, features = drifting),
        settledScore = 0.3f, sinkingScore = 0.2f, hasCalibrationBaseline = true,
      )
      val drowsy = feature(index = 300 + it, logBetaLow = 3f)
      manager.addAdaptiveSample(
        drowsy, scorer.quality(poorSignal = 10, features = drowsy),
        settledScore = 0.8f, sinkingScore = 0.5f, hasCalibrationBaseline = true,
      )
    }
    assertThat(manager.adaptiveSampleCount()).isEqualTo(0)

    // Settled, awake windows enter and blend slowly with the prior.
    repeat(600) {
      val clean = feature(index = 400 + it, logBetaLow = 3.0f)
      manager.addAdaptiveSample(
        clean, scorer.quality(poorSignal = 10, features = clean),
        settledScore = 0.8f, sinkingScore = 0.2f, hasCalibrationBaseline = true,
      )
    }
    val adaptive = manager.buildAdaptiveCalibration(prior)!!
    // n / (n + 600) with n = 600: halfway between 1.0 and 3.0.
    assertThat(adaptive.lnBetaLow.median).isWithin(0.01f).of(2.0f)

    // The window is capped at 30 minutes, the blend at 75%.
    repeat(2_000) {
      val clean = feature(index = 1_000 + it, logBetaLow = 3.0f)
      manager.addAdaptiveSample(
        clean, scorer.quality(poorSignal = 10, features = clean),
        settledScore = 0.8f, sinkingScore = 0.2f, hasCalibrationBaseline = true,
      )
    }
    assertThat(manager.adaptiveSampleCount()).isEqualTo(1_800)
    assertThat(manager.buildAdaptiveCalibration(prior)!!.lnBetaLow.median).isWithin(0.01f).of(2.5f)
  }

  @Test
  fun adaptiveCalibration_contaminatedWindowsNeverEnter() {
    val clock = longArrayOf(0L)
    val manager = CalibrationManager(calibrationSeconds = 60, nowMs = { clock[0] })
    val scorer = ScoreModel()
    calibrate(manager, clock)
    manager.finish(SessionMode.EYES_CLOSED)

    repeat(20) {
      val dirtyPoorSignal = feature(index = 200 + it, logBetaLow = 3f, hfRatio = 0.15f)
      manager.addAdaptiveSample(
        dirtyPoorSignal, scorer.quality(poorSignal = 120, features = dirtyPoorSignal),
        settledScore = 0.8f, sinkingScore = 0.2f, hasCalibrationBaseline = true,
      )
      val dirtyEmg = feature(index = 300 + it, logBetaLow = 3f, hfRatio = 0.50f)
      manager.addAdaptiveSample(
        dirtyEmg, scorer.quality(poorSignal = 10, features = dirtyEmg),
        settledScore = 0.8f, sinkingScore = 0.2f, hasCalibrationBaseline = true,
      )
    }
    assertThat(manager.adaptiveSampleCount()).isEqualTo(0)
  }

  @Test
  fun earlySkip_returnsNoBaseline() {
    val clock = longArrayOf(0L)
    val manager = CalibrationManager(calibrationSeconds = 60, nowMs = { clock[0] })
    val scorer = ScoreModel()

    manager.reset()
    for (t in W..10) {
      clock[0] = t * 1_000L
      val features = feature(index = t - W, logBetaLow = 0.2f)
      manager.addSample(features = features, quality = scorer.quality(poorSignal = 10, features = features))
    }

    // Too few windows, and none in the eyes-closed half: no degenerate or mismatched baseline.
    assertThat(manager.finish(SessionMode.EYES_CLOSED)).isNull()
    assertThat(manager.buildAdaptiveCalibration(prior = null)).isNull()
  }

  @Test
  fun pause_freezesTimerAndPhase() {
    val clock = longArrayOf(0L)
    val manager = CalibrationManager(calibrationSeconds = 60, nowMs = { clock[0] })

    manager.reset()
    clock[0] = 10_000L
    manager.pause()
    clock[0] = 45_000L
    assertThat(manager.remainingSeconds()).isEqualTo(50)
    assertThat(manager.currentPhase()).isEqualTo(SessionMode.EYES_OPEN)

    manager.resume()
    clock[0] = 60_000L // 25 s of active time.
    assertThat(manager.remainingSeconds()).isEqualTo(35)
    assertThat(manager.currentPhase()).isEqualTo(SessionMode.EYES_OPEN)
    clock[0] = 66_000L // 31 s of active time.
    assertThat(manager.currentPhase()).isEqualTo(SessionMode.EYES_CLOSED)
  }

  @Test
  fun startsWithTheChosenEyesState() {
    val clock = longArrayOf(0L)
    val manager = CalibrationManager(calibrationSeconds = 60, nowMs = { clock[0] })
    manager.reset(SessionMode.EYES_CLOSED)
    clock[0] = 10_000L
    assertThat(manager.currentPhase()).isEqualTo(SessionMode.EYES_CLOSED)
    clock[0] = 31_000L
    assertThat(manager.currentPhase()).isEqualTo(SessionMode.EYES_OPEN)
    // Default (and automatic eyes mode): eyes open first.
    manager.reset()
    clock[0] = 41_000L
    assertThat(manager.currentPhase()).isEqualTo(SessionMode.EYES_OPEN)
  }

  @Test
  fun windowsContainingAPause_areNotPure() {
    val clock = longArrayOf(0L)
    val manager = CalibrationManager(calibrationSeconds = 60, nowMs = { clock[0] })
    val scorer = ScoreModel()

    manager.reset()
    clock[0] = 31_000L
    manager.pause()
    clock[0] = 40_000L
    manager.resume() // Active time 31 s: eyes closed, resumed at 40 s.
    // Eyes-closed windows: those starting before the resume hold paused data and should be avoided.
    for (t in 41..80) {
      clock[0] = t * 1_000L
      val logBetaLow = if (t - W >= 40) 1.0f else 9f
      val features = feature(index = t - W, logBetaLow = logBetaLow)
      manager.addSample(features = features, quality = scorer.quality(poorSignal = 10, features = features))
    }

    assertThat(manager.finish(SessionMode.EYES_CLOSED)!!.lnBetaLow.median).isWithin(0.01f).of(1.0f)
  }

  @Test
  fun artefactCalibrationProfile_usesSeparateArtefactSamples() {
    val manager = CalibrationManager()

    manager.reset()
    manager.addArtefactSample(
      prompt = ArtefactPrompt.LOOK_LEFT_RIGHT,
      features = feature(index = 1, logBetaLow = 0.3f, blinkRateHz = 2.2f)
    )
    manager.addArtefactSample(
      prompt = ArtefactPrompt.LOOK_UP_DOWN,
      features = feature(index = 2, logBetaLow = 0.3f, blinkRateHz = 1.6f)
    )
    manager.addArtefactSample(
      prompt = ArtefactPrompt.JAW_CLENCH,
      features = feature(index = 3, logBetaLow = 0.3f, hfRatio = 0.82f)
    )
    manager.addArtefactSample(
      prompt = ArtefactPrompt.BLINK,
      features = feature(index = 5, logBetaLow = 0.3f, blinkRateHz = 3.0f)
    )
    manager.addArtefactSample(
      prompt = ArtefactPrompt.FROWN,
      features = feature(index = 4, logBetaLow = 0.3f, hfRatio = 0.68f)
    )

    val profile = manager.buildArtefactCalibrationProfile()

    assertThat(profile.eyeMotionBlinkPeakHz).isWithin(1e-6f).of(2.2f)
    // The deliberate-blink task sets the blink threshold: 60 % of its 3.0 Hz peak.
    assertThat(profile.blinkTaskPeakHz).isWithin(1e-6f).of(3.0f)
    assertThat(profile.blinkNormalizationHz).isWithin(1e-6f).of(1.8f)
    assertThat(profile.jawClenchHfPeakRatio).isWithin(1e-6f).of(0.82f)
    assertThat(profile.frownHfPeakRatio).isWithin(1e-6f).of(0.68f)
    assertThat(profile.emgNormalizationHfRatio).isWithin(1e-6f).of(0.492f)
  }

  private fun feature(
    index: Int,
    logBetaLow: Float,
    alphaCentroidHz: Float = 10f,
    hfRatio: Float = 0.15f,
    blinkRateHz: Float = 0.1f,
    clipFraction: Float = 0f,
    signalGapMs: Long = 20L,
  ): EegFeatures {
    return EegFeatures(
      windowStartMs = index * 1_000L,
      windowEndMs = index * 1_000L + W * 1_000L,
      pTheta = 1.5f,
      pAlpha = 2.0f,
      pBeta = 1.2f,
      pBetaLow = 0.8f,
      pHf = 0.4f,
      p4To13 = 2.4f,
      p4To30 = 4.7f,
      logTheta = 0.1f,
      logAlpha = 0.2f,
      logBeta = logBetaLow,
      logBetaLow = logBetaLow,
      logHf = -1.0f,
      relativeTheta = 0.3f,
      relativeAlpha = 0.4f,
      relativeBeta = 0.2f,
      relativeHf = hfRatio,
      tbr = 0.05f + index * 0.001f,
      tar = -0.02f + index * 0.001f,
      abr = 0.25f,
      thetaPeakHz = 5.5f,
      alphaPeakHz = 10f,
      alphaCentroidHz = alphaCentroidHz,
      spectralEntropy = 0.55f,
      emg = -1.2f,
      hfRatio = hfRatio,
      blinkRateHz = blinkRateHz,
      clipFraction = clipFraction,
      lineNoiseRatio = 0.02f,
      signalGapMs = signalGapMs,
    )
  }

  @Test
  fun artefactWindow_countsOnlyWhenMostlyInsideTheTask() {
    val promptStart = 100_000L
    val window = ANALYSIS_WINDOW_SECONDS * 1_000L
    // A window that ends right as the task begins shows only the previous task.
    assertThat(artefactWindowCounts(promptStart - window, promptStart, promptStart)).isFalse()
    // Ending 2 s into the task: 1.5 s after the reaction time, too little.
    assertThat(artefactWindowCounts(promptStart + 2_000L - window, promptStart + 2_000L, promptStart)).isFalse()
    // Ending 3 s in: 2.5 s of task, enough.
    assertThat(artefactWindowCounts(promptStart + 3_000L - window, promptStart + 3_000L, promptStart)).isTrue()
    // The task is long enough to give at least three one-second windows of its own.
    val counted = (0..ARTEFACT_PROMPT_SECONDS).count { endS ->
      artefactWindowCounts(promptStart + endS * 1_000L - window, promptStart + endS * 1_000L, promptStart)
    }
    assertThat(counted).isAtLeast(3)
  }

  @Test
  fun adaptivePools_areKeptPerEyesState() {
    val manager = CalibrationManager(calibrationSeconds = 4, nowMs = { 0L })
    manager.finish(SessionMode.EYES_OPEN)
    val scorer = ScoreModel()
    val clean = feature(index = 1, logBetaLow = 0.4f)
    repeat(40) {
      manager.addAdaptiveSample(
        clean, scorer.quality(poorSignal = 10, features = clean), SessionMode.EYES_OPEN,
        settledScore = 0.8f, sinkingScore = 0.2f, hasCalibrationBaseline = false,
      )
    }
    assertThat(manager.adaptiveSampleCount(SessionMode.EYES_OPEN)).isEqualTo(40)
    assertThat(manager.adaptiveSampleCount(SessionMode.EYES_CLOSED)).isEqualTo(0)
    assertThat(manager.buildAdaptiveCalibration(prior = null, mode = SessionMode.EYES_CLOSED)).isNull()
    assertThat(manager.buildAdaptiveCalibration(prior = null, mode = SessionMode.EYES_OPEN)).isNotNull()
  }
}
