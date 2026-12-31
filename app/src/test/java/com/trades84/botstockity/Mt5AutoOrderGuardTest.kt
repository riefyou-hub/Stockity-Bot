package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Mt5AutoOrderGuardTest {
    private val m5 = 300_000L
    private val open = 10 * m5                 // awal sebuah candle M5
    private val day = "2026-12-31"
    private fun decide(
        side: String? = "BUY", pair: String? = "XAUUSDc", minutes: Int = 5, now: Long = open + 5_000L,
        state: Mt5AutoOrderGuard.State = Mt5AutoOrderGuard.State(),
        cfg: Mt5AutoOrderGuard.Config = Mt5AutoOrderGuard.Config(), pos: Int? = null
    ) = Mt5AutoOrderGuard.decide(side, pair, minutes, now, day, state, cfg, pos)

    @Test fun candleOpenIsAligned() = assertEquals(open, Mt5AutoOrderGuard.candleOpenMs(open + 123_456L, 5))

    @Test fun firstSignalNearCandleOpenIsAllowed() {
        val d = decide()
        assertTrue(d is Mt5AutoOrderGuard.Decision.Go)
        assertEquals("XAUUSDc|5|$open", (d as Mt5AutoOrderGuard.Decision.Go).candleKey)
    }

    @Test fun waitOrMissingSignalSkipped() {
        assertTrue(decide(side = "WAIT") is Mt5AutoOrderGuard.Decision.Skip)
        assertTrue(decide(side = null) is Mt5AutoOrderGuard.Decision.Skip)
    }

    @Test fun unknownPairOrTimeframeSkipped() {
        assertTrue(decide(pair = null) is Mt5AutoOrderGuard.Decision.Skip)
        assertTrue(decide(minutes = 0) is Mt5AutoOrderGuard.Decision.Skip)
    }

    @Test fun secondOrderInSameCandleSkipped() {
        val go = decide() as Mt5AutoOrderGuard.Decision.Go
        val state = Mt5AutoOrderGuard.markDone(Mt5AutoOrderGuard.markSent(Mt5AutoOrderGuard.State(), go, day))
        assertTrue(decide(now = open + 9_000L, state = state) is Mt5AutoOrderGuard.Decision.Skip)
        // sinyal berlawanan di candle yang sama juga ditolak
        assertTrue(decide(side = "SELL", now = open + 9_000L, state = state) is Mt5AutoOrderGuard.Decision.Skip)
    }

    @Test fun nextCandleIsAllowedAgain() {
        val go = decide() as Mt5AutoOrderGuard.Decision.Go
        val state = Mt5AutoOrderGuard.markDone(Mt5AutoOrderGuard.markSent(Mt5AutoOrderGuard.State(), go, day))
        assertTrue(decide(now = open + m5 + 4_000L, state = state) is Mt5AutoOrderGuard.Decision.Go)
    }

    @Test fun inFlightBlocksEverything() {
        val state = Mt5AutoOrderGuard.State(inFlight = true)
        assertTrue(decide(now = open + m5 + 4_000L, state = state) is Mt5AutoOrderGuard.Decision.Skip)
    }

    @Test fun lateScanSkipped() {
        assertTrue(decide(now = open + 21_000L) is Mt5AutoOrderGuard.Decision.Skip)
        assertTrue(decide(now = open + 20_000L) is Mt5AutoOrderGuard.Decision.Go)
    }

    @Test fun m1DelayLimitIsQuarterOfCandle() {
        val m1open = 100 * 60_000L
        val late = Mt5AutoOrderGuard.decide("BUY", "XAUUSDc", 1, m1open + 16_000L, day, Mt5AutoOrderGuard.State())
        val ok = Mt5AutoOrderGuard.decide("BUY", "XAUUSDc", 1, m1open + 15_000L, day, Mt5AutoOrderGuard.State())
        assertTrue(late is Mt5AutoOrderGuard.Decision.Skip)
        assertTrue(ok is Mt5AutoOrderGuard.Decision.Go)
    }

    @Test fun dailyLimitEnforcedAndResetsNextDay() {
        val full = Mt5AutoOrderGuard.State(day = day, ordersToday = 10)
        assertTrue(decide(state = full) is Mt5AutoOrderGuard.Decision.Skip)
        val other = Mt5AutoOrderGuard.decide("BUY", "XAUUSDc", 5, open + 5_000L, "2027-01-01", full)
        assertTrue(other is Mt5AutoOrderGuard.Decision.Go)
    }

    @Test fun openPositionBlocks() {
        assertTrue(decide(pos = 1) is Mt5AutoOrderGuard.Decision.Skip)
        assertTrue(decide(pos = 0) is Mt5AutoOrderGuard.Decision.Go)
        assertTrue(decide(pos = null, cfg = Mt5AutoOrderGuard.Config(requireKnownFlat = true)) is Mt5AutoOrderGuard.Decision.Skip)
    }

    @Test fun markSentCountsPerDay() {
        val go = decide() as Mt5AutoOrderGuard.Decision.Go
        val s1 = Mt5AutoOrderGuard.markSent(Mt5AutoOrderGuard.State(day = "2026-12-30", ordersToday = 7), go, day)
        assertEquals(1, s1.ordersToday)
        assertTrue(s1.inFlight)
        val s2 = Mt5AutoOrderGuard.markSent(Mt5AutoOrderGuard.markDone(s1), go, day)
        assertEquals(2, s2.ordersToday)
    }
}
