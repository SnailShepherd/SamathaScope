package com.mordin.samathascope.practice.kasina

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The flame shader ([KASINA_SHADER]) mirrored line by line on the CPU, to render previews without a
 * phone. Runs only when RENDER_KASINA names an output folder. Keep it in step with the shader.
 */
class KasinaShaderPreview {

  private class U(
    val time: Float = 3.7f,
    val steadiness: Float = 0.8f,
    val brightness: Float = 0.7f,
    val desaturation: Float = 0f,
    val flame: Float = 1f,
    val smoke: Float = 0f,
    val cool: Float = 0f,
    val ember: Float = 0f,
    val swell: Float = 0f,
    val halo: Float = 0f,
    val wisp: Float = 0f,
    val wispAge: Float = 0f,
    val dark: Boolean = true,
  )

  private fun fract(x: Float) = x - floor(x)
  private fun hash(x: Float, y: Float): Float {
    val px = fract(x * 0.3183099f + 0.71f) * 17f
    val py = fract(y * 0.3183099f + 0.113f) * 17f
    return fract(px * py * (px + py))
  }
  private fun noise(x: Float, y: Float): Float {
    val ix = floor(x); val iy = floor(y)
    val fx = x - ix; val fy = y - iy
    val ux = fx * fx * (3 - 2 * fx); val uy = fy * fy * (3 - 2 * fy)
    val a = hash(ix, iy); val b = hash(ix + 1, iy); val c = hash(ix, iy + 1); val d = hash(ix + 1, iy + 1)
    return (a + (b - a) * ux) + ((c + (d - c) * ux) - (a + (b - a) * ux)) * uy
  }
  private fun fbm(x0: Float, y0: Float): Float {
    var v = 0f; var a = 0.5f; var x = x0; var y = y0
    repeat(4) { v += a * noise(x, y); x *= 2.03f; y *= 2.03f; a *= 0.5f }
    return v
  }
  private fun ss(e0: Float, e1: Float, x: Float): Float {
    val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
  }
  private fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
  private fun len(x: Float, y: Float) = sqrt(x * x + y * y)

