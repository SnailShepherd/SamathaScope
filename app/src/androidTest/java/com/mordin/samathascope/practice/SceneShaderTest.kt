package com.mordin.samathascope.practice

import android.graphics.RuntimeShader
import com.mordin.samathascope.practice.kasina.KASINA_SHADER
import org.junit.Test

/** AGSL only compiles on the device, so a shader syntax error is caught here rather than at runtime. */
class SceneShaderTest {

  @Test
  fun kasinaShader_compilesAndAcceptsEveryUniform() {
    RuntimeShader(KASINA_SHADER).apply {
      setFloatUniform("resolution", 1080f, 1920f)
      setFloatUniform("time", 12.5f)
      setFloatUniform("steadiness", 0.5f)
      setFloatUniform("brightness", 0.5f)
      setFloatUniform("desaturation", 0.2f)
      setFloatUniform("flame", 1f)
      setFloatUniform("smoke", 0.5f)
      setFloatUniform("background", 0.05f, 0.15f, 0.16f)
      setFloatUniform("backgroundEdge", 0.02f, 0.06f, 0.07f)
    }
  }
}
