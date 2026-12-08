package com.mordin.samathascope

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import com.mordin.samathascope.AppOutlinedButton
import com.mordin.samathascope.AppTextButton

// Settings tab: General (session, appearance, data and sharing, developer options) and Sound.

@Composable
internal fun SettingsTab(
  ui: UiState,
  onAudioEnabledChange: (Boolean) -> Unit,
  onSoundscapeChange: (SoundscapeSettings) -> Unit,
  onSetFeedbackMetric: (PlotType) -> Unit,
  onSensitivityChange: (SensitivityLevel) -> Unit,
  onGMaxDbChange: (Int) -> Unit,
  onToggleSoundPreview: () -> Unit,
  onSoundPreviewValueChange: (Float) -> Unit,
  onRecordingChange: (Boolean) -> Unit,
  onShareLatestSession: () -> Unit,
  onThemeModeChange: (ThemeMode) -> Unit,
  onFontChoiceChange: (FontChoice) -> Unit,
  onDeveloperOptionsChange: (Boolean) -> Unit,
  onNotch50Change: (Boolean) -> Unit,
  onStartDebugRawLoopCapture: () -> Unit,
  onCancelDebugRawLoopCapture: () -> Unit,
  view: SettingsView,
  onViewChange: (SettingsView) -> Unit,
) {
  val layout = LocalLayoutClass.current
  // How the sit sounds. Sound is most of the settings, so it has a view of its own. One panel per
  // part, each named once: what plays and how loud overall, then the sea or wind, the drops and the
  // drone (each with its level and its character), then how fast it all follows you.
  val soundPanels: @Composable () -> Unit = {
    Panel(modifier = Modifier.testTag("settings_sound_panel")) {
      PanelTitle(R.string.settings_sound_title, info = stringResource(R.string.sound_info))
      LabeledCheckbox(
        checked = ui.audioEnabled,
        label = stringResource(R.string.audio_enabled),
        onCheckedChange = onAudioEnabledChange,
      )
      SettingLabel(stringResource(R.string.overall_volume), dbText(ui.gMaxDb))
      Slider(value = ui.gMaxDb.toFloat(), onValueChange = { onGMaxDbChange(it.roundToInt()) }, valueRange = -30f..0f)
      SoundLevel(R.string.calibration_chime_title, ui.soundscape.chimeLevel) { onSoundscapeChange(ui.soundscape.copy(chimeLevel = it)) }
      SoundPreview(ui, onToggleSoundPreview, onSoundPreviewValueChange)
    }
    Panel {
      PanelTitle(R.string.soundscape_bed_title, info = stringResource(R.string.bed_info))
      SeaAndWind(ui.soundscape, onSoundscapeChange)
    }
    Panel {
      PanelTitle(R.string.soundscape_drops_title, info = stringResource(R.string.drops_info))
      Drops(ui.soundscape, onSoundscapeChange)
    }
    Panel {
      PanelTitle(R.string.soundscape_drone_title, info = stringResource(R.string.soundscape_drone_helper))
      Drone(ui.soundscape, onSoundscapeChange)
    }
    // The reset covers every sound panel, so it sits under them rather than inside the last.
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Panel {
        PanelTitle(R.string.soundscape_response_title, info = stringResource(R.string.soundscape_response_helper))
        Response(ui.soundscape, onSoundscapeChange)
      }
      SoundReset(ui.soundscape, ui.gMaxDb, onSoundscapeChange, onGMaxDbChange)
    }
  }
  // What the session follows, appearance, recording and developer options.
  val generalPanels: @Composable () -> Unit = {
    // What every sound and scene follows comes first.
    Panel {
      // One title for both halves of the feedback: the source, then how soon it is answered.
      PanelTitle(R.string.feedback_title, info = infoOf(null to R.string.feedback_source_helper, R.string.sensitivity_title to R.string.sensitivity_info))
      FeedbackSourceDropdown(
        selected = ui.feedbackMetric,
        options = MetricGlossary.feedbackSourceMetrics(),
        onSelect = onSetFeedbackMetric,
      )
      Helper(R.string.feedback_source_line)
      GroupTitle(R.string.sensitivity_title)
      // One slider for the threshold, 0–80 in steps of 20; the label beside it shows the stop.
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Slider(
          value = ui.sensitivity.threshold.toFloat(),
          onValueChange = { onSensitivityChange(SensitivityLevel.fromThreshold(it.roundToInt())) },
          valueRange = 0f..80f,
          // Five stops: 0, 20, 40, 60, 80.
          steps = 3,
          modifier = Modifier
            .weight(1f)
            .testTag("settings_sensitivity_slider")
            .semantics { contentDescription = "Threshold ${ui.sensitivity.threshold}%" },
        )
        Text(
          "${ui.sensitivity.threshold}%",
          style = MaterialTheme.typography.labelLarge,
          modifier = Modifier.widthIn(min = 44.dp),
          textAlign = TextAlign.End,
        )
      }
    }

    Panel {
      PanelTitle(R.string.settings_appearance_title, info = stringResource(R.string.appearance_info))
      SettingLabel(stringResource(R.string.theme_label))
      ChoiceRow(ThemeMode.entries) { mode, itemModifier ->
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
          modifier = itemModifier.testTag("settings_theme_${mode.storageValue}"),
        )
      }
      GroupTitle(R.string.font_choice_title, info = stringResource(R.string.font_choice_info))
      ChoiceRow(FontChoice.entries) { choice, itemModifier ->
        CompactActionButton(
          label = stringResource(
            when (choice) {
              FontChoice.READABLE -> R.string.font_readable
              FontChoice.SYSTEM -> R.string.font_system
            }
          ),
          enabled = true,
          filled = ui.fontChoice == choice,
          onClick = { onFontChoiceChange(choice) },
          modifier = itemModifier.testTag("settings_font_${choice.storageValue}"),
        )
      }
    }

    Panel {
      PanelTitle(R.string.settings_data_title, info = infoOf(R.string.share_last_session to R.string.share_last_session_helper, R.string.notch_50_enabled to R.string.notch_50_helper))
      // Recording, when it was last made, and sharing it read as one sequence; the filter follows.
      LabeledCheckbox(
        checked = ui.recordingEnabled,
        label = stringResource(R.string.record_local),
        onCheckedChange = onRecordingChange,
      )
      ui.lastRecordingPath?.let { path ->
        recordingTime(path)?.let { Text(stringResource(R.string.saved_under, it), style = MaterialTheme.typography.bodySmall) }
      }
      AppOutlinedButton(
        onClick = onShareLatestSession,
        enabled = ui.recordedSessionAvailable && !ui.recordingActive,
        colors = ButtonDefaults.outlinedButtonColors(disabledContentColor = disabledContent()),
        modifier = Modifier
          .padding(top = 4.dp)
          .testTag("settings_share_last_session"),
      ) {
        Text(stringResource(R.string.share_last_session))
      }
      // Why sharing is unavailable is the current state, so it stays on screen.
      when {
        !ui.recordedSessionAvailable -> Helper(R.string.share_none)
        ui.recordingActive -> Helper(R.string.share_unavailable_recording)
      }
      Spacer(Modifier.height(8.dp))
      LabeledCheckbox(
        checked = ui.notch50Enabled,
        label = stringResource(R.string.notch_50_enabled),
        onCheckedChange = onNotch50Change,
      )
    }

    Panel {
      // No ⓘ: the switch says what it does.
      PanelTitle(R.string.developer_options_title)
      LabeledCheckbox(
        checked = ui.developerOptionsEnabled,
        label = stringResource(R.string.developer_options_enabled),
        onCheckedChange = onDeveloperOptionsChange,
        modifier = Modifier.testTag("settings_developer_options_toggle"),
      )
      if (ui.developerOptionsEnabled) {
        DebugReplayCapture(
          ui = ui,
          onStartDebugRawLoopCapture = onStartDebugRawLoopCapture,
          onCancelDebugRawLoopCapture = onCancelDebugRawLoopCapture,
        )
      }
    }
  }

  val spacing = Arrangement.spacedBy(16.dp)
  if (layout.width == WidthClass.EXPANDED) {
    // A tablet: both fit side by side, so there is nothing to switch.
    Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberTabScrollState()).padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp)) {
      Column(modifier = Modifier.cappedWidth(TWO_COLUMN_MAX_WIDTH)) {
        Row(horizontalArrangement = spacing) {
          Column(verticalArrangement = spacing, modifier = Modifier.weight(1f)) { generalPanels() }
          Column(verticalArrangement = spacing, modifier = Modifier.weight(1f)) { soundPanels() }
        }
      }
    }
  } else {
    // One column, at a readable width on a tablet held upright or a phone on its side. The view
    // switch stays above the scroll, like Practice's scene picker, so General and Sound are
    // reachable from anywhere on the page; the caller keeps the view.
    Column(modifier = Modifier.fillMaxSize().padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = spacing) {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        SettingsView.entries.forEach { option ->
          ChoiceButton(
            label = stringResource(option.label),
            selected = view == option,
            onClick = { onViewChange(option) },
            modifier = Modifier
              .weight(1f)
              .testTag("settings_view_${option.name.lowercase()}"),
          )
        }
      }
      Box(modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberTabScrollState())) {
        Column(verticalArrangement = spacing, modifier = Modifier.cappedWidth(COLUMN_MAX_WIDTH)) {
          key(view) {
            when (view) {
              SettingsView.GENERAL -> generalPanels()
              SettingsView.SOUND -> soundPanels()
            }
          }
        }
      }
    }
  }
}

