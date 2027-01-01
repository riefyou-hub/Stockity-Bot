package com.trades84.botstockity

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityNodeInfo
import java.math.BigDecimal
import java.math.RoundingMode

/** Tahap uji: HANYA mengisi Lot, SL, dan TP di layar "Order Baru" MT5. Tidak menekan BUY/SELL. */
class Mt5OrderFormFiller(private val service: AccessibilityService) {
    private val pkg = "net.metaquotes.metatrader5"
    private val handler = Handler(Looper.getMainLooper())

    private fun root(): AccessibilityNodeInfo? =
        service.windows.mapNotNull { it.root }.firstOrNull { it.packageName?.toString() == pkg }

    private fun nodes(id: String): List<AccessibilityNodeInfo> =
        root()?.findAccessibilityNodeInfosByViewId("$pkg:id/$id").orEmpty().sortedBy {
            Rect().also { r -> it.getBoundsInScreen(r) }.left
        }

    private fun setText(node: AccessibilityNodeInfo, value: String) = node.performAction(
        AccessibilityNodeInfo.ACTION_SET_TEXT,
        Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
    )

    private fun number(node: AccessibilityNodeInfo?) =
        node?.text?.toString()?.replace(" ", "")?.toBigDecimalOrNull()

    private fun later(block: () -> Unit) { handler.postDelayed({ block() }, 500L) }

    fun fill(side: String, lot: Double, slPips: Int, tpPips: Int, done: (String) -> Unit) {
        if (nodes("button_buy").isEmpty() || nodes("price_edit").size != 2)
            return done("Buka layar Order Baru MT5 dulu")
        val symbol = nodes("left_title").firstOrNull()?.text?.toString()?.uppercase()
            ?: return done("Simbol tidak terbaca")
        val pip = BigDecimal(when {
            symbol.startsWith("XAUUSD") -> "0.1"
            Regex("^(EUR|GBP|AUD|NZD|USD|CAD|CHF)JPY").containsMatchIn(symbol) -> "0.01"
            Regex("^(EUR|GBP|AUD|NZD|USD|CAD|CHF)(USD|CAD|CHF|AUD|NZD|GBP)").containsMatchIn(symbol) -> "0.0001"
            else -> return done("Ukuran pip untuk $symbol belum diatur")
        })
        val lotText = BigDecimal.valueOf(lot).setScale(2, RoundingMode.HALF_UP)
        val amount = nodes("amount_edit").firstOrNull() ?: return done("Kolom Lot tidak ditemukan")
        setText(amount, lotText.toPlainString())
        later {
            if (number(nodes("amount_edit").firstOrNull())?.compareTo(lotText) != 0)
                return@later done("Lot gagal diisi, cek manual")
            val buy = side == "BUY"
            fillPrice(0, pip.multiply(BigDecimal(slPips)), if (buy) -1 else 1, done) { sl ->
                fillPrice(1, pip.multiply(BigDecimal(tpPips)), if (buy) 1 else -1, done) { tp ->
                    done("$side terisi: lot $lotText, SL $sl, TP $tp. Cek dulu, belum dikirim")
                }
            }
        }
    }

    /** Kosongkan kolom, tekan panah kanan agar MT5 mengisi harga saat ini, lalu geser sejauh [distance]. */
    private fun fillPrice(index: Int, distance: BigDecimal, sign: Int, fail: (String) -> Unit, next: (String) -> Unit) {
        val name = if (index == 0) "SL" else "TP"
        val field = nodes("price_edit").getOrNull(index) ?: return fail("Kolom $name hilang")
        setText(field, "")
        later {
            val arrow = nodes("forward").getOrNull(index) ?: return@later fail("Panah $name tidak ditemukan")
            arrow.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            later {
                val edit = nodes("price_edit").getOrNull(index)
                val base = number(edit)
                if (edit == null || base == null || base <= distance.multiply(BigDecimal(50))) {
                    edit?.let { setText(it, "") }
                    return@later fail("Harga untuk $name tidak terbaca, cek manual")
                }
                val target = base.add(distance.multiply(BigDecimal(sign))).setScale(base.scale(), RoundingMode.HALF_UP)
                setText(edit, target.toPlainString())
                later {
                    if (number(nodes("price_edit").getOrNull(index))?.compareTo(target) != 0) fail("$name gagal diisi, cek manual")
                    else next(target.toPlainString())
                }
            }
        }
    }
}
