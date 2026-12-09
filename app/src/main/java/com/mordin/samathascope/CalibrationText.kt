package com.mordin.samathascope

import androidx.annotation.StringRes

/**
 * Every line the baseline calibration may show, so a slot can keep the height of the tallest
 * (the countdown ones are measured with a one-digit count).
 */
internal val CALIBRATION_INSTRUCTIONS = listOf(
  R.string.calibration_phase_eyes_open,
  R.string.calibration_phase_eyes_open_countdown,
  R.string.calibration_phase_eyes_closed,
  R.string.calibration_phase_eyes_closed_now,
  R.string.calibration_phase_complete,
)

/** What the artefact capture asks for at each step. */
@StringRes
internal fun artefactPromptText(prompt: ArtefactPrompt): Int = when (prompt) {
  ArtefactPrompt.LOOK_LEFT_RIGHT -> R.string.artifact_prompt_look_left_right
  ArtefactPrompt.LOOK_UP_DOWN -> R.string.artifact_prompt_look_up_down
  ArtefactPrompt.BLINK -> R.string.artifact_prompt_blink
  ArtefactPrompt.EYE_SQUEEZE -> R.string.artifact_prompt_eye_squeeze
  ArtefactPrompt.JAW_CLENCH -> R.string.artifact_prompt_jaw_clench
  ArtefactPrompt.FROWN -> R.string.artifact_prompt_frown
  ArtefactPrompt.RELAX -> R.string.artifact_prompt_relax
}

/** Every prompt the artefact capture may show, for the same reason. */
internal val ARTEFACT_PROMPTS: List<Int> = ArtefactPrompt.entries.map(::artefactPromptText)
