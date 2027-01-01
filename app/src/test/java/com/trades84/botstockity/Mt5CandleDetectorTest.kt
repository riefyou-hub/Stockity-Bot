package com.trades84.botstockity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class Mt5CandleDetectorTest {
    private val width = 400
    private val height = 800
    private val gray = 0x808080
    private val teal = 0x26A69A
    private val red = 0xEF5350

    private fun chart(): IntArray {
        val px = IntArray(width * height)
        fun rect(l: Int, t: Int, r: Int, b: Int, color: Int) {
            for (y in t..b) for (x in l..r) px[y * width + x] = color
        }
        rect(0, 100, 360, 100, gray)
        rect(0, 700, 360, 700, gray)
        rect(360, 100, 360, 700, gray)
        rect(0, 400, 359, 400, red) // garis harga
        rect(22, 200, 22, 300, teal); rect(20, 220, 24, 280, teal)
        rect(32, 250, 32, 350, red); rect(30, 260, 34, 330, red)
        return px
    }

    @Test fun readsBodyWickAndIgnoresPriceLine() {
        val result = Mt5CandleDetector.detect(chart(), width, height)
        assertNull(result.error)
        assertEquals(2, result.candles.size)
        val (up, down) = result.candles
        assertEquals("hijau", up.direction)
        assertEquals(listOf(200, 300, 280, 220), listOf(up.topY, up.bottomY, up.openY, up.closeY))
        assertEquals("merah", down.direction)
        assertEquals(listOf(250, 350, 260, 330), listOf(down.topY, down.bottomY, down.openY, down.closeY))
    }

    @Test fun blankScreenIsRejected() {
        assertNotNull(Mt5CandleDetector.detect(IntArray(width * height), width, height).error)
    }

    @Test fun tooFewCandlesGiveNoSignal() {
        assertNull(Mt5Analysis.evaluate(Mt5CandleDetector.detect(chart(), width, height).candles))
    }

    private fun factors(up: Int, down: Int, strength: Double) = List(10) { i ->
        Mt5Analysis.Factor("f$i", if (i < up) strength else if (i < up + down) -strength else 0.0)
    }

    @Test fun signalNeedsFiveAlignedAndTheChosenDifference() {
        assertEquals("BUY", Mt5Analysis.decide(factors(5, 0, 0.4), true, 10).first)
        assertEquals("WAIT", Mt5Analysis.decide(factors(4, 0, 0.9), true, 10).first)
        assertEquals("WAIT", Mt5Analysis.decide(factors(5, 0, 0.4), true, 30).first)
        assertEquals("SELL", Mt5Analysis.decide(factors(0, 6, 0.4), true, 20).first)
        assertEquals("WAIT", Mt5Analysis.decide(factors(6, 0, 0.9), false, 1).first)
    }
}
