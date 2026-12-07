package com.mordin.samathascope

import android.content.Context
import android.content.SharedPreferences

interface KeyValueStore {
  fun getInt(key: String, defaultValue: Int): Int
  fun getFloat(key: String, defaultValue: Float): Float
  fun getBoolean(key: String, defaultValue: Boolean): Boolean
  fun getString(key: String, defaultValue: String): String
  fun putInt(key: String, value: Int)
  fun putFloat(key: String, value: Float)
  fun putBoolean(key: String, value: Boolean)
  fun putString(key: String, value: String)
  fun apply()
}

/**
 * Writes go into one pending editor and reach SharedPreferences together on [apply], so saving a
 * whole settings object (several keys, possibly many times a second while a slider moves) is one
 * commit rather than one per key. Every store calls [apply] after its puts.
 */
class SharedPreferencesStore(private val sharedPreferences: SharedPreferences) : KeyValueStore {
  private var pending: SharedPreferences.Editor? = null

  private val editor: SharedPreferences.Editor
    get() = pending ?: sharedPreferences.edit().also { pending = it }

  override fun getInt(key: String, defaultValue: Int): Int = sharedPreferences.getInt(key, defaultValue)

  override fun getFloat(key: String, defaultValue: Float): Float = sharedPreferences.getFloat(key, defaultValue)

  override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
    sharedPreferences.getBoolean(key, defaultValue)

  override fun getString(key: String, defaultValue: String): String =
    sharedPreferences.getString(key, defaultValue) ?: defaultValue

  @Synchronized
  override fun putInt(key: String, value: Int) {
    editor.putInt(key, value)
  }

  @Synchronized
  override fun putFloat(key: String, value: Float) {
    editor.putFloat(key, value)
  }

  @Synchronized
  override fun putBoolean(key: String, value: Boolean) {
    editor.putBoolean(key, value)
  }

  @Synchronized
  override fun putString(key: String, value: String) {
    editor.putString(key, value)
  }

  @Synchronized
  override fun apply() {
    pending?.apply()
    pending = null
  }
}

class PlotSettingsStore(private val store: KeyValueStore) {
  fun load(): Map<PlotType, PlotSettings> {
    val defaults = defaultPlotSettings()
    return PlotType.entries.associateWith { type ->
      val base = defaults.getValue(type)
      PlotSettings(
        windowSeconds = store.getInt(key(type, "window"), base.windowSeconds),
        yMin = store.getFloat(key(type, "y_min"), base.yMin),
        yMax = store.getFloat(key(type, "y_max"), base.yMax),
        isUserLocked = store.getBoolean(key(type, "locked"), base.isUserLocked)
      )
    }
  }

  fun save(type: PlotType, settings: PlotSettings) {
    store.putInt(key(type, "window"), settings.windowSeconds)
    store.putFloat(key(type, "y_min"), settings.yMin)
    store.putFloat(key(type, "y_max"), settings.yMax)
    store.putBoolean(key(type, "locked"), settings.isUserLocked)
    store.apply()
  }

  private fun key(type: PlotType, suffix: String): String {
    return "plot_${type.name.lowercase()}_$suffix"
  }
}

fun createPlotSettingsStore(context: Context): PlotSettingsStore {
  val prefs = context.getSharedPreferences("samathascope_settings", Context.MODE_PRIVATE)
  return PlotSettingsStore(SharedPreferencesStore(prefs))
}

/** Remembers the last Bluetooth headset the user picked so the device menu survives app restarts. */
class DeviceSelectionStore(private val store: KeyValueStore) {
  fun load(): String? = store.getString(KEY_SELECTED_DEVICE_MAC, "").takeIf { it.isNotBlank() }

  fun save(mac: String) {
    store.putString(KEY_SELECTED_DEVICE_MAC, mac)
    store.apply()
  }

  private companion object {
    const val KEY_SELECTED_DEVICE_MAC = "bt_selected_device_mac"
  }
}

/**
 * Picks which bonded headset the device menu shows: keep the current choice if it is still paired,
 * otherwise the one remembered from the last run, otherwise the first paired device.
 */
internal fun resolveSelectedDeviceMac(
  current: String?,
  remembered: String?,
  bonded: List<String>,
): String? {
  if (current != null && current in bonded) return current
  if (remembered != null && remembered in bonded) return remembered
  // Keep an unpaired remembered choice visible-but-unresolved rather than silently switching devices
  // when the list is empty (e.g. Bluetooth still off at startup).
  if (bonded.isEmpty()) return current ?: remembered
  return bonded.first()
}

