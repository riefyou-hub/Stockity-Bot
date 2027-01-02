package com.trades84.botstockity

import android.content.Context
import android.graphics.*
import android.os.Build
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets

/** Tab Scan satu layar (tanpa scroll), digambar pada koordinat desain 832 x 1766. */
class Mt5ScanPanelView(context: Context, private val s: State, private val onTap: (String) -> Unit) : View(context) {
    class State(
        val action: String?, val percent: Int?, val bars: Int, val pair: String, val tf: String,
        val trend: String, val factor: String, val marks: List<Int>, val scanning: Boolean,
        val total: Int, val wins: Int, val losses: Int, val connected: Boolean, val lastScan: String,
        val tab: String, val auto: Boolean, val lot: String, val sl: Int, val tpips: Int, val diff: Int,
        val minAligned: Int, val status: String, val note: String, val strengths: List<String>,
        val orders: List<String>, val preview: Bitmap?, val platform: String, val learn: String,
        val cancels: Int, val history: List<String>,
        val weights: List<Double>, val before: List<Double>, val autoScan: Boolean
    )

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hits = ArrayList<Pair<RectF, String>>()
    private var top0 = 0f
    private var sx = 1f
    private var sy = 1f
    private val cyan = Color.rgb(0, 220, 255)
    private val green = Color.rgb(60, 240, 40)
    private val red = Color.rgb(255, 40, 90)
    private val navy = Color.rgb(4, 20, 38)
    private val line = Color.rgb(0, 140, 200)
    private val white = Color.WHITE

    private var now = 0L
    private var pulse = 0f

    override fun onDraw(c: Canvas) {
        now = if (Anim.on) android.os.SystemClock.uptimeMillis() else 0L
        pulse = if (Anim.on) (.5 + .5 * kotlin.math.sin(now / 420.0)).toFloat() else .5f
        var bottom = 0f
        top0 = 0f
        if (Build.VERSION.SDK_INT >= 30) rootWindowInsets?.getInsets(WindowInsets.Type.systemBars())?.let {
            top0 = it.top.toFloat(); bottom = it.bottom.toFloat()
        }
        sx = width / 832f
        sy = (height - top0 - bottom) / 1766f
        hits.clear()
        c.drawColor(Color.rgb(2, 10, 22))
        c.save(); c.translate(0f, top0); c.scale(sx, sy); c.translate(0f, -72f)
        header(c); platforms(c)
        when (s.tab) {
            "Setting" -> { nav(c, 307f); setting(c) }
            "Log" -> { nav(c, 307f); log(c) }
            else -> { result(c); factors(c); scanButton(c); nav(c, 1163f); stats(c); record(c) }
        }
        footer(c)
        c.restore()
    }

    private fun box(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float, fill: Int, edge: Int, glow: Float = 8f) {
        val q = RectF(l, t, r, b)
        p.style = Paint.Style.FILL; p.color = fill; c.drawRoundRect(q, rad, rad, p)
        p.style = Paint.Style.STROKE; p.strokeWidth = 2.5f; p.color = edge
        // Bingkai yang disorot berdenyut seperti bernapas.
        p.setShadowLayer(if (glow >= 12f) glow * (.5f + pulse) else glow, 0f, 0f, edge); c.drawRoundRect(q, rad, rad, p); p.clearShadowLayer()
    }

    private fun text(c: Canvas, v: String, x: Float, y: Float, size: Float, color: Int = white, center: Boolean = false, max: Float = 0f) {
        p.style = Paint.Style.FILL; p.color = color; p.textSize = size
        p.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        p.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
        p.textScaleX = 1f
        val w = p.measureText(v)
        if (max > 0f && w > max) p.textScaleX = max / w
        c.drawText(v, x, y, p)
        p.textScaleX = 1f
    }

