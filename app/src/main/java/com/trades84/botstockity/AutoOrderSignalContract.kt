package com.trades84.botstockity

/**
 * Immutable signal contract for the DEMO-only Auto Order pipeline.
 *
 * This stage deliberately contains no WebView, account routing, UI, or click code.
 * [candleMinute] is the epoch minute (epoch milliseconds / 60_000) of the signal candle.
 */
data class AutoOrderSignal(
    val market: String,
    val direction: String,
    val candleMinute: Long,
    val createdAtMillis: Long
) {
    fun isFresh(nowMillis: Long, maxAgeMillis: Long = DEFAULT_MAX_AGE_MILLIS): Boolean {
        if (maxAgeMillis < 0L || createdAtMillis > nowMillis) return false
        return nowMillis - createdAtMillis <= maxAgeMillis
    }

    fun deduplicationKey(): String? {
        val normalizedMarket = market.trim().uppercase()
        val normalizedDirection = direction.trim().uppercase()
        if (normalizedMarket.isEmpty()) return null
        if (normalizedDirection != BUY && normalizedDirection != SELL) return null
        if (candleMinute < 0L) return null
        return "$normalizedMarket|$normalizedDirection|$candleMinute"
    }

    companion object {
        const val BUY = "BUY"
        const val SELL = "SELL"
        const val DEFAULT_MAX_AGE_MILLIS = 20_000L
    }
}

/**
 * In-memory reservation guard used by the signal pipeline.
 *
 * A key is recorded before any future execution attempt. The same key can never
 * be reserved twice, and a second key cannot be reserved while an order is active.
 * Persistence and order-result release are intentionally added in later stages.
 */
class AutoOrderDuplicateGuard {
    private val reservedKeys = mutableSetOf<String>()
    private var activeKey: String? = null

    @Synchronized
    fun tryReserve(signal: AutoOrderSignal): Boolean {
        val key = signal.deduplicationKey() ?: return false
        if (activeKey != null || reservedKeys.contains(key)) return false

        // Reserve before returning success so callers cannot click before the key exists.
        reservedKeys.add(key)
        activeKey = key
        return true
    }

    @Synchronized
    fun activeOrderKey(): String? = activeKey

    /**
     * Releases the active slot only after a later stage has a confirmed terminal result.
     * The key remains in [reservedKeys], preventing retries for that candle.
     */
    @Synchronized
    fun releaseAfterConfirmedResult(key: String): Boolean {
        if (activeKey != key) return false
        activeKey = null
        return true
    }

    @Synchronized
    fun wasReserved(key: String): Boolean = reservedKeys.contains(key)
}
