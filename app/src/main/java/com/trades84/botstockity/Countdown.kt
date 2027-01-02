package com.trades84.botstockity

import android.content.Context
import android.graphics.*
import android.view.View

/** Hitung mundur candle M1 berdasarkan jam HP. */
object Countdown {
    /** Candle berumur 45 detik ke atas ikut dianalisis. */
    const val INCLUDE_AGE = 45

    fun left(): Int = 60 - ((System.currentTimeMillis() / 1000) % 60).toInt()

    fun color(): Int = if (left() <= 60 - INCLUDE_AGE) Color.rgb(60, 240, 40) else Color.WHITE

    /** evaluate() membuang candle terakhir; gandakan supaya candle berjalan yang sudah tua ikut terhitung. */
    fun forAnalysis(candles: List<DetectedCandle>): List<DetectedCandle> =
        if (candles.isNotEmpty() && 60 - left() >= INCLUDE_AGE) candles + candles.last() else candles
}

class CountdownView(context: Context) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }

    override fun onDraw(c: Canvas) {
        p.color = Countdown.color()
        p.textSize = height * .42f
        c.drawText("${Countdown.left()}s", width / 2f, height / 2f + p.textSize * .35f, p)
        postInvalidateDelayed(250)
    }
}
