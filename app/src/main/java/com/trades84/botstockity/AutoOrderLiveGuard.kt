package com.trades84.botstockity

/**
 * Pengaman mode RIIL. Murni Kotlin (tanpa Android) supaya bisa diuji.
 * Semua batas ditentukan pengguna dan tidak punya nilai bawaan.
 */
object AutoOrderLiveGuard {
    const val CONFIRM_WORD = "RIIL"

    data class Limits(val maxStake: Long, val maxSessionLoss: Long, val maxDailyLoss: Long)

    /** Kerugian terburuk satu sesi: semua kolom nominal kalah berturut-turut. */
    fun worstCase(sequence: List<Long>): Long = sequence.sum()

    /** Validasi isian batas. Mengembalikan alasan penolakan atau null jika valid. */
    fun validateLimits(limits: Limits): String? = when {
        limits.maxStake < StockityAmountActions.MIN_AMOUNT ->
            "Batas nominal per order minimal Rp${StockityAmountActions.MIN_AMOUNT}"
        limits.maxSessionLoss < limits.maxStake -> "Batas rugi sesi tidak boleh lebih kecil dari batas nominal"
        limits.maxDailyLoss < limits.maxSessionLoss -> "Batas rugi harian tidak boleh lebih kecil dari batas rugi sesi"
        else -> null
    }

    /**
     * Pemeriksaan sebelum sesi RIIL dimulai. [dailyTotal] adalah untung/rugi RIIL hari ini
     * (negatif = rugi). Kerugian terburuk sesi ini tidak boleh melewati batas sesi maupun batas harian.
     */
    fun checkStart(sequence: List<Long>, limits: Limits, dailyTotal: Long): String? {
        validateLimits(limits)?.let { return it }
        if (sequence.isEmpty()) return "Urutan nominal belum valid"
        val top = sequence.maxOrNull() ?: return "Urutan nominal belum valid"
        if (top > limits.maxStake) return "Nominal kolom tertinggi Rp$top melebihi batas per order Rp${limits.maxStake}"
        val worst = worstCase(sequence)
        if (worst > limits.maxSessionLoss) return "Kerugian terburuk sesi Rp$worst melebihi batas rugi sesi Rp${limits.maxSessionLoss}"
        if (dailyTotal - worst < -limits.maxDailyLoss)
            return "Kerugian terburuk bisa melewati batas rugi harian Rp${limits.maxDailyLoss}"
        return null
    }

    /** Pemeriksaan tepat sebelum klik. [sessionNet] dan [dailyTotal]: untung/rugi RIIL (negatif = rugi). */
    fun checkEntry(stake: Long, sessionNet: Long, dailyTotal: Long, limits: Limits): String? {
        if (stake <= 0L) return "nominal tidak valid"
        if (stake > limits.maxStake) return "nominal Rp$stake melebihi batas per order"
        if (sessionNet - stake < -limits.maxSessionLoss) return "order ini bisa melewati batas rugi sesi"
        if (dailyTotal - stake < -limits.maxDailyLoss) return "order ini bisa melewati batas rugi harian"
        return null
    }

    /** Dipanggil setelah hasil tercatat. Mengembalikan alasan berhenti atau null. */
    fun afterOutcome(sessionNet: Long, dailyTotal: Long, limits: Limits): String? = when {
        sessionNet <= -limits.maxSessionLoss -> "batas rugi sesi RIIL tercapai"
        dailyTotal <= -limits.maxDailyLoss -> "batas rugi harian RIIL tercapai"
        else -> null
    }
}
