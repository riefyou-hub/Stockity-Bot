package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoOrderDemoTimingTest {
    @Test fun nextCandleIsAlwaysTheFollowingMinute() {
        assertEquals(120_000L, AutoOrderDemoTiming.nextCandleStart(60_000L))
        assertEquals(120_000L, AutoOrderDemoTiming.nextCandleStart(119_999L))
    }

    @Test fun clickIsAllowedOnlyAtTheStartOfTheCandle() {
        assertFalse(AutoOrderDemoTiming.insideWindow(119_999L, 120_000L))
        assertTrue(AutoOrderDemoTiming.insideWindow(123_000L, 120_000L))
        assertFalse(AutoOrderDemoTiming.insideWindow(123_001L, 120_000L))
    }

    @Test fun expiryIsOneMinuteAfterCandleStart() {
        val utc = java.util.TimeZone.getTimeZone("UTC")
        assertEquals("00:03", AutoOrderDemoTiming.expectedExpiry(120_000L, utc))
    }
}
