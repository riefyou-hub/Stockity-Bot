package com.trades84.botstockity

/** Perhitungan untung/rugi harian dari order demo yang diklik aplikasi. */
object DailyProfit {
    /** [returned] = uang yang diterima saat menang; 0 jika tidak terbaca, lalu dipakai [payoutPercent]. */
    fun delta(outcome: String, stake: Long, returned: Long, payoutPercent: Int?): Long? = when {
        stake <= 0L -> null
        outcome == "KALAH" -> -stake
        outcome != "MENANG" -> null
        returned > stake -> returned - stake
        payoutPercent != null && payoutPercent in 1..100 -> stake * payoutPercent / 100L
        else -> null
    }

    /** Total kembali ke 0 ketika tanggal berganti. */
    fun total(savedDay: String?, savedTotal: Long, today: String): Long =
        if (savedDay == today) savedTotal else 0L

    fun reached(total: Long, target: Long): Boolean = target > 0L && total >= target

    fun rupiah(value: Long): String {
        val digits = kotlin.math.abs(value).toString().reversed().chunked(3).joinToString(".").reversed()
        return (if (value < 0L) "-Rp" else "Rp") + digits
    }
}