  private fun shade(fx: Float, fy: Float, rw: Float, rh: Float, u: U): Int {
    val bg = if (u.dark) KasinaScene.DARK_BACKGROUND else KasinaScene.LIGHT_BACKGROUND
    val glare = if (u.dark) KasinaScene.DARK_GLARE else KasinaScene.LIGHT_GLARE
    val swayNoise = ShaderNoise.fbm(u.time * 0.55f, 4.7f)
    val s = min(rw, rh) * 2.4f
    val ux = (fx - rw * 0.5f) / s
    val uy = -(fy - rh * 0.66f) / s
    val flicker = mix(mix(0.24f, 0.025f, u.steadiness), 0.32f, u.smoke * 0.6f)
    val lit = ss(0f, 0.7f, u.flame)
    val grow = mix(0.15f, 1f, u.flame)
    val wide = mix(0.4f, 1f, u.flame)
    val height = (0.24f + 0.09f * u.brightness + 0.015f * u.swell) * grow * (1f - 0.3f * u.smoke)
    val rise = max(uy, 0f) / height
    var n = 0.5f
    if (uy > -0.3f * height && uy < (1f + flicker * 1.25f) * height) n = fbm(ux * 7f / wide, uy * 5f / grow - u.time * 2.4f)
    val sway = (swayNoise - 0.5f) * flicker * 2.2f * rise
    val px = ux + (sway + (n - 0.5f) * flicker * 1.4f * rise) * wide
    val y = uy / height
    val tip = 1f + (n - 0.5f) * flicker * 2.5f
    val halfWidth = 0.07f * wide * (1f - ss(0f, tip, y)) * ss(-0.3f, 0.05f, y) + 0.001f
    var body = 1f - ss(halfWidth * 0.35f, halfWidth, abs(px))
    body *= ss(-0.28f, 0f, y) * (1f - ss(tip * 0.8f, tip, y))
    body *= ss(0f, 0.12f, u.flame)
    val core = body.pow(3) * (1f - ss(0.1f, 0.65f, y))
    val low = 1f - ss(0.03f, 0.24f, y)
    val blue = (1f - ss(halfWidth * 0.55f, halfWidth * 1.05f, abs(px))) * ss(-0.22f, -0.02f, y) * low * lit
    val glow = exp(-len(ux, uy - height * 0.35f) * 7f) * (0.25f + 0.35f * u.brightness + 0.3f * u.swell) * lit

    val cx = (fx - rw * 0.5f) / max(rw, rh)
    val cy = (fy - rh * 0.5f) / max(rw, rh)
    val v = ss(0.1f, 0.75f, len(cx, cy) * 1.4f)
    var r = mix(bg[0], bg[3], v); var g = mix(bg[1], bg[4], v); var b = mix(bg[2], bg[5], v)
    val wall = exp(-len(ux * 0.85f, uy - height * 0.5f) * 2.4f)
    val wk = wall * (0.05f + 0.06f * u.brightness + 0.07f * u.swell) * (0.92f + 0.16f * swayNoise) * lit * glare
    r += mix(1f, 0.72f, u.cool) * wk; g += mix(0.70f, 0.76f, u.cool) * wk; b += mix(0.40f, 0.86f, u.cool) * wk
    if (u.halo > 0.001f) {
      val d = len(ux, uy - height * 0.45f)
      val disc = 1f - ss(0.09f, 0.2f, d)
      val rim = exp(-((d - 0.16f) / 0.022f).pow(2))
      val hk = (disc * 0.09f + rim * 0.05f) * u.halo * glare
      r += hk; g += 0.93f * hk; b += 0.80f * hk
    }
    val hw = 0.045f
    val across = (ux / hw).coerceIn(-1f, 1f)
    val candleTop = -0.022f - 0.007f * (1f - across * across)
    val inside = 1f - ss(hw - 0.003f, hw, abs(ux))
    val candle = inside * (1f - ss(candleTop - 0.002f, candleTop + 0.002f, uy)) * ss(-0.55f, -0.12f, uy)
    val girth = sqrt(max(0f, 1f - across * across))
    val waxMix = mix(0.12f, 0.35f, ss(0.2f, 0.5f, bg[0] * 0.299f + bg[1] * 0.587f + bg[2] * 0.114f))
    val wk2 = (0.5f + 0.5f * glow * (0.5f + 0.5f * girth)) * (0.75f + 0.25f * girth)
    val sub = exp((uy - candleTop) * 16f) * 0.18f * (lit + u.ember * 0.5f) * glare
    r = mix(r, mix(bg[0], 0.84f, waxMix) * wk2 + sub, candle); g = mix(g, mix(bg[1], 0.79f, waxMix) * wk2 + 0.55f * sub, candle); b = mix(b, mix(bg[2], 0.70f, waxMix) * wk2 + 0.25f * sub, candle)
    val lip = inside * (1f - ss(0f, 0.004f, abs(uy - candleTop))) * ss(0.4f, 1f, abs(across))
    val lk = lip * (0.06f + 0.35f * glow) * glare
    r += 0.84f * lk; g += 0.79f * lk; b += 0.70f * lk
    val wick = (1f - ss(0.003f, 0.006f, abs(ux))) * (if (uy >= candleTop) 1f else 0f) * (if (uy <= 0.005f) 1f else 0f)
    r = mix(r, 0.12f, wick * 0.85f); g = mix(g, 0.10f, wick * 0.85f); b = mix(b, 0.08f, wick * 0.85f)
    if (u.ember > 0.001f) {
      val e = len(ux, uy - 0.003f)
      val pulse = 0.82f + 0.18f * sin(u.time * 2.2f)
      val ek = (exp(-e * e / 0.000018f) * 0.95f + exp(-e * 28f) * 0.3f) * u.ember * pulse * glare
      r += ek; g += 0.32f * ek; b += 0.06f * ek
    }
    val bk = body * (0.7f + 0.3f * u.brightness + 0.2f * u.swell) * (1f - 0.55f * low) * glare
    r += mix(1f, 0.62f, u.cool) * bk; g += mix(0.42f, 0.68f, u.cool) * bk; b += mix(0.10f, 0.82f, u.cool) * bk
    val blk = blue * (1f - core) * 0.42f * glare
    r += 0.28f * blk; g += 0.45f * blk; b += blk
    val ck = core * (1f + 0.15f * u.swell) * glare
    r += mix(1f, 0.80f, u.cool) * ck; g += mix(0.88f, 0.86f, u.cool) * ck; b += mix(0.62f, 0.97f, u.cool) * ck
    val gk = glow * glare
    r += mix(1f, 0.66f, u.cool) * gk; g += mix(0.55f, 0.72f, u.cool) * gk; b += mix(0.20f, 0.86f, u.cool) * gk
    val reach = u.wispAge * 0.16f
    if (u.wisp > 0.001f && uy > 0f && uy < reach && abs(ux) < 0.02f + 0.12f * uy) {
      val curl = (fbm(uy * 4f - u.time * 0.5f, 2.1f) - 0.5f) * 0.16f * uy + 0.012f * sin(uy * 22f - u.wispAge * 2.5f) * min(uy * 6f, 1f)
      val width = 0.003f + 0.035f * uy
      val thread = 1f - ss(width * 0.3f, width, abs(ux - curl))
      val fade = (1f - ss(reach * 0.55f, reach, uy)) * (1f - ss(0.25f, 0.6f, uy))
      val m = thread * fade * u.wisp * 0.6f
      r = mix(r, 0.62f, m); g = mix(g, 0.63f, m); b = mix(b, 0.64f, m)
    }
    val gray = r * 0.299f + g * 0.587f + b * 0.114f
    val k = mix(1f, 0.6f, u.desaturation)
    r = mix(r, gray, u.desaturation * 0.8f) * k; g = mix(g, gray, u.desaturation * 0.8f) * k; b = mix(b, gray, u.desaturation * 0.8f) * k
    fun c(x: Float) = (x.coerceIn(0f, 1f) * 255f).toInt()
    return (c(r) shl 16) or (c(g) shl 8) or c(b)
  }

