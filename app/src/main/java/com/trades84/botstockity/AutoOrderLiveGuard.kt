package com.trades84.botstockity

/**
 * Pengaman mode RIIL. Hanya memakai satu batas kerugian; nominal order tetap
 * mengikuti kolom nominal yang sudah ada di Engine.
 */
object AutoOrderLiveGuard {
    data class Limits(val maxLoss: Long)

    fun validateLimits(limits: Limits): String? =
        if (limits.maxLoss <= 0L) "Isi batas kerugian RIIL lebih besar dari Rp0." else null

    fun checkStart(sequence: List<Long>, limits: Limits, dailyTotal: Long): String? {
        validateLimits(limits)?.let { return it }
        if (sequence.isEmpty() || sequence.any { it <= 0L }) return "Kolom nominal belum valid."
        if (dailyTotal <= -limits.maxLoss) return "Batas kerugian RIIL hari ini sudah tercapai."
        return null
    }

    fun checkEntry(stake: Long, sessionNet: Long, dailyTotal: Long, limits: Limits): String? {
        if (stake <= 0L) return "nominal tidak valid"
        if (sessionNet - stake < -limits.maxLoss) return "order ini bisa melewati batas kerugian sesi RIIL"
        if (dailyTotal - stake < -limits.maxLoss) return "order ini bisa melewati batas kerugian harian RIIL"
        return null
    }

    fun afterOutcome(sessionNet: Long, dailyTotal: Long, limits: Limits): String? = when {
        sessionNet <= -limits.maxLoss -> "batas kerugian sesi RIIL tercapai"
        dailyTotal <= -limits.maxLoss -> "batas kerugian harian RIIL tercapai"
        else -> null
    }
}