    /** Ikon garis pada bidang 24 x 24, diletakkan di tengah (x, y). */
    private fun icon(c: Canvas, kind: String, x: Float, y: Float, size: Float, color: Int) {
        c.save(); c.translate(x - size / 2, y - size / 2); c.scale(size / 24f, size / 24f)
        p.color = color; p.style = Paint.Style.STROKE; p.strokeWidth = 2.2f
        p.strokeCap = Paint.Cap.ROUND; p.strokeJoin = Paint.Join.ROUND
        p.setShadowLayer(3f, 0f, 0f, color)
        fun ln(a: Float, b: Float, d: Float, e: Float) = c.drawLine(a, b, d, e, p)
        fun poly(vararg v: Float) {
            val q = Path(); q.moveTo(v[0], v[1])
            for (i in 2 until v.size step 2) q.lineTo(v[i], v[i + 1])
            c.drawPath(q, p)
        }
        fun circle(a: Float, b: Float, r: Float) = c.drawCircle(a, b, r, p)
        fun rect(a: Float, b: Float, d: Float, e: Float) = c.drawRoundRect(RectF(a, b, d, e), 2f, 2f, p)
        when (kind) {
            "target" -> { circle(12f, 12f, 9f); circle(12f, 12f, 4f); ln(12f, 0f, 12f, 5f); ln(12f, 19f, 12f, 24f); ln(0f, 12f, 5f, 12f); ln(19f, 12f, 24f, 12f) }
            "info" -> { circle(12f, 12f, 10f); ln(12f, 11f, 12f, 17f); ln(12f, 7f, 12f, 7.2f) }
            "gear" -> { circle(12f, 12f, 7f); circle(12f, 12f, 3f); for (i in 0..7) { c.save(); c.rotate(i * 45f, 12f, 12f); ln(12f, 2f, 12f, 5f); c.restore() } }
            "minus" -> ln(4f, 12f, 20f, 12f)
            "layers" -> { poly(12f, 2f, 22f, 7f, 12f, 12f, 2f, 7f, 12f, 2f); poly(2f, 12f, 12f, 17f, 22f, 12f); poly(2f, 17f, 12f, 22f, 22f, 17f) }
            "candle" -> { p.strokeWidth = 1.8f; for ((i, a) in floatArrayOf(4f, 12f, 20f).withIndex()) { ln(a, 2f, a, 22f); p.style = Paint.Style.FILL; rect(a - 3f, 6f + i % 2 * 2, a + 3f, 17f); p.style = Paint.Style.STROKE } }
            "stockity" -> { p.strokeWidth = 4.5f; poly(20f, 4f, 9f, 4f, 6f, 10f, 17f, 14f, 15f, 20f, 3f, 20f) }
            "olymp" -> { p.strokeWidth = 4.5f; poly(3f, 21f, 12f, 3f, 21f, 21f); poly(8f, 18f, 12f, 12f, 16f, 18f) }
            "up" -> { poly(2f, 19f, 9f, 11f, 13f, 15f, 22f, 5f); poly(15f, 5f, 22f, 5f, 22f, 12f) }
            "down" -> { poly(2f, 5f, 9f, 13f, 13f, 9f, 22f, 19f); poly(15f, 19f, 22f, 19f, 22f, 12f) }
            "clock" -> { circle(12f, 12f, 10f); poly(12f, 6f, 12f, 12f, 17f, 12f) }
            "bars" -> { p.strokeWidth = 4f; ln(4f, 21f, 4f, 15f); ln(12f, 21f, 12f, 9f); ln(20f, 21f, 20f, 3f) }
            "server" -> { for (i in 0..2) { rect(2f, 2f + i * 7.5f, 22f, 7f + i * 7.5f); ln(6f, 4.5f + i * 7.5f, 7f, 4.5f + i * 7.5f) } }
            "gauge" -> { c.drawArc(RectF(2f, 4f, 22f, 24f), 160f, 220f, false, p); ln(12f, 14f, 17f, 9f) }
            "boll" -> { poly(2f, 18f, 8f, 8f, 14f, 12f, 22f, 3f); poly(2f, 22f, 8f, 14f, 14f, 18f, 22f, 9f) }
            "macd" -> { p.strokeWidth = 3.5f; for (i in 0..4) ln(3f + i * 4.5f, 21f, 3f + i * 4.5f, floatArrayOf(13f, 5f, 8f, 12f, 16f)[i]) }
            "cross2" -> { poly(2f, 6f, 7f, 7f, 17f, 17f, 22f, 18f); poly(2f, 18f, 7f, 17f, 17f, 7f, 22f, 6f) }
            "play" -> { p.style = Paint.Style.FILL; poly(5f, 2f, 22f, 12f, 5f, 22f, 5f, 2f) }
            "check" -> { p.strokeWidth = 4f; poly(3f, 13f, 9f, 19f, 21f, 5f) }
            "x" -> { circle(12f, 12f, 10f); ln(8f, 8f, 16f, 16f); ln(16f, 8f, 8f, 16f) }
            "clipboard" -> { rect(4f, 4f, 20f, 22f); rect(9f, 2f, 15f, 6f); ln(8f, 11f, 16f, 11f); ln(8f, 16f, 16f, 16f) }
            "trophy" -> { p.style = Paint.Style.FILL_AND_STROKE; poly(7f, 3f, 17f, 3f, 16f, 11f, 12f, 14f, 8f, 11f, 7f, 3f); rect(7f, 19f, 17f, 21f); ln(12f, 14f, 12f, 19f); p.style = Paint.Style.STROKE; poly(7f, 5f, 3f, 5f, 4f, 10f, 8f, 11f); poly(17f, 5f, 21f, 5f, 20f, 10f, 16f, 11f) }
            "percent" -> { circle(12f, 12f, 11f); ln(8f, 16f, 16f, 8f); circle(8.5f, 8.5f, 1.5f); circle(15.5f, 15.5f, 1.5f) }
            "reset" -> { c.drawArc(RectF(4f, 4f, 20f, 20f), 20f, 140f, false, p); c.drawArc(RectF(4f, 4f, 20f, 20f), 200f, 140f, false, p); poly(20f, 4f, 19f, 9f, 14f, 8f); poly(4f, 20f, 5f, 15f, 10f, 16f) }
            "edit" -> { poly(13f, 4f, 3f, 4f, 3f, 21f, 20f, 21f, 20f, 12f); poly(9f, 15f, 10f, 11f, 19f, 2f, 22f, 5f, 13f, 14f, 9f, 15f) }
            "calendar" -> { rect(2f, 4f, 21f, 21f); ln(2f, 9f, 21f, 9f); ln(7f, 2f, 7f, 6f); ln(16f, 2f, 16f, 6f); circle(17f, 17f, 5f) }
        }
        if (kind == "target" && Anim.on) {
            // Garis radar berputar.
            val angle = (now % 2400) * 360f / 2400f
            p.style = Paint.Style.STROKE; p.color = white; p.strokeWidth = 1.6f
            c.drawArc(RectF(3f, 3f, 21f, 21f), angle, 70f, false, p)
        }
        p.clearShadowLayer(); c.restore()
    }

