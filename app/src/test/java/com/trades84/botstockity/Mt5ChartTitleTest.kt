package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class Mt5ChartTitleTest {
    @Test fun readsPairAndTimeframe() {
        assertEquals(Mt5ChartTitle.Title("XAUUSDc", "M5"), Mt5ChartTitle.parse("XAUUSDc ▾ M5\nGold vs US Dollar"))
        assertEquals(Mt5ChartTitle.Title("EURUSD", "M15"), Mt5ChartTitle.parse("EURUSD v M15"))
        assertNull(Mt5ChartTitle.parse("Gold vs US Dollar").timeframe)
    }

    @Test fun autoScanRunsJustAfterTheCandleCloses() {
        assertEquals(5, Mt5ChartTitle.autoMinutes("M5"))
        assertNull(Mt5ChartTitle.autoMinutes("H4"))
        assertEquals(303_000L, Mt5ChartTitle.millisToNextScan(600_000L, 5))
        assertEquals(4_000L, Mt5ChartTitle.millisToNextScan(899_000L, 5))
    }
}
