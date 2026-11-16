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
  onSoundscapeChange: (SoundscapeSettings) -> Unit,
  onBlossomSpeedChange: (BlossomSpeed) -> Unit,
  onAutoEyesModeChange: (Boolean) -> Unit,
  onSetFeedbackMetric: (PlotType) -> Unit,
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
    // Sound is split by kind: what plays and a preview, how loud each part is, what it sounds like,
    // and how it follows you. Levels never sit next to thresholds.
    Panel {
      PanelTitle(R.string.settings_audio_title)
      LabeledCheckbox(
        checked = ui.audioEnabled,
        label = stringResource(R.string.audio_enabled),
        onCheckedChange = onAudioEnabledChange,
      )
      Helper(R.string.soundscape_helper)
      SoundPreview(ui, onToggleSoundPreview, onSoundPreviewValueChange)
    }

    Panel {
      PanelTitle(R.string.sound_levels_title)
      Helper(R.string.sound_levels_helper)
      SoundLevels(ui.soundscape, ui.gMaxDb, onGMaxDbChange, onSoundscapeChange)
    }

    Panel {
      PanelTitle(R.string.sound_character_title)
      SoundCharacter(ui.soundscape, onSoundscapeChange)
    }

    Panel {
      PanelTitle(R.string.sound_response_title)
      Helper(R.string.sound_response_helper)
      SoundResponses(ui.soundscape, onSoundscapeChange)
      TextButton(onClick = { onSoundscapeChange(SoundscapeSettings()) }) {
        Text(stringResource(R.string.soundscape_reset))
      }
    }

    Panel {
      PanelTitle(R.string.settings_session_title)
      SettingLabel(stringResource(R.string.section_feedback_source))
      FeedbackSourceDropdown(
        selected = ui.feedbackMetric,
        options = MetricGlossary.feedbackSourceMetrics(),
        onSelect = onSetFeedbackMetric,
      )
      Helper(R.string.feedback_source_helper)
      LabeledCheckbox(
        checked = ui.autoEyesMode,
        label = stringResource(R.string.auto_eyes_mode),
        onCheckedChange = onAutoEyesModeChange,
      )
      Helper(R.string.auto_eyes_mode_helper)
    }

    Panel {
      PanelTitle(R.string.settings_practice_title)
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
    Text(windowLabel(selectedSeconds), style = MaterialTheme.typography.labelMedium)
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
          text = windowLabel(seconds),
          style = MaterialTheme.typography.labelSmall,
        )
      }
    }
  }
}

/** A panel's heading. */
@Composable
private fun PanelTitle(text: Int) {
  Text(stringResource(text), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
}

/** Explanatory text, set apart from labels and option names by colour and spacing. */
@Composable
private fun Helper(text: Int) {
  Text(
    stringResource(text),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(top = 2.dp, bottom = 6.dp),
  )
}

/** A setting's name on the left and its current value on the right, above its control. */
@Composable
private fun SettingLabel(name: String, value: String? = null) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = 10.dp, bottom = 2.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
    value?.let {
      Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
  }
}

/** A group heading inside a panel, with a thin rule above it. */
@Composable
private fun GroupTitle(text: Int) {
  Column(modifier = Modifier.padding(top = 12.dp)) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    Text(
      stringResource(text),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(top = 8.dp),
    )
  }
}

/** Plays the sound with the current settings, at a chosen point between restless and settled. */
@Composable
private fun SoundPreview(ui: UiState, onToggle: () -> Unit, onValueChange: (Float) -> Unit) {
  SettingLabel(stringResource(R.string.preview_title))
  if (ui.sessionRunning) {
    Helper(R.string.preview_during_session)
    return
  }
  Helper(R.string.preview_helper)
  ChoiceButton(
    label = stringResource(if (ui.soundPreviewPlaying) R.string.preview_stop else R.string.preview_play),
    selected = ui.soundPreviewPlaying,
    onClick = onToggle,
    modifier = Modifier
      .width(120.dp)
      .testTag("settings_sound_preview"),
  )
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(stringResource(R.string.preview_restless), style = MaterialTheme.typography.labelMedium)
    Slider(value = ui.soundPreviewValue, onValueChange = onValueChange, modifier = Modifier.weight(1f))
    Text(stringResource(R.string.preview_settled), style = MaterialTheme.typography.labelMedium)
  }
}

