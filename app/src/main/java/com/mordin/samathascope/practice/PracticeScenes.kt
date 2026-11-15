package com.mordin.samathascope.practice

import com.mordin.samathascope.PracticeSceneKind
import com.mordin.samathascope.practice.kasina.KasinaScene
import com.mordin.samathascope.practice.tower.TowerScene
import com.mordin.samathascope.practice.tree.TreeScene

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
  PracticeSceneKind.GUIDE -> error("The guide is not a scene")
  PracticeSceneKind.KASINA -> KasinaScene()
  PracticeSceneKind.TREE -> TreeScene(seed)
  PracticeSceneKind.TOWER -> TowerScene(seed)
}