fun createDeviceSelectionStore(context: Context): DeviceSelectionStore {
  val prefs = context.getSharedPreferences("samathascope_settings", Context.MODE_PRIVATE)
  return DeviceSelectionStore(SharedPreferencesStore(prefs))
}

/** Remembers whether sessions are run with eyes closed or open. */
class SessionModeStore(private val store: KeyValueStore) {
  fun load(): SessionMode = SessionMode.fromStorage(store.getString(KEY_SESSION_MODE, SessionMode.EYES_CLOSED.storageValue))

  fun save(mode: SessionMode) {
    store.putString(KEY_SESSION_MODE, mode.storageValue)
    store.apply()
  }

  private companion object {
    const val KEY_SESSION_MODE = "session_mode"
  }
}

fun createSessionModeStore(context: Context): SessionModeStore {
  val prefs = context.getSharedPreferences("samathascope_settings", Context.MODE_PRIVATE)
  return SessionModeStore(SharedPreferencesStore(prefs))
}

/** User preferences that aren't covered by a more specific store above. */
data class UserSettings(
  val audioEnabled: Boolean = true,
  val gMaxDb: Int = -3,
  val notch50Enabled: Boolean = false,
  val recordingEnabled: Boolean = false,
  val feedbackMetric: PlotType = PlotType.MEDITATION_PROXY,
  val sensitivity: SensitivityLevel = SensitivityLevel.L50,
  val visibleMetrics: Set<PlotType> = defaultVisibleMetrics(),
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val fontChoice: FontChoice = FontChoice.READABLE,
  val developerOptionsEnabled: Boolean = false,
  val practiceScene: PracticeSceneKind = PracticeSceneKind.GUIDE,
  val soundscape: SoundscapeSettings = SoundscapeSettings(),
  val autoEyesMode: Boolean = true,
  /** Run the artefact capture straight after each sit's baseline. */
  val artefactCaptureAfterBaseline: Boolean = false,
  /** The saved debug loop was the EEG source; it starts again once its file has loaded. */
  val debugRawLoopOn: Boolean = false,
  /** "Tap to show the controls" has been shown once over a scene; it never shows again. */
  val practiceFadeHintSeen: Boolean = false,
)

