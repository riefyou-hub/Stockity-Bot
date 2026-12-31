package com.trades84.botstockity

import kotlin.math.abs
import kotlin.math.ceil

/** Menggabungkan 10 faktor Engine dengan bobot sama. Hanya sinyal, tidak mengirim order. */
object Mt5Analysis {
    const val MINIMUM_CANDLES = 30

    data class Factor(val name: String, val strength: Double) {
        val direction: Int get() = if (strength > 0.05) 1 else if (strength < -0.05) -1 else 0
    }

    data class Signal(
        val action: String,
        val score: Double,
        val trend: String,
        val factors: List<Factor>,
        val candleCount: Int,
        val note: String
    ) {
        val aligned: Int get() = factors.count {
            (action == "BUY" && it.direction > 0) || (action == "SELL" && it.direction < 0)
        }
        val bars: Int get() = ceil(abs(score) / 0.1).toInt().coerceIn(0, 6)
    }

    /** Candle paling kanan masih berjalan, jadi hanya candle yang sudah tutup yang dihitung. */
    fun evaluate(candles: List<DetectedCandle>): Signal? {
        val closed = candles.dropLast(1).filterNot { it.clipped }
        if (closed.size < MINIMUM_CANDLES) return null
        val base = EngineMarketAnalysis.evaluate(
            closed, false, "",
            EngineMarketAnalysis.Config(phoneCandleAgeSeconds = 0, minimumCandles = 16)
        )
        val priceZones = Stage5BAnalysis.evaluate(closed, base.atr, false)
        val pattern = Stage5CAnalysis.candlestick(closed, 0, 45)
        val bollinger = Stage5CAnalysis.bollingerEma(closed, 0, 45)
        val optional = OptionalFactorAnalysis.evaluate(closed)
        fun extra(name: String) = optional[name]?.strength ?: 0.0
        // Nama dan urutan sama dengan Engine Analysis.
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
        val action = when {
            !base.filterPassed -> "WAIT"
            score >= 0.10 -> "BUY"
            score <= -0.10 -> "SELL"
            else -> "WAIT"
        }
        val trendStrength = base.trend?.strength ?: 0.0
        val trend = when {
            !base.filterPassed -> "Sideways"
            trendStrength > 0.05 -> "Uptrend"
            trendStrength < -0.05 -> "Downtrend"
            else -> "Netral"
        }
        return Signal(action, score, trend, factors, closed.size, base.filterReason)
    }
}
