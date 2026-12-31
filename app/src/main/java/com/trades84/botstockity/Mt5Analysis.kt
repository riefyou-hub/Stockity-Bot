package com.trades84.botstockity

import kotlin.math.abs
import kotlin.math.ceil

/** 10 faktor dan aturan sinyal khusus MT5, terpisah dari Engine. Hanya sinyal, tidak mengirim order. */
object Mt5Analysis {
    const val MINIMUM_CANDLES = 30
    const val MINIMUM_ALIGNED = 5
    const val DEFAULT_DIFFERENCE = 10

    data class Factor(val name: String, val strength: Double) {
        val direction: Int get() = if (strength > 0.000001) 1 else if (strength < -0.000001) -1 else 0
    }

    data class Signal(
        val action: String,
        val score: Double,
        val trend: String,
        val factors: List<Factor>,
        val candleCount: Int,
        val note: String,
        val filterPassed: Boolean
    ) {
        val buyAligned: Int get() = factors.count { it.direction > 0 }
        val sellAligned: Int get() = factors.count { it.direction < 0 }
        val aligned: Int get() = factors.count {
            (action == "BUY" && it.direction > 0) || (action == "SELL" && it.direction < 0)
        }
        val bars: Int get() = ceil(abs(score) / 0.1).toInt().coerceIn(0, 6)
    }

    /**
     * Selisih poin = |BUY - SELL| dengan BUY = 50 + skor*50, sama dengan |skor| x 100.
     * Mengembalikan aksi dan alasannya.
     */
    fun decide(factors: List<Factor>, filterPassed: Boolean, difference: Int): Pair<String, String> {
        val score = factors.sumOf { it.strength } / factors.size
        val threshold = difference.coerceIn(1, 50) / 100.0
        val buy = factors.count { it.direction > 0 }
        val sell = factors.count { it.direction < 0 }
        return when {
            !filterPassed -> "WAIT" to "Pasar sideways atau tidak lolos filter"
            score >= threshold - 1e-9 && buy >= MINIMUM_ALIGNED -> "BUY" to "$buy faktor searah BUY"
            score <= -threshold + 1e-9 && sell >= MINIMUM_ALIGNED -> "SELL" to "$sell faktor searah SELL"
            score >= threshold - 1e-9 -> "WAIT" to "Faktor searah BUY kurang dari $MINIMUM_ALIGNED"
            score <= -threshold + 1e-9 -> "WAIT" to "Faktor searah SELL kurang dari $MINIMUM_ALIGNED"
            else -> "WAIT" to "Selisih poin belum mencapai $difference"
        }
    }

    /** Candle paling kanan masih berjalan, jadi hanya candle yang sudah tutup yang dihitung. */
    fun evaluate(candles: List<DetectedCandle>, difference: Int = DEFAULT_DIFFERENCE): Signal? {
        val closed = candles.dropLast(1).filterNot { it.clipped }
        if (closed.size < MINIMUM_CANDLES) return null
        val base = Mt5Market.evaluate(
            closed, false, "",
            Mt5Market.Config(phoneCandleAgeSeconds = 0, minimumCandles = 16)
        )
        val priceZones = Mt5Zones.evaluate(closed, base.atr, false)
        val pattern = Mt5Patterns.candlestick(closed, 0, 45)
        val bollinger = Mt5Patterns.bollingerEma(closed, 0, 45)
        val optional = Mt5Indicators.evaluate(closed)
        fun extra(name: String) = optional[name]?.strength ?: 0.0
        // Sepuluh faktor MT5.
        val factors = listOf(
            Factor("Trend", base.trend?.strength ?: 0.0),
            Factor("Price Action", priceZones.priceAction.strength),
            Factor("Support / Resistance", priceZones.supportResistance.strength),
            Factor("Momentum", base.momentum?.strength ?: 0.0),
            Factor("Candlestick", pattern.strength),
            Factor("Bollinger + EMA", bollinger.strength),
            Factor("RSI (14)", extra("RSI (14)")),
            Factor("MACD (12,26,9)", extra("MACD (12,26,9)")),
            Factor("Stochastic (14,3,3)", extra("Stochastic (14,3,3)")),
            Factor("ADX (14)", extra("ADX (14)"))
        )
        val score = factors.sumOf { it.strength } / factors.size
        val (action, reason) = decide(factors, base.filterPassed, difference)
        val trendStrength = base.trend?.strength ?: 0.0
        val trend = when {
            !base.filterPassed -> "Sideways"
            trendStrength > 0.05 -> "Uptrend"
            trendStrength < -0.05 -> "Downtrend"
            else -> "Netral"
        }
        return Signal(action, score, trend, factors, closed.size, reason, base.filterPassed)
    }
}
