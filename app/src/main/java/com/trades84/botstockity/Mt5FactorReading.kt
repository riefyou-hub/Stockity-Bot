package com.trades84.botstockity

/** Hasil satu faktor, khusus panel MT5. */
data class Mt5FactorReading(
    val strength: Double, val label: String, val buy: Int, val sell: Int,
    val weight: Double, val detail: String
) { val impact: Double get() = strength * weight / 2.0 }