/** Persists [UserSettings]. Values that are out of range or unknown on load fall back to defaults. */
class UserSettingsStore(private val store: KeyValueStore) {
  fun load(): UserSettings {
    val defaults = UserSettings()
    val gMax = store.getInt(KEY_G_MAX_DB, defaults.gMaxDb).coerceIn(G_MAX_DB_RANGE)
    val sc = defaults.soundscape
    // Before v0.82 there were two feedback sounds. Someone who used plain Noise gets
    // its equivalent once: the sea/wind bed alone, steady, with their old range and curve.
    val fromNoise = !store.getBoolean(KEY_AUDIO_MERGED, false) &&
      store.getString(KEY_FEEDBACK_SOUND, "noise") == "noise" &&
      store.getInt(KEY_G_MIN_DB, Int.MIN_VALUE) != Int.MIN_VALUE
    val oldRange = (gMax - store.getInt(KEY_G_MIN_DB, gMax - 22)).toFloat()
    val sensitivity = SensitivityLevel.fromStorage(store.getString(KEY_SENSITIVITY, defaults.sensitivity.storageValue))
    val feedback = PlotType.entries.firstOrNull { it.name == store.getString(KEY_FEEDBACK_METRIC, "") }
      ?.takeIf { it in MetricGlossary.feedbackSourceMetrics() }
      ?: defaults.feedbackMetric
    val visible = store.getString(KEY_VISIBLE_METRICS, "")
      .split(',')
      // "Drowsiness" was renamed "Sinking": map the stored old name to the new one.
      .map { name -> if (name.trim() == LEGACY_SINKING_NAME) PlotType.SINKING_SCORE.name else name.trim() }
      .mapNotNull { name -> PlotType.entries.firstOrNull { it.name == name } }
      .filter { it != PlotType.RAW }
      .toCollection(LinkedHashSet())
      .ifEmpty { defaults.visibleMetrics }
    return UserSettings(
      audioEnabled = store.getBoolean(KEY_AUDIO_ENABLED, defaults.audioEnabled),
      gMaxDb = gMax,
      notch50Enabled = store.getBoolean(KEY_NOTCH, defaults.notch50Enabled),
      recordingEnabled = store.getBoolean(KEY_RECORDING, defaults.recordingEnabled),
      feedbackMetric = feedback,
      sensitivity = sensitivity,
      visibleMetrics = visible,
      themeMode = ThemeMode.fromStorage(store.getString(KEY_THEME, defaults.themeMode.storageValue)),
      fontChoice = FontChoice.fromStorage(store.getString(KEY_FONT_CHOICE, defaults.fontChoice.storageValue)),
      developerOptionsEnabled = store.getBoolean(KEY_DEVELOPER_OPTIONS, defaults.developerOptionsEnabled),
      practiceScene = PracticeSceneKind.fromStorage(store.getString(KEY_PRACTICE_SCENE, defaults.practiceScene.storageValue)),
      soundscape = SoundscapeSettings(
        noiseLevel = store.getFloat(KEY_SC_NOISE, defaults.soundscape.noiseLevel).coerceIn(SoundscapeSettings.LEVEL_RANGE),
        noiseColor = NoiseColor.fromStorage(store.getString(KEY_SC_NOISE_COLOR, defaults.soundscape.noiseColor.storageValue))
          .takeIf { it in SoundscapeSettings.BED_COLORS } ?: defaults.soundscape.noiseColor,
        texture = if (fromNoise) NoiseTexture.STEADY else NoiseTexture.fromStorage(store.getString(KEY_SC_TEXTURE, sc.texture.storageValue)),
        dropsLevel = if (fromNoise) 0f else store.getFloat(KEY_SC_DROPS, sc.dropsLevel).coerceIn(SoundscapeSettings.LEVEL_RANGE),
        droneLevel = if (fromNoise) 0f else store.getFloat(KEY_SC_DRONE, sc.droneLevel).coerceIn(SoundscapeSettings.LEVEL_RANGE),
        chimeLevel = store.getFloat(KEY_SC_CHIME, sc.chimeLevel).coerceIn(SoundscapeSettings.LEVEL_RANGE),
        dropKind = DropKind.fromStorage(store.getString(KEY_SC_DROP_KIND, sc.dropKind.storageValue)),
        droneRoot = DroneRoot.fromStorage(store.getString(KEY_SC_ROOT, defaults.soundscape.droneRoot.storageValue)),
        responseSec = store.getFloat(KEY_SC_RESPONSE, defaults.soundscape.responseSec).coerceIn(SoundscapeSettings.RESPONSE_RANGE),
        bedSettledDropDb = (if (fromNoise) oldRange else store.getFloat(KEY_SC_BED_DROP, sc.bedSettledDropDb))
          .coerceIn(SoundscapeSettings.BED_DROP_RANGE),
        bedCurve = (if (fromNoise) store.getFloat(KEY_GAMMA, sc.bedCurve) else store.getFloat(KEY_SC_BED_CURVE, sc.bedCurve))
          .coerceIn(SoundscapeSettings.CURVE_RANGE),
      ),
      autoEyesMode = store.getBoolean(KEY_AUTO_EYES, defaults.autoEyesMode),
      artefactCaptureAfterBaseline = store.getBoolean(KEY_ARTEFACT_CAPTURE, defaults.artefactCaptureAfterBaseline),
      debugRawLoopOn = store.getBoolean(KEY_DEBUG_RAW_LOOP, defaults.debugRawLoopOn),
      practiceFadeHintSeen = store.getBoolean(KEY_FADE_HINT_SEEN, defaults.practiceFadeHintSeen),
    )
  }

