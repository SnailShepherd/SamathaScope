package com.mordin.samathascope.practice.fern

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class FlowerMemoryTest {

  @Test
  fun isKnown_tellsAPresentedBranchFromOneStillWaiting() {
    val memory = FlowerMemory()
    memory.beginFrame()
    assertThat(memory.isKnown(5L)).isFalse()
    memory.flowerAge(id = 5L, lottery = 0.3, chance = 0.5)
    assertThat(memory.isKnown(5L)).isTrue()
    assertThat(memory.isKnown(6L)).isFalse()
    // Known stays known (the quiet heart only defers the first presentation).
    memory.beginFrame()
    assertThat(memory.isKnown(5L)).isTrue()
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

  @Test
  fun ageOf_givesTheFramesSinceFirstSeen_orOldEnoughWhenUnremembered() {
    val memory = FlowerMemory()
    memory.beginFrame()
    memory.flowerAge(id = 5L, lottery = 0.5, chance = 0.0, trait = 0.5f)
    repeat(3) { memory.beginFrame() }
    assertThat(memory.ageOf(5L, oldEnough = 100)).isEqualTo(3)
    // A branch the memory has never seen counts as fully grown, not newborn.
    assertThat(memory.ageOf(9L, oldEnough = 100)).isEqualTo(100)
  }
}
