package com.mordin.samathascope

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/**
 * A status line is read at a glance, often mid-sit: one line, fragments, " · " between two facts, no
 * closing full stop (critique of 6 December 2026, finding 5 and Appendix B). 45 characters is what
 * fits on one line of a 360 dp phone at the usual text size. Errors follow the same rule since
 * 7 December 2026. Whole sentences of advice and the ⓘ texts are not short lines and are not listed
 * here; nor is the explorer's gesture hint, the one line allowed past 45 (49 characters).
 */
class ShortLinesTest {

  private val shortLines = listOf(
    // The ready line and the headset card.
    "session_start_ready", "session_start_ready_debug_replay", "session_start_blocked_debug_replay_waiting",
    "session_start_blocked_waiting_for_stream", "connecting",
    "headset_status_helper_disconnected", "headset_status_helper_waiting_for_raw", "headset_status_helper_confirming",
    "headset_status_helper_live", "headset_status_helper_live_in_session", "headset_status_helper_stalled",
    "headset_compact_live", "headset_connected", "headset_disconnected", "eeg_stream_disconnected", "eeg_stream_live",
    "eeg_stream_waiting_for_raw", "eeg_stream_confirming", "eeg_stream_stalled", "eeg_stream_wrong_rate",
    "headset_status_helper_wrong_rate", "session_start_blocked_wrong_rate", "ready_step_allow_bluetooth", "ready_step_pair",
    // Errors.
    "bt_error_unavailable", "bt_error_off", "bt_error_invalid_address", "bt_error_connect_failed",
    "bt_error_connection_lost", "bt_error_connection_lost_sit_ended", "share_failed",
    // The sit card.
    "calibration_provisional_baseline", "calibration_drowsy_baseline", "calibration_phase_complete",
    "artifact_prompt_look_left_right", "artifact_prompt_look_up_down", "artifact_prompt_blink", "artifact_prompt_eye_squeeze",
    "artifact_prompt_jaw_clench", "artifact_prompt_frown", "artifact_prompt_relax",
    "start_session", "stop_pending", "calibrating_countdown", "eyes_line_auto", "eyes_line_auto_now_open",
    "eyes_line_auto_now_closed", "eyes_line_calibrating", "artefact_capture_switch", "artefact_capture_switch_line",
    "artifact_calibration_complete", "state_contaminated_hint", "session_paused_audio_focus",
    "link_hold_status", "link_hold_countdown",
    // The plot, the explainer and Signal details.
    "plot_idle", "plot_none_shown", "metric_source_eligible", "metric_source_plot_only", "reliability_waiting_message",
    "reliability_good", "reliability_fair", "reliability_poor", "reliability_contaminated",
    "reliability_message_contaminated", "reliability_message_low", "reliability_message_medium",
    "reliability_message_none", "telemetry_poor_signal", "diagnostic_artefacts_caption",
    // Practice.
    "practice_status_ready", "practice_reset_scene", "practice_fade_hint",
    // Settings.
    "feedback_source_line", "record_local", "notch_50_enabled", "audio_enabled", "share_last_session",
    "share_unavailable_recording", "share_none", "share_chooser_title", "preview_during_session", "font_choice_helper",
    "drop_kind_title", "soundscape_response_title", "response_steady", "texture_steady", "debug_raw_replay_use_saved",
    "debug_raw_replay_capture", "debug_raw_replay_capture_blocked", "debug_raw_replay_capture_needs_headset", "debug_raw_replay_status_active",
    "debug_raw_replay_status_ready", "debug_raw_replay_status_missing", "debug_raw_replay_status_capturing",
    "debug_raw_replay_headset_missing",
    // The closing card.
    "summary_settled", "summary_returns_once", "summary_returns_twice", "summary_returns_three",
    // The notification.
    "session_notification_channel",
  )

  @Test
  fun shortLines_fitOneLine() {
    shortLines.forEach { name ->
      val line = StringsXml.shown(name)
      assertWithMessage("$name is ${line.length} characters: \"$line\"").that(line.length).isAtMost(MAX_CHARS)
      assertWithMessage("$name wraps: \"$line\"").that(line).doesNotContain("\n")
    }
  }

  @Test
  fun shortLines_haveNoClosingFullStop() {
    shortLines.forEach { name ->
      val line = StringsXml.shown(name)
      assertWithMessage("$name ends with a full stop: \"$line\"").that(line.endsWith(".") && !line.endsWith("…")).isFalse()
    }
  }

  @Test
  fun twoFacts_areJoinedWithAMiddleDot_notAFullStop() {
    shortLines.forEach { name ->
      val line = StringsXml.shown(name)
      assertWithMessage("$name reads as two sentences: \"$line\"").that(line).doesNotMatch(""".*[a-z]\. [A-Z].*""")
    }
  }

  private companion object {
    const val MAX_CHARS = 45
  }
}
