package com.trades84.botstockity

/** Aturan baca hasil: class animasi DAN nilai harus cocok, selain itu tidak pasti. */
object AutoOrderResult {
    fun interpret(animationClass: String, amountText: String, stake: Long): String? {
        val value = amountText.substringBefore(',').filter(Char::isDigit).toLongOrNull() ?: return null
        val tokens = animationClass.split(' ')
        val win = tokens.any { it.matches(Regex("win\\d*")) }
        val lose = "lose" in tokens
        return when {
            stake <= 0L -> null
            win && !lose && value > stake -> "MENANG"
            lose && !win && value == 0L -> "KALAH"
            else -> null
        }
    }
}