    private fun hit(id: String, l: Float, t: Float, r: Float, b: Float) { hits.add(RectF(l, t, r, b) to id) }

    private fun header(c: Canvas) {
        box(c, 6f, 75f, 826f, 1833f, 46f, navy, cyan, 16f)
        icon(c, "target", 72f, 138f, 86f, cyan)
        text(c, "Universal Signal Scanner", 140f, 129f, 39f, max = 420f)
        text(c, "Scan & Analisis Multi-Platform", 140f, 167f, 25f, cyan, max = 400f)
        listOf("info" to 580f, "gear" to 661f, "minus" to 743f).forEach { (k, x) ->
            box(c, x, 102f, x + 64f, 165f, 16f, navy, cyan)
            icon(c, k, x + 32f, 133f, 36f, white); hit(k, x, 95f, x + 72f, 175f)
        }
    }

    private fun platforms(c: Canvas) {
        icon(c, "layers", 46f, 241f, 46f, cyan)
        text(c, "Pilih", 82f, 233f, 23f); text(c, "Platform :", 82f, 261f, 23f, max = 106f)
        fun chip(id: String, l: Float, r: Float) {
            val on = s.platform == id
            box(c, l, 202f, r, 280f, 18f, if (on) Color.rgb(0, 70, 100) else navy, if (on) cyan else line, if (on) 18f else 8f)
            hit("platform:$id", l, 202f, r, 280f)
        }
        chip("mt5", 198f, 380f); chip("stockity", 397f, 581f); chip("olymp", 598f, 810f)
        icon(c, "candle", 248f, 241f, 44f, green); text(c, "MT5", 290f, 252f, 31f)
        icon(c, "stockity", 437f, 241f, 40f, cyan); text(c, "Stockity", 466f, 251f, 28f, max = 104f)
        icon(c, "olymp", 637f, 241f, 46f, green); text(c, "Olymptrade", 668f, 250f, 25f, max = 132f)
    }