/** Settings on a phone: what the app does, and how it sounds. */
internal enum class SettingsView(val label: Int) {
  GENERAL(R.string.settings_view_general),
  SOUND(R.string.settings_view_sound),
}

/**
 * Puts every sound setting back to its default, the overall volume included, with an Undo, since it
 * wipes careful tuning. "Sound during sits" is a switch, not tuning, so it stays as it is.
 */
@Composable
private fun SoundReset(
  settings: SoundscapeSettings,
  volumeDb: Int,
  onChange: (SoundscapeSettings) -> Unit,
  onVolumeChange: (Int) -> Unit,
) {
  val snackbar = LocalSnackbarHost.current
  val scope = rememberCoroutineScope()
  val doneText = stringResource(R.string.sound_settings_reset_done)
  val undoText = stringResource(R.string.undo)
  AppTextButton(onClick = {
    val before = settings
    val volumeBefore = volumeDb
    onChange(SoundscapeSettings())
    onVolumeChange(UserSettings().gMaxDb)
    scope.launch {
      if (snackbar?.showSnackbar(doneText, undoText, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
        onChange(before)
        onVolumeChange(volumeBefore)
      }
    }
  }) {
    Text(stringResource(R.string.soundscape_reset))
  }
}

@Composable
private fun DebugReplayCapture(
  ui: UiState,
  onStartDebugRawLoopCapture: () -> Unit,
  onCancelDebugRawLoopCapture: () -> Unit,
) {
  GroupTitle(
    R.string.debug_raw_replay_title,
    info = stringResource(R.string.debug_raw_replay_helper) + "\n\n" + stringResource(R.string.debug_raw_replay_storage_hint),
  )
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      // While the loop plays the Dashboard says so; here only "turn it off to capture" is news.
      val status = when {
        ui.debugRawLoopCapturing -> stringResource(
          R.string.debug_raw_replay_status_capturing,
          ui.debugRawLoopCapturedSeconds,
        )
        ui.debugRawLoopEnabled -> null
        ui.debugRawLoopAvailable -> stringResource(R.string.debug_raw_replay_status_ready)
        else -> stringResource(R.string.debug_raw_replay_status_missing)
      }
      status?.let { Text(text = it, style = MaterialTheme.typography.bodySmall) }
      if (ui.debugRawLoopCapturing) {
        AppOutlinedButton(
          onClick = onCancelDebugRawLoopCapture,
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
          Text(stringResource(R.string.debug_raw_replay_cancel_capture))
        }
      } else {
        AppOutlinedButton(
          onClick = onStartDebugRawLoopCapture,
          enabled = ui.connected && ui.eegStreamReady && !ui.debugRawLoopEnabled,
          colors = ButtonDefaults.outlinedButtonColors(disabledContentColor = disabledContent()),
          modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
          Text(stringResource(R.string.debug_raw_replay_capture))
        }
        // A disabled button says why: the loop is playing in the headset's place, or there is no
        // live signal to capture.
        when {
          ui.debugRawLoopEnabled -> Helper(R.string.debug_raw_replay_capture_blocked)
          !(ui.connected && ui.eegStreamReady) -> Helper(R.string.debug_raw_replay_capture_needs_headset)
        }
      }
  }
}

