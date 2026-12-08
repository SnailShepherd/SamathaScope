package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class UserSettingsStoreTest {

  @Test
  fun saveAndLoad_roundTripsEverySetting() {
    val memory = InMemoryStore()
    val settings = UserSettings(
      audioEnabled = false,
      gMaxDb = -6,
      notch50Enabled = true,
      recordingEnabled = true,
      feedbackMetric = PlotType.ALERTNESS,
      sensitivity = SensitivityLevel.T80,
      visibleMetrics = linkedSetOf(PlotType.CONTROL, PlotType.MEDITATION_PROXY),
      themeMode = ThemeMode.DARK,
      fontChoice = FontChoice.SYSTEM,
      developerOptionsEnabled = true,
      practiceScene = PracticeSceneKind.TOWER,
      soundscape = SoundscapeSettings(noiseLevel = 0.5f, noiseColor = NoiseColor.PINK, texture = NoiseTexture.WIND, dropsLevel = 0f, droneLevel = 1.25f, droneRoot = DroneRoot.D3, responseSec = 6f, chimeLevel = 0.25f, bedSettledDropDb = 30f, bedCurve = 2f),
      autoEyesMode = false,
      artefactCaptureAfterBaseline = true,
      debugRawLoopOn = true,
      practiceFadeHintSeen = true,
    )

    UserSettingsStore(memory).save(settings)
    val loaded = UserSettingsStore(memory).load()

    assertThat(loaded).isEqualTo(settings)
    assertThat(loaded.visibleMetrics.toList()).containsExactly(PlotType.CONTROL, PlotType.MEDITATION_PROXY).inOrder()
  }

  @Test
  fun load_withNothingSaved_givesDefaults() {
    assertThat(UserSettingsStore(InMemoryStore()).load()).isEqualTo(UserSettings())
  }

  @Test
  fun load_replacesInvalidValuesWithDefaults() {
    val memory = InMemoryStore().apply {
      putString(UserSettingsStore.KEY_FEEDBACK_METRIC, PlotType.ARTEFACT_SCORE.name) // Not a feedback source.
      putString(UserSettingsStore.KEY_VISIBLE_METRICS, "RAW,NOT_A_METRIC")
      putInt(UserSettingsStore.KEY_G_MAX_DB, 20) // Above the range.
      putFloat(UserSettingsStore.KEY_SC_BED_CURVE, 9f)
      putString(UserSettingsStore.KEY_THEME, "sepia")
      putString(UserSettingsStore.KEY_FONT_CHOICE, "comic-sans")
      putString(UserSettingsStore.KEY_SENSITIVITY, "120")
    }

    val loaded = UserSettingsStore(memory).load()
    val defaults = UserSettings()

    assertThat(loaded.feedbackMetric).isEqualTo(defaults.feedbackMetric)
    assertThat(loaded.visibleMetrics).isEqualTo(defaults.visibleMetrics)
    assertThat(loaded.gMaxDb).isEqualTo(0)
    assertThat(loaded.soundscape.bedCurve).isEqualTo(3.0f)
    assertThat(loaded.themeMode).isEqualTo(ThemeMode.SYSTEM)
    assertThat(loaded.fontChoice).isEqualTo(defaults.fontChoice)
    assertThat(loaded.sensitivity).isEqualTo(defaults.sensitivity)
  }

  @Test
  fun oldNoiseUser_getsTheBedAlone_withTheirRangeAndCurve() {
    val memory = InMemoryStore().apply {
      putString(UserSettingsStore.KEY_FEEDBACK_SOUND, "noise")
      putInt(UserSettingsStore.KEY_G_MAX_DB, -6)
      putInt(UserSettingsStore.KEY_G_MIN_DB, -36)
      putFloat(UserSettingsStore.KEY_GAMMA, 2f)
    }
    val loaded = UserSettingsStore(memory).load().soundscape
    assertThat(loaded.texture).isEqualTo(NoiseTexture.STEADY)
    assertThat(loaded.droneLevel).isEqualTo(0f)
    assertThat(loaded.dropsLevel).isEqualTo(0f)
    assertThat(loaded.bedSettledDropDb).isEqualTo(30f)
    assertThat(loaded.bedCurve).isEqualTo(2f)

    // Only once: after a save, the user's own soundscape choices stand.
    UserSettingsStore(memory).save(UserSettingsStore(memory).load().copy(soundscape = loaded.copy(droneLevel = 1f)))
    assertThat(UserSettingsStore(memory).load().soundscape.droneLevel).isEqualTo(1f)
  }

  @Test
  fun soundscapeUser_keepsTheirSoundscape() {
    val memory = InMemoryStore().apply {
      putString(UserSettingsStore.KEY_FEEDBACK_SOUND, "soundscape")
      putInt(UserSettingsStore.KEY_G_MIN_DB, -36)
      putFloat(UserSettingsStore.KEY_SC_DRONE, 1.2f)
    }
    val loaded = UserSettingsStore(memory).load().soundscape
    assertThat(loaded.droneLevel).isEqualTo(1.2f)
    assertThat(loaded.texture).isEqualTo(SoundscapeSettings().texture)
  }

  private class InMemoryStore : KeyValueStore {
    private val values = mutableMapOf<String, Any>()

    override fun getInt(key: String, defaultValue: Int): Int = values[key] as? Int ?: defaultValue
    override fun getFloat(key: String, defaultValue: Float): Float = values[key] as? Float ?: defaultValue
    override fun getBoolean(key: String, defaultValue: Boolean): Boolean = values[key] as? Boolean ?: defaultValue
    override fun getString(key: String, defaultValue: String): String = values[key] as? String ?: defaultValue
    override fun putInt(key: String, value: Int) { values[key] = value }
    override fun putFloat(key: String, value: Float) { values[key] = value }
    override fun putBoolean(key: String, value: Boolean) { values[key] = value }
    override fun putString(key: String, value: String) { values[key] = value }
    override fun apply() = Unit
  }
}
