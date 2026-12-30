package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AutoOrderLiveGuardTest {
    private val limits = AutoOrderLiveGuard.Limits(maxStake = 126_000L, maxSessionLoss = 200_000L, maxDailyLoss = 400_000L)
    private val seq = listOf(14_000L, 42_000L, 126_000L)

    @Test fun worstCaseIsSumOfColumns() = assertEquals(182_000L, AutoOrderLiveGuard.worstCase(seq))

    @Test fun startAllowedWithinLimits() = assertNull(AutoOrderLiveGuard.checkStart(seq, limits, 0L))

    @Test fun startRejectedWhenTopColumnAboveMaxStake() =
        assertNotNull(AutoOrderLiveGuard.checkStart(listOf(14_000L, 42_000L, 126_001L), limits, 0L))

    @Test fun startRejectedWhenWorstCaseAboveSessionLoss() =
        assertNotNull(AutoOrderLiveGuard.checkStart(listOf(14_000L, 42_000L, 126_000L, 126_000L), limits, 0L))

    @Test fun startRejectedWhenDailyCapWouldBeCrossed() =
        assertNotNull(AutoOrderLiveGuard.checkStart(seq, limits, -250_000L))

    @Test fun startRejectedForEmptySequence() = assertNotNull(AutoOrderLiveGuard.checkStart(emptyList(), limits, 0L))

    @Test fun invalidLimitsRejected() {
        assertNotNull(AutoOrderLiveGuard.validateLimits(AutoOrderLiveGuard.Limits(13_999L, 200_000L, 400_000L)))
        assertNotNull(AutoOrderLiveGuard.validateLimits(AutoOrderLiveGuard.Limits(126_000L, 100_000L, 400_000L)))
        assertNotNull(AutoOrderLiveGuard.validateLimits(AutoOrderLiveGuard.Limits(126_000L, 200_000L, 150_000L)))
        assertNull(AutoOrderLiveGuard.validateLimits(limits))
    }

    @Test fun entryRejectedAboveMaxStake() = assertNotNull(AutoOrderLiveGuard.checkEntry(126_001L, 0L, 0L, limits))

    @Test fun entryRejectedWhenSessionCapWouldBeCrossed() =
        assertNotNull(AutoOrderLiveGuard.checkEntry(42_000L, -170_000L, 0L, limits))

    @Test fun entryRejectedWhenDailyCapWouldBeCrossed() =
        assertNotNull(AutoOrderLiveGuard.checkEntry(42_000L, 0L, -370_000L, limits))

    @Test fun entryAllowedWithinLimits() = assertNull(AutoOrderLiveGuard.checkEntry(42_000L, -14_000L, -14_000L, limits))

    @Test fun afterOutcomeStopsAtCaps() {
        assertNotNull(AutoOrderLiveGuard.afterOutcome(-200_000L, 0L, limits))
        assertNotNull(AutoOrderLiveGuard.afterOutcome(0L, -400_000L, limits))
        assertNull(AutoOrderLiveGuard.afterOutcome(-100_000L, -100_000L, limits))
    }
}