  @Test
  fun renderFlamePreviews() {
    val outDir = System.getenv("RENDER_KASINA")
    assumeTrue(outDir != null)
    val dir = File(outDir!!).apply { mkdirs() }
    val w = 500
    val h = 820
    val frames = listOf(
      "0_unlit_light" to U(flame = 0f, dark = false),
      "1_calibrating_ember" to U(flame = 0f, ember = 0.8f),
      "2_catching" to U(flame = 0.35f, ember = 0.3f),
      "3_calm" to U(),
      "4_restless" to U(steadiness = 0.15f, brightness = 0.45f),
      "4b_lost_small_cool" to U(steadiness = 0.55f, brightness = 0.25f, cool = 1f),
      "5_return_swell" to U(swell = 1f),
      "6_deep_calm_halo" to U(steadiness = 0.95f, brightness = 0.85f, halo = 1f),
      "7_snuffed_1s" to U(flame = 0f, ember = 0.4f, wisp = 1f, wispAge = 1.2f),
      "8_snuffed_3s" to U(flame = 0f, ember = 0f, wisp = 0.9f, wispAge = 3f),
      "9_calm_light" to U(dark = false),
    )
    val strip = BufferedImage(w * frames.size, h, BufferedImage.TYPE_INT_RGB)
    for ((k, frame) in frames.withIndex()) {
      for (py in 0 until h) for (px in 0 until w) strip.setRGB(k * w + px, py, shade(px + 0.5f, py + 0.5f, w.toFloat(), h.toFloat(), frame.second))
    }
    ImageIO.write(strip, "png", File(dir, "flame_strip.png"))

    // Lighting, frame by frame as the scene would show it: calibration ending at 60 s.
    val candle = CandleState()
    val dt = 1f / 30f
    val input = com.mordin.samathascope.practice.NeuroInput.IDLE
    var t = 0f
    val shots = listOf(41.9f, 42.1f, 42.25f, 42.5f, 42.8f, 43.3f, 44f, 46f, 50f, 56f, 61f)
    val lighting = BufferedImage(w / 2 * shots.size, h / 2, BufferedImage.TYPE_INT_RGB)
    var shot = 0
    while (shot < shots.size) {
      candle.calibration = (kotlin.math.floor(t) / 60f).coerceAtMost(1f)
      candle.burn(dt, input, 0.55f, 0f, 0f)
      t += dt
      if (t >= shots[shot]) {
        val u = U(time = t, flame = candle.flame, ember = candle.ember, steadiness = 0.55f * (1f - KasinaScene.UNSETTLED_FLICKER * candle.unsettled), brightness = 0.35f)
        for (py in 0 until h / 2) for (px in 0 until w / 2) lighting.setRGB(shot * w / 2 + px, py, shade(px * 2 + 0.5f, py * 2 + 0.5f, w.toFloat(), h.toFloat(), u))
        println("t=$t flame=${candle.flame} ember=${candle.ember} unsettled=${candle.unsettled}")
        shot++
      }
    }
    ImageIO.write(lighting, "png", File(dir, "flame_lighting.png"))
  }
}
