package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyProfitTest {
    @Test fun winUsesReturnedMoneyOrPayout() {
        assertEquals(11_480L, DailyProfit.delta("MENANG", 14_000L, 25_480L, null))
        assertEquals(11_480L, DailyProfit.delta("MENANG", 14_000L, 0L, 82))
        assertNull(DailyProfit.delta("MENANG", 14_000L, 0L, null))
    }

    @Test fun lossCancelAndMissingStake() {
        assertEquals(-42_000L, DailyProfit.delta("KALAH", 42_000L, 0L, 82))
        assertNull(DailyProfit.delta("BATAL", 14_000L, 0L, 82))
        assertNull(DailyProfit.delta("KALAH", 0L, 0L, 82))
    }

    @Test fun totalResetsDailyAndTargetIsOptional() {
        assertEquals(500L, DailyProfit.total("2026-12-30", 500L, "2026-12-30"))
        assertEquals(0L, DailyProfit.total("2026-12-29", 500L, "2026-12-30"))
        assertFalse(DailyProfit.reached(1_000L, 0L))
        assertTrue(DailyProfit.reached(1_000L, 1_000L))
        assertEquals("-Rp1.694.000", DailyProfit.rupiah(-1_694_000L))
    }
}
