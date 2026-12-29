package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AutoOrderSessionTest {
    private fun started(max: Int = 20) = AutoOrderSession(maxOrders = max).apply { start() }

    private fun AutoOrderSession.trade(outcome: String, column: Int): String? {
        onClicked()
        return onOutcome(outcome, column, 4)
    }

    @Test fun stopsAfterTwoRecoveries() {
        val s = started()
        assertNull(s.trade("MENANG", 0))
        assertNull(s.trade("KALAH", 0))
        assertNull(s.trade("MENANG", 1))
        assertNull(s.trade("KALAH", 0))
        assertNull(s.trade("KALAH", 1))
        assertNotNull(s.trade("MENANG", 2))
        assertEquals(2, s.recoveries)
    }

    @Test fun stopsWhenLastColumnLoses() {
        assertNotNull(started().trade("KALAH", 4))
    }

    @Test fun stopsAtOrderLimit() {
        val s = started(max = 2)
        assertNull(s.trade("MENANG", 0))
        assertNotNull(s.trade("MENANG", 0))
    }

    @Test fun cancelStopsAndEarlyOutcomeStops() {
        assertNotNull(started().trade("BATAL", 0))
        val s = started()
        assertNull(s.trade("KALAH", 0))
        assertNotNull(s.onOutcome("MENANG", 1, 4))
    }

    @Test fun leftoverOutcomeBeforeFirstOrderIsNotCounted() {
        val s = started()
        assertNull(s.onOutcome("MENANG", 2, 4))
        assertEquals(0, s.recoveries)
    }
}
