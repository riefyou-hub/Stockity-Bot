package com.trades84.botstockity

/**
 * Aturan "paling banyak satu order per candle" untuk Auto Order MT5.
 * Kotlin murni (tanpa Android) supaya bisa diuji.
 */
object Mt5AutoOrderGuard {
    data class Config(
        /** Batas keterlambatan setelah candle baru dibuka. Dipersempit ke 1/4 panjang candle. */
        val maxDelaySeconds: Int = 20,
        /** Jarak minimal antar-order dalam jumlah candle (1 = candle berikutnya boleh). */
        val minGapCandles: Int = 1,
        val maxOrdersPerDay: Int = 10,
        /** true: jika jumlah posisi terbuka tidak diketahui, jangan order. */
        val requireKnownFlat: Boolean = false
    )

    /** Disimpan permanen supaya restart aplikasi tidak membuka order ganda pada candle yang sama. */
    data class State(
        val lastCandleKey: String? = null,
        val lastCandleOpenMs: Long = 0L,
        val day: String = "",
        val ordersToday: Int = 0,
        val inFlight: Boolean = false
    )

    sealed class Decision {
        data class Go(val candleKey: String, val candleOpenMs: Long, val side: String) : Decision()
        data class Skip(val reason: String) : Decision()
    }

    fun candleOpenMs(nowMs: Long, minutes: Int): Long = nowMs - nowMs % (minutes * 60_000L)

    fun decide(
        side: String?, pair: String?, minutes: Int, nowMs: Long, day: String,
        state: State, cfg: Config = Config(), openPositions: Int? = null
    ): Decision {
        if (side != "BUY" && side != "SELL") return Decision.Skip("tidak ada sinyal BUY/SELL")
        if (pair.isNullOrBlank()) return Decision.Skip("pair belum terbaca")
        if (minutes <= 0) return Decision.Skip("timeframe belum terbaca")
        if (state.inFlight) return Decision.Skip("order sebelumnya belum selesai")
        val period = minutes * 60_000L
        val open = candleOpenMs(nowMs, minutes)
        val delay = (nowMs - open) / 1000
        val limit = minOf(cfg.maxDelaySeconds, minutes * 60 / 4)
        if (delay > limit) return Decision.Skip("terlambat ${delay} dtk setelah candle baru (batas ${limit} dtk)")
        val key = "$pair|$minutes|$open"
        if (key == state.lastCandleKey) return Decision.Skip("sudah order di candle ini")
        if (state.lastCandleOpenMs > 0L && open - state.lastCandleOpenMs < cfg.minGapCandles * period)
            return Decision.Skip("jarak antar-order kurang dari ${cfg.minGapCandles} candle")
        val today = if (state.day == day) state.ordersToday else 0
        if (today >= cfg.maxOrdersPerDay) return Decision.Skip("batas ${cfg.maxOrdersPerDay} order per hari tercapai")
        if (openPositions != null && openPositions > 0) return Decision.Skip("masih ada posisi terbuka")
        if (openPositions == null && cfg.requireKnownFlat) return Decision.Skip("jumlah posisi terbuka tidak diketahui")
        return Decision.Go(key, open, side)
    }

    /** Dipanggil SEBELUM order dikirim dan hasilnya disimpan permanen. */
    fun markSent(state: State, go: Decision.Go, day: String) = State(
        lastCandleKey = go.candleKey,
        lastCandleOpenMs = go.candleOpenMs,
        day = day,
        ordersToday = (if (state.day == day) state.ordersToday else 0) + 1,
        inFlight = true
    )

    fun markDone(state: State) = state.copy(inFlight = false)
}
