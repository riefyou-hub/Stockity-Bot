package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoOrderResultTest {
    @Test fun readsRecordedWinAndLoss() {
        assertEquals("MENANG", AutoOrderResult.interpret("win3 ng-star-inserted", "Rp254.800,00", 140_000L))
        assertEquals("KALAH", AutoOrderResult.interpret("lose ng-star-inserted", "Rp0,00", 140_000L))
    }

    @Test fun anythingElseIsUnknown() {
        assertNull(AutoOrderResult.interpret("win3", "Rp140.000,00", 140_000L))
        assertNull(AutoOrderResult.interpret("lose", "Rp254.800,00", 140_000L))
        assertNull(AutoOrderResult.interpret("draw", "Rp140.000,00", 140_000L))
        assertNull(AutoOrderResult.interpret("win3", "", 140_000L))
    }
}
