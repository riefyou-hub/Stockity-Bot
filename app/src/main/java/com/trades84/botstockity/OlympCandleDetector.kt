package com.trades84.botstockity

import android.graphics.Bitmap
import android.graphics.Color

/** Pembaca candle chart Olymptrade (tema gelap, layar potret): hijau dan merah muda. */
object OlympCandleDetector {
    private fun color(c: Int): Int {
        val r = Color.red(c); val g = Color.green(c); val b = Color.blue(c)
        return when {
            g > 140 && r < 110 && g - r > 70 && b < 160 -> 1
            r > 200 && g < 135 && b in 56..164 && r - g > 90 -> -1
            else -> 0
        }
    }

    fun detect(image: Bitmap): List<DetectedCandle> {
        val w = image.width
        val pixels = IntArray(w * image.height)
        image.getPixels(pixels, 0, w, 0, 0, w, image.height)
        // Batas area chart: melewati bar sentimen di kiri, harga di kanan, menu atas dan bawah.
        val left = (w * .068f).toInt(); val right = (w * .82f).toInt()
        val top = (image.height * .153f).toInt(); val bottom = (image.height * .66f).toInt()
        val columns = IntArray(right - left) { i ->
            var green = 0; var red = 0
            for (y in top until bottom) when (color(pixels[y * w + left + i])) { 1 -> green++; -1 -> red++ }
            if (maxOf(green, red) < 3) 0 else if (green >= red) 1 else -1
        }
        val found = ArrayList<DetectedCandle>()
        var i = 0
        while (i < columns.size) {
            val kind = columns[i]
            var j = i
            while (j < columns.size && columns[j] == kind) j++
            // Run yang menempel di batas kiri adalah candle terpotong.
            if (kind != 0 && i > 0 && j - i >= 3) {
                val a = left + i; val b = left + j - 1
                var high = -1; var low = -1; var bodyTop = -1; var bodyBottom = -1
                var widest = 0; var widestY = 0
                for (y in top until bottom) {
                    var n = 0
                    for (x in a..b) if (color(pixels[y * w + x]) == kind) n++
                    if (n == 0) continue
                    if (high < 0) high = y
                    low = y
                    if (n > widest) { widest = n; widestY = y }
                    if (n >= (b - a + 1) * .6f) { if (bodyTop < 0) bodyTop = y; bodyBottom = y }
                }
                if (bodyTop < 0) { bodyTop = widestY; bodyBottom = widestY }
                found.add(DetectedCandle(
                    (a + b) / 2f, a, b, if (kind == 1) "hijau" else "merah", high, low, bodyTop, bodyBottom,
                    if (kind == 1) bodyBottom else bodyTop, if (kind == 1) bodyTop else bodyBottom,
                    1f, high <= top || low >= bottom - 1, false))
            }
            i = j
        }
        return found.mapIndexed { n, c -> c.copy(temporary = n == found.lastIndex) }
    }
}
