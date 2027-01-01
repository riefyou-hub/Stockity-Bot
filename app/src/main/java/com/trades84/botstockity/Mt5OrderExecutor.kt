package com.trades84.botstockity

/** Pelaksana order MT5. Saat ini hanya ada versi SIMULASI; versi yang benar-benar mengklik MT5 menyusul. */
interface Mt5OrderExecutor {
    enum class Outcome { DRY_RUN, SENT, FAILED, UNKNOWN }

    data class Request(val side: String, val pair: String, val lot: Double, val slPips: Int, val tpPips: Int)

    /** Wajib memanggil [done] tepat satu kali. UNKNOWN berarti belum pasti order masuk: jangan diulang. */
    fun execute(request: Request, done: (Outcome, String) -> Unit)
}

/** Hanya mencatat apa yang AKAN dikirim. Tidak mengklik apa pun. */
class Mt5DryRunExecutor : Mt5OrderExecutor {
    override fun execute(request: Mt5OrderExecutor.Request, done: (Mt5OrderExecutor.Outcome, String) -> Unit) {
        done(
            Mt5OrderExecutor.Outcome.DRY_RUN,
            "SIMULASI ${request.side} ${request.pair} lot ${"%.2f".format(java.util.Locale.US, request.lot)} " +
                "SL ${request.slPips} TP ${request.tpPips} pips (tidak ada klik)"
        )
    }
}
