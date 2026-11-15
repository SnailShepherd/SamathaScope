package com.mordin.samathascope

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import com.mordin.samathascope.practice.BlossomSpeed
import com.mordin.samathascope.practice.BlossomSpeedSelector
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// Settings tab: audio, plots, data and sharing, developer options, appearance.

@Composable
internal fun SettingsTab(
  ui: UiState,
  onAudioEnabledChange: (Boolean) -> Unit,
  onInvertRewardChange: (Boolean) -> Unit,
  onFeedbackSoundChange: (FeedbackSound) -> Unit,
  onSoundscapeChange: (SoundscapeSettings) -> Unit,
  onBlossomSpeedChange: (BlossomSpeed) -> Unit,
  onNoiseColorChange: (NoiseColor) -> Unit,
  onGammaChange: (Float) -> Unit,
  onGMinDbChange: (Int) -> Unit,
  onGMaxDbChange: (Int) -> Unit,
  onToggleSoundPreview: () -> Unit,
  onSoundPreviewValueChange: (Float) -> Unit,
  onMetricWindowChange: (Int) -> Unit,
  onRecordingChange: (Boolean) -> Unit,
  onShareLatestSession: () -> Unit,
  onThemeModeChange: (ThemeMode) -> Unit,
  onDeveloperOptionsChange: (Boolean) -> Unit,
  onNotch50Change: (Boolean) -> Unit,
  onStartDebugRawLoopCapture: () -> Unit,
  onCancelDebugRawLoopCapture: () -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Panel {
      Text(stringResource(R.string.settings_audio_title), fontWeight = FontWeight.SemiBold)
      LabeledCheckbox(
        checked = ui.audioEnabled,
        label = stringResource(R.string.audio_enabled),
        onCheckedChange = onAudioEnabledChange,
      )
      Spacer(Modifier.height(6.dp))
      Text(stringResource(R.string.feedback_sound_label), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
      Spacer(Modifier.height(4.dp))
      FeedbackSoundSelector(selected = ui.feedbackSound, onSelect = onFeedbackSoundChange)
      Text(
        stringResource(
          when (ui.feedbackSound) {
            FeedbackSound.NOISE -> R.string.noise_helper
            FeedbackSound.SOUNDSCAPE -> R.string.soundscape_helper
          }
        ),
        style = MaterialTheme.typography.bodySmall,
      )
      Spacer(Modifier.height(8.dp))
      SoundPreview(ui, onToggleSoundPreview, onSoundPreviewValueChange)
      Spacer(Modifier.height(4.dp))
      when (ui.feedbackSound) {
        FeedbackSound.NOISE -> NoiseControls(
          ui = ui,
          onInvertRewardChange = onInvertRewardChange,
          onNoiseColorChange = onNoiseColorChange,
          onGammaChange = onGammaChange,
          onGMinDbChange = onGMinDbChange,
          onGMaxDbChange = onGMaxDbChange,
        )
        FeedbackSound.SOUNDSCAPE -> SoundscapeControls(ui.soundscape, ui.gMaxDb, onGMaxDbChange, onSoundscapeChange)
      }
    }

    Panel {
      Text(stringResource(R.string.settings_practice_title), fontWeight = FontWeight.SemiBold)
      Spacer(Modifier.height(6.dp))
      BlossomSpeedSelector(ui.blossomSpeed, onBlossomSpeedChange)
    }

    Panel {
      Text(stringResource(R.string.settings_plot_title), fontWeight = FontWeight.SemiBold)
      Spacer(Modifier.height(6.dp))
      WindowSecondsSlider(
        selectedSeconds = ui.plotSettings.getValue(PlotType.MEDITATION_PROXY).windowSeconds,
        options = METRIC_WINDOW_OPTIONS,
        onSelected = onMetricWindowChange,
      )
      Text(stringResource(R.string.settings_plot_helper), style = MaterialTheme.typography.bodySmall)
    }

    Panel {
      Text(stringResource(R.string.settings_data_title), fontWeight = FontWeight.SemiBold)
      LabeledCheckbox(
        checked = ui.recordingEnabled,
        label = stringResource(R.string.record_local),
        onCheckedChange = onRecordingChange,
      )
      LabeledCheckbox(
        checked = ui.notch50Enabled,
        label = stringResource(R.string.notch_50_enabled),
        onCheckedChange = onNotch50Change,
      )
      Text(stringResource(R.string.notch_50_helper), style = MaterialTheme.typography.bodySmall)
      ui.lastRecordingPath?.let {
        Text(stringResource(R.string.saved_under, it), style = MaterialTheme.typography.bodySmall)
      }
      Spacer(Modifier.height(6.dp))
      OutlinedButton(
        onClick = onShareLatestSession,
        enabled = ui.recordedSessionAvailable && !ui.recordingActive,
        modifier = Modifier.testTag("settings_share_last_session"),
      ) {
        Text(stringResource(R.string.share_last_session))
      }
      Text(
        text = stringResource(
          when {
            !ui.recordedSessionAvailable -> R.string.share_none
            ui.recordingActive -> R.string.share_unavailable_recording
            else -> R.string.share_last_session_helper
          }
        ),
        style = MaterialTheme.typography.bodySmall,
      )

      if (ui.developerOptionsEnabled) {
        Spacer(Modifier.height(10.dp))
        DebugReplayCapture(
          ui = ui,
          onStartDebugRawLoopCapture = onStartDebugRawLoopCapture,
          onCancelDebugRawLoopCapture = onCancelDebugRawLoopCapture,
        )
      }
    }

    Panel {
      Text(stringResource(R.string.developer_options_title), fontWeight = FontWeight.SemiBold)
      LabeledCheckbox(
        checked = ui.developerOptionsEnabled,
        label = stringResource(R.string.developer_options_enabled),
        onCheckedChange = onDeveloperOptionsChange,
        modifier = Modifier.testTag("settings_developer_options_toggle"),
      )
      Text(stringResource(R.string.developer_options_helper), style = MaterialTheme.typography.bodySmall)
    }

    Panel {
      Text(stringResource(R.string.settings_appearance_title), fontWeight = FontWeight.SemiBold)
      Spacer(Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeMode.entries.forEach { mode ->
          CompactActionButton(
            label = stringResource(
              when (mode) {
                ThemeMode.SYSTEM -> R.string.theme_system
                ThemeMode.LIGHT -> R.string.theme_light
                ThemeMode.DARK -> R.string.theme_dark
              }
            ),
            enabled = true,
            filled = ui.themeMode == mode,
            onClick = { onThemeModeChange(mode) },
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun DebugReplayCapture(
  ui: UiState,
  onStartDebugRawLoopCapture: () -> Unit,
  onCancelDebugRawLoopCapture: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(stringResource(R.string.debug_raw_replay_title), fontWeight = FontWeight.SemiBold)
      Text(stringResource(R.string.debug_raw_replay_helper), style = MaterialTheme.typography.bodySmall)
      Spacer(Modifier.height(6.dp))
      Text(
        text = when {
          ui.debugRawLoopCapturing -> stringResource(
            R.string.debug_raw_replay_status_capturing,
            ui.debugRawLoopCapturedSeconds,
          )
          ui.debugRawLoopEnabled -> stringResource(R.string.debug_raw_replay_status_active)
          ui.debugRawLoopAvailable -> stringResource(R.string.debug_raw_replay_status_ready)
          else -> stringResource(R.string.debug_raw_replay_status_missing)
        },
        style = MaterialTheme.typography.bodySmall,
      )
      Text(
        stringResource(R.string.debug_raw_replay_storage_hint),
        style = MaterialTheme.typography.bodySmall,
      )
      Spacer(Modifier.height(6.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (ui.debugRawLoopCapturing) {
          OutlinedButton(
            onClick = onCancelDebugRawLoopCapture,
            modifier = Modifier.weight(1f),
          ) {
            Text(stringResource(R.string.debug_raw_replay_cancel_capture))
          }
        } else {
          OutlinedButton(
            onClick = onStartDebugRawLoopCapture,
            enabled = ui.connected && ui.eegStreamReady && !ui.debugRawLoopEnabled,
            modifier = Modifier.weight(1f),
          ) {
            Text(stringResource(R.string.debug_raw_replay_capture))
          }
        }
      }
  }
}

@Composable
private fun WindowSecondsSlider(
  selectedSeconds: Int,
  options: List<Int>,
  onSelected: (Int) -> Unit,
) {
  val selectedIndex = options.indexOf(selectedSeconds).coerceAtLeast(0)

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(stringResource(R.string.plot_window_label), style = MaterialTheme.typography.bodySmall)
    Text(stringResource(R.string.seconds_value, selectedSeconds), style = MaterialTheme.typography.labelMedium)
    Slider(
      value = selectedIndex.toFloat(),
      onValueChange = { value ->
        val nextIndex = value.roundToInt().coerceIn(0, options.lastIndex)
        onSelected(options[nextIndex])
      },
      valueRange = 0f..options.lastIndex.toFloat(),
      steps = (options.size - 2).coerceAtLeast(0),
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      options.forEach { seconds ->
        Text(
          text = stringResource(R.string.seconds_value, seconds),
          style = MaterialTheme.typography.labelSmall,
        )
      }
    }
  }
}

/** Plays the selected sound with the current settings, at a chosen point between restless and settled. */
@Composable
private fun SoundPreview(ui: UiState, onToggle: () -> Unit, onValueChange: (Float) -> Unit) {
  SettingsSection(R.string.preview_title) {
    if (ui.sessionRunning) {
      Text(stringResource(R.string.preview_during_session), style = MaterialTheme.typography.bodySmall)
      return@SettingsSection
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
      ChoiceButton(
        label = stringResource(if (ui.soundPreviewPlaying) R.string.preview_stop else R.string.preview_play),
        selected = ui.soundPreviewPlaying,
        onClick = onToggle,
        modifier = Modifier
          .width(110.dp)
          .testTag("settings_sound_preview"),
      )
      Text(stringResource(R.string.preview_helper), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(stringResource(R.string.preview_restless), style = MaterialTheme.typography.labelSmall)
      Slider(value = ui.soundPreviewValue, onValueChange = onValueChange, modifier = Modifier.weight(1f))
      Text(stringResource(R.string.preview_settled), style = MaterialTheme.typography.labelSmall)
    }
  }
}

/** A titled group inside a settings panel, with a thin rule above it. */
@Composable
private fun SettingsSection(title: Int, helper: Int? = null, content: @Composable () -> Unit) {
  Column(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    Spacer(Modifier.height(4.dp))
    Text(stringResource(title), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    helper?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall) }
    content()
  }
}

/** A row of equal one-of-several buttons. */
@Composable
private fun <T> Choices(options: List<Pair<T, Int>>, selected: T, onSelect: (T) -> Unit) {
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
    options.forEach { (value, label) ->
      ChoiceButton(stringResource(label), value == selected, { onSelect(value) }, Modifier.weight(1f))
    }
  }
}

@Composable
private fun NoiseControls(
  ui: UiState,
  onInvertRewardChange: (Boolean) -> Unit,
  onNoiseColorChange: (NoiseColor) -> Unit,
  onGammaChange: (Float) -> Unit,
  onGMinDbChange: (Int) -> Unit,
  onGMaxDbChange: (Int) -> Unit,
) {
  SettingsSection(R.string.noise_direction_title) {
    Choices(
      listOf(false to R.string.noise_quieter_when_settled, true to R.string.noise_louder_when_settled),
      ui.invertReward,
      onInvertRewardChange,
    )
  }
  SettingsSection(R.string.noise_color_label, R.string.noise_color_helper) {
    Choices(
      listOf(
        NoiseColor.BROWN to R.string.noise_color_brown,
        NoiseColor.PINK to R.string.noise_color_pink,
        NoiseColor.WHITE to R.string.noise_color_white,
        NoiseColor.BLUE to R.string.noise_color_blue,
      ),
      ui.noiseColor,
      onNoiseColorChange,
    )
  }
  SettingsSection(R.string.noise_volume_title) {
    val restlessDb = if (ui.invertReward) ui.gMinDb else ui.gMaxDb
    val settledDb = if (ui.invertReward) ui.gMaxDb else ui.gMinDb
    Text(stringResource(R.string.noise_loudest, ui.gMaxDb, stringResource(if (ui.invertReward) R.string.when_settled else R.string.when_restless)), style = MaterialTheme.typography.bodySmall)
    Slider(value = ui.gMaxDb.toFloat(), onValueChange = { onGMaxDbChange(it.roundToInt()) }, valueRange = -30f..0f)
    Text(stringResource(R.string.noise_quietest, ui.gMinDb, stringResource(if (ui.invertReward) R.string.when_restless else R.string.when_settled)), style = MaterialTheme.typography.bodySmall)
    Slider(value = ui.gMinDb.toFloat(), onValueChange = { onGMinDbChange(it.roundToInt()) }, valueRange = -60f..-10f)
    Text(stringResource(R.string.noise_range_summary, restlessDb, settledDb), style = MaterialTheme.typography.labelSmall)
  }
  SettingsSection(R.string.noise_curve_title, R.string.noise_curve_helper) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(stringResource(R.string.noise_curve_early), style = MaterialTheme.typography.labelSmall)
      Slider(value = ui.gamma, onValueChange = onGammaChange, valueRange = 0.6f..3.0f, modifier = Modifier.weight(1f))
      Text(stringResource(R.string.noise_curve_late), style = MaterialTheme.typography.labelSmall)
    }
  }
}

/** Soundscape tuning, one section per layer, each saying what the signal does to it. */
@Composable
private fun SoundscapeControls(
  settings: SoundscapeSettings,
  volumeDb: Int,
  onVolumeChange: (Int) -> Unit,
  onChange: (SoundscapeSettings) -> Unit,
) {
  @Composable
  fun levelSlider(label: Int, value: Float, update: (Float) -> SoundscapeSettings) {
    val text = if (value <= 0f) stringResource(R.string.level_off) else "${(value * 100).roundToInt()}%"
    Text(stringResource(label, text), style = MaterialTheme.typography.bodySmall)
    Slider(
      value = value,
      onValueChange = { onChange(update((it * 20).roundToInt() / 20f)) },
      valueRange = SoundscapeSettings.LEVEL_RANGE,
    )
  }

  SettingsSection(R.string.soundscape_volume_title) {
    Text(stringResource(R.string.soundscape_volume, volumeDb), style = MaterialTheme.typography.bodySmall)
    Slider(value = volumeDb.toFloat(), onValueChange = { onVolumeChange(it.roundToInt()) }, valueRange = -30f..0f)
  }
  SettingsSection(R.string.soundscape_bed_title, R.string.soundscape_bed_helper) {
    Text(stringResource(R.string.soundscape_bed_movement), style = MaterialTheme.typography.bodySmall)
    Choices(
      listOf(
        NoiseTexture.WAVES to R.string.texture_waves,
        NoiseTexture.WIND to R.string.texture_wind,
        NoiseTexture.STEADY to R.string.texture_steady,
      ),
      settings.texture,
    ) { onChange(settings.copy(texture = it)) }
    Spacer(Modifier.height(4.dp))
    Text(stringResource(R.string.noise_color_label), style = MaterialTheme.typography.bodySmall)
    Choices(
      listOf(
        NoiseColor.BROWN to R.string.noise_color_brown,
        NoiseColor.PINK to R.string.noise_color_pink,
        NoiseColor.WHITE to R.string.noise_color_white,
      ),
      settings.noiseColor,
    ) { onChange(settings.copy(noiseColor = it)) }
    levelSlider(R.string.soundscape_layer_level, settings.noiseLevel) { settings.copy(noiseLevel = it) }
  }
  SettingsSection(R.string.soundscape_drops_title, R.string.soundscape_drops_helper) {
    levelSlider(R.string.soundscape_layer_level, settings.dropsLevel) { settings.copy(dropsLevel = it) }
  }
  SettingsSection(R.string.soundscape_drone_title, R.string.soundscape_drone_helper) {
    levelSlider(R.string.soundscape_layer_level, settings.droneLevel) { settings.copy(droneLevel = it) }
    Text(stringResource(R.string.soundscape_drone_pitch), style = MaterialTheme.typography.bodySmall)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
      DroneRoot.entries.forEach { root ->
        ChoiceButton(root.noteName, root == settings.droneRoot, { onChange(settings.copy(droneRoot = root)) }, Modifier.weight(1f))
      }
    }
  }
  SettingsSection(R.string.soundscape_bells_title, R.string.soundscape_bells_helper) {
    levelSlider(R.string.soundscape_layer_level, settings.bellLevel) { settings.copy(bellLevel = it) }
    Text(stringResource(R.string.soundscape_bells_when), style = MaterialTheme.typography.bodySmall)
    Choices(
      listOf(
        SoundscapeSettings.BELLS_LIGHT to R.string.bells_light,
        SoundscapeSettings.BELLS_STEADY to R.string.bells_steady,
        SoundscapeSettings.BELLS_DEEP to R.string.bells_deep,
      ),
      nearest(settings.bellThreshold, SoundscapeSettings.BELLS_LIGHT, SoundscapeSettings.BELLS_STEADY, SoundscapeSettings.BELLS_DEEP),
    ) { onChange(settings.copy(bellThreshold = it)) }
  }
  SettingsSection(R.string.soundscape_response_title, R.string.soundscape_response_helper) {
    Choices(
      listOf(
        SoundscapeSettings.RESPONSE_QUICK to R.string.response_quick,
        SoundscapeSettings.RESPONSE_GENTLE to R.string.response_gentle,
        SoundscapeSettings.RESPONSE_SLOW to R.string.response_slow,
      ),
      nearest(settings.responseSec, SoundscapeSettings.RESPONSE_QUICK, SoundscapeSettings.RESPONSE_GENTLE, SoundscapeSettings.RESPONSE_SLOW),
    ) { onChange(settings.copy(responseSec = it)) }
  }
  TextButton(onClick = { onChange(SoundscapeSettings()) }) {
    Text(stringResource(R.string.soundscape_reset))
  }
}

/** The option closest to [value], so values saved from the old sliders still select a button. */
private fun nearest(value: Float, vararg options: Float): Float = options.minBy { kotlin.math.abs(it - value) }

@Composable
private fun FeedbackSoundSelector(selected: FeedbackSound, onSelect: (FeedbackSound) -> Unit) {
  Choices(
    listOf(FeedbackSound.NOISE to R.string.feedback_sound_noise, FeedbackSound.SOUNDSCAPE to R.string.feedback_sound_soundscape),
    selected,
    onSelect,
  )
}
