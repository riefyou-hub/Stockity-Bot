package com.trades84.botstockity

internal object StockityAmountActions {
    const val ACTION_SET_AMOUNT = "com.trades84.botstockity.action.SET_STOCKITY_AMOUNT"
    const val ACTION_AMOUNT_RESULT = "com.trades84.botstockity.action.STOCKITY_AMOUNT_RESULT"
    const val EXTRA_AMOUNT = "amount"
    const val EXTRA_MAX = "max_amount"
    const val EXTRA_SUCCESS = "success"
    const val EXTRA_MESSAGE = "message"

    const val MIN_AMOUNT = 14_000
    const val DEFAULT_MAX_AMOUNT = 140_000

    fun parseDigits(raw: String): Long? {
        val digits = raw.filter(Char::isDigit)
        if (digits.isEmpty()) return null
        return digits.toLongOrNull()
    }

    fun validate(raw: String, maxAmount: Long): Long? {
        val amount = parseDigits(raw) ?: return null
        if (maxAmount < MIN_AMOUNT || amount < MIN_AMOUNT || amount > maxAmount) return null
        return amount
    }

    fun isAllowedTradingUrl(url: String?): Boolean {
        val uri = runCatching { java.net.URI(url ?: return false) }.getOrNull() ?: return false
        return uri.scheme == "https" &&
            uri.host == "stockitymob.com" &&
            uri.path == "/trading"
    }

    fun isAllowedAccountHeader(headerText: String?): Boolean {
        val text = headerText ?: return false
        val demo = text.contains("Akun demo", ignoreCase = false)
        val real = text.contains("Akun real", ignoreCase = true) || text.contains("Akun riil", ignoreCase = true)
        return demo.xor(real)
    }

    fun isAllowedPage(url: String?, headerText: String?): Boolean =
        isAllowedTradingUrl(url) && isAllowedAccountHeader(headerText)
}
