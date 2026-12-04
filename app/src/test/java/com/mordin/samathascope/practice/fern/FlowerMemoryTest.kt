package com.mordin.samathascope.practice.fern

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FlowerMemoryTest {

  @Test
  fun markGold_bloomsABranchAlreadyOnScreen_forGood() {
    val memory = FlowerMemory()
    memory.beginFrame()
    // Two bare branches, one of which a return will gild mid-screen.
    memory.flowerAge(id = 5L, lottery = 0.3, chance = 0.0)
    memory.flowerAge(id = 6L, lottery = 0.3, chance = 0.0)
    memory.markGold(5L)
    assertThat(memory.flowerAge(id = 5L, lottery = 0.3, chance = 0.0)).isEqualTo(0)
    assertThat(memory.lastMarked).isTrue()
    repeat(10) { memory.beginFrame() }
    // However long it stays, the gold is kept, whatever the level later.
    assertThat(memory.flowerAge(id = 5L, lottery = 0.3, chance = 0.0)).isEqualTo(10)
    assertThat(memory.lastMarked).isTrue()
    // A branch never presented is left alone.
    memory.markGold(9L)
    assertThat(memory.flowerAge(id = 9L, lottery = 0.3, chance = 0.0)).isEqualTo(-1)
    // The other branch stays bare.
    assertThat(memory.flowerAge(id = 6L, lottery = 0.3, chance = 0.0)).isEqualTo(-1)
  }

  @Test
  fun aBranchKeepsItsFlower_whateverTheLevelLater() {
    val memory = FlowerMemory()
    memory.beginFrame()
    assertThat(memory.flowerAge(id = 1L, lottery = 0.3, chance = 0.5)).isEqualTo(0) // Born in bloom.
    assertThat(memory.flowerAge(id = 2L, lottery = 0.3, chance = 0.1)).isEqualTo(-1) // Born bare.
    repeat(10) { memory.beginFrame() }
    // The level has since dropped (or risen); decisions made at birth stand.
    assertThat(memory.flowerAge(id = 1L, lottery = 0.3, chance = 0.0)).isEqualTo(10)
    assertThat(memory.flowerAge(id = 2L, lottery = 0.3, chance = 1.0)).isEqualTo(-1)
  }

  @Test
  fun forgetsBranchesNoLongerSeen_andGrowsWhenFull() {
    val memory = FlowerMemory(initialCapacity = 64, forgetAfterFrames = 20)
    memory.beginFrame()
    for (id in 0L until 1_000L) memory.flowerAge(id, 0.5, 1.0)
    assertThat(memory.remembered).isEqualTo(1_000)
    for (id in 0L until 1_000L) assertThat(memory.flowerAge(id, 0.5, 0.0)).isEqualTo(0)
    repeat(400) {
      memory.beginFrame()
      memory.flowerAge(7L, 0.5, 0.0) // Only branch 7 stays on screen.
    }
    assertThat(memory.remembered).isEqualTo(1)
    assertThat(memory.flowerAge(7L, 0.5, 0.0)).isEqualTo(400)
  }

  @Test
  fun lastAge_countsFramesSinceFirstSeen_forFloweredAndBareBranches() {
    val memory = FlowerMemory()
    memory.beginFrame()
    memory.flowerAge(id = 1L, lottery = 0.3, chance = 0.5, trait = 0.7f) // Flowers.
    memory.flowerAge(id = 2L, lottery = 0.3, chance = 0.0, trait = 0.4f) // Bare.
    assertThat(memory.lastAge).isEqualTo(0)
    assertThat(memory.lastWasNew).isTrue()
    repeat(7) { memory.beginFrame() }
    memory.flowerAge(id = 1L, lottery = 0.3, chance = 0.5, trait = 0.7f)
    assertThat(memory.lastAge).isEqualTo(7)
    assertThat(memory.lastWasNew).isFalse()
    memory.flowerAge(id = 2L, lottery = 0.3, chance = 0.0, trait = 0.4f)
    assertThat(memory.lastAge).isEqualTo(7)
  }

}
