package com.mordin.samathascope.practice.kasina

import android.graphics.RuntimeShader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.PracticeScene
import com.mordin.samathascope.practice.SignalQuality
import com.mordin.samathascope.practice.sinkingGrey
import kotlin.math.exp

/**
 * What the flame shader is told. All values 0..1.
 * - [steadiness]: how still the flame burns; the flicker amplitude falls as it rises.
 * - [brightness]: flame height and glow; rises with the value and its trend.
 * - [desaturation]: sinking greys and dims the flame.
 */
internal data class KasinaParams(
  val steadiness: Float,
  val brightness: Float,
  val desaturation: Float,
) {
  companion object {
    /**
     * A calm, modest flame for when there is no usable signal (no session, calibrating, lost). At
     * LOST the scene also tints it cool (see [KasinaScene.cool]), so "no signal" reads as its own
     * state, apart from both the held flame and the grey of sinking.
     */
    val RESTING = KasinaParams(steadiness = 0.55f, brightness = 0.25f, desaturation = 0f)

    fun from(input: NeuroInput): KasinaParams {
      if (input.quality == SignalQuality.LOST) return RESTING
      return KasinaParams(
        steadiness = input.value.coerceIn(0f, 1f),
        brightness = (0.45f + 0.35f * input.value + 0.25f * input.trend).coerceIn(0.2f, 1f),
        desaturation = sinkingGrey(input.sinking),
      )
    }
  }
}

/**
 * Kasina: a single candle flame at a fixed point, the classic visual object of samatha practice.
 * The eyes rest on one spot, which keeps blinks and eye movements (artefacts) low, so nothing here
 * ever moves the flame. A calm, settled signal makes the flame burn still and bright; restlessness
 * makes it flicker. Its life around that ([CandleState]): an ember on the wick while the baseline is
 * calibrated, catching into flame as it completes; a swell of light at each return; a still halo in
 * sustained calm; and at the end it is snuffed, a thin curl of smoke rising from the wick.
 */
internal class KasinaScene : PracticeScene {
  override val maxFps: Int get() = 30
  override val mistColor: Color get() = Color(0xFF39414A)
  // Contamination shows as smoke from a guttering flame, not as a grey veil that would look like
  // sinking greying the flame.
  override val usesMist: Boolean get() = false
  override val animating: Boolean get() = candle.snuffing

  private val shader = RuntimeShader(KASINA_SHADER)
  private val candle = CandleState()
  private var time = 0f
  private var steadiness = KasinaParams.RESTING.steadiness
  private var brightness = KasinaParams.RESTING.brightness
  private var desaturation = KasinaParams.RESTING.desaturation
  /** 0..1: smoke and guttering while the signal is held (contaminated). */
  private var smoke = 0f
  /** 0..1: the cool blue tint of a lost signal, so "no signal" reads as its own state. */
  private var cool = 0f
  private var wasActive = false
  private var background = DARK_BACKGROUND
  private var glare = DARK_GLARE

  override fun applyTheme(dark: Boolean) {
    background = if (dark) DARK_BACKGROUND else LIGHT_BACKGROUND
    glare = if (dark) DARK_GLARE else LIGHT_GLARE
  }

  override fun onCalibration(progress: Float) {
    candle.calibration = progress.coerceIn(0f, 1f)
  }

  override fun onShown(active: Boolean) {
    // The session ended while the flame was off screen: it went out then, so show it unlit, not snuffed now.
    if (wasActive && !active) {
      candle.extinguish()
      wasActive = false
    }
  }

  override fun step(dt: Float, input: NeuroInput) {
    // Wrapped so the shader's noise inputs stay small; the jump every hour is lost in the flicker.
    time = (time + dt) % TIME_WRAP_SEC
    if (candle.snuffing) {
      candle.settle(dt)
      return
    }
    val smokeTarget = if (input.quality == SignalQuality.HELD) 1f else 0f
    smoke += (smokeTarget - smoke) * (1f - exp(-dt / SMOKE_EASE_SEC))
    val coolTarget = if (input.quality == SignalQuality.LOST) 1f else 0f
    cool += (coolTarget - cool) * (1f - exp(-dt / COOL_EASE_SEC))
    val target = KasinaParams.from(input)
    val k = 1f - exp(-dt / PARAM_EASE_SEC)
    steadiness += (target.steadiness - steadiness) * k
    brightness += (target.brightness - brightness) * k
    desaturation += (target.desaturation - desaturation) * k
    candle.burn(dt, input, steadiness, smoke, desaturation)
  }