/** A row of equal one-of-several buttons. */
@Composable
private fun <T> Choices(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
    options.forEach { (value, label) ->
      ChoiceButton(label, value == selected, { onSelect(value) }, Modifier.weight(1f))
    }
  }
}

/** Level multiplier to slider position: 0 is off, the rest spans [LEVEL_MIN_DB]..[LEVEL_MAX_DB]. */
internal fun levelToSlider(level: Float): Float {
  if (level <= 0f) return 0f
  val db = 20f * kotlin.math.log10(level)
  return ((db - SoundscapeSettings.LEVEL_MIN_DB) / (SoundscapeSettings.LEVEL_MAX_DB - SoundscapeSettings.LEVEL_MIN_DB))
    .coerceIn(SLIDER_OFF_BELOW, 1f)
}

/** Slider position to level multiplier, in whole dB; the far left is off. */
internal fun sliderToLevel(position: Float): Float {
  if (position < SLIDER_OFF_BELOW) return 0f
  val db = (SoundscapeSettings.LEVEL_MIN_DB + position * (SoundscapeSettings.LEVEL_MAX_DB - SoundscapeSettings.LEVEL_MIN_DB)).roundToInt()
  return dbToAmp(db.toFloat())
}

private const val SLIDER_OFF_BELOW = 0.02f

@Composable
private fun levelText(level: Float): String =
  if (level <= 0f) stringResource(R.string.level_off) else stringResource(R.string.db_value, (20f * kotlin.math.log10(level)).roundToInt())

/** How loud each sound is, in dB, each on its own line; 0 dB is the designed default. */
@Composable
private fun SoundLevels(settings: SoundscapeSettings, volumeDb: Int, onVolumeChange: (Int) -> Unit, onChange: (SoundscapeSettings) -> Unit) {
  @Composable
  fun level(name: Int, value: Float, update: (Float) -> SoundscapeSettings) {
    SettingLabel(stringResource(name), levelText(value))
    Slider(value = levelToSlider(value), onValueChange = { onChange(update(sliderToLevel(it))) })
  }
  SettingLabel(stringResource(R.string.overall_volume), stringResource(R.string.db_value, volumeDb))
  Slider(value = volumeDb.toFloat(), onValueChange = { onVolumeChange(it.roundToInt()) }, valueRange = -30f..0f)
  level(R.string.soundscape_bed_title, settings.noiseLevel) { settings.copy(noiseLevel = it) }
  level(R.string.soundscape_drops_title, settings.dropsLevel) { settings.copy(dropsLevel = it) }
  level(R.string.soundscape_drone_title, settings.droneLevel) { settings.copy(droneLevel = it) }
  level(R.string.soundscape_bells_title, settings.bellLevel) { settings.copy(bellLevel = it) }
  level(R.string.calibration_chime_title, settings.chimeLevel) { settings.copy(chimeLevel = it) }
}

/** What the sounds are: the sea or wind's movement and colour, and the drone's key. */
@Composable
private fun SoundCharacter(settings: SoundscapeSettings, onChange: (SoundscapeSettings) -> Unit) {
  GroupTitle(R.string.soundscape_bed_title)
  Helper(R.string.soundscape_bed_helper)
  SettingLabel(stringResource(R.string.soundscape_bed_movement))
  Choices(
    listOf(
      NoiseTexture.WAVES to stringResource(R.string.texture_waves),
      NoiseTexture.WIND to stringResource(R.string.texture_wind),
      NoiseTexture.STEADY to stringResource(R.string.texture_steady),
    ),
    settings.texture,
  ) { onChange(settings.copy(texture = it)) }
  SettingLabel(stringResource(R.string.noise_color_label))
  Choices(
    listOf(
      NoiseColor.BROWN to stringResource(R.string.noise_color_brown),
      NoiseColor.PINK to stringResource(R.string.noise_color_pink),
      NoiseColor.WHITE to stringResource(R.string.noise_color_white),
    ),
    settings.noiseColor,
  ) { onChange(settings.copy(noiseColor = it)) }
  Helper(R.string.noise_color_helper)

  GroupTitle(R.string.soundscape_drops_title)
  Helper(R.string.soundscape_drops_helper)
  SettingLabel(stringResource(R.string.drop_kind_title))
  Choices(
    listOf(
      DropKind.WATER to stringResource(R.string.drop_kind_water),
      DropKind.LEAVES to stringResource(R.string.drop_kind_leaves),
      DropKind.TUNED to stringResource(R.string.drop_kind_tuned),
    ),
    settings.dropKind,
  ) { onChange(settings.copy(dropKind = it)) }
  Helper(
    when (settings.dropKind) {
      DropKind.WATER -> R.string.drop_kind_water_helper
      DropKind.LEAVES -> R.string.drop_kind_leaves_helper
      DropKind.TUNED -> R.string.drop_kind_tuned_helper
    }
  )

  GroupTitle(R.string.soundscape_drone_title)
  Helper(R.string.soundscape_drone_helper)
  SettingLabel(stringResource(R.string.soundscape_drone_pitch))
  Choices(DroneRoot.entries.map { it to it.noteName }, settings.droneRoot) { onChange(settings.copy(droneRoot = it)) }

  GroupTitle(R.string.soundscape_bells_title)
  Helper(R.string.soundscape_bells_helper)
  SettingLabel(stringResource(R.string.bell_pitch_title))
  Choices(
    listOf(
      BellPitch.ONE_OCTAVE to stringResource(R.string.bell_pitch_one),
      BellPitch.TWO_OCTAVES to stringResource(R.string.bell_pitch_two),
    ),
    settings.bellPitch,
  ) { onChange(settings.copy(bellPitch = it)) }
}

