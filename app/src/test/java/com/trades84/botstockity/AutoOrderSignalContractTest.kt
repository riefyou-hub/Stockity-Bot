package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoOrderSignalContractTest {

    @Test
    fun freshSignalWithinTwentySecondsIsAccepted() {
        val signal = AutoOrderSignal("EUR/USD", "BUY", 29_000L, 100_000L)

        assertTrue(signal.isFresh(nowMillis = 120_000L))
    }

    @Test
    fun signalOlderThanTwentySecondsIsRejected() {
        val signal = AutoOrderSignal("EUR/USD", "SELL", 29_000L, 99_999L)

        assertFalse(signal.isFresh(nowMillis = 120_000L))
    }

    @Test
    fun futureDatedSignalIsRejected() {
        val signal = AutoOrderSignal("EUR/USD", "BUY", 29_000L, 120_001L)

        assertFalse(signal.isFresh(nowMillis = 120_000L))
    }

    @Test
    fun deduplicationKeyNormalizesMarketAndDirection() {
        val signal = AutoOrderSignal(" eur/usd ", " buy ", 29_000L, 100_000L)

        assertEquals("EUR/USD|BUY|29000", signal.deduplicationKey())
    }

    @Test
    fun invalidDirectionCannotProduceAKeyOrReservation() {
        val signal = AutoOrderSignal("EUR/USD", "WAIT", 29_000L, 100_000L)
        val guard = AutoOrderDuplicateGuard()

        assertNull(signal.deduplicationKey())
        assertFalse(guard.tryReserve(signal))
    }

    @Test
    fun duplicateKeyCannotBeReservedTwice() {
        val signal = AutoOrderSignal("EUR/USD", "BUY", 29_000L, 100_000L)
        val guard = AutoOrderDuplicateGuard()

        assertTrue(guard.tryReserve(signal))
        assertFalse(guard.tryReserve(signal))
        assertTrue(guard.wasReserved("EUR/USD|BUY|29000"))
    }

    @Test
    fun onlyOneOrderCanBeActiveAtATime() {
        val first = AutoOrderSignal("EUR/USD", "BUY", 29_000L, 100_000L)
        val second = AutoOrderSignal("GBP/USD", "SELL", 29_000L, 100_000L)
        val guard = AutoOrderDuplicateGuard()

        assertTrue(guard.tryReserve(first))
        assertFalse(guard.tryReserve(second))
        assertEquals("EUR/USD|BUY|29000", guard.activeOrderKey())
    }

    @Test
    fun confirmedReleaseAllowsNextKeyButNeverRetriesOldKey() {
        val first = AutoOrderSignal("EUR/USD", "BUY", 29_000L, 100_000L)
        val second = AutoOrderSignal("GBP/USD", "SELL", 29_000L, 100_000L)
        val guard = AutoOrderDuplicateGuard()

        assertTrue(guard.tryReserve(first))
        assertTrue(guard.releaseAfterConfirmedResult("EUR/USD|BUY|29000"))
        assertFalse(guard.tryReserve(first))
        assertTrue(guard.tryReserve(second))
    }

    @Test
    fun wrongKeyCannotReleaseActiveOrder() {
        val signal = AutoOrderSignal("EUR/USD", "BUY", 29_000L, 100_000L)
        val guard = AutoOrderDuplicateGuard()

        assertTrue(guard.tryReserve(signal))
        assertFalse(guard.releaseAfterConfirmedResult("OTHER|SELL|29000"))
        assertEquals("EUR/USD|BUY|29000", guard.activeOrderKey())
    }
}
