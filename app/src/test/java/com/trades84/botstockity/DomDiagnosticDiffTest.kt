package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Test

class DomDiagnosticDiffTest {
    @Test
    fun detectsValueChangeForTwoInputsWithSameClass() {
        val amountInput = "input:nth-of-type(1)>div:nth-of-type(1)>input:nth-of-type(1)"
        val timeInput = "input:nth-of-type(1)>div:nth-of-type(2)>input:nth-of-type(1)"

        // Both controls can share the same CSS class; their DOM paths keep
        // them distinct, and serialized values participate in the comparison.
        val before = mapOf(
            amountInput to """{"className":"input-controls_input-lower__2ePca","value":"14000"}""",
            timeInput to """{"className":"input-controls_input-lower__2ePca","value":"08:49"}"""
        )
        val after = mapOf(
            amountInput to """{"className":"input-controls_input-lower__2ePca","value":"42000"}""",
            timeInput to """{"className":"input-controls_input-lower__2ePca","value":"08:49"}"""
        )

        assertEquals(listOf(amountInput), DomDiagnosticDiff.changedKeys(before, after))
    }

    @Test
    fun detectsAddedAndRemovedControls() {
        assertEquals(
            listOf("input:nth-of-type(2)", "input:nth-of-type(3)"),
            DomDiagnosticDiff.changedKeys(
                mapOf("input:nth-of-type(2)" to "old"),
                mapOf("input:nth-of-type(3)" to "new")
            )
        )
    }
}
