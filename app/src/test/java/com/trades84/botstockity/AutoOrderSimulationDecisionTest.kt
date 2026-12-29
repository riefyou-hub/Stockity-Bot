package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoOrderSimulationDecisionTest {
    private fun valid() = AutoOrderSimulationChecks(true, true, true, true, "25000", 1, "25000", 1, true, true)

    @Test fun allChecksPass() {
        assertEquals(AutoOrderSimulationDecision.OK, AutoOrderSimulationDecision.decide(valid()))
    }

    @Test fun missingWebViewOrJavaScriptResultIsRejected() {
        assertEquals(AutoOrderSimulationDecision.WEBVIEW_NOT_READY, AutoOrderSimulationDecision.decide(valid().copy(webViewReady = false)))
        assertEquals(AutoOrderSimulationDecision.WEBVIEW_NOT_READY, AutoOrderSimulationDecision.decide(valid().copy(resultPresent = false)))
    }

    @Test fun firstFailureFollowsRequiredValidationOrder() {
        val checks = valid().copy(allowedOriginAndPath = false, demoAccount = false, lastAppliedAmount = null)
        assertEquals(AutoOrderSimulationDecision.INVALID_PAGE, AutoOrderSimulationDecision.decide(checks))
    }

    @Test fun nonDemoAccountIsRejected() {
        assertEquals(AutoOrderSimulationDecision.NOT_DEMO, AutoOrderSimulationDecision.decide(valid().copy(demoAccount = false)))
    }

    @Test fun missingNominalIsRejectedWithoutDefault() {
        assertEquals(AutoOrderSimulationDecision.AMOUNT_NOT_APPLIED, AutoOrderSimulationDecision.decide(valid().copy(lastAppliedAmount = null)))
        assertEquals(AutoOrderSimulationDecision.AMOUNT_NOT_APPLIED, AutoOrderSimulationDecision.decide(valid().copy(lastAppliedAmount = "")))
    }

    @Test fun amountInputMustBeUniqueAndMatchAppliedNominal() {
        assertEquals(AutoOrderSimulationDecision.AMOUNT_INPUT_COUNT, AutoOrderSimulationDecision.decide(valid().copy(amountInputCount = 2)))
        assertEquals(AutoOrderSimulationDecision.AMOUNT_MISMATCH, AutoOrderSimulationDecision.decide(valid().copy(amountInputDigits = "25001")))
    }

    @Test fun tradingButtonsMustBeUniqueVisibleAndEnabled() {
        assertEquals(AutoOrderSimulationDecision.BUTTON_COUNT, AutoOrderSimulationDecision.decide(valid().copy(tradingButtonCount = 0)))
        assertEquals(AutoOrderSimulationDecision.BUTTON_NOT_VISIBLE, AutoOrderSimulationDecision.decide(valid().copy(tradingButtonVisible = false)))
        assertEquals(AutoOrderSimulationDecision.BUTTON_DISABLED, AutoOrderSimulationDecision.decide(valid().copy(tradingButtonEnabled = false)))
    }

    @Test fun pendingRequestRejectsBlankAndDuplicateIds() {
        val requests = AutoOrderSimulationPendingRequests()
        val request = AutoOrderSimulationPendingRequest("signal-1", "CALL", 100L, 3100L)
        assertFalse(requests.add(request.copy(signalId = "")))
        assertTrue(requests.add(request))
        assertFalse(requests.add(request))
        assertEquals(1, requests.size())
    }

    @Test fun matchingReplyCompletesOnlyItsPendingRequest() {
        val requests = AutoOrderSimulationPendingRequests()
        val request = AutoOrderSimulationPendingRequest("signal-1", "PUT", 100L, 3100L)
        requests.add(request)
        assertNull(requests.complete("signal-other"))
        assertEquals(request, requests.complete("signal-1"))
        assertFalse(requests.contains("signal-1"))
        assertNull(requests.complete("signal-1"))
    }

    @Test fun timeoutExpiresAtThreeSecondDeadlineAndIgnoresLateReply() {
        val requests = AutoOrderSimulationPendingRequests()
        val request = AutoOrderSimulationPendingRequest("signal-1", "CALL", 1000L, 4000L)
        requests.add(request)
        assertTrue(requests.expire(3999L).isEmpty())
        assertEquals(listOf(request), requests.expire(4000L))
        assertNull(requests.complete("signal-1"))
    }

    @Test fun clearReturnsAndRemovesAllPendingRequests() {
        val requests = AutoOrderSimulationPendingRequests()
        val first = AutoOrderSimulationPendingRequest("signal-1", "CALL", 0L, 3000L)
        val second = AutoOrderSimulationPendingRequest("signal-2", "PUT", 1L, 3001L)
        requests.add(first)
        requests.add(second)
        assertEquals(listOf(first, second), requests.clear())
        assertEquals(0, requests.size())
    }
}