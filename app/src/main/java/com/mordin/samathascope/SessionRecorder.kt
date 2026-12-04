package com.mordin.samathascope

import android.content.Context
import java.io.BufferedOutputStream
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class RecordedFeatureRow(
  val timestampMs: Long,
  val poorSignal: Int,
  val notch50Enabled: Boolean,
  val features: EegFeatures,
  val zScores: FeatureZScores,
  val quality: QualityMetrics,
  val artefactCalibrationProfile: ArtefactCalibrationProfile,
  val rawProbabilities: StateProbabilities,
  val smoothedProbabilities: StateProbabilities,
  val rawStateLabel: StateLabel,
  val displayedStateLabel: StateLabel,
  val driftEvidence: DriftEvidence,
  val displayedSinkingScore: Float,
  val alertness: Float,
  val control: Float,
  val settledness: Float,
  val meditationProxy: Float,
  val feedbackMetric: PlotType,
  val feedbackValue: Float,
  val eyesMode: SessionMode = SessionMode.EYES_CLOSED,
)

fun recordedFeatureCsvHeader(): String {
  return listOf(
    "timestamp_ms",
    "window_start_ms",
    "window_end_ms",
    "poor_signal",
    "notch50_enabled",
    "p_theta",
    "p_alpha",
    "p_beta",
    "p_hf",
    "p_4_13",
    "p_4_30",
    "log_theta",
    "log_alpha",
    "log_beta",
    "ln_beta_low",
    "log_hf",
    "rel_theta",
    "rel_alpha",
    "rel_beta",
    "rel_hf",
    "tbr",
    "tar",
    "abr",
    "theta_peak_hz",
    "alpha_peak_hz",
    "alpha_centroid_hz",
    "spectral_entropy",
    "emg",
    "hf_ratio",
    "blink_rate_hz",
    "blink_fraction",
    "blink_amplitude",
    "clip_fraction",
    "line_noise_ratio",
    "signal_gap_ms",
    "mains_hz",
    "z_theta",
    "z_alpha",
    "z_beta_low",
    "z_alpha_centroid",
    "z_tbr",
    "z_tar",
    "z_abr",
    "z_entropy",
    "z_emg",
    "a_contact",
    "a_line",
    "a_emg",
    "a_blink",
    "a_clip",
    "a_stall",
    "artefact_blink_norm_hz",
    "artefact_emg_norm_hf_ratio",
    "artefact_eye_motion_peak_hz",
    "artefact_jaw_peak_hf_ratio",
    "artefact_frown_peak_hf_ratio",
    "artefact_blink_task_peak_hz",
    "artefact_eye_squeeze_peak_hf_ratio",
    "artefact_blink_amplitude",
    "artefact_score",
    "quality_confidence",
    "drift",
    "mind_wandering",
    "sinking",
    "settled",
    "raw_contaminated",
    "raw_sinking",
    "raw_settled",
    "raw_drift",
    "raw_mind_wandering",
    "raw_uncertain",
    "smoothed_contaminated",
    "smoothed_sinking",
    "smoothed_settled",
    "smoothed_drift",
    "smoothed_mind_wandering",
    "smoothed_uncertain",
    "displayed_sinking_score",
    "alertness",
    "control",
    "settledness",
    "meditation_proxy",
    "raw_state_label",
    "displayed_state_label",
    "feedback_metric",
    "feedback_value",
    "eyes_mode",
  ).joinToString(",")
}

fun RecordedFeatureRow.toCsvRow(): String {
  fun float(value: Float): String = String.format(Locale.US, "%.6f", value)

  return listOf(
    timestampMs,
    features.windowStartMs,
    features.windowEndMs,
    poorSignal,
    notch50Enabled,
    float(features.pTheta),
    float(features.pAlpha),
    float(features.pBeta),
    float(features.pHf),
    float(features.p4To13),
    float(features.p4To30),
    float(features.logTheta),
    float(features.logAlpha),
    float(features.logBeta),
    float(features.logBetaLow),
    float(features.logHf),
    float(features.relativeTheta),
    float(features.relativeAlpha),
    float(features.relativeBeta),
    float(features.relativeHf),
    float(features.tbr),
    float(features.tar),
    float(features.abr),
    float(features.thetaPeakHz),
    float(features.alphaPeakHz),
    float(features.alphaCentroidHz),
    float(features.spectralEntropy),
    float(features.emg),
    float(features.hfRatio),
    float(features.blinkRateHz),
    float(features.blinkFraction),
    float(features.blinkAmplitude),
    float(features.clipFraction),
    float(features.lineNoiseRatio),
    features.signalGapMs,
    features.mainsHz,
    float(zScores.zTheta),
    float(zScores.zAlpha),
    float(zScores.zBetaLow),
    float(zScores.zAlphaCentroid),
    float(zScores.zTbr),
    float(zScores.zTar),
    float(zScores.zAbr),
    float(zScores.zEntropy),
    float(zScores.zEmg),
    float(quality.contact),
    float(quality.lineNoise),
    float(quality.emg),
    float(quality.blink),
    float(quality.clip),
    float(quality.stall),
    float(artefactCalibrationProfile.blinkNormalizationHz),
    float(artefactCalibrationProfile.emgNormalizationHfRatio),
    float(artefactCalibrationProfile.eyeMotionBlinkPeakHz),
    float(artefactCalibrationProfile.jawClenchHfPeakRatio),
    float(artefactCalibrationProfile.frownHfPeakRatio),
    float(artefactCalibrationProfile.blinkTaskPeakHz),
    float(artefactCalibrationProfile.eyeSqueezeHfPeakRatio),
    float(artefactCalibrationProfile.blinkAmplitude),
    float(quality.artefactScore),
    float(quality.qualityConfidence),
    float(driftEvidence.drift),
    float(driftEvidence.mindWandering),
    float(driftEvidence.sinking),
    float(driftEvidence.settled),
    float(rawProbabilities.contaminated),
    float(rawProbabilities.sinking),
    float(rawProbabilities.settled),
    float(rawProbabilities.drift),
    float(rawProbabilities.mindWandering),
    float(rawProbabilities.uncertain),
    float(smoothedProbabilities.contaminated),
    float(smoothedProbabilities.sinking),
    float(smoothedProbabilities.settled),
    float(smoothedProbabilities.drift),
    float(smoothedProbabilities.mindWandering),
    float(smoothedProbabilities.uncertain),
    float(displayedSinkingScore),
    float(alertness),
    float(control),
    float(settledness),
    float(meditationProxy),
    rawStateLabel.name,
    displayedStateLabel.name,
    feedbackMetric.name,
    float(feedbackValue),
    eyesMode.storageValue,
  ).joinToString(",")
}