@Composable
private fun PanelTitle(text: Int, info: String? = null) {
  Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 32.dp)) {
    Text(stringResource(text), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).appHeading())
    info?.let { InfoButton(stringResource(text), it, Modifier.overhang(8.dp)) }
  }
}

/**
 * The text of a box's ⓘ: each part's explanation under its setting's name (no name for the box's
 * own introduction), separated by blank lines.
 */
@Composable
private fun infoOf(vararg parts: Pair<Int?, Int>): String {
  val lines = ArrayList<String>(parts.size)
  for ((name, text) in parts) {
    lines += if (name == null) stringResource(text) else stringResource(name) + ": " + stringResource(text)
  }
  return lines.joinToString("\n\n")
}

/** A short status line under a control (explanations go behind an ⓘ instead). */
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
      .padding(top = 10.dp, bottom = 2.dp)
      .heightIn(min = 24.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    // A setting's name is quieter than a group heading above it: medium weight and the variant
    // tone against the group's semibold full-strength text (8 December 2026).
    Text(
      name,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.Normal,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.weight(1f))
    value?.let {
      Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
  }
}

/** A group heading inside a panel, with a thin rule above it. */
@Composable
private fun GroupTitle(text: Int, info: String? = null) {
  Column(modifier = Modifier.padding(top = 20.dp)) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 32.dp)) {
      Text(stringResource(text), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).appHeading())
      info?.let { InfoButton(stringResource(text), it, Modifier.overhang(8.dp)) }
    }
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
  if (level <= 0f) stringResource(R.string.level_off) else dbText((20f * kotlin.math.log10(level)).roundToInt())

