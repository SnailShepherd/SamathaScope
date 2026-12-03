package com.mordin.samathascope.practice

import com.mordin.samathascope.PracticeSceneKind
import com.mordin.samathascope.practice.kasina.KasinaScene
import com.mordin.samathascope.practice.tower.TowerScene
import com.mordin.samathascope.practice.fern.FernScene

/**
 * Keeps the Practice scenes alive across tab switches for the length of a session. A new session
 * (a new [generation]) starts every scene fresh. Main thread only, like the scenes themselves.
 */
internal class PracticeSceneCache {
  private var generation = Int.MIN_VALUE
  private val scenes = HashMap<PracticeSceneKind, PracticeScene>()
  private var resets = 0

  fun get(kind: PracticeSceneKind, generation: Int): PracticeScene {
    if (generation != this.generation) {
      scenes.clear()
      this.generation = generation
    }
    return scenes.getOrPut(kind) { createPracticeScene(kind, seed = generation.toLong() * 1_009L + resets) }
  }

  /** Starts [kind] afresh (a new tower, a new fern) without touching the session. */
  /** Starts [kind] afresh; returns the scene it replaced, so the reset can be undone. */
  fun reset(kind: PracticeSceneKind): PracticeScene? {
    resets++
    return scenes.remove(kind)
  }

  /**
   * Puts back a scene a [reset] removed, made for session [generation]; ignored once a newer session
   * has begun, so an old session's scene never replaces a fresh one.
   */
  fun restore(kind: PracticeSceneKind, scene: PracticeScene, generation: Int) {
    if (generation != this.generation) return
    scenes[kind] = scene
  }
}

internal fun createPracticeScene(kind: PracticeSceneKind, seed: Long): PracticeScene = when (kind) {
  PracticeSceneKind.GUIDE -> error("The guide is not a scene")
  PracticeSceneKind.KASINA -> KasinaScene()
  PracticeSceneKind.FERN -> FernScene(seed)
  PracticeSceneKind.TOWER -> TowerScene(seed)
}