/** How the sound follows you: when the sea quiets and how far, when bells ring, how fast it all moves. */
@Composable
private fun SoundResponses(settings: SoundscapeSettings, onChange: (SoundscapeSettings) -> Unit) {
  GroupTitle(R.string.soundscape_bed_title)
  SettingLabel(stringResource(R.string.bed_drop_title), stringResource(R.string.db_value, -settings.bedSettledDropDb.roundToInt()))
  Slider(
    value = settings.bedSettledDropDb,
    onValueChange = { onChange(settings.copy(bedSettledDropDb = it.roundToInt().toFloat())) },
    valueRange = SoundscapeSettings.BED_DROP_RANGE,
  )
  Helper(R.string.bed_drop_helper)
  SettingLabel(stringResource(R.string.bed_curve_title))
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(stringResource(R.string.bed_curve_late), style = MaterialTheme.typography.labelMedium)
    Slider(
      value = settings.bedCurve,
      onValueChange = { onChange(settings.copy(bedCurve = (it * 10).roundToInt() / 10f)) },
      valueRange = SoundscapeSettings.CURVE_RANGE,
      modifier = Modifier.weight(1f),
    )
    Text(stringResource(R.string.bed_curve_early), style = MaterialTheme.typography.labelMedium)
  }
  Helper(R.string.bed_curve_helper)

  GroupTitle(R.string.soundscape_bells_title)
  SettingLabel(stringResource(R.string.soundscape_bells_when))
  Choices(
    listOf(
      SoundscapeSettings.BELLS_LIGHT to stringResource(R.string.bells_light),
      SoundscapeSettings.BELLS_STEADY to stringResource(R.string.bells_steady),
      SoundscapeSettings.BELLS_DEEP to stringResource(R.string.bells_deep),
    ),
    nearest(settings.bellThreshold, SoundscapeSettings.BELLS_LIGHT, SoundscapeSettings.BELLS_STEADY, SoundscapeSettings.BELLS_DEEP),
  ) { onChange(settings.copy(bellThreshold = it)) }

  GroupTitle(R.string.soundscape_response_title)
  Choices(
    listOf(
      SoundscapeSettings.RESPONSE_QUICK to stringResource(R.string.response_quick),
      SoundscapeSettings.RESPONSE_GENTLE to stringResource(R.string.response_gentle),
      SoundscapeSettings.RESPONSE_SLOW to stringResource(R.string.response_slow),
    ),
    nearest(settings.responseSec, SoundscapeSettings.RESPONSE_QUICK, SoundscapeSettings.RESPONSE_GENTLE, SoundscapeSettings.RESPONSE_SLOW),
  ) { onChange(settings.copy(responseSec = it)) }
  Helper(R.string.soundscape_response_helper)
}

/** The option closest to [value], so values saved from the old sliders still select a button. */
private fun nearest(value: Float, vararg options: Float): Float = options.minBy { kotlin.math.abs(it - value) }

@Composable
private fun windowLabel(seconds: Int): String =
  if (seconds == WHOLE_SESSION_WINDOW) stringResource(R.string.plot_window_whole) else stringResource(R.string.seconds_value, seconds)
