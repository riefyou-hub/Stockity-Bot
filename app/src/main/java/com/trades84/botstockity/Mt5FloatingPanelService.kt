package com.trades84.botstockity

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** Panel sinyal MT5: membaca layar lalu menghitung 10 faktor. Auto Order saat ini SIMULASI (belum mengklik MT5). */
class Mt5FloatingPanelService : Service() {
    private lateinit var wm: WindowManager
    private var panel: View? = null
    private var mode = FULL
    private var restoreMode = FULL
    private var tab = "Scan"
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var signal: Mt5Analysis.Signal? = null
    private var status = "Buka chart MT5, lalu tekan Scan"
    private var preview: android.graphics.Bitmap? = null
    private var scanning = false
    private var scanId = 0
    private var lastScan = "--:--"
    private var zoomed = false
    private var autoScan = false
    private val autoScanTick = Runnable {
        if (autoScan) {
            scan()
            if (!scanning) scheduleAutoScan(false)
        }
    }

    private fun toggleAutoScan() {
        if (autoScan) {
            stopAuto()
            status = "Auto Scan dimatikan"
            render()
            return
        }
        stopAuto()
        autoScan = true
        status = "Auto Scan aktif"
        // Panel diringkas supaya chart terlihat.
        mode = COMPACT
        render()
        scheduleAutoScan(false)
    }

    /** Detik ke-45 tiap menit. Setelah BUY/SELL dilewati satu menit supaya WIN/LOSS sempat dicatat. */
    private fun scheduleAutoScan(afterSignal: Boolean) {
        handler.removeCallbacks(autoScanTick)
        if (!autoScan) return
        val now = System.currentTimeMillis()
        var wait = (Countdown.INCLUDE_AGE * 1000L - now % 60_000L + 60_000L) % 60_000L
        if (wait < 2_000L) wait += 60_000L
        if (afterSignal) wait += 60_000L
        handler.postDelayed(autoScanTick, wait)
    }
    private var platform = "mt5"
    private var pair: String? = null
    private var timeframe: String? = null
    private var auto = false
    private val executor: Mt5OrderExecutor = Mt5DryRunExecutor()
    private var orderInFlight = false
    private val orderEvents = ArrayDeque<String>()
    private val autoTick = Runnable { scan() }
    private val recognizer by lazy {
        com.google.mlkit.vision.text.TextRecognition.getClient(
            com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private fun toggleAuto() {
        if (auto) {
            stopAuto()
            status = "Auto order dimatikan"
            render()
            return
        }
        if (Mt5ChartTitle.autoMinutes(timeframe) == null) {
            Toast.makeText(this, "Scan dulu sampai TF terbaca (M1 sampai H1).", Toast.LENGTH_LONG).show()
            return
        }
        stopAuto()
        auto = true
        status = "Auto order aktif • SIMULASI: belum mengirim order ke MT5"
        // Panel diringkas supaya chart tetap terbaca oleh scan berikutnya.
        restoreMode = COMPACT
        mode = COMPACT
        render()
        scheduleAuto()
    }

    private fun stopAuto() {
        auto = false
        handler.removeCallbacks(autoTick)
        autoScan = false
        handler.removeCallbacks(autoScanTick)
    }

    private fun scheduleAuto() {
        handler.removeCallbacks(autoTick)
        val minutes = Mt5ChartTitle.autoMinutes(timeframe) ?: return stopAuto()
        if (auto) handler.postDelayed(autoTick, Mt5ChartTitle.millisToNextScan(System.currentTimeMillis(), minutes))
    }

    private fun alertSignal() {
        runCatching {
            val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 90)
            tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP2, 500)
            handler.postDelayed({ tone.release() }, 800L)
        }
    }

    // --- rencana order (catatan untuk diisi sendiri di MT5) ---
    private fun lot() = settings().getInt("lot_x100", 1)
    private fun stopPips() = settings().getInt("sl_pips", 50)
    private fun targetPips() = settings().getInt("tp_pips", 100)
    private fun lotText() = "%.2f".format(java.util.Locale.US, lot() / 100.0)

    private fun adjustPlan(key: String, value: Int) {
        settings().edit().putInt(key, value).apply()
        render()
    }

    private fun openManual(side: String) {
        Toast.makeText(this, "Tekan $side di aplikasi MT5: lot ${lotText()}, SL ${stopPips()}, TP ${targetPips()} pips.",
            Toast.LENGTH_LONG).show()
        restoreMode = FULL
        mode = MIN
        render()
    }

    private fun settings() = getSharedPreferences("mt5_panel", MODE_PRIVATE)
    private fun difference() =
        settings().getInt("difference_points", Mt5Analysis.DEFAULT_DIFFERENCE).coerceIn(1, 50)

    private fun changeDifference(step: Int) {
        val value = (difference() + step).coerceIn(1, 50)
        settings().edit().putInt("difference_points", value).apply()
        signal = signal?.let { PlatformLearning.apply(it, PlatformLearning.weights(settings(), platform), value) }
        // Sinyal yang sudah dicatat WIN/LOSS tidak boleh menunggu hasil lagi.
        if (settings().contains("${platform}_pending")) PlatformLearning.savePending(settings(), platform, signal)
        render()
    }

    private fun settingCard() = col().apply {
        background = bg(CARD, 14, BORDER, 2)
        setPadding(dp(16), dp(14), dp(16), dp(18))
        addView(label("SETTING MT5", 18, CYAN, true))
        addView(label("Selisih poin minimum (1–50)", 14, WHITE).apply { setPadding(0, dp(14), 0, dp(6)) })
        addView(row().apply {
            listOf(-5, -1).forEach { step -> addView(controlStep("$step") { changeDifference(step) }) }
            addView(label("${difference()}", 24, WHITE, true).apply { gravity = Gravity.CENTER },
                LinearLayout.LayoutParams(0, dp(44), 1f))
            listOf(1, 5).forEach { step -> addView(controlStep("+$step") { changeDifference(step) }) }
        })
        addView(label("Minimal faktor searah: ${Mt5Analysis.MINIMUM_ALIGNED} dari 10", 14, WHITE).apply {
            setPadding(0, dp(14), 0, 0)
        })
        addView(label("Diagnostik: buka layar Order Baru di MT5, lalu tekan tombol ini.", 13, WHITE).apply {
            setPadding(0, dp(18), 0, dp(6))
        })
        addView(toolActionButton("Rekam layar MT5", "scan") { dumpScreen() }, LinearLayout.LayoutParams(-1, dp(52)))
        addView(label("Uji isi form (tidak menekan BUY/SELL). Buka Order Baru dulu.", 13, WHITE).apply {
            setPadding(0, dp(18), 0, dp(6))
        })
        listOf("BUY", "SELL").forEach { side ->
            addView(toolActionButton("Isi form $side", "scan") { fillForm(side) }, LinearLayout.LayoutParams(-1, dp(52)))
        }
    }

    private fun actionColor() = when (signal?.action) { "BUY" -> GREEN; "SELL" -> RED; else -> WHITE }