internal const val PRACTICE_EVENTS_HEADER = "timestamp_ms,scene,event,value"

internal fun practiceEventCsvRow(timestampMs: Long, scene: String, event: String, value: Float): String =
  "$timestampMs,$scene,$event,${String.format(Locale.US, "%.4f", value)}"

class SessionRecorder(private val ctx: Context) {

  lateinit var sessionDir: File
    private set

  private var rawOut: BufferedOutputStream? = null
  // A BufferedWriter, not a PrintWriter: PrintWriter swallows IOExceptions, which would hide a full
  // disk from the caller's failure handling and silently produce a truncated features.csv.
  private var featOut: BufferedWriter? = null
  // Created on the first practice-scene event, so sessions without a scene get no empty file.
  private var eventsOut: BufferedWriter? = null

  /**
   * Opens the session files. Throws if storage is unavailable; callers should treat that as "not
   * recording". [metadata] is written to meta.txt after the format keys, one `key=value` per line.
   */
  fun start(sampleRateHz: Int, metadata: Map<String, String> = emptyMap()) {
    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    sessionDir = File(sessionsRoot(ctx), ts)
    sessionDir.mkdirs()

    File(sessionDir, META_FILE).writeText(
      formatMetadata(mapOf("sampleRateHz" to "$sampleRateHz", "format" to "raw16le") + metadata)
    )

    rawOut = BufferedOutputStream(FileOutputStream(File(sessionDir, "raw.raw16le")))
    featOut = BufferedWriter(OutputStreamWriter(FileOutputStream(File(sessionDir, "features.csv")), Charsets.UTF_8)).apply {
      write(recordedFeatureCsvHeader())
      newLine()
      flush()
    }
  }

  /** Adds lines to meta.txt, e.g. the baseline once calibration finishes or the end time. */
  fun appendMeta(metadata: Map<String, String>) {
    if (metadata.isEmpty()) return
    File(sessionDir, META_FILE).appendText(formatMetadata(metadata))
  }

  fun appendRaw(v: Short) {
    val out = rawOut ?: return
    out.write(v.toInt() and 0xFF)
    out.write((v.toInt() shr 8) and 0xFF)
  }

  fun appendFeatures(row: RecordedFeatureRow) {
    val out = featOut ?: return
    out.write(row.toCsvRow())
    out.newLine()
    out.flush()
  }

  /** One row of practice_events.csv: what a Practice scene did, e.g. a stone dropped or lost. */
  fun appendPracticeEvent(timestampMs: Long, scene: String, event: String, value: Float) {
    val out = eventsOut ?: BufferedWriter(
      OutputStreamWriter(FileOutputStream(File(sessionDir, PRACTICE_EVENTS_FILE)), Charsets.UTF_8)
    ).also {
      it.write(PRACTICE_EVENTS_HEADER)
      it.newLine()
      eventsOut = it
    }
    out.write(practiceEventCsvRow(timestampMs, scene, event, value))
    out.newLine()
    out.flush()
  }

  fun stop() {
    try { rawOut?.flush() } catch (_: Throwable) {}
    try { rawOut?.close() } catch (_: Throwable) {}
    rawOut = null
    try { featOut?.flush() } catch (_: Throwable) {}
    try { featOut?.close() } catch (_: Throwable) {}
    featOut = null
    try { eventsOut?.close() } catch (_: Throwable) {}
    eventsOut = null
  }

  private companion object {
    const val META_FILE = "meta.txt"
    const val PRACTICE_EVENTS_FILE = "practice_events.csv"
  }
}
