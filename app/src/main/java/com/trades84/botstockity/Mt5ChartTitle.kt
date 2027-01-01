package com.trades84.botstockity

/** Membaca "XAUUSDc ▾ M5" dari teks hasil OCR judul chart. Kotlin murni. */
object Mt5ChartTitle {
    data class Title(val pair: String?, val timeframe: String?)

    private val frame = Regex("(?<![A-Za-z0-9])(MN|M30|M15|M12|M10|M6|M5|M4|M3|M2|M1|H12|H8|H6|H4|H3|H2|H1|D1|W1)(?![A-Za-z0-9])")
    private val symbol = Regex("^[^A-Za-z0-9]*([A-Z]{3}[A-Z0-9]{1,9}[a-z]{0,3}(?:[._#][A-Za-z0-9]+)?)")

    fun parse(text: String): Title {
        val line = text.lineSequence().map { it.trim() }.firstOrNull { frame.containsMatchIn(it) }
            ?: return Title(null, null)
        return Title(symbol.find(line)?.groupValues?.get(1), frame.findAll(line).last().value)
    }

    /** Panjang candle dalam menit, hanya untuk timeframe yang didukung Auto scan. */
    fun autoMinutes(timeframe: String?): Int? = when (timeframe) {
        "M1" -> 1; "M2" -> 2; "M3" -> 3; "M4" -> 4; "M5" -> 5; "M6" -> 6
        "M10" -> 10; "M12" -> 12; "M15" -> 15; "M30" -> 30; "H1" -> 60
        else -> null
    }

    /** Jeda sampai 3 detik setelah candle berikutnya dibuka (candle sebelumnya sudah tutup). */
    fun millisToNextScan(now: Long, minutes: Int): Long {
        val period = minutes * 60_000L
        return period - (now % period) + 3_000L
    }
}
