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

    fun compoundingSequence(base: Long, multiplierText: String, columns: Int, maxAmount: Long): List<Long> {
        if (base < MIN_AMOUNT || maxAmount < MIN_AMOUNT || base > maxAmount) return emptyList()
        val multiplier = multiplierText.trim().replace(',', '.').toBigDecimalOrNull() ?: return emptyList()
        if (multiplier < java.math.BigDecimal.ONE || multiplier > java.math.BigDecimal("100")) return emptyList()
        if (columns !in 1..20) return emptyList()
        val values = mutableListOf<Long>()
        var current = java.math.BigDecimal.valueOf(base)
        repeat(columns) {
            val rounded = runCatching { current.setScale(0, java.math.RoundingMode.HALF_UP).longValueExact() }.getOrNull()
                ?: return values
            if (rounded > maxAmount || rounded < MIN_AMOUNT) return values
            values.add(rounded)
            current = current.multiply(multiplier)
        }
        return values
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
