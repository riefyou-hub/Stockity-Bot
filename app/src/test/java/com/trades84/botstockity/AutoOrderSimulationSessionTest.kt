package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AutoOrderSimulationSessionTest {
    private val now = 600_000L

    @Test fun replyBeforeDeadlineCompletesRequest() {
        val session = AutoOrderSimulationSession()
        val request = session.begin("Crypto IDX", "BUY", now, 1_000L)!!
        assertEquals(request, session.complete(request.signalId, 3_999L))
        assertNull(session.complete(request.signalId, 3_999L))
    }

    @Test fun lateAndUnknownRepliesAreIgnored() {
        val session = AutoOrderSimulationSession()
        val request = session.begin("Crypto IDX", "BUY", now, 1_000L)!!
        assertNull(session.complete("lain", 1_100L))
        assertNull(session.complete(request.signalId, 4_000L))
    }

    @Test fun timeoutExpiresAndFreesTheSlot() {
        val session = AutoOrderSimulationSession()
        val request = session.begin("Crypto IDX", "BUY", now, 1_000L)!!
        assertEquals(listOf(request), session.expire(4_000L))
        assertNull(session.complete(request.signalId, 4_001L))
        assertNotNull(session.begin("Crypto IDX", "SELL", now, 5_000L))
    }

    @Test fun sameCandleIsNeverSentTwice() {
        val session = AutoOrderSimulationSession()
        val request = session.begin("Crypto IDX", "BUY", now, 1_000L)!!
        session.complete(request.signalId, 1_100L)
        assertNull(session.begin("crypto idx", "buy", now + 30_000L, 31_000L))
        assertNotNull(session.begin("Crypto IDX", "BUY", now + 60_000L, 61_000L))
    }

    @Test fun onlyOnePendingAtATimeAndWaitIsRejected() {
        val session = AutoOrderSimulationSession()
        assertNull(session.begin("Crypto IDX", "WAIT", now, 1_000L))
        assertNotNull(session.begin("Crypto IDX", "BUY", now, 1_000L))
        assertNull(session.begin("Crypto IDX", "SELL", now, 1_100L))
    }

    @Test fun logKeepsNewestFirstAndIsCapped() {
        assertEquals("c\nb", prependLogLine("b\na", "c", limit = 2))
        assertEquals("a", prependLogLine("", "a"))
    }
}
