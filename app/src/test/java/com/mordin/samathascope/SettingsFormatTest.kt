package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SettingsFormatTest {

  @Test
  fun negativeLevels_useATrueMinus() {
    assertThat(signedNumber(-12)).isEqualTo("−12")
    assertThat(signedNumber(0)).isEqualTo("0")
    assertThat(signedNumber(6)).isEqualTo("6")
  }

  @Test
  fun fadeCurve_slider_runsEarlyToLate_whileTheStoredValueKeepsItsMeaning() {
    val range = SoundscapeSettings.CURVE_RANGE
    // The slider's left end is Early, which is the stored curve's top end, and back again.
    assertThat(mirrorCurve(range.start)).isWithin(1e-6f).of(range.endInclusive)
    assertThat(mirrorCurve(range.endInclusive)).isWithin(1e-6f).of(range.start)
    assertThat(mirrorCurve(mirrorCurve(2f))).isWithin(1e-6f).of(2f)
  }
}