/** A whole number of decibels, "−35 dB", with a true minus sign as in the formulas, not a hyphen. */
@Composable
private fun dbText(db: Int): String = stringResource(R.string.db_value, signedNumber(db))

/** [value] with a true minus sign (U+2212) when negative. */
internal fun signedNumber(value: Int): String = if (value < 0) "−${-value}" else "$value"

/** One part's level in dB, with its value beside its name; 0 dB is the designed default, far left off. */
@Composable
private fun SoundLevel(name: Int, value: Float, onLevelChange: (Float) -> Unit) {
  SettingLabel(stringResource(name), levelText(value))
  Slider(value = levelToSlider(value), onValueChange = { onLevelChange(sliderToLevel(it)) })
}

/** The sea or wind: how loud, how it moves and sounds, and how far and when it fades as you settle. */
@Composable
private fun SeaAndWind(settings: SoundscapeSettings, onChange: (SoundscapeSettings) -> Unit) {
  SoundLevel(R.string.sound_part_level, settings.noiseLevel) { onChange(settings.copy(noiseLevel = it)) }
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
  SettingLabel(
    stringResource(R.string.bed_drop_title),
    dbText(-settings.bedSettledDropDb.roundToInt()),
  )
  Slider(
    value = settings.bedSettledDropDb,
    onValueChange = { onChange(settings.copy(bedSettledDropDb = it.roundToInt().toFloat())) },
    valueRange = SoundscapeSettings.BED_DROP_RANGE,
  )
  SettingLabel(stringResource(R.string.bed_curve_title))
  // Early on the left, late on the right, as time runs. A larger curve exponent fades earlier, so
  // the slider shows it mirrored; the stored value keeps its meaning.
  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(stringResource(R.string.bed_curve_early), style = MaterialTheme.typography.labelMedium)
    Slider(
      value = mirrorCurve(settings.bedCurve),
      onValueChange = { onChange(settings.copy(bedCurve = (mirrorCurve(it) * 10).roundToInt() / 10f)) },
      valueRange = SoundscapeSettings.CURVE_RANGE,
      modifier = Modifier
        .weight(1f)
        .testTag("settings_bed_curve"),
    )
    Text(stringResource(R.string.bed_curve_late), style = MaterialTheme.typography.labelMedium)
  }
}

