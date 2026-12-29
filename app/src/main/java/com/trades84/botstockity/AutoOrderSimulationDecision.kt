package com.trades84.botstockity

/** Pure Kotlin decision contract for read-only Auto Order simulation validation. */
data class AutoOrderSimulationChecks(
    val webViewReady: Boolean, val resultPresent: Boolean, val allowedOriginAndPath: Boolean,
    val demoAccount: Boolean, val lastAppliedAmount: String?, val amountInputCount: Int,
    val amountInputDigits: String, val tradingButtonCount: Int,
    val tradingButtonVisible: Boolean, val tradingButtonEnabled: Boolean
)

/** Immutable request identity shared by the Activity and overlay service. */
data class AutoOrderSimulationPendingRequest(
    val signalId: String,
    val direction: String,
    val signalAtMillis: Long,
    val deadlineAtMillis: Long
)

/**
 * Small, deterministic pending-request registry. Android Handler scheduling stays in the
 * service; this class makes matching, late replies, and timeout decisions unit-testable.
 */
class AutoOrderSimulationPendingRequests {
    private val pending = LinkedHashMap<String, AutoOrderSimulationPendingRequest>()

    fun add(request: AutoOrderSimulationPendingRequest): Boolean {
        if (request.signalId.isBlank() || pending.containsKey(request.signalId)) return false
        pending[request.signalId] = request
        return true
    }

    fun contains(signalId: String): Boolean = pending.containsKey(signalId)

    fun complete(signalId: String): AutoOrderSimulationPendingRequest? =
        pending.remove(signalId)

    fun expire(nowMillis: Long): List<AutoOrderSimulationPendingRequest> {
        val expired = pending.values.filter { nowMillis >= it.deadlineAtMillis }
        expired.forEach { pending.remove(it.signalId) }
        return expired
    }

    fun clear(): List<AutoOrderSimulationPendingRequest> {
        val remaining = pending.values.toList()
        pending.clear()
        return remaining
    }

    fun size(): Int = pending.size
}

object AutoOrderSimulationDecision {
    const val OK = "SIMULASI_OK"
    const val WEBVIEW_NOT_READY = "DITOLAK: WEBVIEW_TIDAK_SIAP"
    const val INVALID_PAGE = "DITOLAK: HALAMAN_TIDAK_DIIZINKAN"
    const val NOT_DEMO = "DITOLAK: BUKAN_AKUN_DEMO"
    const val AMOUNT_NOT_APPLIED = "DITOLAK: NOMINAL_BELUM_DITERAPKAN"
    const val AMOUNT_INPUT_COUNT = "DITOLAK: INPUT_NOMINAL_TIDAK_TEPAT_SATU"
    const val AMOUNT_MISMATCH = "DITOLAK: NOMINAL_TIDAK_COCOK"
    const val BUTTON_COUNT = "DITOLAK: TOMBOL_TRADING_TIDAK_TEPAT_SATU"
    const val BUTTON_NOT_VISIBLE = "DITOLAK: TOMBOL_TRADING_TIDAK_TERLIHAT"
    const val BUTTON_DISABLED = "DITOLAK: TOMBOL_TRADING_NONAKTIF"

    fun decide(checks: AutoOrderSimulationChecks): String {
        if (!checks.webViewReady || !checks.resultPresent) return WEBVIEW_NOT_READY
        if (!checks.allowedOriginAndPath) return INVALID_PAGE
        if (!checks.demoAccount) return NOT_DEMO
        val expected = checks.lastAppliedAmount?.filter(Char::isDigit).orEmpty()
        if (expected.isEmpty()) return AMOUNT_NOT_APPLIED
        if (checks.amountInputCount != 1) return AMOUNT_INPUT_COUNT
        if (checks.amountInputDigits.filter(Char::isDigit) != expected) return AMOUNT_MISMATCH
        if (checks.tradingButtonCount != 1) return BUTTON_COUNT
        if (!checks.tradingButtonVisible) return BUTTON_NOT_VISIBLE
        if (!checks.tradingButtonEnabled) return BUTTON_DISABLED
        return OK
    }
}