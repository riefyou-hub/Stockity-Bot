package com.trades84.botstockity

import android.content.SharedPreferences

/** Pembelajaran bobot terpisah per platform. Bobot dihitung ulang setiap 20 hasil WIN/LOSS. */
object PlatformLearning {
    const val BATCH = 20
    private const val MAX_HISTORY = 200

    fun weights(prefs: SharedPreferences, platform: String): List<Double> =
        prefs.getString("${platform}_weights", null)?.split(",")?.mapNotNull { it.toDoubleOrNull() }
            ?.takeIf { it.size == 10 } ?: List(10) { 10.0 }

    /** Bobot sebelum pembelajaran terakhir, untuk menampilkan naik/turun. */
    fun previousWeights(prefs: SharedPreferences, platform: String): List<Double> =
        prefs.getString("${platform}_weights_lama", null)?.split(",")?.mapNotNull { it.toDoubleOrNull() }
            ?.takeIf { it.size == 10 } ?: List(10) { 10.0 }

    fun progress(prefs: SharedPreferences, platform: String) = prefs.getInt("${platform}_samples", 0) % BATCH

    /** Skor dan keputusan memakai bobot platform; daftar faktor asli tetap disimpan. */
    fun apply(signal: Mt5Analysis.Signal, weights: List<Double>, difference: Int): Mt5Analysis.Signal {
        val weighted = signal.factors.mapIndexed { i, f -> Mt5Analysis.Factor(f.name, f.strength * weights[i] / 10.0) }
        val (action, reason) = Mt5Analysis.decide(weighted, signal.filterPassed, difference)
        return signal.copy(action = action, note = reason, score = weighted.sumOf { it.strength } / weighted.size)
    }

    fun savePending(prefs: SharedPreferences, platform: String, signal: Mt5Analysis.Signal?) {
        val key = "${platform}_pending"
        if (signal == null || (signal.action != "BUY" && signal.action != "SELL")) prefs.edit().remove(key).apply()
        else prefs.edit().putString(key, signal.action + ";" + signal.factors.joinToString(",") { it.strength.toString() }).apply()
    }

    /** false bila tidak ada sinyal BUY/SELL yang menunggu hasil (mencegah hitungan ganda). */
    fun record(prefs: SharedPreferences, platform: String, win: Boolean): Boolean {
        val pending = prefs.getString("${platform}_pending", null) ?: return false
        val history = (prefs.getString("${platform}_history", "")!!.split("\n").filter { it.isNotBlank() } +
            "${if (win) "W" else "L"};$pending").takeLast(MAX_HISTORY)
        val samples = prefs.getInt("${platform}_samples", 0) + 1
        val edit = prefs.edit().remove("${platform}_pending").putInt("${platform}_samples", samples)
            .putString("${platform}_history", history.joinToString("\n"))
        if (samples % BATCH == 0) edit.putString("${platform}_weights_lama", weights(prefs, platform).joinToString(","))
            .putString("${platform}_weights", learn(history).joinToString(","))
        edit.apply()
        return true
    }

    private fun learn(history: List<String>): List<Double> {
        val raw = (0 until 10).map { i ->
            var correct = 8.0
            var total = 16.0
            history.forEach { row ->
                val part = row.split(";")
                val strength = part.getOrNull(2)?.split(",")?.getOrNull(i)?.toDoubleOrNull() ?: 0.0
                if (kotlin.math.abs(strength) > 0.000001) {
                    val agreed = (strength > 0) == (part[1] == "BUY")
                    if (agreed == (part[0] == "W")) correct += 1.0
                    total += 1.0
                }
            }
            (0.5 + (correct / total - 0.5) * 1.5).coerceIn(0.25, 0.75)
        }
        val mean = raw.average()
        val bounded = raw.map { (it / mean * 10.0).coerceIn(5.0, 18.0) }
        return bounded.map { it * 100.0 / bounded.sum() }
    }
}
