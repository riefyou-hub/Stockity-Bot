package com.trades84.botstockity

import org.junit.Assert.*
import org.junit.Test

class StockityAmountActionsTest {
    @Test fun parsesRupiahDigits() {
        assertEquals(14_000L, StockityAmountActions.parseDigits("Rp14000"))
        assertEquals(42_000L, StockityAmountActions.parseDigits("Rp42.000"))
        assertNull(StockityAmountActions.parseDigits("Rp"))
    }

    @Test fun enforcesMinimumAndConfigurableMaximum() {
        assertNull(StockityAmountActions.validate("Rp13000", 140_000))
        assertEquals(42_000L, StockityAmountActions.validate("42000", 140_000))
        assertNull(StockityAmountActions.validate("140001", 140_000))
        assertEquals(140_000L, StockityAmountActions.validate("140000", 200_000))
        assertNull(StockityAmountActions.validate("42000", 10_000))
    }

    @Test fun rejectsAnythingButExactDemoTradingPage() {
        assertTrue(StockityAmountActions.isAllowedPage("https://stockitymob.com/trading", "Akun demo"))
        assertTrue(StockityAmountActions.isAllowedPage("https://stockitymob.com/trading", "Akun real"))
        assertTrue(StockityAmountActions.isAllowedPage("https://stockitymob.com/trading", "Akun riil"))
        assertFalse(StockityAmountActions.isAllowedPage("https://stockitymob.com/trading", "Akun demo Akun real"))
        assertFalse(StockityAmountActions.isAllowedPage("https://stockitymob.com/other", "Akun demo"))
        assertFalse(StockityAmountActions.isAllowedPage("http://stockitymob.com/trading", "Akun demo"))
        assertFalse(StockityAmountActions.isAllowedPage("https://evil.example/trading", "Akun demo"))
    }
}
