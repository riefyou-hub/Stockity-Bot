package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Test

class AutoOrderSimulationDecisionTest {
    private fun valid() = AutoOrderSimulationChecks(true, true, true, true, "25000", 1, "25000", 1, true, true)
    @Test fun allChecksPass() { assertEquals(AutoOrderSimulationDecision.OK, AutoOrderSimulationDecision.decide(valid())) }
    @Test fun missingWebViewResultIsRejected() { assertEquals(AutoOrderSimulationDecision.WEBVIEW_NOT_READY, AutoOrderSimulationDecision.decide(valid().copy(resultPresent = false))) }
    @Test fun invalidPageIsFirstFailure() { assertEquals(AutoOrderSimulationDecision.INVALID_PAGE, AutoOrderSimulationDecision.decide(valid().copy(allowedOriginAndPath = false, demoAccount = false))) }
    @Test fun nonDemoAccountIsRejected() { assertEquals(AutoOrderSimulationDecision.NOT_DEMO, AutoOrderSimulationDecision.decide(valid().copy(demoAccount = false))) }
    @Test fun missingNominalIsRejectedWithoutDefault() { assertEquals(AutoOrderSimulationDecision.AMOUNT_NOT_APPLIED, AutoOrderSimulationDecision.decide(valid().copy(lastAppliedAmount = null))); assertEquals(AutoOrderSimulationDecision.AMOUNT_NOT_APPLIED, AutoOrderSimulationDecision.decide(valid().copy(lastAppliedAmount = ""))) }
    @Test fun amountInputMustBeUniqueAndMatch() { assertEquals(AutoOrderSimulationDecision.AMOUNT_INPUT_COUNT, AutoOrderSimulationDecision.decide(valid().copy(amountInputCount = 2))); assertEquals(AutoOrderSimulationDecision.AMOUNT_MISMATCH, AutoOrderSimulationDecision.decide(valid().copy(amountInputDigits = "25001"))) }
    @Test fun tradingButtonMustBeUniqueVisibleAndEnabled() { assertEquals(AutoOrderSimulationDecision.BUTTON_COUNT, AutoOrderSimulationDecision.decide(valid().copy(tradingButtonCount = 0))); assertEquals(AutoOrderSimulationDecision.BUTTON_NOT_VISIBLE, AutoOrderSimulationDecision.decide(valid().copy(tradingButtonVisible = false))); assertEquals(AutoOrderSimulationDecision.BUTTON_DISABLED, AutoOrderSimulationDecision.decide(valid().copy(tradingButtonEnabled = false))) }
}