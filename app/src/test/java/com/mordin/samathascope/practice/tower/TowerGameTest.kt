package com.mordin.samathascope.practice.tower

import com.google.common.truth.Truth.assertThat
import com.mordin.samathascope.StateLabel
import com.mordin.samathascope.practice.NeuroInput
import com.mordin.samathascope.practice.SignalQuality
import org.junit.Test

class TowerGameTest {

  private val dt = Dyn4jStackPhysics.STEP_SEC

  private fun signal(value: Double, quality: SignalQuality = SignalQuality.CLEAN) =
    NeuroInput(value.toFloat(), 0f, quality, StateLabel.SETTLED, 0f, 0L)

  private fun TowerGame.run(seconds: Double, input: NeuroInput) = repeat((seconds / dt).toInt()) { step(dt, input) }

  @Test
  fun calm_swingsTheHangingStoneLess() {
    fun swingRange(value: Double): Double {
      val game = TowerGame(seed = 1L)
      game.run(15.0, signal(value)) // Let the calm estimate settle.
      var min = Double.MAX_VALUE
      var max = -Double.MAX_VALUE
      repeat((30.0 / dt).toInt()) {
        game.step(dt, signal(value))
        game.held?.let {
          min = minOf(min, it.current.x)
          max = maxOf(max, it.current.x)
        }
      }
      return max - min
    }
    assertThat(swingRange(1.0)).isLessThan(swingRange(0.0) / 4)
  }

  @Test
  fun theRopesTopEnd_staysPut_overThePlinthCentre() {
    val game = TowerGame(seed = 8L)
    repeat((20.0 / dt).toInt()) {
      game.step(dt, signal(0.0))
      assertThat(game.pivot.x).isEqualTo(TowerGame.PIVOT_X)
    }
  }

  @Test
  fun dropsOnItsCadence_andNotWithoutSignal() {
    val game = TowerGame(seed = 2L, dropIntervalSec = 10.0)
    game.run(62.0, signal(0.8))
    // First drop at 3 s, then every 10 s: 3, 13, ..., 53 → 6.
    assertThat(game.droppedCount).isEqualTo(6)

    val idle = TowerGame(seed = 2L, dropIntervalSec = 10.0)
    idle.run(60.0, signal(0.8, SignalQuality.LOST))
    assertThat(idle.droppedCount).isEqualTo(0)
  }

  @Test
  fun heldSignal_keepsBuilding() {
    val game = TowerGame(seed = 3L, dropIntervalSec = 5.0)
    game.run(30.0, signal(0.7, SignalQuality.HELD))
    assertThat(game.droppedCount).isGreaterThan(3)
  }

  @Test
  fun calmPlay_buildsATallerTowerThanRestlessPlay() {
    // Real physics varies a lot between stone sequences, so compare over several of them.
    fun play(value: Double): List<TowerGame> = (1L..6L).map { seed ->
      TowerGame(seed = seed, dropIntervalSec = 6.0).also { it.run(30 * 6.0, signal(value)) }
    }
    val calm = play(1.0)
    val restless = play(0.0)
    val calmHeight = calm.map { it.bestHeight }.average()
    val restlessHeight = restless.map { it.bestHeight }.average()
    assertThat(calmHeight).isGreaterThan(restlessHeight * 1.8)
    assertThat(calmHeight).isGreaterThan(1.5)
    assertThat(calm.sumOf { it.lostCount }).isLessThan(restless.sumOf { it.lostCount })
  }

  @Test
  fun twoHundredDrops_keepTheSimulationBounded() {
    val game = TowerGame(seed = 5L, dropIntervalSec = 3.0)
    var maxDynamic = 0
    var maxBodies = 0
    repeat(200) {
      game.run(3.0, signal(0.9))
      maxDynamic = maxOf(maxDynamic, game.dynamicBodyCount())
      maxBodies = maxOf(maxBodies, game.bodyCount())
    }
    // A stone hooked after a slow settle hangs a moment longer before release, so a few drops slip.
    assertThat(game.droppedCount).isAtLeast(170)
    // The live top, the hanging and the falling stone, and a few lost ones fading out.
    assertThat(maxDynamic).isAtMost(TowerGame.LIVE_STONES + 6)
    // Ground, plinth, the stones in and just below view; far-below frozen stones are pruned.
    assertThat(maxBodies).isLessThan(90)
    assertThat(game.height.isFinite()).isTrue()
  }

  @Test
  fun allButTheTopFourLandedStones_freeze_andNeverThaw() {
    val game = TowerGame(seed = 3L, dropIntervalSec = 4.0)
    val everFrozen = HashSet<Int>()
    repeat(60) {
      game.run(4.0, signal(0.7)) // Unsteady enough that the top sometimes collapses.
      val stones = game.stones()
      // Once frozen, always frozen (until pruned far below the view).
      for (s in stones) if (s.id in everFrozen) assertThat(s.frozen).isTrue()
      stones.filter { it.frozen }.forEach { everFrozen += it.id }
      val liveLanded = stones.count { !it.lost && !it.frozen && it.settled }
      assertThat(liveLanded).isAtMost(TowerGame.LIVE_STONES + 1) // +1: the newest may still be coming to rest.
    }
    assertThat(everFrozen.size).isAtLeast(5)
  }

  @Test
  fun lostStones_areCountedAndRemoved() {
    val game = TowerGame(seed = 6L, dropIntervalSec = 3.0)
    game.run(3 * 40.0, signal(0.0)) // Wide, fast sway: some stones miss.
    assertThat(game.lostCount).isGreaterThan(0)
    assertThat(game.stones().count { it.lost }).isAtMost(2) // Only the ones still fading out.
  }

  @Test
  fun events_reportDropsLossesAndHeights() {
    val game = TowerGame(seed = 7L, dropIntervalSec = 3.0)
    game.run(60.0, signal(0.5))
    val names = game.drainEvents().map { it.name }.toSet()
    assertThat(names).contains("stone_dropped")
    assertThat(names).contains("height")
    assertThat(game.drainEvents()).isEmpty()
  }
}