    private fun scan() {
        if (scanning) return
        val reader = StockityAccessibilityService.instance
        if (reader == null) {
            status = "Aktifkan dulu Accessibility (Pengaturan aplikasi)"
            render()
            return
        }
        scanning = true
        val id = ++scanId
        if (platform != "mt5") { scanDisplay(reader, id); return }
        // Android 14+ memotret jendela MT5 saja: panel tidak perlu dilepas, jadi tidak berkedip.
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            status = "Scan berjalan..."
            if (mode != MIN) render()
            capture(reader, id, hidden = false)
        } else hideAndCapture(reader, id)
    }

    private fun scanDisplay(reader: StockityAccessibilityService, id: Int) {
        val target = platform
        status = "Scan ${if (target == "olymp") "Olymptrade" else "Stockity"} berjalan..."
        // Android 11-13 memotret seluruh layar, jadi panel dilepas sesaat.
        val hide = android.os.Build.VERSION.SDK_INT < 34
        if (hide) { panel?.let { runCatching { wm.removeView(it) } }; panel = null }
        else if (mode != MIN) render()
        handler.postDelayed({
            val onShot = { bitmap: android.graphics.Bitmap?, error: String? ->
                if (bitmap == null) finishScan(id, null, error ?: "Tangkapan kosong", null)
                else Thread {
                    val outcome = runCatching { if (target == "olymp") analyzeOlymp(bitmap) else analyzeStockity(bitmap) }.getOrNull()
                    val market = runCatching { if (target == "olymp") readOlympMarket(bitmap) else readStockityMarket(bitmap) }.getOrNull()
                    handler.post {
                        if (id == scanId) {
                            pair = market
                            timeframe = "M1"
                            finishScan(id, outcome?.first, outcome?.second ?: "Gagal menganalisis gambar", outcome?.third)
                        }
                    }
                }.start()
            }
            if (id == scanId) {
                if (target == "olymp") captureOlymp(reader, id, onShot)
                else reader.captureDisplay({ }) { bitmap, error, _ -> onShot(bitmap, error) }
            }
        }, if (hide) 450L else 0L)
    }

    /** Tanpa kedip di Android 14+; panel hanya dilepas bila jendela Olymptrade tidak bisa dipotret. */
    private fun captureOlymp(reader: StockityAccessibilityService, id: Int, done: (android.graphics.Bitmap?, String?) -> Unit) {
        if (android.os.Build.VERSION.SDK_INT < 34) { reader.captureScreen(done); return }
        // Panel dibuat tembus sentuh sesaat (tampilan tetap) agar jendela di belakangnya terdaftar.
        setPanelTouchable(false)
        handler.postDelayed({
            if (id == scanId) reader.captureAppWindow { bitmap, _ ->
                setPanelTouchable(true)
                if (bitmap != null) done(bitmap, null)
                else if (id == scanId) {
                    panel?.let { runCatching { wm.removeView(it) } }; panel = null
                    handler.postDelayed({ if (id == scanId) reader.captureScreen(done) }, 450L)
                }
            } else setPanelTouchable(true)
        }, 300L)
    }

    private fun setPanelTouchable(touchable: Boolean) {
        val host = panel ?: return
        val params = host.layoutParams as? WindowManager.LayoutParams ?: return
        val flag = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        params.flags = if (touchable) params.flags and flag.inv() else params.flags or flag
        runCatching { wm.updateViewLayout(host, params) }
    }

    /** Memakai detektor candle Stockity yang sudah ada; chart Stockity harus pada timeframe 1m. */
    private fun analyzeStockity(bitmap: android.graphics.Bitmap): Triple<Mt5Analysis.Signal?, String, android.graphics.Bitmap?> {
        val age = java.util.Calendar.getInstance().get(java.util.Calendar.SECOND)
        val found = CandleDetector.detect(bitmap, "", null, null, "proporsi", 60, age, true)
        found.error?.let { return Triple(null, it, null) }
        val used = Countdown.forAnalysis(found.candles)
        val result = Mt5Analysis.evaluate(used, difference())
        val text = if (result == null) "Candle kurang: ${found.candles.size} terbaca, butuh ${Mt5Analysis.MINIMUM_CANDLES + 1}. Perkecil chart."
            else "Scan Stockity • ${result.candleCount} candle${if (used.size > found.candles.size) " (termasuk berjalan)" else " tutup"}"
        return Triple(result, text, Mt5Preview.numbered(bitmap, used))
    }

    private fun readStockityMarket(bitmap: android.graphics.Bitmap): String? {
        val crop = android.graphics.Bitmap.createBitmap(bitmap, 0, bitmap.height * 11 / 100, bitmap.width * 7 / 10, bitmap.height * 7 / 100)
        val task = recognizer.process(com.google.mlkit.vision.common.InputImage.fromBitmap(crop, 0))
        val text = com.google.android.gms.tasks.Tasks.await(task, 3, java.util.concurrent.TimeUnit.SECONDS).text
        return text.lines().firstOrNull { it.contains("%") }?.replace(Regex("\\d+\\s*%.*"), "")?.trim(' ', '+')
            // Ikon market di kiri nama sering terbaca OCR sebagai angka atau satu huruf.
            ?.replace(Regex("^(?:(?:[^A-Za-z\\s]+|\\S)\\s+)+"), "")?.takeIf { it.length >= 3 }
    }

    /** Chart Olymptrade harus pada timeframe 1m. */
    private fun analyzeOlymp(bitmap: android.graphics.Bitmap): Triple<Mt5Analysis.Signal?, String, android.graphics.Bitmap?> {
        val candles = OlympCandleDetector.detect(bitmap)
        val used = Countdown.forAnalysis(candles)
        val result = Mt5Analysis.evaluate(used, difference())
        val text = if (result == null) "Candle kurang: ${candles.size} terbaca, butuh ${Mt5Analysis.MINIMUM_CANDLES + 1}. Perkecil chart."
            else "Scan Olymptrade • ${result.candleCount} candle${if (used.size > candles.size) " (termasuk berjalan)" else " tutup"}"
        return Triple(result, text, Mt5Preview.numbered(bitmap, used))
    }

    /** Nama market ada di baris pilihan aset, tepat di bawah chart. */
    private fun readOlympMarket(bitmap: android.graphics.Bitmap): String? {
        val crop = android.graphics.Bitmap.createBitmap(bitmap, bitmap.width * 14 / 100, bitmap.height * 665 / 1000,
            bitmap.width * 47 / 100, bitmap.height * 5 / 100)
        val task = recognizer.process(com.google.mlkit.vision.common.InputImage.fromBitmap(crop, 0))
        val text = com.google.android.gms.tasks.Tasks.await(task, 3, java.util.concurrent.TimeUnit.SECONDS).text
        return text.lines().map { it.trim() }.maxByOrNull { line -> line.count { it.isLetter() } }?.takeIf { it.length >= 3 }
    }

    private fun selectPlatform(name: String) {
        if (name == platform) return
        stopAuto()
        scanId++
        scanning = false
        platform = name
        signal = null
        preview = null
        pair = null
        timeframe = null
        lastScan = "--:--"
        status = when (name) { "stockity" -> "Buka chart Stockity 1m, lalu tekan Scan"; "olymp" -> "Buka chart Olymptrade 1m, lalu tekan Scan"; else -> "Buka chart MT5, lalu tekan Scan" }
        render()
    }

    /** Cara lama (berkedip): hanya untuk Android < 14, atau cadangan bila jendela MT5 tidak ditemukan. */
    private fun hideAndCapture(reader: StockityAccessibilityService, id: Int) {
        panel?.let { runCatching { wm.removeView(it) } }
        panel = null
        handler.postDelayed({ capture(reader, id, hidden = true) }, 450L)
    }

    private fun capture(reader: StockityAccessibilityService, id: Int, hidden: Boolean) {
        reader.captureMt5 { bitmap, error ->
            if (bitmap == null) {
                if (!hidden && mode == FULL && id == scanId) hideAndCapture(reader, id)
                else finishScan(id, null, error ?: "Tangkapan kosong", null)
            } else Thread {
                val outcome = runCatching { analyzeBitmap(bitmap) }
                readTitle(bitmap)
                handler.post {
                    val value = outcome.getOrNull()
                    if (value == null) finishScan(id, null, "Gagal menganalisis gambar", null)
                    else finishScan(id, value.first, value.second, value.third)
                }
            }.start()
        }
    }

    /** Dipanggil di thread latar. Judul chart berada di kiri atas, di bawah toolbar. */
    private fun readTitle(bitmap: android.graphics.Bitmap) {
        val title = runCatching {
            val found = IntArray(bitmap.width * bitmap.height).also {
                bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            }.let { Mt5CandleDetector.detect(it, bitmap.width, bitmap.height) }
            if (found.error != null) return
            val height = (bitmap.height / 14).coerceAtMost(bitmap.height - found.top)
            val crop = android.graphics.Bitmap.createBitmap(bitmap, 0, found.top, bitmap.width * 6 / 10, height)
            val large = android.graphics.Bitmap.createScaledBitmap(crop, crop.width * 2, crop.height * 2, true)
            val task = recognizer.process(com.google.mlkit.vision.common.InputImage.fromBitmap(large, 0))
            Mt5ChartTitle.parse(com.google.android.gms.tasks.Tasks.await(task, 3, java.util.concurrent.TimeUnit.SECONDS).text)
        }.getOrNull() ?: return
        handler.post {
            pair = title.pair ?: pair
            timeframe = title.timeframe ?: timeframe
        }
    }

    private fun analyzeBitmap(bitmap: android.graphics.Bitmap): Triple<Mt5Analysis.Signal?, String, android.graphics.Bitmap?> {
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val found = Mt5CandleDetector.detect(pixels, bitmap.width, bitmap.height)
        found.error?.let { return Triple(null, it, null) }

        val copy = bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(copy)
        val box = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.YELLOW }
        found.candles.forEach {
            canvas.drawRect(it.leftX.toFloat(), it.topY.toFloat(), it.rightX + 1f, it.bottomY + 1f, box)
        }
        val cropped = android.graphics.Bitmap.createBitmap(copy, 0, found.top,
            (found.axisX + 1).coerceAtMost(copy.width), (found.bottom - found.top).coerceAtLeast(1))

        // Aturan 45 detik hanya untuk chart M1.
        val used = if (timeframe == "M1") Countdown.forAnalysis(found.candles) else found.candles
        val result = Mt5Analysis.evaluate(used, difference())
        val text = if (result == null) {
            "Candle kurang: ${found.candles.size} terbaca, butuh ${Mt5Analysis.MINIMUM_CANDLES + 1}"
        } else {
            val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
            "Scan $time • ${result.candleCount} candle${if (used.size > found.candles.size) " (termasuk berjalan)" else " tutup"}"
        }
        return Triple(result, text, if (result == null) cropped else Mt5Preview.numbered(bitmap, used))
    }

    private fun finishScan(id: Int, result: Mt5Analysis.Signal?, message: String, image: android.graphics.Bitmap?) {
        if (id != scanId) return
        scanning = false
        lastScan = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date())
        val learned = result?.let { PlatformLearning.apply(it, PlatformLearning.weights(settings(), platform), difference()) }
        signal = learned
        PlatformLearning.savePending(settings(), platform, learned)
        val totalKey = "${platform}_total_scan"
        // Hanya sinyal BUY/SELL yang dihitung; WAIT dan scan gagal tidak.
        if (learned?.action == "BUY" || learned?.action == "SELL")
            settings().edit().putInt(totalKey, settings().getInt(totalKey, 0) + 1).apply()
        status = message
        // Scan gagal tidak boleh diam: tampilkan alasannya.
        if (result == null) Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        preview = image
        if (autoScan) {
            val found = learned?.action == "BUY" || learned?.action == "SELL"
            if (found) alertSignal()
            scheduleAutoScan(found)
        }
        if (auto) {
            if (learned?.action == "BUY" || learned?.action == "SELL") alertSignal()
            maybeAutoOrder(learned)
            scheduleAuto()
        }
        render()
    }

    private fun noteOrder(text: String) {
        val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        orderEvents.addFirst("$time $text")
        while (orderEvents.size > 30) orderEvents.removeLast()
        status = text
    }

    private fun autoOrderState() = Mt5AutoOrderGuard.State(
        lastCandleKey = settings().getString("ao_last_key", null),
        lastCandleOpenMs = settings().getLong("ao_last_open", 0L),
        day = settings().getString("ao_day", "") ?: "",
        ordersToday = settings().getInt("ao_count", 0),
        inFlight = orderInFlight
    )

    /** Dipanggil setelah scan otomatis: paling banyak satu order per candle, lalu dikirim ke pelaksana order. */
    private fun maybeAutoOrder(result: Mt5Analysis.Signal?) {
        val minutes = Mt5ChartTitle.autoMinutes(timeframe) ?: return
        val side = result?.action
        val now = System.currentTimeMillis()
        val day = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(now))
        when (val decision = Mt5AutoOrderGuard.decide(side, pair, minutes, now, day, autoOrderState())) {
            is Mt5AutoOrderGuard.Decision.Skip -> {
                if (side == "BUY" || side == "SELL") noteOrder("LEWAT $side: ${decision.reason}")
            }
            is Mt5AutoOrderGuard.Decision.Go -> {
                val sent = Mt5AutoOrderGuard.markSent(autoOrderState(), decision, day)
                // Disimpan DULU sebelum order dikirim: jika aplikasi mati di tengah jalan, candle ini tidak diulang.
                settings().edit()
                    .putString("ao_last_key", sent.lastCandleKey)
                    .putLong("ao_last_open", sent.lastCandleOpenMs)
                    .putString("ao_day", sent.day)
                    .putInt("ao_count", sent.ordersToday)
                    .commit()
                orderInFlight = true
                executor.execute(
                    Mt5OrderExecutor.Request(decision.side, pair ?: "", lot() / 100.0, stopPips(), targetPips())
                ) { outcome, message ->
                    orderInFlight = false
                    noteOrder(message)
                    if (outcome == Mt5OrderExecutor.Outcome.UNKNOWN) {
                        stopAuto()
                        noteOrder("Auto order dihentikan: hasil order tidak pasti, cek MT5 manual")
                    }
                }
            }
        }
    }

    /** Panel diperkecil dulu agar layar Order Baru terbaca, lalu kolom diisi. */
    private fun fillForm(side: String) {
        val service = StockityAccessibilityService.instance
        if (service == null) {
            Toast.makeText(this, "Aktifkan dulu Accessibility (Pengaturan aplikasi)", Toast.LENGTH_LONG).show()
            return
        }
        restoreMode = FULL
        mode = MIN
        render()
        android.os.Handler(mainLooper).postDelayed({
            Mt5OrderFormFiller(service).fill(side, lot() / 100.0, stopPips(), targetPips()) { message ->
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        }, 600L)
    }

    /** Menyalin susunan layar MT5 ke clipboard untuk diagnostik. Hanya membaca. */
    private fun dumpScreen() {
        val service = StockityAccessibilityService.instance
        if (service == null) {
            Toast.makeText(this, "Aktifkan dulu Accessibility (Pengaturan aplikasi)", Toast.LENGTH_LONG).show()
            return
        }
        val text = Mt5NodeDump.dump(service)
        runCatching { java.io.File(filesDir, "mt5_node_dump.txt").writeText(text) }
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("mt5-node-dump", text))
        Toast.makeText(this, "Tersalin (${text.length} karakter). Tempel di chat.", Toast.LENGTH_LONG).show()
    }

    private fun stopScan() {
        stopAuto()
        scanId++
        scanning = false
        signal = null
        preview = null
        status = "Hasil dihapus. Tekan Scan untuk membaca ulang"
        render()
    }

    override fun onCreate() { super.onCreate(); wm = getSystemService(WINDOW_SERVICE) as WindowManager }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        mode = intent?.getIntExtra(EXTRA_MODE, mode) ?: mode
        render()
        return START_NOT_STICKY
    }

    private fun render() {
        Anim.on = settings().getBoolean("animasi", true)
        val v = when (mode) { MIN -> bubble(); COMPACT -> compact(); else -> full() }
        val p = WindowManager.LayoutParams(
            if (mode == FULL) -1 else if (mode == COMPACT) dp(300) else dp(76),
            if (mode == FULL) -1 else if (mode == COMPACT) dp(48) else dp(76),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            val screen = resources.displayMetrics
            // Posisi compact dan minim disimpan sendiri-sendiri, hasil geseran pengguna.
            x = if (mode == FULL) 0 else settings().getInt("panel_x_$mode",
                if (mode == MIN) (screen.widthPixels - dp(88)).coerceAtLeast(dp(8)) else dp(12))
                .coerceIn(0, (screen.widthPixels - width).coerceAtLeast(0))
            y = if (mode == FULL) 0 else settings().getInt("panel_y_$mode", dp(80))
                .coerceIn(0, (screen.heightPixels - height).coerceAtLeast(0))
        }
        runCatching {
            val host = panel as? android.widget.FrameLayout
            if (host == null) {
                val created = android.widget.FrameLayout(this)
                created.addView(v, android.widget.FrameLayout.LayoutParams(-1, -1))
                wm.addView(created, p)
                panel = created
            } else {
                host.removeAllViews()
                host.addView(v, android.widget.FrameLayout.LayoutParams(-1, -1))
                wm.updateViewLayout(host, p)
            }
        }.onFailure {
            Toast.makeText(this, "Izinkan tampil di atas aplikasi lain untuk panel MT5", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    private fun bubble() = Mt5TargetIcon(this, true).apply {
        contentDescription = "Panel minim — buka mode compact"
        setOnClickListener { mode = COMPACT; render() }
        drag()
    }

    private inner class MiniBubble : View(this@Mt5FloatingPanelService) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = minOf(width, height).toFloat()
            val cx = width / 2f
            val cy = height / 2f

            // Circular dark badge and cyan outline from the approved MT5 reference.
            p.shader = null
            p.style = Paint.Style.FILL
            p.color = DARK
            canvas.drawCircle(cx, cy, d * .485f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = d * .022f
            p.color = CYAN
            canvas.drawCircle(cx, cy, d * .485f, p)

            // Five glossy MT5 petals, arranged and proportioned like the reference artwork.
            val petals = listOf(
                Triple(-.015f, -.235f, Color.rgb(0, 196, 111)),  // green, top
                Triple(.225f, -.045f, Color.rgb(255, 171, 0)),   // amber, upper-right
                Triple(.155f, .205f, Color.rgb(0, 139, 224)),    // blue, lower-right
                Triple(-.105f, .235f, Color.rgb(0, 112, 202)),   // deep blue, bottom
                Triple(-.245f, .105f, Color.rgb(255, 204, 0))    // yellow, left
            )
            val radius = d * .145f
            petals.forEach { (ox, oy, color) ->
                val x = cx + ox * d
                val y = cy + oy * d
                p.style = Paint.Style.FILL
                p.color = color
                canvas.drawCircle(x, y, radius, p)
                p.color = Color.argb(72, 255, 255, 255)
                canvas.drawCircle(x - radius * .28f, y - radius * .38f, radius * .34f, p)
            }

            // White center disc and the dark numeral 5.
            p.color = Color.WHITE
            canvas.drawCircle(cx, cy - d * .015f, d * .155f, p)
            p.color = Color.rgb(7, 24, 42)
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            p.textSize = d * .205f
            canvas.drawText("5", cx, cy + d * .055f, p)

            // MT5 wordmark sits below the emblem, inside the cyan ring.
            p.color = Color.WHITE
            p.textSize = d * .155f
            p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            canvas.drawText("MT5", cx, cy + d * .365f, p)
        }
    }

    // Tinggi 48dp, serasi dengan tombol Deposit di Stockity.
    private fun compact() = row().apply {
        background = bg(DARK, 16, CYAN, 2)
        glow(this)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(6), dp(3), dp(6), dp(3))
        addView(Mt5TargetIcon(this@Mt5FloatingPanelService, false).apply {
            contentDescription = "Perkecil jadi ikon"
            setOnClickListener { mode = MIN; render() }
        }, LinearLayout.LayoutParams(dp(36), dp(36)))
        fun line(text: String, size: Int, color: Int) = label(text, size, color, true).apply {
            includeFontPadding = false
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        addView(col().apply {
            addView(line("${pair ?: "—"}  ${timeframe ?: ""}", 10, WHITE))
            addView(line(signal?.action ?: "—", 16, actionColor()))
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        addView(col().apply {
            val percent = signal?.takeIf { it.action == "BUY" || it.action == "SELL" }?.let { "${it.aligned * 10}%" }
            addView(line(percent ?: "—", 10, WHITE).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(-1, -2))
            addView(CompactStrength(), LinearLayout.LayoutParams(dp(40), dp(18)))
        }, LinearLayout.LayoutParams(dp(40), -2))
        addView(CountdownView(this@Mt5FloatingPanelService), LinearLayout.LayoutParams(dp(36), dp(36)))
        addView(compactButton("⛶") { mode = FULL; render() })
        addView(spaceW(4))
        addView(compactButton("×") { mode = MIN; render() })
        drag()
    }

    /** Bingkai compact berdenyut; animasi berhenti saat panel dilepas. */
    private fun glow(view: View) {
        if (!Anim.on) return
        val shape = view.background as? android.graphics.drawable.GradientDrawable ?: return
        val animator = android.animation.ValueAnimator.ofObject(android.animation.ArgbEvaluator(), CYAN, Color.rgb(150, 60, 255)).apply {
            duration = 1200
            repeatCount = android.animation.ValueAnimator.INFINITE
            repeatMode = android.animation.ValueAnimator.REVERSE
            addUpdateListener { shape.setStroke(dp(2), it.animatedValue as Int) }
        }
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { animator.start() }
            override fun onViewDetachedFromWindow(v: View) { animator.cancel() }
        })
    }

    private fun compactButton(text: String, click: () -> Unit) = label(text, 15, WHITE, true).apply {
        gravity = Gravity.CENTER
        includeFontPadding = false
        layoutParams = LinearLayout.LayoutParams(dp(28), dp(30))
        background = bg(BUTTON, 9, BORDER, 1)
        setOnClickListener { click() }
    }

    private inner class CompactLogo : View(this@Mt5FloatingPanelService) {
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d=minOf(width,height).toFloat()
            val p=Paint(3)
            p.color=CYAN; p.style=Paint.Style.STROKE; p.strokeWidth=dp(2).toFloat()
            canvas.drawCircle(width/2f,height/2f,d*.48f,p)
            // Draw the MT5 mark centered inside the cyan ring.
            val cx=width/2f; val cy=height/2f
            p.style=Paint.Style.FILL
            val colors=listOf(Color.rgb(255,205,0),Color.rgb(0,145,240),Color.rgb(0,205,112),Color.rgb(0,125,210))
            val offsets=listOf(-.24f to .08f,.22f to .10f,-.03f to -.24f,.02f to .24f)
            offsets.forEachIndexed { i,o -> p.color=colors[i]; canvas.drawCircle(cx+o.first*width,cy+o.second*height,width*.15f,p) }
            p.color=WHITE; canvas.drawCircle(cx,cy,width*.18f,p)
            p.color=DARK; p.textAlign=Paint.Align.CENTER; p.typeface=Typeface.DEFAULT_BOLD; p.textSize=width*.27f
            canvas.drawText("5",cx,cy+width*.10f,p)
        }
    }

    private inner class CompactStrength : View(this@Mt5FloatingPanelService) {
        private val p=Paint(3)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val hs=listOf(5,7,9,11,13,15); val bw=dp(5).toFloat(); val gap=dp(2).toFloat()
            val filled=signal?.takeIf { it.action == "BUY" || it.action == "SELL" }?.let { (it.aligned * 6 + 5) / 10 } ?: 0
            hs.forEachIndexed { i,h ->
                p.color=if(i < filled) actionColor() else Color.rgb(91,108,123)
                val left=i*(bw+gap)
                canvas.drawRoundRect(left,height-dp(h).toFloat(),left+bw,height.toFloat(),dp(1).toFloat(),dp(1).toFloat(),p)
            }
        }
    }

    private fun scanPanel(): View {
        val current = signal
        val names = listOf("Trend", "Price Action", "Support / Resistance", "Momentum", "Candlestick",
            "Bollinger + EMA", "RSI (14)", "MACD (12,26,9)", "Stochastic (14,3,3)", "ADX (14)")
        // +1 = faktor searah sinyal, -1 = berlawanan, 0 = netral.
        val marks = names.map { name ->
            val d = current?.factors?.firstOrNull { it.name == name }?.direction ?: 0
            if (current?.action == "SELL") -Integer.signum(d.compareTo(0)) else Integer.signum(d.compareTo(0))
        }
        val directional = current?.action == "BUY" || current?.action == "SELL"
        val state = Mt5ScanPanelView.State(
            current?.action, if (directional) current!!.aligned * 10 else null, if (directional) (current!!.aligned * 6 + 5) / 10 else 0,
            pair ?: "—", timeframe ?: "—", current?.trend ?: "—",
            if (directional) "${current!!.aligned}/10" else "—", marks, scanning,
            settings().getInt("${platform}_total_scan", 0), settings().getInt("${platform}_total_win", 0),
            settings().getInt("${platform}_total_loss", 0), StockityAccessibilityService.instance != null, lastScan,
            tab, auto, lotText(), stopPips(), targetPips(), difference(), Mt5Analysis.MINIMUM_ALIGNED, status,
            current?.note ?: "", names.map { name ->
                current?.factors?.firstOrNull { it.name == name }?.let { "%+.3f".format(java.util.Locale.US, it.strength) } ?: "—"
            }, orderEvents.toList(), preview, platform, "belajar ${PlatformLearning.progress(settings(), platform)}/${PlatformLearning.BATCH}",
            settings().getInt("${platform}_total_batal", 0),
            settings().getString("${platform}_riwayat", "")!!.split("\n").filter { it.isNotBlank() },
            PlatformLearning.weights(settings(), platform), PlatformLearning.previousWeights(settings(), platform), autoScan)
        return Mt5ScanPanelView(this, state) { raw ->
            val id = raw.removePrefix("long:")
            val times = if (raw.startsWith("long:")) 10 else 1
            when (id) {
                "exit" -> { stopAuto(); stopSelf() }
                "autoscan" -> toggleAutoScan()
                "anim" -> { settings().edit().putBoolean("animasi", !Anim.on).apply(); render() }
                "auto", "dump", "fillBUY", "fillSELL", "buy", "sell" ->
                    if (platform != "mt5") Toast.makeText(this, "Fitur order ini hanya untuk MT5", Toast.LENGTH_SHORT).show()
                    else when (id) {
                        "auto" -> toggleAuto()
                        "dump" -> dumpScreen()
                        "buy" -> openManual("BUY")
                        "sell" -> openManual("SELL")
                        else -> fillForm(id.removePrefix("fill"))
                    }
                "lot-", "lot+" -> adjustPlan("lot_x100", (lot() + (if (id.endsWith("+")) times else -times)).coerceIn(1, 10_000))
                "sl-", "sl+" -> adjustPlan("sl_pips", (stopPips() + (if (id.endsWith("+")) 10 else -10) * times).coerceIn(10, 5_000))
                "tp-", "tp+" -> adjustPlan("tp_pips", (targetPips() + (if (id.endsWith("+")) 10 else -10) * times).coerceIn(10, 10_000))
                "diff-5", "diff-1", "diff+1", "diff+5" -> changeDifference(id.removePrefix("diff").toInt())
                "info" -> Toast.makeText(this, status, Toast.LENGTH_LONG).show()
                "gear" -> { tab = "Setting"; render() }
                "minus" -> { mode = COMPACT; render() }
                "scan" -> { scan(); if (!scanning) Toast.makeText(this, status, Toast.LENGTH_LONG).show() }
                "reset" -> { settings().edit().putInt("${platform}_total_scan", 0).putInt("${platform}_total_win", 0).putInt("${platform}_total_loss", 0).putInt("${platform}_total_batal", 0).remove("${platform}_riwayat").apply(); render() }
                "zoom" -> { zoomed = true; render() }
                "batal" -> recordScanResult("BATAL")
                "win" -> recordScanResult("WIN")
                "loss" -> recordScanResult("LOSS")
                else -> if (id.startsWith("platform:")) selectPlatform(id.removePrefix("platform:")) else if (id.startsWith("tab:")) { tab = id.removePrefix("tab:"); render() }
            }
            Unit
        }
    }

    private fun full(): View {
        val image = preview
        if (zoomed && image != null && !image.isRecycled) return Mt5ZoomView(this, image) { zoomed = false; render() }
        zoomed = false
        return scanPanel()
    }

    private fun platformChip(text: String, icon: String, selected: Boolean) = row().apply {
        gravity = Gravity.CENTER
        addView(ScannerIcon(icon, if (selected) CYAN else Color.rgb(0, 190, 255)), LinearLayout.LayoutParams(dp(22), dp(24)))
        addView(label(text, 11, if (selected) WHITE else Color.LTGRAY, true).apply { setPadding(dp(3), 0, 0, 0) })
        background = bg(if (selected) Color.rgb(0, 72, 91) else Color.rgb(8, 29, 48), 12, if (selected) CYAN else Color.rgb(0, 151, 190), if (selected) 2 else 1)
        elevation = if (selected) dp(10).toFloat() else dp(3).toFloat()
    }

    private fun navAction(glyph: String, title: String, selected: Boolean, click: () -> Unit) = col().apply {
        gravity = Gravity.CENTER
        background = bg(if (selected) Color.rgb(0, 65, 80) else PANEL, 12, if (selected) CYAN else BORDER, if (selected) 2 else 1)
        addView(ScannerIcon(glyph, if (selected) CYAN else WHITE), LinearLayout.LayoutParams(dp(23), dp(23)))
        addView(label(title, 12, if (selected) CYAN else WHITE, true).apply { gravity = Gravity.CENTER })
        setOnClickListener { click() }
    }

    private fun navRow() = row().apply {
        addView(navAction("scan", "Scan", tab == "Scan" || tab == "Analisis") { tab = "Scan"; render() }, LinearLayout.LayoutParams(0, dp(46), 1f))
        addView(spaceW(6))
        addView(navAction("log", "Log", tab == "Log") { tab = "Log"; render() }, LinearLayout.LayoutParams(0, dp(46), 1f))
        addView(spaceW(6))
        addView(navAction("settings", "Setting", tab == "Setting") { tab = "Setting"; render() }, LinearLayout.LayoutParams(0, dp(46), 1f))
    }

    private fun statisticsCard() = col().apply {
        background = bg(CARD, 14, CYAN, 2)
        elevation = dp(6).toFloat()
        setPadding(dp(7), dp(8), dp(7), dp(8))
        addView(row().apply {
            addView(label("▥  STATISTIK HASIL SINYAL", 15, WHITE, true), LinearLayout.LayoutParams(0, dp(30), 1f))
            addView(btn("↻ Reset") {
                settings().edit().putInt("mt5_total_scan", 0).putInt("mt5_total_win", 0).putInt("mt5_total_loss", 0).apply()
                render()
            })
        })
        val total = settings().getInt("mt5_total_scan", 0)
        val wins = settings().getInt("mt5_total_win", 0)
        val losses = settings().getInt("mt5_total_loss", 0)
        val rate = if (wins + losses == 0) 0.0 else wins * 100.0 / (wins + losses)
        addView(row().apply {
            listOf(Triple("Total Scan", total.toString(), CYAN), Triple("Total Win", wins.toString(), GREEN),
                Triple("Total Loss", losses.toString(), RED), Triple("Win Rate", "%.1f%%".format(java.util.Locale.US, rate), CYAN)
            ).forEach { (name, value, color) ->
                addView(col().apply {
                    gravity = Gravity.CENTER
                    background = bg(PANEL, 10, color, 1)
                    setPadding(dp(2), dp(8), dp(2), dp(8))
                    addView(label(name, 10, WHITE, true).apply { gravity = Gravity.CENTER })
                    addView(label(value, 20, color, true).apply { gravity = Gravity.CENTER })
                }, LinearLayout.LayoutParams(0, dp(66), 1f))
                addView(spaceW(4))
            }
        })
    }

    private fun resultRecordCard() = col().apply {
        background = bg(CARD, 14, CYAN, 2)
        elevation = dp(6).toFloat()
        setPadding(dp(8), dp(8), dp(8), dp(8))
        addView(row().apply { addView(ScannerIcon("edit", CYAN), LinearLayout.LayoutParams(dp(22), dp(22))); addView(label(" CATAT HASIL SINYAL", 15, WHITE, true)) })
        addView(space(6))
        addView(row().apply {
            addView(iconActionButton("trophy", "WIN", GREEN) { recordScanResult("WIN") }, LinearLayout.LayoutParams(0, dp(56), 1f))
            addView(spaceW(8))
            addView(iconActionButton("loss", "LOSS", RED) { recordScanResult("LOSS") }, LinearLayout.LayoutParams(0, dp(56), 1f))
        })
    }

    private fun recordScanResult(outcome: String) {
        val prefs = settings()
        val action = prefs.getString("${platform}_pending", null)?.substringBefore(";")
        if (action == null) {
            Toast.makeText(this, "Scan sampai muncul BUY/SELL dulu; satu sinyal dicatat sekali", Toast.LENGTH_LONG).show()
            return
        }
        // BATAL tidak ikut dipelajari dan tidak memengaruhi win rate.
        if (outcome == "BATAL") prefs.edit().remove("${platform}_pending").apply()
        else PlatformLearning.record(prefs, platform, outcome == "WIN")
        val key = "${platform}_total_${outcome.lowercase(java.util.Locale.US)}"
        val time = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.US).format(java.util.Date())
        val history = listOf("$time  $action  ${pair ?: "-"}  $outcome") +
            prefs.getString("${platform}_riwayat", "")!!.split("\n").filter { it.isNotBlank() }
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1)
            .putString("${platform}_riwayat", history.take(100).joinToString("\n")).apply()
        status = "Hasil ${platform.uppercase()} dicatat: $outcome"
        if (outcome != "BATAL" && PlatformLearning.progress(prefs, platform) == 0) {
            status = "Bobot ${platform.uppercase()} diperbarui — lihat menu Log"
            Toast.makeText(this, status, Toast.LENGTH_LONG).show()
        }
        render()
    }

    private inner class ScannerIcon(private val kind: String, private val tint: Int) : View(this@Mt5FloatingPanelService) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = dp(2).toFloat(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas); val w=width.toFloat(); val h=height.toFloat(); val x=w/2f; val y=h/2f; val r=minOf(w,h)*.34f
            p.color=tint; p.style=Paint.Style.STROKE; p.setShadowLayer(dp(3).toFloat(),0f,0f,tint)
            when(kind) {
                "info" -> { canvas.drawCircle(x,y,r,p); canvas.drawLine(x,y-r*.2f,x,y+r*.5f,p); p.style=Paint.Style.FILL; canvas.drawCircle(x,y-r*.55f,dp(1).toFloat(),p) }
                "settings" -> { canvas.drawCircle(x,y,r*.6f,p); canvas.drawCircle(x,y,r*.22f,p); for(i in 0..7){val a=i*Math.PI/4; canvas.drawLine(x+kotlin.math.cos(a).toFloat()*r*.7f,y+kotlin.math.sin(a).toFloat()*r*.7f,x+kotlin.math.cos(a).toFloat()*r,y+kotlin.math.sin(a).toFloat()*r,p)} }
                "minus" -> canvas.drawLine(x-r,y,x+r,y,p)
                "mt5","platform" -> { for(i in -1..1){val xx=x+i*r*.8f; canvas.drawLine(xx,y-r,xx,y+r,p); canvas.drawRoundRect(xx-r*.22f,y-r*.3f,xx+r*.22f,y+r*.1f,dp(2).toFloat(),dp(2).toFloat(),p)} }
                "stockity" -> { val q=Path().apply{moveTo(x+r*.7f,y-r*.7f);lineTo(x-r*.2f,y-r*.7f);quadTo(x-r*.8f,y-r*.6f,x-r*.5f,y-r*.1f);lineTo(x+r*.4f,y+r*.1f);quadTo(x+r*.8f,y+r*.6f,x+r*.2f,y+r*.7f);lineTo(x-r*.7f,y+r*.7f)};canvas.drawPath(q,p) }
                "olymp" -> { val q=Path().apply{moveTo(x,y-r);lineTo(x+r*.8f,y+r*.7f);lineTo(x+r*.25f,y+r*.7f);lineTo(x,y+r*.1f);lineTo(x-r*.25f,y+r*.7f);lineTo(x-r*.8f,y+r*.7f);close()};canvas.drawPath(q,p) }
                "scan" -> { canvas.drawCircle(x,y,r,p);canvas.drawCircle(x,y,r*.45f,p);canvas.drawLine(x-r*1.2f,y,x+r*1.2f,y,p);canvas.drawLine(x,y-r*1.2f,x,y+r*1.2f,p) }
                "log","edit" -> { canvas.drawRoundRect(x-r*.7f,y-r,x+r*.7f,y+r,dp(2).toFloat(),dp(2).toFloat(),p);for(i in -1..1)canvas.drawLine(x-r*.4f,y+i*r*.45f,x+r*.4f,y+i*r*.45f,p) }
                "chart" -> { val q=Path().apply{moveTo(x-r,y+r*.7f);lineTo(x-r*.4f,y);lineTo(x,y+r*.25f);lineTo(x+r*.7f,y-r*.75f)};canvas.drawPath(q,p) }
                "trophy" -> { canvas.drawRoundRect(x-r*.4f,y-r*.7f,x+r*.4f,y+r*.2f,dp(2).toFloat(),dp(2).toFloat(),p);canvas.drawArc(x-r,y-r*.6f,x-r*.2f,y+r*.1f,80f,200f,false,p);canvas.drawArc(x+r*.2f,y-r*.6f,x+r,y+r*.1f,260f,200f,false,p);canvas.drawLine(x,y+r*.2f,x,y+r*.7f,p);canvas.drawLine(x-r*.4f,y+r*.7f,x+r*.4f,y+r*.7f,p) }
                "loss" -> { canvas.drawCircle(x,y,r,p);canvas.drawLine(x-r*.35f,y-r*.35f,x+r*.35f,y+r*.35f,p);canvas.drawLine(x+r*.35f,y-r*.35f,x-r*.35f,y+r*.35f,p) }
                "server" -> { for(i in -1..1 step 2){canvas.drawRoundRect(x-r,y+i*r*.55f-r*.3f,x+r,y+i*r*.55f+r*.3f,dp(2).toFloat(),dp(2).toFloat(),p);canvas.drawCircle(x-r*.6f,y+i*r*.55f,dp(1).toFloat(),p)} }
                "clock" -> { canvas.drawCircle(x,y,r,p);canvas.drawLine(x,y,x,y-r*.55f,p);canvas.drawLine(x,y,x+r*.45f,y,p) }
                "edit" -> {}
            }; p.clearShadowLayer()
        }
    }
    private inner class ScannerLogo : View(this@Mt5FloatingPanelService) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f; val cy = height / 2f; val r = minOf(width, height) * .42f
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(2).toFloat(); p.color = CYAN
            canvas.drawCircle(cx, cy, r, p); canvas.drawCircle(cx, cy, r * .62f, p)
            canvas.drawLine(cx-r, cy, cx+r, cy, p); canvas.drawLine(cx, cy-r, cx, cy+r, p)
            p.style = Paint.Style.FILL; canvas.drawCircle(cx, cy, dp(3).toFloat(), p)
        }
    }

    private fun signalCard() = row().apply {
        background = bg(CARD, 14, CYAN, 2)
        setPadding(dp(14), dp(12), dp(12), dp(12))
        val left = col().apply {
            addView(label("SINYAL SAAT INI", 15, WHITE, true))
            val action = signal?.action
            addView(label(when (action) { "BUY" -> "BUY ↗"; "SELL" -> "SELL ↘"; "WAIT" -> "WAIT"; else -> "—" },
                43, actionColor(), true))
            addView(label("Kekuatan:", 13, WHITE))
            addView(StrengthBars(), LinearLayout.LayoutParams(dp(118), dp(28)))
        }
        addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        addView(col().apply {
            background = bg(PANEL, 12, BORDER, 1)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(detailLine("Pair", pair ?: "—", "pair"))
            addView(detailLine("TF", timeframe ?: "—", "tf"))
            addView(detailLine("Trend", signal?.trend ?: "—", "trend"))
            addView(detailLine("Faktor", signal?.let { "${it.aligned} / 10" } ?: "—", "factor"))
        }, LinearLayout.LayoutParams(0, -2, 1.05f))
    }

    private fun factorCard() = col().apply {
        background = bg(PANEL, 14, CYAN, 2)
        addView(row().apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(ScannerIcon("chart", CYAN), LinearLayout.LayoutParams(dp(25), dp(25)))
            addView(label(" 10 FAKTOR ANALYSIS", 17, CYAN, true), LinearLayout.LayoutParams(0, dp(42), 1f))
            addView(label("⌄", 21, CYAN, true).apply { gravity = Gravity.CENTER; setPadding(0, 0, dp(12), 0) })
            setPadding(dp(12), dp(3), 0, dp(3))
        })
        // Sama dengan daftar faktor di Engine Analysis.
        val names = listOf("Trend", "Price Action", "Support / Resistance", "Momentum", "Candlestick",
            "Bollinger + EMA", "RSI (14)", "MACD (12,26,9)", "Stochastic (14,3,3)", "ADX (14)")
        val grid = row()
        for (side in 0..1) {
            val column = col()
            names.drop(side * 5).take(5).forEachIndexed { index, name ->
                val direction = signal?.factors?.firstOrNull { it.name == name }?.direction ?: 0
                column.addView(row().apply {
                    background = bg(if (index % 2 == 0) PANEL else CARD, 8, CYAN, 1)
                    setPadding(dp(7), 0, dp(7), 0)
                    addView(FactorGlyph(name), LinearLayout.LayoutParams(dp(22), dp(20)))
                    addView(label(name, 11, WHITE).apply { maxLines = 1 }, LinearLayout.LayoutParams(0, -1, 1f))
                    addView(StatusMark(direction), LinearLayout.LayoutParams(dp(22), dp(22)))
                }, LinearLayout.LayoutParams(-1, dp(32)))
            }
            grid.addView(column, LinearLayout.LayoutParams(0, -2, 1f))
            if (side == 0) grid.addView(spaceW(6))
        }
        addView(grid)
    }

    private fun controlCard() = col().apply {
        background = bg(CARD, 12, BORDER, 2)
        addView(label("KONTROL", 17, CYAN, true).apply {
            background = bg(PANEL, 8, BORDER, 1)
            setPadding(dp(12), dp(8), dp(8), dp(8))
        })
        addView(row().apply {
            addView(AutoOrderSwitch(), LinearLayout.LayoutParams(dp(38), dp(24)))
            addView(label("Auto Order", 14, WHITE), LinearLayout.LayoutParams(0, dp(42), 1f))
            addView(label(if (auto) "ON" else "OFF", 14, if (auto) GREEN else WHITE, true))
            addView(label("ⓘ", 17, WHITE, true).apply {
                gravity = Gravity.CENTER; setPadding(dp(10), 0, dp(4), 0)
                setOnClickListener { Toast.makeText(context, "Auto Order: sinyal BUY/SELL diproses sekali per candle baru. Saat ini SIMULASI, belum mengklik MT5.", Toast.LENGTH_LONG).show() }
            })
        }.apply { setPadding(dp(10), 0, dp(10), 0); setOnClickListener { toggleAuto() } })
        addView(row().apply {
            listOf(
                Triple("Lot", lotText(), { step: Int -> adjustPlan("lot_x100", (lot() + step).coerceIn(1, 10_000)) }),
                Triple("SL (pips)", "${stopPips()}", { step: Int -> adjustPlan("sl_pips", (stopPips() + step * 10).coerceIn(10, 5_000)) }),
                Triple("TP (pips)", "${targetPips()}", { step: Int -> adjustPlan("tp_pips", (targetPips() + step * 10).coerceIn(10, 10_000)) })
            ).forEach { (title, value, change) ->
                addView(col().apply {
                    addView(label(title, 12, WHITE))
                    addView(row().apply {
                        background = bg(PANEL, 7, BORDER, 1)
                        addView(label(value, 16, WHITE, true).apply {
                            gravity = Gravity.CENTER
                            setPadding(dp(3), 0, dp(3), 0)
                        }, LinearLayout.LayoutParams(0, dp(38), 1f))
                        addView(controlStep("−") { change(-1) }.apply { setOnLongClickListener { change(-10); true } })
                        addView(controlStep("+") { change(1) }.apply { setOnLongClickListener { change(10); true } })
                    })
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }
        })
        addView(space(8))
        addView(row().apply {
            addView(actionButton("↗  BUY", GREEN) { openManual("BUY") }, LinearLayout.LayoutParams(0, dp(56), 1f))
            addView(spaceW(8))
            addView(actionButton("↘  SELL", RED) { openManual("SELL") }, LinearLayout.LayoutParams(0, dp(56), 1f))
        })
        setPadding(dp(2), dp(2), dp(2), dp(8))
    }

    private inner class NavigationGlyph(private val kind: String) : View(this@Mt5FloatingPanelService) {
        private val p = Paint(3).apply { style = Paint.Style.STROKE; strokeWidth = dp(2).toFloat(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas); p.color = if (tab == kind) CYAN else WHITE
            val l=dp(3).toFloat(); val t=dp(3).toFloat(); val r=width-dp(3).toFloat(); val b=height-dp(3).toFloat()
            when(kind) {
                "Analisis" -> { val path=Path().apply { moveTo(l,b-dp(2)); lineTo(l+dp(5),b-dp(8)); lineTo(l+dp(9),b-dp(5)); lineTo(r,t+dp(1)) }; canvas.drawPath(path,p); canvas.drawLine(r-dp(5),t+dp(1),r,t+dp(1),p); canvas.drawLine(r,t+dp(1),r,t+dp(6),p) }
                "Order" -> { for(i in 0..2) { val y=t+i*dp(6); canvas.drawRect(l,y,l+dp(3),y+dp(3),p); canvas.drawLine(l+dp(7),y+dp(1),r,y+dp(1),p) } }
                "Setting" -> { canvas.drawCircle((l+r)/2,(t+b)/2,dp(6).toFloat(),p); canvas.drawCircle((l+r)/2,(t+b)/2,dp(2).toFloat(),p); for(i in 0..7) { val a=i*Math.PI/4; val x1=(width/2+ kotlin.math.cos(a)*dp(7)).toFloat(); val y1=(height/2+ kotlin.math.sin(a)*dp(7)).toFloat(); val x2=(width/2+ kotlin.math.cos(a)*dp(9)).toFloat(); val y2=(height/2+ kotlin.math.sin(a)*dp(9)).toFloat(); canvas.drawLine(x1,y1,x2,y2,p) } }
                else -> { canvas.drawPath(Path().apply { moveTo(l+dp(3),t); lineTo(r-dp(3),t); lineTo(r,b); lineTo(l,b); close(); moveTo(l+dp(3),t+dp(5)); lineTo(r-dp(3),t+dp(5)) },p); canvas.drawLine(l+dp(4),t+dp(10),r-dp(4),t+dp(10),p) }
            }
        }
    }

    private inner class DetailGlyph(private val kind: String) : View(this@Mt5FloatingPanelService) {
        private val p = Paint(3).apply { color=WHITE; style=Paint.Style.STROKE; strokeWidth=dp(2).toFloat(); strokeCap=Paint.Cap.ROUND; strokeJoin=Paint.Join.ROUND }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas); val l=dp(3).toFloat(); val t=dp(3).toFloat(); val r=width-dp(3).toFloat(); val b=height-dp(3).toFloat()
            when(kind) {
                "pair" -> {
                    val w=dp(5).toFloat(); val mid=(l+r)/2f
                    val top=Path().apply { moveTo(mid,t); lineTo(r,t+dp(5)); lineTo(mid,t+dp(10)); lineTo(l,t+dp(5)); close() }
                    canvas.drawPath(top,p)
                    canvas.drawLine(l,t+dp(9),mid,t+dp(14),p); canvas.drawLine(mid,t+dp(14),r,t+dp(9),p)
                    canvas.drawLine(l,t+dp(13),mid,t+dp(18),p); canvas.drawLine(mid,t+dp(18),r,t+dp(13),p)
                }
                "tf" -> { canvas.drawCircle((l+r)/2,(t+b)/2,dp(7).toFloat(),p); canvas.drawLine((l+r)/2,(t+b)/2,(l+r)/2,t+dp(4),p); canvas.drawLine((l+r)/2,(t+b)/2,r-dp(4),(t+b)/2,p) }
                "trend" -> { val path=Path().apply { moveTo(l,b-dp(2)); lineTo(l+dp(5),b-dp(7)); lineTo(l+dp(9),b-dp(5)); lineTo(r,t+dp(1)) }; canvas.drawPath(path,p); canvas.drawLine(r-dp(5),t+dp(1),r,t+dp(1),p) }
                else -> { for(i in 0..3) { val x=l+i*dp(4); val h=dp(5+i*3).toFloat(); canvas.drawRect(x,b-h,x+dp(2),b,p) } }
            }
        }
    }

    private inner class AutoOrderSwitch : View(this@Mt5FloatingPanelService) {
        private val paint = Paint(3)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            paint.color = if (auto) GREEN else Color.rgb(75, 105, 128)
            paint.style = Paint.Style.FILL
            val h = height.toFloat()
            canvas.drawRoundRect(0f, 0f, width.toFloat(), h, h/2f, h/2f, paint)
            paint.color = WHITE
            canvas.drawCircle(if (auto) width - h/2f else h/2f, h/2f, h*.39f, paint)
        }
        init { contentDescription = "Auto Order" }
    }

    private inner class StatusMark(private val direction: Int) : View(this@Mt5FloatingPanelService) {
        private val paint = Paint(3)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f; val cy = height / 2f; val radius = dp(9).toFloat()
            paint.color = when { direction > 0 -> GREEN; direction < 0 -> RED; else -> Color.rgb(145, 158, 171) }
            paint.style = Paint.Style.FILL
            if (direction != 0) {
                canvas.drawCircle(cx, cy, radius, paint)
                paint.color = WHITE; paint.strokeWidth = dp(2).toFloat()
                paint.style = Paint.Style.STROKE
                val tip = if (direction > 0) -dp(4) else dp(4)
                // Panah atas = BUY, panah bawah = SELL.
                val path = Path().apply { moveTo(cx-dp(4),cy-tip/2); lineTo(cx,cy+tip); lineTo(cx+dp(4),cy-tip/2) }
                canvas.drawPath(path, paint)
            } else {
                paint.strokeWidth = dp(2).toFloat()
                canvas.drawLine(cx-dp(5),cy,cx+dp(5),cy,paint)
            }
        }
    }

    private inner class FactorGlyph(private val factor: String) : View(this@Mt5FloatingPanelService) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = CYAN; style = Paint.Style.STROKE; strokeWidth = dp(2).toFloat()
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val l=dp(2).toFloat(); val t=dp(2).toFloat(); val r=width-dp(2).toFloat(); val b=height-dp(2).toFloat()
            paint.color = when (factor) {
                "Momentum", "RSI (14)" -> Color.rgb(40, 220, 255)
                "Candlestick", "Price Action" -> Color.rgb(0, 245, 190)
                "MACD (12,26,9)", "Bollinger + EMA" -> Color.rgb(80, 190, 255)
                else -> CYAN
            }
            paint.setShadowLayer(dp(5).toFloat(), 0f, 0f, paint.color)
            when (factor) {
                "Trend" -> { val p=Path().apply { moveTo(l,b-dp(2)); lineTo(l+dp(5),b-dp(8)); lineTo(l+dp(9),b-dp(5)); lineTo(r,t+dp(1)) }; canvas.drawPath(p,paint); canvas.drawLine(r-dp(5),t+dp(1),r,t+dp(1),paint); canvas.drawLine(r,t+dp(1),r,t+dp(6),paint) }
                "Price Action" -> { canvas.drawRoundRect(l,t,r,b,dp(2).toFloat(),dp(2).toFloat(),paint); canvas.drawLine(l,(t+b)/2,r,(t+b)/2,paint); canvas.drawLine(l+dp(5),t+dp(3),l+dp(5),b-dp(3),paint) }
                "Support / Resistance" -> { canvas.drawLine(l,t+dp(3),r,t+dp(3),paint); canvas.drawLine(l,b-dp(3),r,b-dp(3),paint); canvas.drawLine(l+dp(3),t+dp(7),l+dp(3),b-dp(7),paint); canvas.drawLine(r-dp(3),t+dp(7),r-dp(3),b-dp(7),paint) }
                "Momentum" -> { val base=b-dp(1); for(i in 0..3) { val x=l+i*dp(4); val h=dp(4+i*2).toFloat(); canvas.drawRoundRect(x,base-h,x+dp(2),base,dp(1).toFloat(),dp(1).toFloat(),paint) }; canvas.drawLine(l,t+dp(2),r,t+dp(2),paint) }
                "Candlestick" -> for(i in 0..2) { val x=l+dp(4)+i*dp(5); canvas.drawLine(x,t+dp(1),x,b-dp(1),paint); canvas.drawRoundRect(x-dp(2),t+dp(4+i%2*3),x+dp(2),b-dp(5-i%2*2),dp(1).toFloat(),dp(1).toFloat(),paint) }
                "Bollinger + EMA" -> { val upper=Path().apply { moveTo(l,b-dp(3)); cubicTo(l+dp(5),t,l+dp(9),t+dp(4),r,t+dp(2)) }; val lower=Path().apply { moveTo(l,t+dp(3)); cubicTo(l+dp(5),b,l+dp(9),b-dp(4),r,b-dp(2)) }; val mid=Path().apply { moveTo(l,b-dp(5)); cubicTo(l+dp(5),t+dp(5),l+dp(9),b-dp(2),r,t+dp(5)) }; canvas.drawPath(upper,paint); canvas.drawPath(lower,paint); paint.strokeWidth=dp(3).toFloat(); canvas.drawPath(mid,paint) }
                "RSI (14)" -> { canvas.drawArc(RectF(l,t,r,b),180f,180f,false,paint); canvas.drawLine(l,(t+b)/2,r,(t+b)/2,paint); canvas.drawCircle((l+r)/2,(t+b)/2,dp(2).toFloat(),paint) }
                "MACD (12,26,9)" -> { for(i in 0..3) { val x=l+i*dp(4); val h=dp(4+(i%2)*4).toFloat(); canvas.drawLine(x,b-dp(1),x,b-h,paint) }; val p=Path().apply { moveTo(l,b-dp(4)); lineTo(l+dp(4),t+dp(6)); lineTo(l+dp(8),b-dp(5)); lineTo(r,t+dp(1)) }; canvas.drawPath(p,paint) }
                "Stochastic (14,3,3)" -> { val p1=Path().apply { moveTo(l,b-dp(2)); cubicTo(l+dp(5),t,l+dp(8),b,r,t+dp(2)) }; val p2=Path().apply { moveTo(l,t+dp(2)); cubicTo(l+dp(5),b,l+dp(8),t,r,b-dp(2)) }; canvas.drawPath(p1,paint); canvas.drawPath(p2,paint) }
                "ADX (14)" -> { for(i in 0..3) { val x=l+i*dp(4); val h=dp(5+i*2).toFloat(); canvas.drawRoundRect(x,b-h,x+dp(2),b,dp(1).toFloat(),dp(1).toFloat(),paint) }; canvas.drawLine(l,t+dp(2),r,t+dp(2),paint) }
            }
            paint.clearShadowLayer()
        }
    }

    private inner class StrengthBars : View(this@Mt5FloatingPanelService) {
        private val paint=Paint(3)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val heights=listOf(10,14,18,22,26,30)
            val gap=dp(5).toFloat(); val barW=dp(8).toFloat()
            heights.forEachIndexed { i,h ->
                val x=dp(3)+i*(barW+gap); val top=height-dp(h).toFloat()
                paint.color=if(i < (signal?.bars ?: 0)) actionColor() else Color.rgb(91,108,123)
                canvas.drawRoundRect(x,top,x+barW,height-dp(2).toFloat(),dp(1).toFloat(),dp(1).toFloat(),paint)
            }
        }
    }

    private inner class Mt5Logo : View(this@Mt5FloatingPanelService) {
        private val paint=Paint(3)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val s=minOf(width,height).toFloat(); val cx=width/2f; val cy=height/2f
            paint.style=Paint.Style.FILL
            paint.setShadowLayer(s*.06f,0f,s*.025f,Color.BLACK)
            val petals=listOf(
                Triple(-.28f,.10f,Color.rgb(255,205,0)),
                Triple(.25f,.12f,Color.rgb(0,145,240)),
                Triple(-.04f,-.29f,Color.rgb(0,205,112)),
                Triple(.02f,.29f,Color.rgb(0,125,210)),
                Triple(.30f,-.13f,Color.rgb(255,175,0))
            )
            petals.forEach { (x,y,color) ->
                paint.color=color
                canvas.drawCircle(cx+x*s,cy+y*s,s*.205f,paint)
                paint.color=Color.argb(85,255,255,255)
                canvas.drawCircle(cx+x*s-s*.045f,cy+y*s-s*.055f,s*.07f,paint)
            }
            paint.clearShadowLayer()
            paint.color=Color.WHITE
            canvas.drawCircle(cx,cy,s*.255f,paint)
            paint.color=Color.rgb(12,35,55); paint.textAlign=Paint.Align.CENTER
            paint.typeface=Typeface.create("sans-serif-black",Typeface.BOLD); paint.textSize=s*.38f
            canvas.drawText("5",cx,cy+s*.135f,paint)
        }
    }

    private fun infoCard(title: String, body: String) = col().apply {
        background = bg(CARD, 14, BORDER, 2); setPadding(dp(16), dp(14), dp(16), dp(18))
        addView(label(title, 18, CYAN, true))
        addView(label(body, 15, WHITE).apply { setPadding(0, dp(14), 0, dp(10)) })
    }

    private fun headerIconButton(kind: String, click: () -> Unit) = FrameLayout(this).apply {
        layoutParams = LinearLayout.LayoutParams(dp(38), dp(40)); background = bg(BUTTON, 8, BORDER, 1)
        addView(ScannerIcon(kind, WHITE), FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER))
        setOnClickListener { click() }
    }

    private fun controlStep(text: String, click: () -> Unit) = label(text, 17, WHITE, true).apply {
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(dp(30), dp(36))
        background = bg(BUTTON, 6, BORDER, 1)
        setOnClickListener { click() }
    }

    private fun detailLine(title: String, value: String, glyph: String) = row().apply {
        addView(DetailGlyph(glyph), LinearLayout.LayoutParams(dp(22), dp(22)))
        addView(label(title, 13, WHITE), LinearLayout.LayoutParams(dp(50), -1))
        addView(label(": $value", 13, WHITE).apply { maxLines = 1 }, LinearLayout.LayoutParams(0, -1, 1f))
    }

    private fun tabButton(text: String, selected: Boolean, click: () -> Unit) =
        row().apply {
            gravity = Gravity.CENTER
            addView(NavigationGlyph(text), LinearLayout.LayoutParams(dp(22), dp(22)))
            addView(label(text, 13, if (selected) CYAN else WHITE, true))
            background = bg(if (selected) Color.rgb(10, 65, 79) else PANEL, 10,
                if (selected) CYAN else BORDER, 1)
            setOnClickListener { click() }
        }

    private fun toolActionButton(title: String, kind: String, click: () -> Unit) = row().apply {
        gravity = Gravity.CENTER
        background = bg(BUTTON, 9, BORDER, 1)
        addView(ToolActionGlyph(kind), LinearLayout.LayoutParams(dp(20), dp(20)))
        addView(label(title, 15, WHITE, true).apply { setPadding(dp(5),0,0,0) })
        setOnClickListener { click() }
    }

    private inner class ToolActionGlyph(private val kind: String) : View(this@Mt5FloatingPanelService) {
        private val p=Paint(3).apply { color=WHITE; style=Paint.Style.STROKE; strokeWidth=dp(2).toFloat(); strokeCap=Paint.Cap.ROUND; strokeJoin=Paint.Join.ROUND }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx=width/2f; val cy=height/2f; val r=dp(7).toFloat()
            when(kind) {
                "scan" -> {
                    val path=Path().apply { moveTo(cx-r,cy-r); lineTo(cx+r,cy); lineTo(cx-r,cy+r); close() }
                    p.style=Paint.Style.FILL; canvas.drawPath(path,p); p.style=Paint.Style.STROKE
                }
                "auto" -> {
                    val rect=RectF(cx-r,cy-r,cx+r,cy+r)
                    canvas.drawArc(rect,35f,285f,false,p)
                    canvas.drawLine(cx+r-dp(1),cy-r-dp(1),cx+r,cy-dp(5),p)
                    canvas.drawLine(cx+r-dp(1),cy-r-dp(1),cx+r-dp(6),cy-r+dp(1),p)
                }
                else -> {
                    p.style=Paint.Style.FILL
                    canvas.drawRect(cx-r*.7f,cy-r*.7f,cx+r*.7f,cy+r*.7f,p)
                    p.style=Paint.Style.STROKE
                }
            }
        }
    }

    private fun actionButton(text: String, color: Int, click: () -> Unit) = label(text, 22, WHITE, true).apply {
        gravity = Gravity.CENTER
        background = bg(color, 12, color, 1)
        setOnClickListener { click() }
    }
    private fun iconActionButton(icon: String, text: String, color: Int, click: () -> Unit) = row().apply {
        gravity = Gravity.CENTER; background = bg(color, 12, color, 1); elevation = dp(9).toFloat()
        addView(ScannerIcon(icon, WHITE), LinearLayout.LayoutParams(dp(28), dp(28)))
        addView(label(text, 21, WHITE, true).apply { setPadding(dp(7), 0, 0, 0) })
        setOnClickListener { click() }
    }

    private fun btn(text: String, click: () -> Unit) = label(text, 15, WHITE, true).apply {
        gravity = Gravity.CENTER
        setPadding(dp(9), dp(8), dp(9), dp(8))
        background = bg(BUTTON, 9, BORDER, 1)
        setOnClickListener { click() }
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = true
        }

    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private fun col() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun space(h: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }
    private fun spaceW(w: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(w), 1) }
    private fun bg(color: Int, radius: Int, stroke: Int, width: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(width), stroke)
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun View.drag() {
        var x0=0f; var y0=0f; var px=0; var py=0; var moved=false
        setOnTouchListener { view,event ->
            val host=panel ?: return@setOnTouchListener false
            val params=host.layoutParams as? WindowManager.LayoutParams ?: return@setOnTouchListener false
            when(event.action) {
                MotionEvent.ACTION_DOWN -> { x0=event.rawX; y0=event.rawY; px=params.x; py=params.y; moved=false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx=event.rawX-x0; val dy=event.rawY-y0
                    if(kotlin.math.abs(dx)>dp(5)||kotlin.math.abs(dy)>dp(5)) moved=true
                    if(moved) { params.x=(px+(event.rawX-x0).toInt()).coerceIn(0,(resources.displayMetrics.widthPixels-view.width).coerceAtLeast(0)); params.y=(py+(event.rawY-y0).toInt()).coerceIn(0,(resources.displayMetrics.heightPixels-view.height).coerceAtLeast(0)); runCatching { wm.updateViewLayout(host,params) } }
                    true
                }
                MotionEvent.ACTION_UP -> { if(!moved) view.performClick() else settings().edit().putInt("panel_x_$mode",params.x).putInt("panel_y_$mode",params.y).apply(); true }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    override fun onDestroy() {
        scanId++
        auto = false
        handler.removeCallbacksAndMessages(null)
        runCatching { recognizer.close() }
        panel?.let { runCatching { wm.removeView(it) } }; panel = null; super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_MODE = "mt5_panel_mode"
        const val MIN = 0; const val COMPACT = 1; const val FULL = 2
        private val DARK = Color.rgb(7, 20, 37)
        private val PANEL = Color.rgb(15, 35, 57)
        private val CARD = Color.rgb(10, 27, 46)
        private val BUTTON = Color.rgb(29, 54, 78)
        private val BORDER = Color.rgb(58, 105, 139)
        private val CYAN = Color.rgb(0, 224, 242)
        private val GREEN = Color.rgb(46, 245, 87)
        private val RED = Color.rgb(239, 54, 65)
        private val WHITE = Color.WHITE
    }
}
