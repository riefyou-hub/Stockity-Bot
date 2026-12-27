package com.trades84.botstockity

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Engine-only adaptive voting. It learns from outcome-labelled Engine scans,
 * never from Internal/External panel history.
 */
object AdaptiveFactorWeights {
    private const val HISTORY_KEY = "adaptive_engine_factor_history_v1"
    private const val PENDING_KEY = "adaptive_engine_pending_scan_v1"
    private const val MIN_TRAINING_SAMPLES = 20
    private const val MAX_HISTORY = 200
    private const val MIN_WEIGHT = 5.0
    private const val MAX_WEIGHT = 18.0

    data class Sample(val signal: String, val outcome: String, val strengths: List<Double>)

    fun savePending(prefs: SharedPreferences, signal: String, strengths: Map<String, Double>) {
        if (signal != "BUY" && signal != "SELL") {
            prefs.edit().remove(PENDING_KEY).apply()
            return
        }
        val json = JSONObject().put("signal", signal)
        Stage6Engine.ALL_FACTOR_NAMES.forEach { name ->
            val value = strengths[name] ?: 0.0
            json.put(name, value.takeIf { it.isFinite() }?.coerceIn(-1.0, 1.0) ?: 0.0)
        }
        prefs.edit().putString(PENDING_KEY, json.toString()).apply()
    }

    fun recordOutcome(prefs: SharedPreferences, outcomeInput: String): Map<String, Double> {
        val outcome = outcomeInput.uppercase()
        require(outcome in setOf("MENANG", "KALAH", "BATAL"))
        val pending = runCatching { JSONObject(prefs.getString(PENDING_KEY, null) ?: return currentWeights(prefs)) }.getOrNull()
            ?: return currentWeights(prefs)
        val signal = pending.optString("signal")
        if ((signal != "BUY" && signal != "SELL") || outcome == "BATAL") {
            prefs.edit().remove(PENDING_KEY).apply()
            return currentWeights(prefs)
        }
        val strengths = Stage6Engine.ALL_FACTOR_NAMES.map { pending.optDouble(it, 0.0).coerceIn(-1.0, 1.0) }
        val history = readHistory(prefs).toMutableList()
        history.add(Sample(signal, outcome, strengths))
        val bounded = history.takeLast(MAX_HISTORY)
        val array = JSONArray()
        bounded.forEach { sample ->
            val row = JSONObject().put("signal", sample.signal).put("outcome", sample.outcome)
                .put("strengths", JSONArray(sample.strengths))
            array.put(row)
        }
        prefs.edit().putString(HISTORY_KEY, array.toString()).remove(PENDING_KEY).apply()
        return calculateWeights(bounded)
    }

    fun currentWeights(prefs: SharedPreferences): Map<String, Double> =
        calculateWeights(readHistory(prefs))

    fun sampleCount(prefs: SharedPreferences): Int = readHistory(prefs).size

    fun hasPending(prefs: SharedPreferences): Boolean = prefs.contains(PENDING_KEY)

    fun evaluate(
        strengthsByName: Map<String, Double>,
        marketFilterPassed: Boolean,
        buySecondsRemaining: Int?,
        minimumDifferencePoints: Int,
        minimumBuySeconds: Int,
        prefs: SharedPreferences
    ): Stage6Result {
        val names = Stage6Engine.ALL_FACTOR_NAMES
        val strengths = names.map { (strengthsByName[it] ?: 0.0).coerceIn(-1.0, 1.0) }
        require(strengths.all { it.isFinite() })
        require(minimumDifferencePoints in 1..50)
        require(minimumBuySeconds in 0..59)
        val weights = currentWeights(prefs)
        val score = names.indices.sumOf { weights.getValue(names[it]) * strengths[it] } / 100.0
        val buy = 50.0 + score * 50.0
        val sell = 100.0 - buy
        val buyAligned = strengths.count { it > Stage6Engine.NEUTRAL_EPSILON }
        val sellAligned = strengths.count { it < -Stage6Engine.NEUTRAL_EPSILON }
        val minAligned = ceil(names.size * 2.0 / 3.0).toInt()
        val threshold = minimumDifferencePoints / 100.0
        val signal: String
        val reason: String
        when {
            !marketFilterPassed -> { signal = "WAIT"; reason = "Market Filter tidak Lolos" }
            buySecondsRemaining == null -> { signal = "WAIT"; reason = "Waktu beli tidak terbaca" }
            minimumBuySeconds > 0 && buySecondsRemaining < minimumBuySeconds ->
                { signal = "WAIT"; reason = "Sisa waktu beli < $minimumBuySeconds dtk (minimum $minimumBuySeconds dtk)" }
            score >= threshold && buyAligned < minAligned ->
                { signal = "WAIT"; reason = "Faktor searah BUY kurang dari $minAligned/10" }
            score <= -threshold && sellAligned < minAligned ->
                { signal = "WAIT"; reason = "Faktor searah SELL kurang dari $minAligned/10" }
            score >= threshold -> { signal = "BUY"; reason = "" }
            score <= -threshold -> { signal = "SELL"; reason = "" }
            else -> { signal = "WAIT"; reason = "Score belum mencapai ambang BUY/SELL (±${"%.2f".format(java.util.Locale.US, threshold)})" }
        }
        return Stage6Result(score, buy, sell, abs(buy - sell), signal, reason,
            buyAligned, sellAligned, buyAligned + sellAligned, weights)
    }

    private fun readHistory(prefs: SharedPreferences): List<Sample> {
        val raw = prefs.getString(HISTORY_KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val row = array.optJSONObject(index) ?: return@mapNotNull null
                val signal = row.optString("signal")
                val outcome = row.optString("outcome")
                val values = row.optJSONArray("strengths") ?: return@mapNotNull null
                if ((signal != "BUY" && signal != "SELL") || (outcome != "MENANG" && outcome != "KALAH") ||
                    values.length() != Stage6Engine.ALL_FACTOR_NAMES.size) return@mapNotNull null
                val strengths = (0 until values.length()).map { values.optDouble(it, 0.0) }
                Sample(signal, outcome, strengths)
            }
        }.getOrDefault(emptyList())
    }

    private fun calculateWeights(history: List<Sample>): Map<String, Double> {
        val names = Stage6Engine.ALL_FACTOR_NAMES
        if (history.size < MIN_TRAINING_SAMPLES) return names.associateWith { 10.0 }
        val raw = names.indices.map { factorIndex ->
            var correct = 8.0 // prior setara 8 hasil benar + 8 salah
            var total = 16.0
            history.forEach { sample ->
                val strength = sample.strengths.getOrElse(factorIndex) { 0.0 }
                if (abs(strength) > Stage6Engine.NEUTRAL_EPSILON) {
                    val factorAgreedWithSignal = if (sample.signal == "BUY") strength > 0 else strength < 0
                    val outcomeWasWin = sample.outcome == "MENANG"
                    if (factorAgreedWithSignal == outcomeWasWin) correct += 1.0
                    total += 1.0
                }
            }
            val accuracy = correct / total
            (0.5 + (accuracy - 0.5) * 1.5).coerceIn(0.25, 0.75)
        }
        val mean = raw.average().coerceAtLeast(1e-9)
        val normalized = raw.map { (it / mean * 10.0).coerceIn(MIN_WEIGHT, MAX_WEIGHT) }
        val normalizedTotal = normalized.sum()
        return names.indices.associate { names[it] to normalized[it] * 100.0 / normalizedTotal }
    }
}
