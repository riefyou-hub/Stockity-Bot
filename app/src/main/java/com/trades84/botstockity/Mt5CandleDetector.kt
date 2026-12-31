package com.trades84.botstockity

/** Pembaca candle untuk chart MT5 berlatar gelap (candle teal/hijau dan merah). Kotlin murni. */
object Mt5CandleDetector {
    data class Result(
        val candles: List<DetectedCandle>,
        val top: Int = 0,
        val bottom: Int = 0,
        val axisX: Int = 0,
        val error: String? = null
    )

    private fun red(c: Int) = c shr 16 and 255
    private fun green(c: Int) = c shr 8 and 255
    private fun blue(c: Int) = c and 255

    /** Garis bingkai MT5: abu-abu netral. */
    private fun isGray(c: Int): Boolean {
        val r = red(c); val g = green(c); val b = blue(c)
        return r > 55 && maxOf(r, g, b) - minOf(r, g, b) < 28
    }

    /** 1 = naik (teal/hijau), 2 = turun (merah), 0 = bukan candle. */
    private fun kind(c: Int): Byte {
        val r = red(c); val g = green(c); val b = blue(c)
        return when {
            g > 45 && g - r > 16 && b * 4 < g * 5 -> 1
            r > 55 && r - g > 20 && r - b > 14 -> 2
            else -> 0
        }
    }

    fun detect(pixels: IntArray, width: Int, height: Int): Result {
        if (width < 100 || height < 100 || pixels.size < width * height) return Result(emptyList(), error = "Gambar tidak valid")
        fun px(x: Int, y: Int) = pixels[y * width + x]

        val frameRows = (height * 6 / 100 until height * 96 / 100).filter { y ->
            val samples = (0 until width * 8 / 10 step 2)
            samples.count { isGray(px(it, y)) } > samples.count() * 85 / 100
        }
        if (frameRows.size < 2) return Result(emptyList(), error = "Bingkai chart MT5 tidak ditemukan")
        val top = frameRows.first()
        val bottom = frameRows.last()
        if (bottom - top < height / 5) return Result(emptyList(), error = "Area chart MT5 terlalu kecil")

        val axis = (width / 2 until width).firstOrNull { x ->
            val samples = (top until bottom step 2)
            samples.count { isGray(px(x, it)) } > samples.count() * 7 / 10
        } ?: return Result(emptyList(), error = "Sumbu harga MT5 tidak ditemukan")

        val first = top + 2
        val rows = bottom - 2 - first
        val mask = Array(rows) { y -> ByteArray(axis) { x -> kind(px(x, first + y)) } }
        // Garis harga Bid/Ask membentang jauh lebih panjang daripada lebar satu candle.
        val longest = maxOf(60, width / 16)
        for (row in mask) {
            var x = 0
            while (x < axis) {
                if (row[x] == 0.toByte()) { x++; continue }
                val start = x
                while (x < axis && row[x] != 0.toByte()) x++
                if (x - start > longest) row.fill(0, start, x)
            }
        }

        // Warna dominan tiap kolom, lalu kolom berurutan sewarna digabung.
        val columnKind = IntArray(axis) { x ->
            var up = 0; var down = 0
            for (row in mask) if (row[x] == 1.toByte()) up++ else if (row[x] == 2.toByte()) down++
            if (up + down == 0) 0 else if (up >= down) 1 else 2
        }
        val runs = ArrayList<IntArray>()
        var x = 0
        while (x < axis) {
            val k = columnKind[x]
            if (k == 0) { x++; continue }
            val start = x
            while (x < axis && columnKind[x] == k) x++
            runs.add(intArrayOf(start, x - 1, k))
        }
        if (runs.isEmpty()) return Result(emptyList(), top, bottom, axis, "Candle tidak ditemukan")
        val widths = runs.map { it[1] - it[0] + 1 }.sorted()
        val typical = maxOf(1, widths[widths.size / 2])
        // Candle sewarna yang menempel (zoom kecil) dibagi rata.
        val groups = runs.flatMap { run ->
            val w = run[1] - run[0] + 1
            val parts = if (w > typical * 17 / 10 + 1) maxOf(1, (w + typical / 2) / (typical + 1)) else 1
            (0 until parts).map { i ->
                intArrayOf(run[0] + w * i / parts, run[0] + w * (i + 1) / parts - 1, run[2])
            }
        }

        val candles = groups.mapNotNull { group ->
            val left = group[0]; val right = group[1]; val k = group[2]
            val count = IntArray(rows) { y -> (left..right).count { mask[y][it] != 0.toByte() } }
            // Ambil potongan vertikal terpanjang agar teks atau ikon lain tidak ikut.
            var bestStart = -1; var bestEnd = -1; var start = -1; var end = -1
            for (y in 0 until rows) {
                if (count[y] == 0) continue
                if (start < 0 || y - end > 8) start = y
                end = y
                if (end - start > bestEnd - bestStart) { bestStart = start; bestEnd = end }
            }
            if (bestStart < 0) return@mapNotNull null
            val need = maxOf(1, ((right - left + 1) * 6 + 9) / 10)
            val body = (bestStart..bestEnd).filter { count[it] >= need }
            val middle = (bestStart + bestEnd) / 2
            val bodyTop = first + (body.firstOrNull() ?: middle)
            val bodyBottom = first + (body.lastOrNull() ?: middle)
            val highY = first + bestStart
            val lowY = first + bestEnd
            val up = k == 1
            DetectedCandle(
                centerX = (left + right) / 2f, leftX = left, rightX = right,
                direction = if (up) "hijau" else "merah",
                topY = highY, bottomY = lowY, bodyTopY = bodyTop, bodyBottomY = bodyBottom,
                openY = if (up) bodyBottom else bodyTop,
                closeY = if (up) bodyTop else bodyBottom,
                confidence = 1f,
                clipped = highY <= first + 1 || lowY >= first + rows - 2,
                temporary = false
            )
        }
        return Result(candles, top, bottom, axis)
    }
}
