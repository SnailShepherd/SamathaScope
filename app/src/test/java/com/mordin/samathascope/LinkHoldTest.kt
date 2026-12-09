package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LinkHoldTest {

  @Test
  fun dropDuringARunningSit_pausesAndHoldsForAMinute() {
    val hold = LinkHold()

    assertThat(hold.drop(nowMs = 1_000L, alreadyPaused = false)).isTrue()
    assertThat(hold.holding).isTrue()
    assertThat(hold.endsAtMs).isEqualTo(1_000L + LINK_HOLD_MS)
    assertThat(hold.expired(1_000L + LINK_HOLD_MS - 1)).isFalse()
    assertThat(hold.expired(1_000L + LINK_HOLD_MS)).isTrue()
  }

  @Test
  fun linkBack_resumesASitTheDropPaused() {
    val hold = LinkHold()
    hold.drop(nowMs = 0L, alreadyPaused = false)

    assertThat(hold.linkBack()).isEqualTo(LinkHold.Return.RESUME)
    assertThat(hold.holding).isFalse()
    assertThat(hold.endsAtMs).isNull()
  }

  @Test
  fun aSitPausedBeforeTheDrop_staysPausedWhenTheLinkReturns() {
    val hold = LinkHold()

    assertThat(hold.drop(nowMs = 0L, alreadyPaused = true)).isFalse()
    assertThat(hold.holding).isTrue()
    assertThat(hold.linkBack()).isEqualTo(LinkHold.Return.STAY_PAUSED)
  }

  @Test
  fun aSecondDropWhileHolding_keepsTheFirstClock() {
    val hold = LinkHold()
    hold.drop(nowMs = 0L, alreadyPaused = false)

    // A reconnect that fell over again: no new pause, and the minute still counts from the first drop.
    assertThat(hold.drop(nowMs = 20_000L, alreadyPaused = true)).isFalse()
    assertThat(hold.endsAtMs).isEqualTo(LINK_HOLD_MS)
    assertThat(hold.linkBack()).isEqualTo(LinkHold.Return.RESUME)
  }

  @Test
  fun nothingHeld_neverExpires() {
    val hold = LinkHold()

    assertThat(hold.holding).isFalse()
    assertThat(hold.expired(Long.MAX_VALUE)).isFalse()
  }

  @Test
  fun clear_forgetsTheHold() {
    val hold = LinkHold()
    hold.drop(nowMs = 0L, alreadyPaused = false)
    hold.clear()

    assertThat(hold.holding).isFalse()
    assertThat(hold.expired(LINK_HOLD_MS)).isFalse()
    // The next drop starts its own clock.
    assertThat(hold.drop(nowMs = 5_000L, alreadyPaused = false)).isTrue()
    assertThat(hold.endsAtMs).isEqualTo(5_000L + LINK_HOLD_MS)
  }
}
