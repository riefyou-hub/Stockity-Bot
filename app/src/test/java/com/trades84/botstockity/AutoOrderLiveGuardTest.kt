package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AutoOrderLiveGuardTest {
    private val limits = AutoOrderLiveGuard.Limits(maxLoss = 200_000L)
    private val seq = listOf(14_000L, 42_000L, 126_000L)

    @Test fun validLossLimitAccepted() = assertNull(AutoOrderLiveGuard.validateLimits(limits))
    @Test fun zeroLossLimitRejected() = assertNotNull(AutoOrderLiveGuard.validateLimits(AutoOrderLiveGuard.Limits(0L)))
    @Test fun startAllowedWithValidColumnsAndLossLimit() =
        assertNull(AutoOrderLiveGuard.checkStart(seq, limits, 0L))
    @Test fun startRejectedForEmptySequence() =
        assertNotNull(AutoOrderLiveGuard.checkStart(emptyList(), limits, 0L))
    @Test fun startRejectedWhenDailyLossAlreadyReached() =
        assertNotNull(AutoOrderLiveGuard.checkStart(seq, limits, -200_000L))
    @Test fun entryRejectedWhenSessionLossWouldBeCrossed() =
        assertNotNull(AutoOrderLiveGuard.checkEntry(42_000L, -170_000L, 0L, limits))
    @Test fun entryRejectedWhenDailyLossWouldBeCrossed() =
        assertNotNull(AutoOrderLiveGuard.checkEntry(42_000L, 0L, -170_000L, limits))
    @Test fun entryAllowedWithinLossLimit() =
        assertNull(AutoOrderLiveGuard.checkEntry(42_000L, -14_000L, -14_000L, limits))
    @Test fun afterOutcomeStopsAtSessionOrDailyLoss() {
        assertNotNull(AutoOrderLiveGuard.afterOutcome(-200_000L, 0L, limits))
        assertNotNull(AutoOrderLiveGuard.afterOutcome(0L, -200_000L, limits))
        assertNull(AutoOrderLiveGuard.afterOutcome(-100_000L, -100_000L, limits))
    }
}