/** The drops: how loud, and which kind. */
@Composable
private fun Drops(settings: SoundscapeSettings, onChange: (SoundscapeSettings) -> Unit) {
  SoundLevel(R.string.sound_part_level, settings.dropsLevel) { onChange(settings.copy(dropsLevel = it)) }
  SettingLabel(stringResource(R.string.drop_kind_title))
  Choices(
    listOf(
      DropKind.BAMBOO to stringResource(R.string.drop_kind_bamboo),
      DropKind.TENT to stringResource(R.string.drop_kind_tent),
      DropKind.TUNED to stringResource(R.string.drop_kind_tuned),
    ),
    settings.dropKind,
  ) { onChange(settings.copy(dropKind = it)) }
}

/** The drone: how loud, and its key. */
@Composable
private fun Drone(settings: SoundscapeSettings, onChange: (SoundscapeSettings) -> Unit) {
  SoundLevel(R.string.sound_part_level, settings.droneLevel) { onChange(settings.copy(droneLevel = it)) }
  SettingLabel(stringResource(R.string.soundscape_drone_pitch))
  Choices(DroneRoot.entries.map { it to it.noteName }, settings.droneRoot) { onChange(settings.copy(droneRoot = it)) }
}

/** How fast every part follows a change in the feedback. */
@Composable
private fun Response(settings: SoundscapeSettings, onChange: (SoundscapeSettings) -> Unit) {
  Choices(
    listOf(
      SoundscapeSettings.RESPONSE_QUICK to stringResource(R.string.response_quick),
      SoundscapeSettings.RESPONSE_STEADY to stringResource(R.string.response_steady),
      SoundscapeSettings.RESPONSE_SLOW to stringResource(R.string.response_slow),
    ),
    nearest(settings.responseSec, SoundscapeSettings.RESPONSE_QUICK, SoundscapeSettings.RESPONSE_STEADY, SoundscapeSettings.RESPONSE_SLOW),
  ) { onChange(settings.copy(responseSec = it)) }
}

/**
 * The fade curve's slider position for a stored exponent, and back (the mirror is its own inverse):
 * the range's ends swap, so the far left is the earliest fade.
 */
internal fun mirrorCurve(value: Float): Float =
  SoundscapeSettings.CURVE_RANGE.start + SoundscapeSettings.CURVE_RANGE.endInclusive - value

/** The option closest to [value], so values saved from the old sliders still select a button. */
private fun nearest(value: Float, vararg options: Float): Float = options.minBy { kotlin.math.abs(it - value) }

/**
 * When the last recording was made, from its folder name (yyyyMMdd_HHmmss), as people say it:
 * "21 Nov, 02:38". The storage path itself is for developers and lives in the shared file.
 */
private fun recordingTime(path: String): String? = try {
  val name = java.io.File(path).name
  val at = java.time.LocalDateTime.parse(name, java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
  at.format(java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm"))
} catch (_: Exception) {
  null
}