  fun save(settings: UserSettings) {
    store.putBoolean(KEY_AUDIO_ENABLED, settings.audioEnabled)
    store.putBoolean(KEY_AUDIO_MERGED, true)
    store.putInt(KEY_G_MAX_DB, settings.gMaxDb)
    store.putBoolean(KEY_NOTCH, settings.notch50Enabled)
    store.putBoolean(KEY_RECORDING, settings.recordingEnabled)
    store.putString(KEY_FEEDBACK_METRIC, settings.feedbackMetric.name)
    store.putString(KEY_SENSITIVITY, settings.sensitivity.storageValue)
    store.putString(KEY_VISIBLE_METRICS, settings.visibleMetrics.joinToString(",") { it.name })
    store.putString(KEY_THEME, settings.themeMode.storageValue)
    store.putString(KEY_FONT_CHOICE, settings.fontChoice.storageValue)
    store.putBoolean(KEY_DEVELOPER_OPTIONS, settings.developerOptionsEnabled)
    store.putString(KEY_PRACTICE_SCENE, settings.practiceScene.storageValue)
    store.putFloat(KEY_SC_NOISE, settings.soundscape.noiseLevel)
    store.putString(KEY_SC_NOISE_COLOR, settings.soundscape.noiseColor.storageValue)
    store.putString(KEY_SC_TEXTURE, settings.soundscape.texture.storageValue)
    store.putFloat(KEY_SC_DROPS, settings.soundscape.dropsLevel)
    store.putFloat(KEY_SC_DRONE, settings.soundscape.droneLevel)
    store.putString(KEY_SC_ROOT, settings.soundscape.droneRoot.storageValue)
    store.putFloat(KEY_SC_RESPONSE, settings.soundscape.responseSec)
    store.putFloat(KEY_SC_CHIME, settings.soundscape.chimeLevel)
    store.putString(KEY_SC_DROP_KIND, settings.soundscape.dropKind.storageValue)
    store.putFloat(KEY_SC_BED_DROP, settings.soundscape.bedSettledDropDb)
    store.putFloat(KEY_SC_BED_CURVE, settings.soundscape.bedCurve)
    store.putBoolean(KEY_AUTO_EYES, settings.autoEyesMode)
    store.putBoolean(KEY_ARTEFACT_CAPTURE, settings.artefactCaptureAfterBaseline)
    store.putBoolean(KEY_DEBUG_RAW_LOOP, settings.debugRawLoopOn)
    store.putBoolean(KEY_FADE_HINT_SEEN, settings.practiceFadeHintSeen)
    store.apply()
  }

  internal companion object {
    // Same ranges as the Settings sliders.
    val G_MAX_DB_RANGE = -30..0
    const val KEY_AUDIO_ENABLED = "audio_enabled"
    // Read only to migrate the old Noise sound: its curve and quietest level.
    const val KEY_GAMMA = "audio_gamma"
    const val KEY_G_MIN_DB = "audio_g_min_db"
    const val KEY_AUDIO_MERGED = "audio_merged_v1"
    const val KEY_G_MAX_DB = "audio_g_max_db"
    const val KEY_NOTCH = "filter_notch_enabled"
    const val KEY_RECORDING = "recording_enabled"
    const val KEY_FEEDBACK_METRIC = "feedback_metric"
    const val KEY_SENSITIVITY = "feedback_sensitivity"
    const val KEY_VISIBLE_METRICS = "visible_metrics"
    /** The metric stored before "Drowsiness" was renamed "Sinking" (built so a rename can't touch it). */
    val LEGACY_SINKING_NAME = "DROW" + "SY_SCORE"
    const val KEY_THEME = "theme_mode"
    const val KEY_FONT_CHOICE = "font_choice"
    const val KEY_DEVELOPER_OPTIONS = "developer_options_enabled"
    const val KEY_PRACTICE_SCENE = "practice_scene"
    const val KEY_FEEDBACK_SOUND = "audio_feedback_sound"
    // Ignored old keys: "soundscape_rain" (its bed was replaced), the settled bells
    // ("soundscape_bells", "soundscape_bell_threshold", "soundscape_bell_pitch") and the fern's
    // "practice_blossom_speed", all removed.
    const val KEY_SC_NOISE = "soundscape_noise"
    const val KEY_SC_NOISE_COLOR = "soundscape_noise_color"
    const val KEY_SC_TEXTURE = "soundscape_texture"
    const val KEY_SC_DROPS = "soundscape_drops"
    const val KEY_SC_DRONE = "soundscape_drone"
    const val KEY_SC_ROOT = "soundscape_root"
    const val KEY_SC_RESPONSE = "soundscape_response"
    const val KEY_SC_CHIME = "soundscape_chime"
    const val KEY_SC_DROP_KIND = "soundscape_drop_kind"
    const val KEY_SC_BED_DROP = "soundscape_bed_settled_drop_db"
    const val KEY_SC_BED_CURVE = "soundscape_bed_curve"
    const val KEY_AUTO_EYES = "session_auto_eyes_mode"
    const val KEY_ARTEFACT_CAPTURE = "session_artefact_capture"
    const val KEY_DEBUG_RAW_LOOP = "debug_raw_loop_on"
    const val KEY_FADE_HINT_SEEN = "practice_fade_hint_seen"
  }
}

fun createUserSettingsStore(context: Context): UserSettingsStore {
  val prefs = context.getSharedPreferences("samathascope_settings", Context.MODE_PRIVATE)
  return UserSettingsStore(SharedPreferencesStore(prefs))
}
