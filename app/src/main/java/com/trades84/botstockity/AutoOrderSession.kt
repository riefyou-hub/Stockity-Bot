package com.trades84.botstockity

/**
 * Aturan sesi semi-otomatis (demo). "Penyelamatan" = WIN ketika nominal sudah naik
 * (kolom ke-2 atau lebih). Sesi berhenti setelah [targetRecoveries] penyelamatan.
 */
class AutoOrderSession(
    private val targetRecoveries: Int = 2,
    private val maxOrders: Int = 20
) {
    var active = false
        private set
    var orders = 0
        private set
    var recoveries = 0
        private set
    private var awaitingOutcome = false

    fun start() {
        active = true
        orders = 0
        recoveries = 0
        awaitingOutcome = false
    }

    fun stop() {
        active = false
        awaitingOutcome = false
    }

    fun onClicked() {
        if (!active) return
        orders++
        awaitingOutcome = true
    }

    /**
     * [columnIndex] adalah kolom nominal SEBELUM hasil diterapkan.
     * Mengembalikan alasan berhenti, atau null jika sesi boleh lanjut.
     */
    fun onOutcome(outcome: String, columnIndex: Int, lastColumnIndex: Int): String? {
        if (!active) return null
        if (outcome != "MENANG" && outcome != "KALAH") return "hasil BATAL"
        // Hasil sisa scan sebelum sesi dimulai tidak dihitung.
        if (!awaitingOutcome) return if (orders == 0) null else "hasil dicatat sebelum order diklik"
        awaitingOutcome = false
        if (outcome == "MENANG" && columnIndex > 0) recoveries++
        return when {
            recoveries >= targetRecoveries -> "target $targetRecoveries penyelamatan tercapai"
            outcome == "KALAH" && columnIndex >= lastColumnIndex -> "kalah di kolom terakhir"
            orders >= maxOrders -> "batas $maxOrders order tercapai"
            else -> null
        }
    }

    fun summary(): String = "order $orders | penyelamatan $recoveries/$targetRecoveries"
}