  override fun DrawScope.draw(alpha: Float, input: NeuroInput, active: Boolean) {
    // The session has just ended: snuff the flame (the host keeps animating while it settles).
    if (wasActive && !active) candle.snuff()
    wasActive = active
    val shown = active || candle.snuffing
    shader.setFloatUniform("flame", if (shown) candle.flame else 0f)
    shader.setFloatUniform("ember", if (shown) candle.ember else 0f)
    shader.setFloatUniform("swell", if (active) candle.swell else 0f)
    shader.setFloatUniform("halo", if (shown) candle.halo else 0f)
    shader.setFloatUniform("wisp", if (shown) candle.wisp else 0f)
    shader.setFloatUniform("wispAge", candle.wispAge)
    shader.setFloatUniform("smoke", if (active) smoke else 0f)
    shader.setFloatUniform("cool", if (shown) cool else 0f)
    shader.setFloatUniform("resolution", size.width, size.height)
    shader.setFloatUniform("time", time)
    // A flame that has just caught flickers more, whatever the signal says.
    shader.setFloatUniform("steadiness", steadiness * (1f - UNSETTLED_FLICKER * candle.unsettled))
    shader.setFloatUniform("brightness", brightness)
    shader.setFloatUniform("desaturation", desaturation)
    shader.setFloatUniform("background", background[0], background[1], background[2])
    shader.setFloatUniform("backgroundEdge", background[3], background[4], background[5])
    shader.setFloatUniform("swayNoise", ShaderNoise.fbm(time * 0.55f, 4.7f))
    shader.setFloatUniform("glare", glare)
    drawRect(brush = ShaderBrush(shader))
  }

  internal companion object {
    const val PARAM_EASE_SEC = 1.5f
    const val TIME_WRAP_SEC = 3_600f
    const val SMOKE_EASE_SEC = 1.2f
    /** How quickly a lost signal's cool tint gathers and clears. */
    const val COOL_EASE_SEC = 2.5f
    /** How much of the steadiness a just-caught flame loses: it flickers more until it settles. */
    const val UNSETTLED_FLICKER = 0.6f
    /** Centre then edge colour, RGB 0..1. Deep teal in the dark theme, muted teal in the light. */
    // The dark theme's teal is lifted a little and the flame softened, for less contrast on long sits.
    val DARK_BACKGROUND = floatArrayOf(0.12f, 0.27f, 0.285f, 0.065f, 0.165f, 0.18f)
    const val DARK_GLARE = 0.68f
    /** Up close on a pale wall the flame clips to white at full strength; a little less keeps its colour. */
    const val LIGHT_GLARE = 0.82f
    val LIGHT_BACKGROUND = floatArrayOf(0.40f, 0.56f, 0.55f, 0.31f, 0.46f, 0.45f)
  }
}

/**
 * AGSL candle flame: a teardrop body shaped by fractal noise that rises through it, a faint blue
 * zone at its base, a white-hot core, a soft glow and warm light on the wall behind, and a quiet wax
 * candle below. Around it: an ember on the wick, a return's swell of light, deep calm's still halo,
 * smoke while the signal is disturbed and a curl of smoke after snuffing. Every uniform is used, so
 * setting one never fails. [KasinaShaderPreview] in the tests mirrors it line by line.
 */