    private fun result(c: Canvas) {
        box(c, 19f, 307f, 813f, 591f, 26f, navy, cyan)
        icon(c, "target", 68f, 341f, 40f, cyan); text(c, "HASIL SCAN", 105f, 352f, 32f)
        val color = when (s.action) { "BUY" -> green; "SELL" -> red; else -> Color.GRAY }
        box(c, 48f, 384f, 315f, 465f, 40f, Color.argb(110, Color.red(color), Color.green(color), Color.blue(color)), color, 20f)
        icon(c, if (s.action == "SELL") "down" else if (s.action == "BUY") "up" else "minus", 117f, 424f, 55f, white)
        text(c, s.action ?: "—", 228f, 441f, 48f, center = true)
        text(c, "Kekuatan Sinyal:", 58f, 503f, 24f, max = 198f)
        text(c, s.percent?.let { "$it%" } ?: "—", 265f, 506f, 34f, color, max = 100f)
        for (i in 0..5) {
            p.style = Paint.Style.FILL; p.color = if (i < s.bars) color else Color.rgb(75, 92, 108)
            val x = 62f + i * 32f
            c.drawRoundRect(RectF(x, 550f - i * 5, x + 22f, 570f), 4f, 4f, p)
        }
        p.color = line; c.drawRect(392f, 332f, 395f, 566f, p)
        box(c, 422f, 336f, 791f, 562f, 22f, navy, cyan)
        val trendColor = when (s.action) { "BUY" -> green; "SELL" -> red; else -> white }
        listOf(Triple("layers", "Pair", s.pair), Triple("clock", "TF", s.tf), Triple("up", "Trend", s.trend), Triple("bars", "Faktor", s.factor))
            .forEachIndexed { i, (k, name, v) ->
                val y = 371f + i * 51f
                icon(c, k, 471f, y, 38f, cyan)
                text(c, name, 508f, y + 10f, 27f); text(c, ":", 607f, y + 10f, 27f)
                text(c, v, 630f, y + 10f, 28f, if (i == 2) trendColor else white, max = 150f)
            }
    }

    private fun factors(c: Canvas) {
        box(c, 19f, 611f, 813f, 1003f, 24f, navy, cyan)
        icon(c, "layers", 68f, 646f, 44f, cyan); text(c, "10 FAKTOR ANALISIS", 106f, 657f, 32f)
        box(c, 705f, 624f, 793f, 669f, 20f, Color.rgb(6, 35, 65), line)
        poly(c, 744f, 643f, 759f, 657f, 774f, 643f)
        val names = listOf("Trend", "Price Action", "Support / Resistance", "Momentum", "Candlestick",
            "Bollinger + EMA", "RSI (14)", "MACD (12,26,9)", "Stochastic (14,3,3)", "ADX (14)")
        val icons = listOf("bars", "candle", "server", "gauge", "candle", "boll", "gauge", "macd", "cross2", "bars")
        names.forEachIndexed { i, name ->
            val left = i < 5
            val x = if (left) 31f else 426f
            val r = if (left) 411f else 803f
            val y = 686f + (i % 5) * 62f
            box(c, x, y, r, y + 55f, 15f, navy, line, 5f)
            icon(c, icons[i], x + 43f, y + 28f, 38f, cyan)
            text(c, name, x + 82f, y + 37f, 25f, max = r - x - 135f)
            val m = s.marks.getOrElse(i) { 0 }
            icon(c, if (m > 0) "check" else if (m < 0) "x" else "minus", r - 29f, y + 28f, 32f,
                if (m > 0) green else if (m < 0) red else white)
        }
    }

    private fun poly(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        p.style = Paint.Style.STROKE; p.strokeWidth = 5f; p.color = cyan
        c.drawLine(x1, y1, x2, y2, p); c.drawLine(x2, y2, x3, y3, p)
    }

