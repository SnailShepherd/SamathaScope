package com.mordin.samathascope.practice

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.mordin.samathascope.PracticeSceneKind
import com.mordin.samathascope.practice.kasina.KasinaScene
import com.mordin.samathascope.practice.tree.TreeScene
import kotlin.math.min
import kotlin.math.sin

/**
 * Keeps the Practice scenes alive across tab switches for the length of a session. A new session
 * (a new [generation]) starts every scene fresh. Main thread only, like the scenes themselves.
 */
internal class PracticeSceneCache {
  private var generation = Int.MIN_VALUE
  private val scenes = HashMap<PracticeSceneKind, PracticeScene>()

  fun get(kind: PracticeSceneKind, generation: Int): PracticeScene {
    if (generation != this.generation) {
      scenes.clear()
      this.generation = generation
    }
    return scenes.getOrPut(kind) { createPracticeScene(kind, seed = generation.toLong()) }
  }
}

internal fun createPracticeScene(kind: PracticeSceneKind, seed: Long): PracticeScene = when (kind) {
  PracticeSceneKind.KASINA -> KasinaScene()
  PracticeSceneKind.TREE -> TreeScene(seed)
  PracticeSceneKind.TOWER -> PlaceholderScene()
}

/** A slowly breathing disc, shown until a scene's real implementation exists. */
private class PlaceholderScene : PracticeScene {
  private var time = 0f
  override val maxFps: Int get() = 30

  override fun step(dt: Float, input: NeuroInput) {
    time += dt
  }

  override fun DrawScope.draw(alpha: Float, input: NeuroInput) {
    drawRect(Color(0xFF0B1A1A))
    val radius = min(size.width, size.height) * (0.18f + 0.02f * sin(time * 0.8f))
    drawCircle(Color(0xFF7FD3C8).copy(alpha = 0.4f + 0.5f * input.value), radius, Offset(size.width / 2, size.height / 2))
  }
}