internal const val KASINA_SHADER = """
uniform float2 resolution;
uniform float time;
uniform float steadiness;
uniform float brightness;
uniform float desaturation;
uniform float flame;
uniform float smoke;
uniform float cool;
uniform float ember;
uniform float swell;
uniform float halo;
uniform float wisp;
uniform float wispAge;
uniform float3 background;
uniform float3 backgroundEdge;
// fbm(time * 0.55, 4.7), the same for every pixel, so computed once per frame on the CPU.
uniform float swayNoise;
// How strongly the flame's light is added: lower in the dark theme, where a full-strength flame on a
// deep background is a glare the eyes tire of.
uniform float glare;

const float ZOOM = 2.4;

float hash(float2 p) {
  p = fract(p * 0.3183099 + float2(0.71, 0.113));
  p *= 17.0;
  return fract(p.x * p.y * (p.x + p.y));
}

float noise(float2 p) {
  float2 i = floor(p);
  float2 f = fract(p);
  float2 u = f * f * (3.0 - 2.0 * f);
  float a = hash(i);
  float b = hash(i + float2(1.0, 0.0));
  float c = hash(i + float2(0.0, 1.0));
  float d = hash(i + float2(1.0, 1.0));
  return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(float2 p) {
  float v = 0.0;
  float a = 0.5;
  for (int i = 0; i < 4; i++) {
    v += a * noise(p);
    p *= 2.03;
    a *= 0.5;
  }
  return v;
}

half4 main(float2 fragCoord) {
  // Zoomed in so the flame and its light fill the middle of the screen; the candle's top shows below.
  float s = min(resolution.x, resolution.y) * ZOOM;
  // Origin at the flame base, a little below the centre; y grows upwards.
  float2 uv = (fragCoord - float2(resolution.x * 0.5, resolution.y * 0.66)) / s;
  uv.y = -uv.y;

  // Contamination makes the flame gutter: lower and more agitated.
  float flicker = mix(mix(0.24, 0.025, steadiness), 0.32, smoke * 0.6);
  // Igniting: the flame grows from the wick as a whole, a small round bead first, taller as it
  // grows; an unlit candle (flame = 0) shows no fire at all. Its light comes up with it.
  float lit = smoothstep(0.0, 0.7, flame);
  float grow = mix(0.15, 1.0, flame);
  float wide = mix(0.4, 1.0, flame);
  float height = (0.24 + 0.09 * brightness + 0.015 * swell) * grow * (1.0 - 0.3 * smoke);
  float rise = max(uv.y, 0.0) / height;

  // Noise rising through the flame bends it; the whole flame sways slowly. The noise is laid out in
  // the flame's own proportions, so a growing flame keeps its shape. It only matters in the band the
  // flame can reach (below it the body is cut off, above it the tip), so it isn't evaluated
  // elsewhere: most of the screen skips it, which roughly quarters the GPU work.
  float n = 0.5;
  if (uv.y > -0.3 * height && uv.y < (1.0 + flicker * 1.25) * height) {
    n = fbm(float2(uv.x * 7.0 / wide, uv.y * 5.0 / grow - time * 2.4));
  }
  float sway = (swayNoise - 0.5) * flicker * 2.2 * rise;
  float2 p = uv;
  p.x += (sway + (n - 0.5) * flicker * 1.4 * rise) * wide;

  float y = p.y / height;
  float tip = 1.0 + (n - 0.5) * flicker * 2.5;
  float halfWidth = 0.07 * wide * (1.0 - smoothstep(0.0, tip, y)) * smoothstep(-0.3, 0.05, y) + 0.001;
  float body = (1.0 - smoothstep(halfWidth * 0.35, halfWidth, abs(p.x)));
  body *= smoothstep(-0.28, 0.0, y) * (1.0 - smoothstep(tip * 0.8, tip, y));
  // A catching flame is small but already bright.
  body *= smoothstep(0.0, 0.12, flame);
  float core = pow(body, 3.0) * (1.0 - smoothstep(0.1, 0.65, y));
  // The blue zone at the flame's base, where it burns cleanest, under the bright body.
  float low = 1.0 - smoothstep(0.03, 0.24, y);
  float blue = (1.0 - smoothstep(halfWidth * 0.55, halfWidth * 1.05, abs(p.x))) * smoothstep(-0.22, -0.02, y) * low * lit;
  float glowDist = length(float2(uv.x, uv.y - height * 0.35));
  float glow = exp(-glowDist * 7.0) * (0.25 + 0.35 * brightness + 0.3 * swell) * lit;

  // Teal backdrop with a soft vignette, so the screen neither glares nor reads as a black hole.
  float2 centred = (fragCoord - resolution * 0.5) / max(resolution.x, resolution.y);
  float3 col = mix(background, backgroundEdge, smoothstep(0.1, 0.75, length(centred) * 1.4));
  // Warm light falling on the wall behind, breathing a little with the flame; cool when the signal
  // is lost, so the room itself goes quiet with the flame.
  float wall = exp(-length(float2(uv.x * 0.85, uv.y - height * 0.5)) * 2.4);
  col += mix(float3(1.0, 0.70, 0.40), float3(0.72, 0.76, 0.86), cool) * wall * (0.05 + 0.06 * brightness + 0.07 * swell) * (0.92 + 0.16 * swayNoise) * lit * glare;

  // Deep calm's halo: a perfectly still disc of pale light around the flame, with a soft rim.
  if (halo > 0.001) {
    float d = length(float2(uv.x, uv.y - height * 0.45));
    float disc = 1.0 - smoothstep(0.09, 0.2, d);
    float rim = exp(-pow((d - 0.16) / 0.022, 2.0));
    col += float3(1.0, 0.93, 0.80) * (disc * 0.09 + rim * 0.05) * halo * glare;
  }

  // The candle: a quiet wax column, rounded by shading, its top dished where the wax melts, glowing
  // a little through the wax near the flame, and fading into the dark below.
  float hw = 0.045;
  float across = clamp(uv.x / hw, -1.0, 1.0);
  float candleTop = -0.022 - 0.007 * (1.0 - across * across);
  float inside = 1.0 - smoothstep(hw - 0.003, hw, abs(uv.x));
  float candle = inside * (1.0 - smoothstep(candleTop - 0.002, candleTop + 0.002, uv.y)) * smoothstep(-0.55, -0.12, uv.y);
  float girth = sqrt(max(0.0, 1.0 - across * across));
  float3 wax = float3(0.84, 0.79, 0.70);
  // Pale wax tinted by the room, close to the wall in tone so the candle never draws the eye.
  // Less of the wax's own colour on a dark wall, so the candle stays as quiet there as on a light one.
  float waxMix = mix(0.12, 0.35, smoothstep(0.2, 0.5, dot(background, float3(0.299, 0.587, 0.114))));
  float3 waxLit = mix(background, wax, waxMix) * (0.5 + 0.5 * glow * (0.5 + 0.5 * girth)) * (0.75 + 0.25 * girth);
  waxLit += float3(1.0, 0.55, 0.25) * exp((uv.y - candleTop) * 16.0) * 0.18 * (lit + ember * 0.5) * glare;
  col = mix(col, waxLit, candle);
  // The lip of the dished top catches the light.
  float lip = inside * (1.0 - smoothstep(0.0, 0.004, abs(uv.y - candleTop))) * smoothstep(0.4, 1.0, abs(across));
  col += wax * lip * (0.06 + 0.35 * glow) * glare;
  float wick = (1.0 - smoothstep(0.003, 0.006, abs(uv.x))) * step(candleTop, uv.y) * step(uv.y, 0.005);
  col = mix(col, float3(0.12, 0.10, 0.08), wick * 0.85);
  // The ember on the wick's tip, breathing slowly.
  if (ember > 0.001) {
    float e = length(uv - float2(0.0, 0.003));
    float pulse = 0.82 + 0.18 * sin(time * 2.2);
    col += float3(1.0, 0.32, 0.06) * (exp(-e * e / 0.000018) * 0.95 + exp(-e * 28.0) * 0.3) * ember * pulse * glare;
  }

  // A lost signal tints the whole flame cool, so it reads as "no signal", not as poor practice.
  float3 bodyCol = mix(float3(1.0, 0.42, 0.10), float3(0.62, 0.68, 0.82), cool);
  float3 coreCol = mix(float3(1.0, 0.88, 0.62), float3(0.80, 0.86, 0.97), cool);
  float3 glowCol = mix(float3(1.0, 0.55, 0.20), float3(0.66, 0.72, 0.86), cool);
  col += bodyCol * body * (0.7 + 0.3 * brightness + 0.2 * swell) * (1.0 - 0.55 * low) * glare;
  col += float3(0.28, 0.45, 1.0) * blue * (1.0 - core) * 0.42 * glare;
  col += coreCol * core * (1.0 + 0.15 * swell) * glare;
  col += glowCol * glow * glare;

  // Smoke: a soft grey plume rising and drifting above the flame tip. Only evaluated while there
  // is smoke, inside the plume's reach (its drift is at most 0.06 * uv.y sideways).
  if (smoke * lit > 0.001 && uv.y > height * 0.8 && uv.y < 0.95 &&
      abs(uv.x) < 0.03 + 0.10 * max(uv.y - height, 0.0) + 0.06 * uv.y) {
    float2 sp = float2(uv.x - (fbm(float2(uv.y * 3.0 - time * 0.6, 1.3)) - 0.5) * 0.12 * uv.y, uv.y);
    float plume = smoothstep(height * 0.8, height * 1.3, sp.y) * (1.0 - smoothstep(0.55, 0.95, sp.y));
    float width = 0.03 + 0.10 * max(sp.y - height, 0.0);
    float wisps = fbm(float2(sp.x * 9.0, sp.y * 6.0 - time * 1.1));
    float smokeMask = smoke * lit * plume * (1.0 - smoothstep(width * 0.4, width, abs(sp.x))) * smoothstep(0.35, 0.75, wisps);
    col = mix(col, float3(0.36, 0.37, 0.39), smokeMask * 0.75);
  }

  // After snuffing: a thin curl of smoke rising from the wick, widening and thinning as it goes.
  float reach = wispAge * 0.16;
  if (wisp > 0.001 && uv.y > 0.0 && uv.y < reach && abs(uv.x) < 0.02 + 0.12 * uv.y) {
    float curl = (fbm(float2(uv.y * 4.0 - time * 0.5, 2.1)) - 0.5) * 0.16 * uv.y + 0.012 * sin(uv.y * 22.0 - wispAge * 2.5) * min(uv.y * 6.0, 1.0);
    float width = 0.003 + 0.035 * uv.y;
    float thread = 1.0 - smoothstep(width * 0.3, width, abs(uv.x - curl));
    float fade = (1.0 - smoothstep(reach * 0.55, reach, uv.y)) * (1.0 - smoothstep(0.25, 0.6, uv.y));
    col = mix(col, float3(0.62, 0.63, 0.64), thread * fade * wisp * 0.6);
  }

  float gray = dot(col, float3(0.299, 0.587, 0.114));
  col = mix(col, float3(gray), desaturation * 0.8) * mix(1.0, 0.6, desaturation);
  return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""

/** The shader's value noise, on the CPU, for values that are the same for every pixel. */
internal object ShaderNoise {
  private fun fract(x: Float) = x - kotlin.math.floor(x)

  private fun hash(x: Float, y: Float): Float {
    val px = fract(x * 0.3183099f + 0.71f) * 17f
    val py = fract(y * 0.3183099f + 0.113f) * 17f
    return fract(px * py * (px + py))
  }

  private fun noise(x: Float, y: Float): Float {
    val ix = kotlin.math.floor(x)
    val iy = kotlin.math.floor(y)
    val fx = x - ix
    val fy = y - iy
    val ux = fx * fx * (3f - 2f * fx)
    val uy = fy * fy * (3f - 2f * fy)
    val a = hash(ix, iy)
    val b = hash(ix + 1f, iy)
    val c = hash(ix, iy + 1f)
    val d = hash(ix + 1f, iy + 1f)
    val top = a + (b - a) * ux
    val bottom = c + (d - c) * ux
    return top + (bottom - top) * uy
  }

  fun fbm(x: Float, y: Float): Float {
    var v = 0f
    var a = 0.5f
    var px = x
    var py = y
    repeat(4) {
      v += a * noise(px, py)
      px *= 2.03f
      py *= 2.03f
      a *= 0.5f
    }
    return v
  }
}
