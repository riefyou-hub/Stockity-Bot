package com.trades84.botstockity

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import android.widget.ImageView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.Locale
import java.util.regex.Pattern

/** Engine mandiri: capture, lifecycle, tampilan, dan penyimpanan terpisah dari panel Internal. */
class EngineAnalysisActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private lateinit var status: TextView
    private lateinit var marketView: TextView
    private lateinit var resultView: TextView
    private lateinit var capturePreview: ImageView
    private lateinit var scanButton: Button
    private var market = "--"
    private var payout = "--"
    private var readerStatus = "Menunggu pembacaan market dari Browser Stockity..."
    private var busy = false
    private val prefs by lazy { getSharedPreferences("engine_analysis_state", MODE_PRIVATE) }

    private val marketReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                InternalMarketActions.ACTION_MARKET -> {
                    market = intent.getStringExtra("market") ?: market
                    payout = intent.getStringExtra("payout") ?: payout
                    marketView.text = "$market  •  PAYOUT $payout"
                    readerStatus = "Market terbaca melalui " + (intent.getStringExtra("reader_source") ?: "reader")
                    status.text = readerStatus
                }
                InternalMarketActions.ACTION_STATUS -> {
                    readerStatus = intent.getStringExtra("status") ?: readerStatus
                    if (market == "--" || payout == "--") status.text = readerStatus
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.rgb(10, 17, 29)
        window.navigationBarColor = Color.rgb(10, 17, 29)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            setBackgroundColor(Color.rgb(10, 17, 29))
        }
        root.addView(text("ENGINE ANALISIS", 23, Color.rgb(35,205,220), true))
        root.addView(text("Pemindaian mandiri • Browser Stockity yang sama", 12, 0xff9baabe.toInt()))
        val marketPrefs = getSharedPreferences("engine_market_state", MODE_PRIVATE)
        market = marketPrefs.getString("market", "--") ?: "--"
        payout = marketPrefs.getString("payout", "--") ?: "--"
        val lastReadAt = marketPrefs.getLong("read_at", 0L)
        if (lastReadAt > 0L && System.currentTimeMillis() - lastReadAt < 15000L) readerStatus = "Market tersimpan dari pembacaan terbaru"
        marketView = text("$market  •  PAYOUT $payout", 14, Color.WHITE, true)
        marketView.setPadding(0, dp(18), 0, dp(12))
        root.addView(marketView)
        status = text(readerStatus, 12, 0xff9baabe.toInt())
        root.addView(status)
        root.addView(text("Build Engine: 4652dc5", 10, 0xff71869d.toInt()))
        scanButton = Button(this).apply {
            text = "SCAN ENGINE SEKARANG"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(0, 135, 170))
            setOnClickListener { runIndependentScan() }
        }
        root.addView(scanButton, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(14) })
        capturePreview = ImageView(this).apply { adjustViewBounds = true; scaleType = ImageView.ScaleType.FIT_CENTER; visibility = android.view.View.GONE }
        root.addView(capturePreview, LinearLayout.LayoutParams(-1, dp(150)).apply { topMargin = dp(10) })
        resultView = text(prefs.getString("last_result", "Belum ada hasil scan.") ?: "Belum ada hasil scan.", 13, Color.WHITE)
        resultView.setPadding(dp(12), dp(14), dp(12), dp(14))
        resultView.background = android.graphics.drawable.GradientDrawable().apply {
            setColor(Color.rgb(17,29,46)); cornerRadius = dp(14).toFloat()
            setStroke(dp(1), Color.rgb(43,61,82))
        }
        val scroll = ScrollView(this).apply { addView(resultView) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(14) })
        val bottomNav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(4), dp(5), dp(5))
            setBackgroundColor(Color.rgb(13, 23, 39))
            elevation = dp(10).toFloat()
        }
        val navLabels = listOf("BERANDA", "STOCKITY", "STRATEGI", "ENGINE", "RIWAYAT", "PENGATURAN")
        navLabels.forEachIndexed { index, title ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(2), dp(7), dp(2), dp(7))
                layoutParams = LinearLayout.LayoutParams(0, dp(62), 1f).apply {
                    setMargins(dp(1), 0, dp(1), 0)
                }
                val label = TextView(this@EngineAnalysisActivity).apply {
                    text = title
                    textSize = 8.5f
                    gravity = Gravity.CENTER
                    setTextColor(if (index == 3) Color.rgb(35,205,220) else 0xff9aaabd.toInt())
                }
                addView(label)
                setBackground(android.graphics.drawable.GradientDrawable().apply {
                    setColor(if (index == 3) Color.rgb(22,48,68) else Color.TRANSPARENT)
                    cornerRadius = dp(10).toFloat()
                })
                setOnClickListener {
                    if (index == 3) return@setOnClickListener
                    sendBroadcast(Intent(MainActivity.ACTION_ENGINE_NAVIGATE)
                        .setPackage(packageName)
                        .putExtra(MainActivity.EXTRA_ENGINE_PAGE, index))
                    finish()
                }
            }
            bottomNav.addView(item)
        }
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(10,17,29))
            addView(root, LinearLayout.LayoutParams(-1, 0, 1f))
            addView(bottomNav, LinearLayout.LayoutParams(-1, dp(70)))
        }
        setContentView(screen)
    }

    override fun onStart() {
        super.onStart()
        val saved = getSharedPreferences("engine_market_state", MODE_PRIVATE)
        market = saved.getString("market", market) ?: market
        payout = saved.getString("payout", payout) ?: payout
        marketView.text = "$market  •  PAYOUT $payout"
        val filter = IntentFilter().apply {
            addAction(InternalMarketActions.ACTION_MARKET)
            addAction(InternalMarketActions.ACTION_STATUS)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(marketReceiver, filter, RECEIVER_NOT_EXPORTED)
        else { @Suppress("DEPRECATION") registerReceiver(marketReceiver, filter) }
    }

    override fun onStop() {
        try { unregisterReceiver(marketReceiver) } catch (_: Exception) {}
        super.onStop()
    }

    private fun runIndependentScan() {
        if (busy) return
        busy = true
        scanButton.isEnabled = false
        status.text = "Meminta frame chart dari browser Stockity yang sama..."
        val requestId = EngineCaptureCoordinator.begin { result ->
            val bitmap = result.bitmap
            if (bitmap == null) {
                finishScan("GAGAL CAPTURE: " + (result.failure ?: "MainActivity tidak mengirim bitmap") +
                    if (result.diagnostics.isBlank()) "" else "\\n" + result.diagnostics)
            } else {
                val frame = EngineWebViewFrame(
                    bitmap = bitmap,
                    webViewWidth = bitmap.width,
                    webViewHeight = bitmap.height,
                    capturedHeight = bitmap.height,
                    elapsedMs = 0L,
                    method = "PixelCopy via MainActivity/InternalWebViewCapture",
                    webViewAttached = true,
                    webViewVisible = true,
                    webViewX = 0,
                    webViewY = 0,
                    layerType = android.view.View.LAYER_TYPE_HARDWARE,
                    hardwareAccelerated = true,
                    activityResumed = true,
                    diagnosticSnapshot = result.diagnostics
                )
                processCapturedFrame(frame)
            }
        }
        if (requestId == null) {
            finishScan("GAGAL CAPTURE: permintaan Engine lain masih aktif")
            return
        }
        try {
            startActivity(Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_ENGINE_CAPTURE_REQUEST
                putExtra(MainActivity.EXTRA_ENGINE_CAPTURE_REQUEST_ID, requestId)
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            })
        } catch (error: Exception) {
            EngineCaptureCoordinator.cancel(requestId,
                "Tidak dapat mengaktifkan browser Stockity: ${error.message ?: error.javaClass.simpleName}")
        }
    }

    private fun processCapturedFrame(frame: EngineWebViewFrame) {
        val bitmap = frame.bitmap
        val bands = countMiddleBandPixels(bitmap)
        val savedUri = saveCapture(bitmap)
        if (bands < 20) {
            showCaptureThumbnail(bitmap)
            finishScan("GAGAL CAPTURE: chart tidak tertangkap (metode " + frame.method + ")\\nPiksel candle pita 10-90%: " + bands +
                "\\nPNG: " + (savedUri ?: "gagal disimpan") + "\\n" + captureDiagnostics(frame))
            if (!bitmap.isRecycled) bitmap.recycle()
            return
        }
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { vision ->
                val timer = Regex("(?<!\\d)(?::[0-5]\\d|[0-5]?\\d:[0-5]\\d)(?!\\d)")
                    .findAll(vision.text).map { it.value }.lastOrNull()
                analyzeFrame(bitmap, timer, frame, bands, savedUri)
            }
            .addOnFailureListener { analyzeFrame(bitmap, null, frame, bands, savedUri) }
    }

    private fun analyzeFrame(bitmap: android.graphics.Bitmap, timer: String?, frame: EngineWebViewFrame, middleBandPixels: Int, savedUri: Uri?) {
        try {
            // Samakan sumber umur candle dengan mode Internal: jam perangkat.
            // OCR countdown (contoh :26) hanya bukti visual tambahan.
            val age = CandleAgeClock.ageSeconds(System.currentTimeMillis(), 60)
            val timerSource = if (timer != null) "OCR countdown + jam HP" else "jam HP (CandleAgeClock)"
            val timerDisplay = timer ?: "OCR countdown tidak terbaca"
            // Hitung warna candle pada bitmap sebelum deteksi.
            val sampleWidth = 120
            val sampleHeight = 100
            var vividPixels = 0
            var greenPixels = 0
            var redPixels = 0
            val hsv = FloatArray(3)
            // Sampling merata di seluruh bitmap, bukan hanya pojok kiri atas.
            for (sy in 0 until sampleHeight) for (sx in 0 until sampleWidth) {
                val x = (sx * (bitmap.width - 1) / (sampleWidth - 1)).coerceIn(0, bitmap.width - 1)
                val y = (sy * (bitmap.height - 1) / (sampleHeight - 1)).coerceIn(0, bitmap.height - 1)
                Color.colorToHSV(bitmap.getPixel(x, y), hsv)
                if (hsv[1] >= 0.12f && hsv[2] >= 0.16f) {
                    if (hsv[0] in 75f..165f) { greenPixels++; vividPixels++ }
                    else if (hsv[0] <= 22f || hsv[0] >= 338f) { redPixels++; vividPixels++ }
                }
            }
            val engineDetection = EngineCandleDetector.detect(bitmap, timer ?: "", null, null, "engine-independent", 60, age, false, minimumCandles = 16)
            // Read-only comparison on the identical bitmap; do not modify the Internal detector.
            val internalDetection = CandleDetector.detect(bitmap, timer ?: "", null, null, "engine-capture-compare", 60, age, true)
            val detection = if (engineDetection.candles.isEmpty() && internalDetection.candles.isNotEmpty()) internalDetection else engineDetection
            showCaptureThumbnail(internalDetection.annotated ?: engineDetection.annotated ?: bitmap)
            if (detection.candles.isEmpty()) {
                finishScan("GAGAL DETEKSI: piksel chart tertangkap, tetapi kedua detektor belum menemukan candle. Tidak ada sinyal WAIT 50/50 yang dibuat.")
                return
            }
            val factorCandles = detection.candles.filterNot { it.clippedTop || it.clippedBottom }
            val analysis = EngineMarketAnalysis.evaluate(
                factorCandles, timer != null, timer ?: "",
                EngineMarketAnalysis.Config(temporaryMinAgeSeconds = 45, candlePeriodSeconds = 60,
                    phoneCandleAgeSeconds = age, minimumCandles = 16)
            )
            val stage5b = Stage5BAnalysis.evaluate(factorCandles, analysis.atr,
                analysis.temporaryDecision.contains("ikut"))
            val candle = Stage5CAnalysis.candlestick(factorCandles, analysis.candleAgeSeconds, 45)
            val bollinger = Stage5CAnalysis.bollingerEma(factorCandles, analysis.candleAgeSeconds, 45)
            val internalBase = MarketAnalysis.evaluate(factorCandles, true, timer ?: "",
                MarketAnalysis.Config(temporaryMinAgeSeconds = 45, candlePeriodSeconds = 60,
                    phoneCandleAgeSeconds = age))
            val internalStage5b = Stage5BAnalysis.evaluate(factorCandles, internalBase.atr,
                internalBase.temporaryDecision.contains("ikut"))
            val internalCandle = Stage5CAnalysis.candlestick(factorCandles, age, 45)
            val internalBollinger = Stage5CAnalysis.bollingerEma(factorCandles, age, 45)
            val closeSeries = factorCandles.map { c -> -(c.closeYPrecise.takeIf { it.isFinite() } ?: c.closeY.toDouble()) }
            val bbWindow = closeSeries.takeLast(20)
            val bbMiddle = if (bbWindow.size == 20) bbWindow.average() else Double.NaN
            val bbDeviation = if (bbWindow.size == 20) kotlin.math.sqrt(bbWindow.sumOf { (it - bbMiddle) * (it - bbMiddle) } / 20.0) else Double.NaN
            val bbUpper = bbMiddle + 2.0 * bbDeviation
            val bbLower = bbMiddle - 2.0 * bbDeviation
            val bbPercentB = if (bbWindow.size == 20 && bbUpper != bbLower) (bbWindow.last() - bbLower) / (bbUpper - bbLower) else Double.NaN
            val internalStrengths = linkedMapOf(
                "Trend" to (internalBase.trend?.strength ?: 0.0),
                "Price Action" to internalStage5b.priceAction.strength,
                "Support / Resistance" to internalStage5b.supportResistance.strength,
                "Momentum" to (internalBase.momentum?.strength ?: 0.0),
                "Candlestick" to internalCandle.strength,
                "Bollinger + EMA" to internalBollinger.strength
            )
            val strengths = linkedMapOf(
                "Trend" to (analysis.trend?.strength ?: 0.0),
                "Price Action" to stage5b.priceAction.strength,
                "Support / Resistance" to stage5b.supportResistance.strength,
                "Momentum" to (analysis.momentum?.strength ?: 0.0),
                "Candlestick" to candle.strength,
                "Bollinger + EMA" to bollinger.strength
            )
            // Bollinger(20) baru ikut voting setelah tersedia 20 candle valid.
            val selected = listOf("Trend", "Price Action", "Support / Resistance", "Momentum", "Candlestick") +
                if (factorCandles.size >= 20) listOf("Bollinger + EMA") else emptyList()
            val directionDiff = strengths.map { (name, value) ->
                val internal = internalStrengths[name] ?: 0.0
                "$name Engine=${if (value > 0) "BUY" else if (value < 0) "SELL" else "NETRAL"} / Internal=${if (internal > 0) "BUY" else if (internal < 0) "SELL" else "NETRAL"}" +
                    if (value * internal < 0) " [BERLAWANAN]" else ""
            }.joinToString("\n")
            val factorDiagnostics = buildString {
                append("Trend: ${analysis.trendDiagnostics}; candle=${analysis.trendDiagnostics["candleCount"]}\n")
                append("Price Action: ${stage5b.diagnostics["priceAction"]}; candle=${stage5b.diagnostics["priceActionCandleCount"]}\n")
                append("Support/Resistance: zona=${stage5b.diagnostics["supportResistanceZones"]}; kandidat=${stage5b.diagnostics["supportResistanceCandidates"]}; candle=${stage5b.diagnostics["supportResistanceCandleCount"]}\n")
                append("Momentum: ${analysis.momentumDiagnostics}; candle=${analysis.momentumDiagnostics["candleCount"]}\n")
                append("Candlestick: pola=${candle.diagnostics["pattern"]}; konteks=${candle.diagnostics["context"]}; body/avg=${candle.diagnostics["bodyToAverage"]}; wick atas/bawah=${candle.diagnostics["upperWickToAverage"]}/${candle.diagnostics["lowerWickToAverage"]}; candle=${candle.diagnostics["candleCount"]}; ${candle.label}\n")
                append("Bollinger+EMA: mid=$bbMiddle; upper=$bbUpper; lower=$bbLower; %B=$bbPercentB; bandwidth=${bollinger.diagnostics["bandwidth"]}; EMA21=${bollinger.diagnostics["ema21"]}; candle=${bollinger.diagnostics["candleCount"]}; ${bollinger.label}; ${bollinger.detail}\n")
            }
            var decision = Stage6Engine.evaluateSelected(strengths, selected, analysis.filterPassed,
                (60 - age).coerceIn(0, 59), Stage6Engine.DEFAULT_SCORE_DIFFERENCE_POINTS,
                Stage6Engine.MIN_BUY_SECONDS)
            if (market == "--" || payout == "--") decision = decision.copy(signal = "WAIT", waitReason = "Market/payout belum terbaca")
            val report = buildString {
                append("HASIL: ${decision.signal}\n")
                append("Market: $market  |  Payout: $payout\n")
                append("Score: ${"%.3f".format(Locale.US, decision.score)}  |  BUY ${"%.1f".format(Locale.US, decision.buy)}%  |  SELL ${"%.1f".format(Locale.US, decision.sell)}%\n")
                append("Candle Engine: ${engineDetection.candles.size} | Detektor Internal: ${internalDetection.candles.size} | dipakai: ${if (detection === internalDetection) "Internal fallback" else "Engine"}\n")
                append("Valid untuk faktor: ${factorCandles.size}\n")
                append("Capture: ${bitmap.width}x${bitmap.height} | piksel candle warna: $vividPixels (hijau $greenPixels / merah $redPixels)\n")
                if (detection.error != null) append("Diagnostik detektor: ${detection.error}\n")
                append("Timer: ${timerDisplay} | umur candle: ${age} dtk | sumber: ${timerSource} | status: terbaca\n")
                append("Status transaksi: ${if (timer == null) "OCR countdown tidak terbaca; umur dari jam HP" else "countdown OCR terbaca"}\n")
                append("Filter struktur: ${analysis.filterReason}\n")
                if (decision.waitReason.isNotBlank()) append("Alasan WAIT: ${decision.waitReason}\n")
                append("\nFAKTOR\n")
                strengths.forEach { (name, value) -> append("$name: ${"%+.3f".format(Locale.US, value)}\n") }
                append("\nDETAIL NILAI MENTAH FAKTOR\n$factorDiagnostics")
                append("SILANG-PERIKSA ARAH ENGINE vs INTERNAL\n$directionDiff\n")
                append("\n${detection.validationLog()}")
            }
            prefs.edit().putString("last_result", report).putLong("last_scan_at", System.currentTimeMillis()).apply()
            resultView.text = report
            finishScan("Scan selesai.")
        } catch (error: Exception) {
            finishScan("GAGAL ANALISIS: ${error.message ?: error.javaClass.simpleName}")
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    private fun countMiddleBandPixels(bitmap: Bitmap): Int {
        val hsv = FloatArray(3)
        var count = 0
        val left = (bitmap.width * 0.03f).toInt().coerceAtLeast(0)
        val right = (bitmap.width * 0.97f).toInt().coerceAtMost(bitmap.width)
        val top = (bitmap.height * 0.10f).toInt()
        val bottom = (bitmap.height * 0.90f).toInt()
        val stepX = (bitmap.width / 240).coerceAtLeast(1)
        val stepY = (bitmap.height / 240).coerceAtLeast(1)
        for (y in top until bottom step stepY) for (x in left until right step stepX) {
            Color.colorToHSV(bitmap.getPixel(x, y), hsv)
            if (hsv[1] >= 0.35f && hsv[2] >= 0.25f &&
                (hsv[0] in 75f..165f || hsv[0] <= 22f || hsv[0] >= 338f)) count++
        }
        return count
    }

    private fun captureDiagnostics(frame: EngineWebViewFrame): String =
        frame.diagnosticSnapshot.ifBlank { "WebView attached=${frame.webViewAttached}, visible=${frame.webViewVisible}, ukuran=${frame.webViewWidth}x${frame.webViewHeight}" }

    private fun saveCapture(bitmap: Bitmap): Uri? {
        if (Build.VERSION.SDK_INT < 29) return null
        return try {
            val name = "engine_capture_${System.currentTimeMillis()}.png"
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/BotStockity")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            contentResolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            uri
        } catch (_: Exception) { null }
    }

    private fun showCaptureThumbnail(bitmap: Bitmap) {
        val preview = bitmap.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(preview)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.YELLOW; style = Paint.Style.STROKE; strokeWidth = (bitmap.width / 360f).coerceAtLeast(2f)
        }
        canvas.drawRect(RectF(0f, bitmap.height * 0.10f, bitmap.width.toFloat(), bitmap.height * 0.90f), paint)
        capturePreview.setImageBitmap(preview)
        capturePreview.visibility = android.view.View.VISIBLE
    }

    private fun finishScan(message: String) {
        handler.post {
            busy = false
            scanButton.isEnabled = true
            status.text = message
        }
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(0, dp(5), 0, dp(5))
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
    override fun onDestroy() { try { recognizer.close() } catch (_: Exception) {}; super.onDestroy() }
}