    private fun scanButton(c: Canvas) {
        p.style = Paint.Style.FILL; p.color = line
        val speed = if (s.scanning) 70.0 else 180.0
        for (col in 0..9) for (row in 0..4) {
            // Titik-titik bergelombang menjauhi tombol.
            val left = (.5 + .5 * kotlin.math.sin(now / speed + col * .7)).toFloat()
            val right = (.5 + .5 * kotlin.math.sin(now / speed - col * .7)).toFloat()
            c.drawCircle(27f + col * 8f, 1064f + row * 11f, 1f + 2.4f * left, p)
            c.drawCircle(733f + col * 8f, 1064f + row * 11f, 1f + 2.4f * right, p)
        }
        val q = RectF(109f, 1033f, 722f, 1136f)
        p.shader = LinearGradient(109f, 0f, 722f, 0f, intArrayOf(Color.rgb(0, 130, 210), Color.rgb(20, 55, 210), Color.rgb(110, 20, 210)), null, Shader.TileMode.CLAMP)
        c.drawRoundRect(q, 52f, 52f, p); p.shader = null
        box(c, q.left, q.top, q.right, q.bottom, 52f, Color.TRANSPARENT, cyan, 22f)
        // Kilau yang melintas di tombol SCAN.
        val period = if (s.scanning) 800L else 2600L
        val shine = q.left - 140f + (now % period) * (q.width() + 280f) / period
        c.save()
        c.clipPath(Path().apply { addRoundRect(q, 52f, 52f, Path.Direction.CW) })
        p.style = Paint.Style.FILL; p.color = white
        p.shader = LinearGradient(shine - 70f, 0f, shine + 70f, 0f, intArrayOf(0x00FFFFFF, 0x66FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
        if (Anim.on) c.drawRect(q, p)
        p.shader = null
        c.restore()
        icon(c, "target", 242f, 1084f, 72f, cyan)
        p.style = Paint.Style.FILL; p.color = cyan; c.drawRect(321f, 1053f, 324f, 1115f, p)
        icon(c, "play", 393f, 1084f, 50f, white)
        text(c, if (s.scanning) "SCAN…" else "SCAN", 437f, 1105f, 58f, max = 150f)
        text(c, "${Countdown.left()}s", 650f, 1103f, 50f, Countdown.color(), true)
        postInvalidateDelayed(if (Anim.on) 50L else 250L)
        hit("scan", q.left, q.top, q.right, q.bottom)
    }

    private fun nav(c: Canvas, y: Float) {
        listOf(Triple("target", "Scan", 19f), Triple("clipboard", "Log", 290f), Triple("gear", "Setting", 559f))
            .forEachIndexed { i, (k, name, x) ->
                val r = x + if (i == 2) 254f else 251f
                val on = name == s.tab || (name == "Scan" && s.tab == "Analisis")
                box(c, x, y, r, y + 107f, 18f, if (on) Color.rgb(0, 60, 80) else navy, if (on) cyan else line, if (on) 16f else 6f)
                icon(c, k, (x + r) / 2, y + 39f, 46f, if (on) cyan else white)
                text(c, name, (x + r) / 2, y + 90f, 29f, if (on) cyan else white, true)
                hit("tab:$name", x, y, r, y + 107f)
            }
    }

    private fun card(c: Canvas, title: String, kind: String, t: Float, b: Float) {
        box(c, 19f, t, 813f, b, 24f, navy, cyan)
        icon(c, kind, 66f, t + 37f, 40f, cyan); text(c, title, 105f, t + 48f, 31f, cyan)
    }

    private fun button(c: Canvas, id: String, label: String, l: Float, t: Float, r: Float, b: Float, fill: Int, edge: Int, size: Float = 30f) {
        box(c, l, t, r, b, 20f, fill, edge, 12f)
        text(c, label, (l + r) / 2, (t + b) / 2 + size * .35f, size, white, true, r - l - 16f)
        hit(id, l, t, r, b)
    }

    private fun exitButton(c: Canvas, t: Float) =
        button(c, "exit", "KELUAR PANEL", 19f, t, 813f, t + 95f, Color.rgb(150, 5, 45), red, 36f)

    private fun setting(c: Canvas) {
        val blue = Color.rgb(10, 45, 80)
        card(c, "KONTROL", "gear", 435f, 845f)
        text(c, "Auto Order (MT5)", 48f, 541f, 30f)
        box(c, 665f, 505f, 780f, 560f, 28f, if (s.auto) Color.rgb(10, 130, 30) else blue, if (s.auto) green else line)
        p.style = Paint.Style.FILL; p.color = white
        c.drawCircle(if (s.auto) 752f else 693f, 532.5f, 21f, p)
        text(c, if (s.auto) "ON" else "OFF", 600f, 542f, 28f, if (s.auto) green else white)
        hit("auto", 40f, 495f, 795f, 570f)
        listOf(Triple("lot", "Lot", s.lot), Triple("sl", "SL (pips)", "${s.sl}"), Triple("tp", "TP (pips)", "${s.tpips}"))
            .forEachIndexed { i, (k, name, v) ->
                val x = 40f + i * 254f
                text(c, name, x, 616f, 25f)
                box(c, x, 632f, x + 244f, 710f, 16f, blue, line, 4f)
                text(c, v, x + 56f, 682f, 32f, center = true, max = 100f)
                button(c, "$k-", "−", x + 112f, 638f, x + 174f, 704f, navy, line, 38f)
                button(c, "$k+", "+", x + 178f, 638f, x + 238f, 704f, navy, line, 38f)
            }
        button(c, "buy", "↗  BUY", 40f, 735f, 408f, 825f, Color.rgb(10, 140, 30), green, 40f)
        button(c, "sell", "↘  SELL", 424f, 735f, 792f, 825f, Color.rgb(170, 10, 45), red, 40f)

        card(c, "SETTING SINYAL", "bars", 870f, 1120f)
        text(c, "Selisih poin minimum (1–50)", 48f, 960f, 26f)
        listOf("-5", "-1").forEachIndexed { i, v -> button(c, "diff$v", v, 40f + i * 130f, 980f, 158f + i * 130f, 1050f, blue, line) }
        text(c, "${s.diff}", 416f, 1032f, 46f, cyan, true)
        listOf("+1", "+5").forEachIndexed { i, v -> button(c, "diff$v", v, 544f + i * 130f, 980f, 662f + i * 130f, 1050f, blue, line) }
        text(c, "Minimal faktor searah: ${s.minAligned} dari 10", 48f, 1095f, 24f)

        card(c, "ALAT & DIAGNOSTIK", "server", 1145f, 1455f)
        text(c, "Buka layar Order Baru di MT5 dulu.", 48f, 1232f, 24f)
        button(c, "dump", "Rekam layar MT5", 40f, 1255f, 792f, 1335f, blue, cyan)
        button(c, "fillBUY", "Isi form BUY", 40f, 1355f, 408f, 1435f, blue, green)
        button(c, "fillSELL", "Isi form SELL", 424f, 1355f, 792f, 1435f, blue, red)
        toggle(c, "autoscan", "Auto Scan", s.autoScan, 19f, 1485f, 408f)
        toggle(c, "anim", "Animasi", Anim.on, 424f, 1485f, 813f)
        text(c, "Auto Scan berjalan 15 detik sebelum candle berganti.", 416f, 1612f, 23f, Color.GRAY, true, 780f)
        exitButton(c, 1635f)
    }

    private fun toggle(c: Canvas, id: String, label: String, on: Boolean, l: Float, t: Float, r: Float) =
        button(c, id, "$label: ${if (on) "ON" else "OFF"}", l, t, r, t + 95f,
            if (on) Color.rgb(10, 130, 30) else Color.rgb(10, 45, 80), if (on) green else line, 32f)

    private fun wrap(c: Canvas, v: String, y: Float, lines: Int, color: Int = white) {
        p.textSize = 25f
        p.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        val out = ArrayList<String>()
        var row = ""
        for (word in v.split(" ")) {
            val next = if (row.isEmpty()) word else "$row $word"
            if (p.measureText(next) > 730f && row.isNotEmpty()) { out.add(row); row = word } else row = next
        }
        out.add(row)
        out.take(lines).forEachIndexed { i, t -> text(c, t, 48f, y + i * 34f, 25f, color, max = 735f) }
    }

    private fun log(c: Canvas) {
        card(c, "LOG SCAN ${if (s.platform == "olymp") "OLYMPTRADE" else s.platform.uppercase()}", "clipboard", 435f, 1075f)
        wrap(c, s.status, 525f, 2, cyan)
        val color = when (s.action) { "BUY" -> green; "SELL" -> red; else -> white }
        text(c, s.action ?: "Belum ada hasil", 48f, 607f, 38f, color)
        wrap(c, s.note, 650f, 2)
        val names = listOf("Trend", "Price Action", "Support / Resistance", "Momentum", "Candlestick",
            "Bollinger + EMA", "RSI (14)", "MACD (12,26,9)", "Stochastic (14,3,3)", "ADX (14)")
        text(c, "Faktor", 48f, 710f, 22f, cyan); text(c, "Nilai", 420f, 710f, 22f, cyan)
        text(c, "Bobot", 545f, 710f, 22f, cyan); text(c, "Perubahan", 665f, 710f, 22f, cyan, max = 130f)
        names.forEachIndexed { i, name ->
            val y = 744f + i * 31f
            val v = s.strengths.getOrElse(i) { "—" }
            text(c, name, 48f, y, 23f, max = 350f)
            text(c, v, 420f, y, 23f, if (v.startsWith("+0.000")) white else if (v.startsWith("+")) green else if (v.startsWith("-")) red else white)
            val weight = s.weights.getOrElse(i) { 10.0 }
            val change = weight - s.before.getOrElse(i) { 10.0 }
            text(c, "%.1f".format(java.util.Locale.US, weight), 545f, y, 23f)
            val mark = when { change >= .05 -> "▲ +"; change <= -.05 -> "▼ "; else -> "=" }
            val amount = if (kotlin.math.abs(change) < .05) "" else "%.1f".format(java.util.Locale.US, change)
            text(c, mark + amount, 665f, y, 23f, if (change >= .05) green else if (change <= -.05) red else Color.GRAY, max = 135f)
        }
        text(c, "Bobot awal 10.0 • ${s.learn} hasil menuju pembaruan", 48f, 1062f, 21f, Color.GRAY, max = 735f)
        card(c, "PREVIEW (ketuk untuk perbesar)", "target", 1095f, 1360f)
        val image = s.preview
        if (image == null || image.isRecycled) text(c, "Belum ada gambar", 416f, 1250f, 26f, Color.GRAY, true)
        else {
            val k = minOf(750f / image.width, 185f / image.height)
            val w = image.width * k
            val h = image.height * k
            c.drawBitmap(image, null, RectF(416f - w / 2, 1255f - h / 2, 416f + w / 2, 1255f + h / 2), p)
            hit("zoom", 19f, 1095f, 813f, 1360f)
        }
        card(c, "RIWAYAT HASIL", "edit", 1378f, 1610f)
        val rows = s.history.take(if (s.orders.isEmpty()) 5 else 3) + s.orders.take(2)
        if (rows.isEmpty()) text(c, "Belum ada hasil dicatat", 48f, 1465f, 25f, Color.GRAY)
        rows.take(5).forEachIndexed { i, t ->
            val color = when { t.endsWith("WIN") -> green; t.endsWith("LOSS") -> red; t.endsWith("BATAL") -> Color.YELLOW; else -> white }
            text(c, t, 48f, 1460f + i * 32f, 23f, color, max = 735f)
        }
        exitButton(c, 1630f)
    }

    private fun stats(c: Canvas) {
        box(c, 19f, 1291f, 813f, 1528f, 22f, navy, line)
        icon(c, "bars", 66f, 1325f, 38f, cyan); text(c, "STATISTIK ${if (s.platform == "olymp") "OLYMPTRADE" else s.platform.uppercase()} • ${s.learn}", 105f, 1336f, 30f, max = 535f)
        val purple = Color.rgb(165, 70, 255)
        box(c, 656f, 1303f, 803f, 1350f, 23f, Color.rgb(35, 15, 70), purple)
        icon(c, "reset", 693f, 1326f, 34f, white); text(c, "Reset", 722f, 1335f, 25f)
        hit("reset", 656f, 1298f, 803f, 1358f)
        val done = s.wins + s.losses
        val rate = if (done == 0) "0.0%" else "%.1f%%".format(java.util.Locale.US, s.wins * 100.0 / done)
        val cells = listOf(
            listOf("clipboard", "Total Sinyal", s.total.toString()), listOf("trophy", "Total Win", s.wins.toString()),
            listOf("x", "Total Loss", s.losses.toString()), listOf("minus", "Batal", s.cancels.toString()),
            listOf("percent", "Win Rate", rate))
        val fills = intArrayOf(Color.rgb(5, 35, 90), Color.rgb(5, 80, 15), Color.rgb(90, 5, 30), Color.rgb(80, 60, 0), Color.rgb(5, 35, 75))
        val edges = intArrayOf(Color.rgb(0, 150, 255), green, red, Color.rgb(255, 190, 0), cyan)
        cells.forEachIndexed { i, (k, name, v) ->
            val x = 27f + i * 157f
            box(c, x, 1364f, x + 150f, 1523f, 18f, fills[i], edges[i], 12f)
            icon(c, k, x + 75f, 1399f, 40f, if (i == 1 || i == 3) Color.YELLOW else if (i == 2) white else cyan)
            text(c, name, x + 75f, 1450f, 21f, center = true, max = 138f)
            text(c, v, x + 75f, 1500f, 40f, if (i == 4) cyan else white, true, 138f)
        }
    }

    private fun record(c: Canvas) {
        box(c, 19f, 1545f, 813f, 1735f, 22f, navy, line)
        icon(c, "edit", 66f, 1573f, 42f, white); text(c, "CATAT HASIL SINYAL", 105f, 1584f, 30f)
        val amber = Color.rgb(255, 190, 0)
        box(c, 38f, 1612f, 282f, 1721f, 24f, Color.rgb(10, 145, 25), green, 18f)
        icon(c, "trophy", 95f, 1666f, 52f, white); text(c, "WIN", 137f, 1682f, 44f)
        hit("win", 38f, 1612f, 282f, 1721f)
        box(c, 294f, 1612f, 538f, 1721f, 24f, Color.rgb(140, 100, 0), amber, 18f)
        icon(c, "minus", 340f, 1666f, 46f, white); text(c, "BATAL", 374f, 1682f, 44f, max = 150f)
        hit("batal", 294f, 1612f, 538f, 1721f)
        box(c, 550f, 1612f, 799f, 1721f, 24f, Color.rgb(170, 5, 50), red, 18f)
        icon(c, "x", 600f, 1666f, 50f, white); text(c, "LOSS", 640f, 1682f, 44f, max = 140f)
        hit("loss", 550f, 1612f, 799f, 1721f)
    }

    private fun footer(c: Canvas) {
        box(c, 19f, 1743f, 813f, 1816f, 26f, navy, line)
        icon(c, "server", 60f, 1780f, 38f, cyan); text(c, "Status Platform :", 88f, 1788f, 22f, max = 146f)
        box(c, 236f, 1756f, 317f, 1804f, 22f, navy, cyan)
        text(c, when (s.platform) { "mt5" -> "MT5"; "olymp" -> "OLY"; else -> "STK" }, 276f, 1789f, 26f, center = true)
        val color = if (s.connected) green else red
        p.style = Paint.Style.FILL; p.color = color; c.drawCircle(347f, 1780f, 9f + 3f * pulse, p)
        p.alpha = ((1f - (now % 1400) / 1400f) * 150).toInt()
        c.drawCircle(347f, 1780f, 11f + (now % 1400) / 100f, p)
        p.alpha = 255
        text(c, if (s.connected) "Terhubung" else "Terputus", 369f, 1788f, 23f, color, max = 122f)
        p.color = line; c.drawRect(507f, 1758f, 510f, 1802f, p)
        icon(c, "calendar", 555f, 1780f, 40f, cyan)
        text(c, "Scan Terakhir :", 585f, 1788f, 22f, max = 140f)
        text(c, s.lastScan, 732f, 1789f, 26f, max = 70f)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) {
            val x = e.x / sx
            val y = (e.y - top0) / sy + 72f
            val long = e.eventTime - e.downTime > 500
            hits.firstOrNull { it.first.contains(x, y) }?.let { performClick(); onTap(if (long) "long:${it.second}" else it.second) }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}
