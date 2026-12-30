package com.trades84.botstockity

import android.app.Activity
import android.animation.ValueAnimator
import android.content.res.ColorStateList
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
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.ColorFilter
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.content.ContentValues
import android.os.Build
import android.provider.MediaStore
import android.widget.ImageView
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.animation.LinearInterpolator
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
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
    private lateinit var resultView: TextView
    private lateinit var capturePreview: ImageView
    private lateinit var summaryTable: android.widget.TableLayout
    private lateinit var factorTable: android.widget.TableLayout
    private lateinit var resultDetailView: TextView
    private lateinit var detailToggle: TextView
    private lateinit var outcomeRow: LinearLayout
    private var rawDetailsExpanded = false
    private lateinit var scanButton: Button
    private var market = "--"
    private val autoOrderClient by lazy { AutoOrderSimulationClient(this, "ENGINE") }
    private var payout = "--"
    private var readerStatus = "Menunggu pembacaan market dari Browser Stockity..."
    private var busy = false
    private var scanBoxWidthFraction = 0.84f
    private var scanBoxHeightFraction = 0.56f
    private var scanBoxOffsetXFraction = 0f
    private var scanBoxOffsetYFraction = 0f
    private var resultPanelExpanded = false
    private var scanGuideView: android.view.View? = null
    private var chartStageView: android.view.View? = null
    private var resultPanelView: android.view.View? = null
    private var panelVisibilityButton: android.widget.TextView? = null
    private var scanVisualState = "idle"
    private var scanVisualSignal = "WAIT"
    private var scanAnimationPhase = 0f
    private var scanAnimationProgress = 0f
    private var scanPendingVisualState: String? = null
    private var scanPendingVisualSignal = "WAIT"
    private val scanAnimationTick = object : Runnable {
        override fun run() {
            if (scanVisualState != "scanning") return
            // Satu lintasan linear dari atas ke bawah; tidak memakai sin() agar tidak bolak-balik.
            scanAnimationProgress = (scanAnimationProgress + 16f / 1400f).coerceAtMost(1f)
            scanAnimationPhase = scanAnimationProgress
            if (scanAnimationProgress >= 1f) {
                val completedState = scanPendingVisualState
                if (completedState != null) {
                    scanVisualState = completedState
                    scanVisualSignal = scanPendingVisualSignal
                    scanPendingVisualState = null
                    busy = false
                    scanButton.isEnabled = true
                    scanButton.text = "◎\nSCAN\nENGINE"
                    scanShimmer.stop()
                } else {
                    // Garis berhenti di batas bawah sambil menunggu analisis selesai.
                    scanVisualState = "scan_waiting"
                }
                scanGuideView?.invalidate()
                return
            }
            scanGuideView?.invalidate()
            handler.postDelayed(this, 16L)
        }
    }
    private val amountResultReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != StockityAmountActions.ACTION_AMOUNT_RESULT) return
            val ok = intent.getBooleanExtra(StockityAmountActions.EXTRA_SUCCESS, false)
            val message = intent.getStringExtra(StockityAmountActions.EXTRA_MESSAGE) ?: "Gagal"
            amountStatusView?.text = message
            amountStatusView?.setTextColor(if (ok) Color.rgb(65, 220, 145) else Color.rgb(255, 105, 105))
            if (autoAwaitingAmount) {
                if (ok) {
                    autoAwaitingAmount = false
                    handler.postDelayed(autoScanTick, 2_000L)
                } else if (autoAmountRetries < 3) {
                    // Stockity kadang menimpa nilai tepat setelah order selesai: isi ulang.
                    autoAmountRetries++
                    AutoOrderDemoClick.log(applicationContext, "NOMINAL",
                        "ulang $autoAmountRetries/3, target $lastSubmittedAmount: $message")
                    handler.removeCallbacks(autoAmountRetry)
                    handler.postDelayed(autoAmountRetry, 3_000L)
                } else {
                    autoStop("nominal gagal diterapkan: $message")
                }
            }
        }
    }
    private var amountStatusView: TextView? = null

    private val autoSession = AutoOrderSession()
    private var autoButton: Button? = null
    private var autoResultEnabled = false
    private var autoAwaitingAmount = false
    private var autoAmountRetries = 0
    private var dailyView: TextView? = null

    private fun today(): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())

    private fun dailyTotal(): Long =
        DailyProfit.total(prefs.getString("daily_day", null), prefs.getLong("daily_total", 0L), today())

    private fun dailyTarget(): Long = prefs.getLong("daily_target", 0L)

    // ---- Mode RIIL (terpisah dari catatan demo) ----
    private var liveSessionNet = 0L
    private var liveLimits: AutoOrderLiveGuard.Limits? = null
    private var liveButton: Button? = null

    private fun liveDailyTotal(): Long =
        DailyProfit.total(prefs.getString("live_daily_day", null), prefs.getLong("live_daily_total", 0L), today())

    /** Total harian yang dipakai target/batas: RIIL jika sesi aktif adalah RIIL, selain itu demo. */
    private fun activeDailyTotal(): Long = if (AutoOrderDemoClick.live) liveDailyTotal() else dailyTotal()

    private fun refreshDaily() {
        val target = if (dailyTarget() > 0L) DailyProfit.rupiah(dailyTarget()) else "tanpa batas"
        dailyView?.text = "Keuntungan hari ini (demo): ${DailyProfit.rupiah(dailyTotal())}\n" +
            "Untung/rugi hari ini (RIIL): ${DailyProfit.rupiah(liveDailyTotal())}\nTarget: $target"
    }

    private fun recordDaily(outcome: String) {
        val wasLive = AutoOrderDemoClick.openLive
        val delta = DailyProfit.delta(outcome, AutoOrderDemoClick.openStake, AutoOrderDemoClick.openReturn,
            payout.filter(Char::isDigit).toIntOrNull())
        AutoOrderDemoClick.openStake = 0L
        AutoOrderDemoClick.openReturn = 0L
        AutoOrderDemoClick.openLive = false
        if (delta == null) return
        if (wasLive) {
            liveSessionNet += delta
            prefs.edit().putLong("live_daily_total", liveDailyTotal() + delta).putString("live_daily_day", today()).apply()
        } else {
            prefs.edit().putLong("daily_total", dailyTotal() + delta).putString("daily_day", today()).apply()
        }
        refreshDaily()
    }
    private var lastSubmittedAmount = 0L
    private val autoAmountRetry = Runnable {
        if (autoSession.active && autoAwaitingAmount) {
            sendBroadcast(Intent(StockityAmountActions.ACTION_SET_AMOUNT).setPackage(packageName)
                .putExtra(StockityAmountActions.EXTRA_AMOUNT, lastSubmittedAmount)
                .putExtra(StockityAmountActions.EXTRA_MAX, Long.MAX_VALUE))
        }
    }
    private var autoScanAttempts = 0
    private val autoScanTick = Runnable { autoScan() }

    private fun autoLabel() {
        autoButton?.text = if (autoSession.active) "STOP SEMI-OTOMATIS${if (AutoOrderDemoClick.live) " RIIL" else ""} (${autoSession.summary()})"
            else "MULAI SEMI-OTOMATIS DEMO"
        liveButton?.text = if (autoSession.active && AutoOrderDemoClick.live) "STOP RIIL (${autoSession.summary()})"
            else "MULAI SEMI-OTOMATIS RIIL"
        autoButton?.keepScreenOn = autoSession.active
    }

    private fun autoStop(reason: String) {
        if (!autoSession.active) {
            // Pengaman: mode RIIL tidak boleh tersisa di luar sesi.
            AutoOrderDemoClick.live = false
            AutoOrderDemoClick.liveEntryCheck = null
            return
        }
        val summary = autoSession.summary()
        val wasLive = AutoOrderDemoClick.live
        autoSession.stop()
        AutoOrderDemoClick.live = false
        AutoOrderDemoClick.liveEntryCheck = null
        autoAwaitingAmount = false
        handler.removeCallbacks(autoScanTick)
        handler.removeCallbacks(autoAmountRetry)
        AutoOrderDemoClick.listener = null
        AutoOrderDemoClick.resultListener = null
        AutoOrderDemoClick.cancelResultWatch()
        AutoOrderDemoClick.arm(false)
        AutoOrderDemoClick.log(applicationContext, "SESI", "BERHENTI${if (wasLive) " (RIIL)" else ""}: $reason | $summary")
        autoLabel()
    }

    private fun autoStart(live: Boolean = false) {
        autoSession.start()
        autoScanAttempts = 0
        liveSessionNet = 0L
        AutoOrderDemoClick.live = live
        if (live) {
            val limits = liveLimits
            AutoOrderDemoClick.liveMaxStake = limits?.maxStake ?: 0L
            AutoOrderDemoClick.liveEntryCheck = { stake ->
                if (limits == null) "batas RIIL belum diset"
                else AutoOrderLiveGuard.checkEntry(stake, liveSessionNet, liveDailyTotal(), limits)
            }
        } else {
            AutoOrderDemoClick.liveMaxStake = 0L
            AutoOrderDemoClick.liveEntryCheck = null
        }
        AutoOrderDemoClick.listener = { clicked ->
            if (clicked) { autoSession.onClicked(); autoLabel() }
            else autoStop("klik ditolak atau tidak pasti")
        }
        AutoOrderDemoClick.resultListener = { outcome ->
            if (autoSession.active && autoResultEnabled && AdaptiveFactorWeights.hasPending(prefs)) {
                if (outcome == null) android.widget.Toast.makeText(this,
                    "Hasil tidak terbaca. Tekan WIN/LOSS manual.", android.widget.Toast.LENGTH_LONG).show()
                // Memakai tombol yang sama dengan input manual, sehingga alurnya identik.
                else outcomeRow.getChildAt(if (outcome == "MENANG") 0 else 1).performClick()
            }
        }
        AutoOrderDemoClick.log(applicationContext, "SESI", if (live) "MULAI (RIIL)" else "MULAI")
        autoLabel()
        autoScan()
    }

    /** Dialog konfirmasi RIIL: batas ditentukan pengguna, harus mengetik RIIL. Batas tidak punya nilai bawaan. */
    private fun confirmLiveStart(sequence: List<Long>) {
        if (sequence.isEmpty()) {
            android.widget.Toast.makeText(this, "Urutan nominal belum valid.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        val worst = AutoOrderLiveGuard.worstCase(sequence)
        fun field(hint: String, key: String) = android.widget.EditText(this).apply {
            this.hint = hint
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            prefs.getLong(key, 0L).takeIf { it > 0L }?.let { setText(it.toString()) }
        }
        val maxStake = field("Batas nominal per order (Rp)", "live_max_stake")
        val maxSession = field("Batas rugi per sesi (Rp)", "live_max_session_loss")
        val maxDaily = field("Batas rugi per hari (Rp)", "live_max_daily_loss")
        val confirm = android.widget.EditText(this).apply { hint = "Ketik ${AutoOrderLiveGuard.CONFIRM_WORD} untuk melanjutkan" }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), 0)
            addView(maxStake); addView(maxSession); addView(maxDaily); addView(confirm)
        }
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("MULAI SEMI-OTOMATIS RIIL")
            .setView(ScrollView(this).apply { addView(box) })
            .setMessage("Ini memakai UANG SUNGGUHAN. Setiap KALAH menaikkan nominal ke kolom berikutnya. " +
                "Kerugian terburuk satu sesi (semua kolom kalah): ${DailyProfit.rupiah(worst)}. " +
                "Kerugian tidak dijamin kembali oleh kolom berikutnya. Isi batas, lalu ketik ${AutoOrderLiveGuard.CONFIRM_WORD}.")
            .setPositiveButton("MULAI", null)
            .setNegativeButton("BATAL", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val limits = AutoOrderLiveGuard.Limits(
                    maxStake.text.toString().toLongOrNull() ?: 0L,
                    maxSession.text.toString().toLongOrNull() ?: 0L,
                    maxDaily.text.toString().toLongOrNull() ?: 0L)
                val problem = when {
                    confirm.text.toString().trim() != AutoOrderLiveGuard.CONFIRM_WORD ->
                        "Ketik ${AutoOrderLiveGuard.CONFIRM_WORD} untuk konfirmasi."
                    else -> AutoOrderLiveGuard.checkStart(sequence, limits, liveDailyTotal())
                }
                if (problem != null) {
                    android.widget.Toast.makeText(this, problem, android.widget.Toast.LENGTH_LONG).show()
                    return@setOnClickListener
                }
                prefs.edit().putLong("live_max_stake", limits.maxStake)
                    .putLong("live_max_session_loss", limits.maxSessionLoss)
                    .putLong("live_max_daily_loss", limits.maxDailyLoss).apply()
                liveLimits = limits
                dialog.dismiss()
                autoStart(live = true)
            }
        }
        dialog.show()
    }

    private fun autoScan() {
        if (!autoSession.active || AdaptiveFactorWeights.hasPending(prefs)) return
        // Scan hanya saat candle tersisa 15 detik.
        val wait = AutoOrderDemoTiming.millisUntilScan(AutoOrderDemoClick.stockityNow())
        if (wait > 0L) {
            handler.removeCallbacks(autoScanTick)
            handler.postDelayed(autoScanTick, wait)
            return
        }
        if (busy) { handler.postDelayed(autoScanTick, 1_000L); return }
        if (++autoScanAttempts > 30) { autoStop("tidak ada sinyal setelah 30 kali scan"); return }
        AutoOrderDemoClick.arm(true)
        runIndependentScan()
    }

    private val scanShimmer = ScanButtonShimmerDrawable()
    private val prefs by lazy { getSharedPreferences("engine_analysis_state", MODE_PRIVATE) }

    private val marketReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                InternalMarketActions.ACTION_MARKET -> {
                    market = intent.getStringExtra("market") ?: market
                    payout = intent.getStringExtra("payout") ?: payout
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
        autoOrderClient.start()
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = Color.rgb(10, 17, 29)
        window.navigationBarColor = Color.rgb(10, 17, 29)
        // Bingkai scan memakai lebar layar penuh; tinggi terakhir tetap dapat disetel pengguna.
        scanBoxWidthFraction = 1.0f
        scanBoxHeightFraction = prefs.getFloat("scan_box_height_fraction", 0.56f).coerceIn(0.30f, 0.92f)
        scanBoxOffsetXFraction = 0f
        scanBoxOffsetYFraction = 0f
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(0), 0, dp(66))
            setBackgroundColor(Color.TRANSPARENT)
        }

        val marketPrefs = getSharedPreferences("engine_market_state", MODE_PRIVATE)
        market = marketPrefs.getString("market", "--") ?: "--"
        payout = marketPrefs.getString("payout", "--") ?: "--"
        val lastReadAt = marketPrefs.getLong("read_at", 0L)
        if (lastReadAt > 0L && System.currentTimeMillis() - lastReadAt < 15000L) {
            readerStatus = "Market tersimpan dari pembacaan terbaru"
        }
        status = text(readerStatus, 9, 0xffaabbd0.toInt())
        status.setPadding(dp(5), dp(2), dp(5), dp(2))
        status.visibility = android.view.View.GONE

        // Area ini transparan: chart tetap berasal dari WebView Stockity yang sudah ada.
        // Lapisan scan hanya menggambar bingkai dan garis di atas chart, bukan membuat chart baru.
        val chartStage = android.widget.FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            isClickable = false
        }
        val scanGuide = object : android.view.View(this) {
            private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(0, 225, 239)
                style = Paint.Style.STROKE
                strokeWidth = dp(2).toFloat()
                setShadowLayer(dp(7).toFloat(), 0f, 0f, Color.rgb(0, 210, 235))
            }
            private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(235, 0, 235, 245)
                strokeWidth = dp(2).toFloat()
                setShadowLayer(dp(8).toFloat(), 0f, 0f, Color.CYAN)
            }
            private val signalRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(2).toFloat() }
            private val signalAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(3).toFloat(); strokeCap = Paint.Cap.ROUND }
            private val signalTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = Typeface.create("sans-serif", Typeface.BOLD_ITALIC)
            }
            private val signalArrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = dp(7).toFloat()
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            override fun onDraw(canvas: Canvas) {
                super.onDraw(canvas)
                val boxWidth = (width - dp(4)).coerceAtLeast(1) * scanBoxWidthFraction
                val boxHeight = height * scanBoxHeightFraction
                val centerX = width / 2f
                val centerY = height / 2f + height * scanBoxOffsetYFraction
                val left = centerX - boxWidth / 2f
                val right = centerX + boxWidth / 2f
                val top = centerY - boxHeight / 2f
                val bottom = centerY + boxHeight / 2f
                canvas.drawRoundRect(left, top, right, bottom, dp(14).toFloat(), dp(14).toFloat(), framePaint)
                // Animasi garis barcode tetap dihapus. Visual BUY/SELL dikembalikan.
                if (scanVisualState == "signal") {
                    val isBuy = scanVisualSignal == "BUY"
                    val signalColor = if (isBuy) Color.rgb(35, 255, 95) else Color.rgb(255, 76, 83)
                    val cx = centerX
                    val cy = (top + bottom) / 2f
                    val radius = minOf(boxWidth, boxHeight) * 0.205f
                    val pulse = 1f + 0.025f * kotlin.math.sin(scanAnimationPhase.toDouble()).toFloat()
                    signalRingPaint.color = Color.argb(145, Color.red(signalColor), Color.green(signalColor), Color.blue(signalColor))
                    signalRingPaint.setShadowLayer(dp(12).toFloat(), 0f, 0f, signalColor)
                    signalAccentPaint.color = Color.argb(205, Color.red(signalColor), Color.green(signalColor), Color.blue(signalColor))
                    signalAccentPaint.setShadowLayer(dp(9).toFloat(), 0f, 0f, signalColor)
                    signalTextPaint.color = signalColor
                    signalTextPaint.textSize = dp(37).toFloat()
                    signalTextPaint.setShadowLayer(dp(12).toFloat(), 0f, 0f, signalColor)
                    signalArrowPaint.color = signalColor
                    signalArrowPaint.setShadowLayer(dp(10).toFloat(), 0f, 0f, signalColor)
                    canvas.drawCircle(cx, cy, radius * pulse, signalRingPaint)
                    signalAccentPaint.strokeWidth = dp(1).toFloat()
                    canvas.drawCircle(cx, cy, radius * 0.88f, signalAccentPaint)
                    signalAccentPaint.strokeWidth = dp(3).toFloat()
                    canvas.drawArc(cx - radius * 1.08f, cy - radius * 1.08f, cx + radius * 1.08f, cy + radius * 1.08f,
                        if (isBuy) 205f else 25f, 125f, false, signalAccentPaint)
                    val arrow = android.graphics.Path().apply {
                        val direction = if (isBuy) 1f else -1f
                        val y = cy - radius * 0.08f
                        moveTo(cx - radius * 0.30f, y + direction * radius * 0.04f)
                        lineTo(cx, y - direction * radius * 0.25f)
                        lineTo(cx + radius * 0.30f, y + direction * radius * 0.04f)
                        moveTo(cx - radius * 0.30f, y + direction * radius * 0.27f)
                        lineTo(cx, y - direction * radius * 0.02f)
                        lineTo(cx + radius * 0.30f, y + direction * radius * 0.27f)
                    }
                    canvas.drawPath(arrow, signalArrowPaint)
                    canvas.drawText(scanVisualSignal, cx, cy + radius * 0.58f, signalTextPaint)
                }

                // Handle tengah bawah hanya mengubah tinggi; lebar bingkai selalu selebar layar.
                canvas.drawCircle(centerX, bottom, dp(10).toFloat(), linePaint)
            }
        }.apply {
            alpha = 0.92f
            isClickable = true
            var startY = 0f
            var startHeight = scanBoxHeightFraction
            var startOffsetY = scanBoxOffsetYFraction
            var gesture = 0 // 0=none, 2=resize height only
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        val boxHeight = height * scanBoxHeightFraction
                        val centerX = width / 2f
                        val centerY = height / 2f + height * scanBoxOffsetYFraction
                        val bottom = centerY + boxHeight / 2f
                        gesture = if (
                            kotlin.math.abs(event.x - centerX) <= dp(38) &&
                            event.y >= bottom - dp(38)
                        ) 2 else 0
                        if (gesture != 0) {
                            startY = event.y
                            startHeight = scanBoxHeightFraction
                            startOffsetY = scanBoxOffsetYFraction
                            view.parent.requestDisallowInterceptTouchEvent(true)
                        }
                        gesture != 0
                    }
                    android.view.MotionEvent.ACTION_MOVE -> {
                        if (gesture == 2) {
                            scanBoxHeightFraction = (startHeight +
                                2f * (event.y - startY) / height.coerceAtLeast(1)
                            ).coerceIn(0.30f, 0.92f)
                            // Jaga bingkai tetap di dalam area chart saat tinggi berubah.
                            val halfH = scanBoxHeightFraction / 2f
                            scanBoxOffsetYFraction = startOffsetY.coerceIn(-0.5f + halfH, 0.5f - halfH)
                        } else return@setOnTouchListener false
                        view.invalidate()
                        true
                    }
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                        val handled = gesture != 0
                        if (handled) prefs.edit()
                            .putFloat("scan_box_height_fraction", scanBoxHeightFraction)
                            .apply()
                        gesture = 0
                        handled
                    }
                    else -> gesture != 0
                }
            }
        }
        scanGuideView = scanGuide
        chartStageView = chartStage
        chartStage.addView(scanGuide, android.widget.FrameLayout.LayoutParams(-1, -1))
        root.addView(chartStage, LinearLayout.LayoutParams(-1, 0, 1.0f).apply {
            topMargin = dp(4)
            bottomMargin = dp(2)
        })

        scanButton = Button(this).apply {
            text = "◎\nSCAN\nENGINE"
            textSize = 13f
            letterSpacing = 0.01f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            isAllCaps = false
            gravity = Gravity.CENTER
            minWidth = 0
            minHeight = 0
            setPadding(dp(4), dp(4), dp(4), dp(4))
            val buttonGradient = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xff073b48.toInt(), 0xff061d2b.toInt())).apply {
                setShape(GradientDrawable.OVAL)
                setStroke(dp(2), Color.rgb(0, 235, 225))
            }
            val mask = GradientDrawable().apply {
                setShape(GradientDrawable.OVAL)
                setColor(Color.WHITE)
            }
            background = RippleDrawable(ColorStateList.valueOf(0x66FFFFFF), buttonGradient, mask)
            foreground = scanShimmer
            elevation = dp(5).toFloat()
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> view.animate().scaleX(0.975f).scaleY(0.975f).setDuration(85L).start()
                    android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL ->
                        view.animate().scaleX(1f).scaleY(1f).setDuration(130L).start()
                }
                false
            }
            setOnClickListener { runIndependentScan() }
        }
        val resultPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(6))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xff101e30.toInt())
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), Color.rgb(44, 76, 101))
            }
        }
        val panelHandle = android.view.View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.rgb(70, 91, 112))
                cornerRadius = dp(3).toFloat()
            }
        }
        resultPanel.addView(panelHandle, LinearLayout.LayoutParams(dp(56), dp(5)).apply {
            gravity = Gravity.CENTER
            bottomMargin = dp(5)
        })
        val resultHeading = text("HASIL ANALISIS  •  FAKTOR", 12, Color.rgb(35,205,220), true).apply {
            visibility = android.view.View.GONE
        }
        resultPanel.addView(resultHeading)
        resultView = text("", 12, Color.WHITE).apply {
            setLineSpacing(dp(3).toFloat(), 1.02f)
        }
        resultView.setPadding(dp(8), dp(8), dp(8), dp(8))
        summaryTable = android.widget.TableLayout(this).apply {
            isStretchAllColumns = true
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        factorTable = android.widget.TableLayout(this).apply {
            isStretchAllColumns = true
            setPadding(dp(4), dp(4), dp(4), dp(8))
        }
        resultDetailView = text("", 11, Color.WHITE).apply {
            setLineSpacing(dp(3).toFloat(), 1.02f)
            setPadding(dp(8), dp(4), dp(8), dp(8))
        }
        detailToggle = text("DETAIL NILAI MENTAH FAKTOR    ▸", 11, Color.rgb(45, 205, 220), true).apply {
            setPadding(dp(8), dp(10), dp(8), dp(6))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                rawDetailsExpanded = !rawDetailsExpanded
                resultDetailView.visibility = if (rawDetailsExpanded) android.view.View.VISIBLE else android.view.View.GONE
                text = if (rawDetailsExpanded) "DETAIL NILAI MENTAH FAKTOR    ▾" else "DETAIL NILAI MENTAH FAKTOR    ▸"
            }
        }
        resultDetailView.visibility = android.view.View.GONE
        capturePreview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            visibility = android.view.View.GONE
            isClickable = true
            contentDescription = "Sentuh untuk melihat screenshot Engine ukuran besar"
            setOnClickListener { openScreenshotZoom() }
        }
        // Pengaturan ambang selisih BUY/SELL untuk keputusan Engine.
        val scoreSettingRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(3), dp(14), dp(3))
        }
        val scoreSettingLabel = text("SELISIH SKOR MINIMUM", 11, Color.rgb(190, 210, 225), true)
        scoreSettingRow.addView(scoreSettingLabel, LinearLayout.LayoutParams(0, dp(42), 1f))
        val scoreDifferenceInput = android.widget.EditText(this).apply {
            setText(prefs.getInt("minimum_score_difference_points", Stage6Engine.DEFAULT_SCORE_DIFFERENCE_POINTS).toString())
            setTextColor(Color.WHITE)
            setHintTextColor(0xff91a5b8.toInt())
            hint = "10"
            textSize = 15f
            gravity = Gravity.CENTER
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            isSingleLine = true
            filters = arrayOf(android.text.InputFilter.LengthFilter(2))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xff172b40.toInt())
                cornerRadius = dp(8).toFloat()
                setStroke(dp(1), Color.rgb(44, 190, 205))
            }
            setPadding(dp(8), dp(4), dp(8), dp(4))
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    s?.toString()?.toIntOrNull()?.takeIf { it in 1..50 }?.let {
                        prefs.edit().putInt("minimum_score_difference_points", it).apply()
                    }
                }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
            setOnFocusChangeListener { _, hasFocus ->
                if (!hasFocus) {
                    val value = text.toString().toIntOrNull()?.coerceIn(1, 50)
                        ?: prefs.getInt("minimum_score_difference_points", Stage6Engine.DEFAULT_SCORE_DIFFERENCE_POINTS)
                    prefs.edit().putInt("minimum_score_difference_points", value).apply()
                    if (text.toString() != value.toString()) setText(value.toString())
                }
            }
        }
        scoreSettingRow.addView(scoreDifferenceInput, LinearLayout.LayoutParams(dp(64), dp(38)))

        // Filter sideways dapat diaktifkan/nonaktifkan tanpa mematikan filter volatilitas atau timer.
        val sidewaysFilterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(2), dp(14), dp(2))
        }
        val sidewaysFilterLabel = text("FILTER STRUKTUR PASAR SIDEWAYS", 11, Color.rgb(190, 210, 225), true)
        sidewaysFilterRow.addView(sidewaysFilterLabel, LinearLayout.LayoutParams(0, dp(44), 1f))
        val sidewaysFilterSwitch = android.widget.Switch(this).apply {
            isChecked = prefs.getBoolean("engine_sideways_filter_enabled", true)
            contentDescription = "Aktifkan filter struktur pasar sideways"
            setOnCheckedChangeListener { _, enabled ->
                prefs.edit().putBoolean("engine_sideways_filter_enabled", enabled).apply()
                status.text = if (enabled) "Filter sideways AKTIF" else "Filter sideways NONAKTIF; filter volatilitas dan timer tetap berlaku"
            }
        }
        sidewaysFilterRow.addView(sidewaysFilterSwitch, LinearLayout.LayoutParams(-2, dp(44)))

        // Penyimpanan screenshot Engine dapat dikendalikan pengguna dan tersimpan antar-sesi.
        val screenshotSaveRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(2), dp(14), dp(2))
        }
        val screenshotSaveLabel = text("SIMPAN SCREENSHOT HASIL SCAN", 11, Color.rgb(190, 210, 225), true)
        screenshotSaveRow.addView(screenshotSaveLabel, LinearLayout.LayoutParams(0, dp(44), 1f))
        val screenshotSaveSwitch = android.widget.Switch(this).apply {
            isChecked = prefs.getBoolean("engine_save_screenshots_enabled", false)
            contentDescription = "Simpan screenshot hasil scan Engine ke Download/BotStockity"
            setOnCheckedChangeListener { _, enabled ->
                prefs.edit().putBoolean("engine_save_screenshots_enabled", enabled).apply()
                status.text = if (enabled) "Penyimpanan screenshot AKTIF • Download/BotStockity" else "Penyimpanan screenshot NONAKTIF • file lama tetap tersimpan"
            }
        }
        screenshotSaveRow.addView(screenshotSaveSwitch, LinearLayout.LayoutParams(-2, dp(44)))

        // Statistik hasil yang dikonfirmasi di Engine; disimpan terpisah dari data pembelajaran.
        fun statCount(key: String) = prefs.getInt(key, 0).coerceAtLeast(0)
        lateinit var winStat: TextView
        lateinit var lossStat: TextView
        lateinit var cancelStat: TextView
        lateinit var rateStat: TextView
        lateinit var totalStat: TextView
        fun refreshEngineStats() {
            val wins = statCount("engine_stats_win")
            val losses = statCount("engine_stats_loss")
            val cancelled = statCount("engine_stats_cancel")
            val decided = wins + losses
            val rate = if (decided > 0) wins * 100.0 / decided else 0.0
            winStat.text = wins.toString()
            lossStat.text = losses.toString()
            cancelStat.text = cancelled.toString()
            rateStat.text = String.format(Locale.US, "%.2f%%", rate)
            totalStat.text = "TOTAL TRANSAKSI  ${wins + losses + cancelled}"
        }
        val engineStatsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xff142438.toInt())
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.rgb(44, 76, 101))
            }
        }
        engineStatsCard.addView(text("STATISTIK PERFORMA ENGINE", 11, Color.rgb(45, 205, 220), true))
        val statsCells = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(6))
        }
        fun statCell(label: String, valueColor: Int): LinearLayout {
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(3), dp(8), dp(3), dp(8))
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(0xff1a3047.toInt())
                    cornerRadius = dp(7).toFloat()
                }
            }
            val value = text("0", 20, valueColor, true).apply { gravity = Gravity.CENTER }
            cell.addView(value, LinearLayout.LayoutParams(-1, -2))
            cell.addView(text(label, 10, Color.rgb(205, 218, 230), true).apply { gravity = Gravity.CENTER })
            when (label) {
                "WIN" -> winStat = value
                "LOSS" -> lossStat = value
                "BATAL" -> cancelStat = value
            }
            return cell
        }
        listOf(
            statCell("WIN", Color.rgb(74, 222, 128)),
            statCell("LOSS", Color.rgb(251, 113, 133)),
            statCell("BATAL", Color.rgb(203, 213, 225))
        ).forEach { statsCells.addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) }) }
        engineStatsCard.addView(statsCells)
        rateStat = text("0.00%", 23, Color.rgb(74, 222, 128), true).apply { gravity = Gravity.CENTER }
        engineStatsCard.addView(text("WINRATE", 10, Color.rgb(145, 221, 232), true).apply { gravity = Gravity.CENTER })
        engineStatsCard.addView(rateStat, LinearLayout.LayoutParams(-1, -2))
        totalStat = text("TOTAL TRANSAKSI  0", 10, Color.rgb(190, 210, 225), true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, 0)
        }
        engineStatsCard.addView(totalStat)
        refreshEngineStats()


        var handleProgressOutcome: ((String) -> Unit)? = null
        outcomeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(4), dp(6), dp(4))
        }
        listOf("WIN" to "MENANG", "LOSS" to "KALAH", "BATAL" to "BATAL").forEach { (label, outcome) ->
            outcomeRow.addView(Button(this).apply {
                text = label
                textSize = 10f
                isAllCaps = false
                setTextColor(Color.WHITE)
                setOnClickListener {
                    AutoOrderDemoClick.cancelResultWatch()
                    recordDaily(outcome)
                    AdaptiveFactorWeights.recordOutcome(prefs, outcome)
                    if (outcome == "MENANG" || outcome == "KALAH") handleProgressOutcome?.invoke(outcome)
                    else autoStop("hasil BATAL")
                    if (DailyProfit.reached(activeDailyTotal(), dailyTarget())) autoStop("target harian tercapai")
                    val statsKey = when (outcome) {
                        "MENANG" -> "engine_stats_win"
                        "KALAH" -> "engine_stats_loss"
                        else -> "engine_stats_cancel"
                    }
                    prefs.edit().putInt(statsKey, statCount(statsKey) + 1).apply()
                    refreshEngineStats()
                    // Setelah WIN/LOSS/BATAL dikonfirmasi, hilangkan visual BUY/SELL dari chart.
                    scanVisualState = "idle"
                    scanVisualSignal = "WAIT"
                    scanPendingVisualState = null
                    scanGuideView?.invalidate()
                    outcomeRow.visibility = if (AdaptiveFactorWeights.hasPending(prefs)) android.view.View.VISIBLE else android.view.View.GONE
                    val count = AdaptiveFactorWeights.sampleCount(prefs)
                    android.widget.Toast.makeText(this@EngineAnalysisActivity,
                        if (outcome == "BATAL") "Hasil dibatalkan; tidak melatih bobot." else "Hasil Engine tersimpan. Sampel pembelajaran: $count",
                        android.widget.Toast.LENGTH_LONG).show()
                    status.text = if (count < 20) "Bobot awal seimbang • butuh 20 hasil WIN/LOSS (saat ini $count)" else "Bobot adaptif diperbarui dari $count hasil Engine"
                }
            }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(4) })
        }
        outcomeRow.visibility = if (AdaptiveFactorWeights.hasPending(prefs)) android.view.View.VISIBLE else android.view.View.GONE


        val amountControls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = GradientDrawable().apply {
                setColor(0xff142438.toInt())
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), Color.rgb(44, 76, 101))
            }
        }
        amountControls.addView(text("GANTI NOMINAL • DEMO / RIIL", 11, Color.rgb(45, 205, 220), true))
        val amountFields = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        fun amountEdit(hintText: String, initial: String): android.widget.EditText =
            android.widget.EditText(this).apply {
                setText(initial); hint = hintText; textSize = 13f
                setTextColor(Color.WHITE); setHintTextColor(0xff91a5b8.toInt())
                gravity = Gravity.CENTER; inputType = android.text.InputType.TYPE_CLASS_NUMBER
                isSingleLine = true; filters = arrayOf(android.text.InputFilter.LengthFilter(9))
                setPadding(dp(6), dp(3), dp(6), dp(3))
                background = GradientDrawable().apply {
                    setColor(0xff0d1b2a.toInt()); cornerRadius = dp(7).toFloat()
                    setStroke(dp(1), Color.rgb(44, 190, 205))
                }
            }
        val sequenceSettings = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val amountInput = amountEdit("Nominal Awal", "14000")
        val multiplierOptions = listOf("OFF", "2×", "2,5×", "3×", "3,5×", "4×")
        val countOptions = listOf("2", "3", "4", "5")
        fun makeAmountSpinner(items: List<String>, initial: Int): android.widget.Spinner {
            val adapter = android.widget.ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
            return android.widget.Spinner(this).apply {
                this.adapter = adapter
                setSelection(initial)
                background = GradientDrawable().apply {
                    setColor(0xff0d1b2a.toInt()); cornerRadius = dp(7).toFloat()
                    setStroke(dp(1), Color.rgb(44, 190, 205))
                }
            }
        }
        val multiplierSpinner = makeAmountSpinner(multiplierOptions, 3)
        val columnCountSpinner = makeAmountSpinner(countOptions, 3)
        fun settingBox(label: String, control: android.view.View): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(text(label, 10, 0xffaabbd0.toInt()))
            addView(control, LinearLayout.LayoutParams(-1, dp(42)))
        }
        val nominalBox = settingBox("Nominal Awal", amountInput)
        val multiplierBox = settingBox("Pengali", multiplierSpinner)
        val countBox = settingBox("Jumlah Kolom", columnCountSpinner)
        sequenceSettings.addView(nominalBox, LinearLayout.LayoutParams(0, -2, 1.55f).apply { marginEnd = dp(5) })
        sequenceSettings.addView(multiplierBox, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(5) })
        sequenceSettings.addView(countBox, LinearLayout.LayoutParams(0, -2, 1.05f))
        amountControls.addView(sequenceSettings)
        amountControls.addView(text("OFF: nominal tetap. Pilih pengali untuk mengaktifkan progresif WIN/LOSS.", 9, 0xffaabbd0.toInt()))
        val amountColumnRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(4)) }
        amountControls.addView(amountColumnRow, LinearLayout.LayoutParams(-1, dp(46)))
        fun selectedMultiplier(): String = multiplierOptions[multiplierSpinner.selectedItemPosition].replace("×", "").replace(",", ".")
        var currentAmountIndex = 0
        var currentSequence: List<Long> = emptyList()
        fun submitAmount(value: Long) {
            val validated = StockityAmountActions.validate(value.toString(), Long.MAX_VALUE)
            if (validated == null) {
                amountStatusView?.text = "Gagal: nominal minimal Rp14.000 atau angka tidak valid."
                amountStatusView?.setTextColor(Color.rgb(255, 105, 105)); return
            }
            amountStatusView?.text = "Memproses verifikasi nominal..."
            amountStatusView?.setTextColor(Color.rgb(45, 205, 220))
            lastSubmittedAmount = validated
            sendBroadcast(Intent(StockityAmountActions.ACTION_SET_AMOUNT).setPackage(packageName)
                .putExtra(StockityAmountActions.EXTRA_AMOUNT, validated)
                .putExtra(StockityAmountActions.EXTRA_MAX, Long.MAX_VALUE))
        }
        fun compactAmountLabel(value: Long): String {
            val unit = when { value >= 1_000_000L -> "jt"; value >= 1_000L -> "k"; else -> "" }
            if (unit.isEmpty()) return value.toString()
            val divisor = if (unit == "jt") 1_000_000L else 1_000L
            val scaled = java.math.BigDecimal.valueOf(value).divide(java.math.BigDecimal.valueOf(divisor), 1, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
            return scaled.replace('.', ',') + unit
        }
        fun rebuildAmountColumns() {
            val progressiveEnabled = multiplierSpinner.selectedItemPosition != 0
            // OFF hanya mematikan progresi otomatis; kartu terakhir tetap dipertahankan.
            if (progressiveEnabled || currentSequence.isEmpty()) {
                val base = StockityAmountActions.parseDigits(amountInput.text.toString())
                val count = countOptions[columnCountSpinner.selectedItemPosition].toInt()
                val values = if (base == null) emptyList() else
                    StockityAmountActions.compoundingSequence(base, selectedMultiplier().let { if (it == "OFF") "3" else it }, count, Long.MAX_VALUE)
                if (values.isEmpty() || values.size != count) {
                    amountColumnRow.removeAllViews()
                    amountColumnRow.addView(text("Nominal awal minimal Rp14.000 dan hasil perkalian harus valid.", 9, 0xffff8585.toInt()))
                    currentSequence = emptyList()
                    currentAmountIndex = 0
                    return
                }
                // Kembali ke kolom awal hanya jika urutan nominal benar-benar berubah.
                if (values != currentSequence) {
                    currentSequence = values
                    currentAmountIndex = if (prefs.getString("amount_sequence", null) == values.joinToString(","))
                        prefs.getInt("amount_index", 0) else 0
                }
            }
            amountColumnRow.removeAllViews()
            if (currentSequence.isEmpty()) return
            currentAmountIndex = currentAmountIndex.coerceIn(0, currentSequence.lastIndex)
            currentSequence.forEachIndexed { index, value ->
                val column = Button(this).apply {
                    text = compactAmountLabel(value); textSize = 10f; isAllCaps = false; setTextColor(Color.WHITE)
                    setPadding(dp(2), dp(2), dp(2), dp(2))
                    background = GradientDrawable().apply {
                        setColor(if (index == currentAmountIndex) 0xff16a34a.toInt() else 0xff1b3045.toInt())
                        cornerRadius = dp(7).toFloat()
                        setStroke(dp(1), if (index == currentAmountIndex) 0xff4ade80.toInt() else Color.rgb(0, 205, 210))
                    }
                    setOnClickListener {
                        currentAmountIndex = index
                        rebuildAmountColumns()
                        prefs.edit().putString("amount_sequence", currentSequence.joinToString(","))
                            .putInt("amount_index", currentAmountIndex).apply()
                        submitAmount(value)
                    }
                }
                amountColumnRow.addView(column, LinearLayout.LayoutParams(0, dp(36), 1f).apply { marginEnd = if (index < currentSequence.lastIndex) dp(4) else 0 })
            }
        }
        val sequenceWatcher = object : android.text.TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) { rebuildAmountColumns() }
            override fun afterTextChanged(editable: android.text.Editable?) {}
        }
        amountInput.addTextChangedListener(sequenceWatcher)
        multiplierSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) { rebuildAmountColumns() }
        }
        columnCountSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) { rebuildAmountColumns() }
        }
        handleProgressOutcome = { outcome ->
            if (autoSession.active) {
                val liveReason = liveLimits?.takeIf { AutoOrderDemoClick.live }
                    ?.let { AutoOrderLiveGuard.afterOutcome(liveSessionNet, liveDailyTotal(), it) }
                val reason = liveReason ?: if (multiplierSpinner.selectedItemPosition == 0) "pengali OFF"
                    else autoSession.onOutcome(outcome, currentAmountIndex, currentSequence.lastIndex)
                if (reason != null) autoStop(reason)
                else {
                    autoAwaitingAmount = true
                    autoAmountRetries = 0
                    autoScanAttempts = 0
                    autoLabel()
                }
            }
            if (multiplierSpinner.selectedItemPosition != 0 && currentSequence.isNotEmpty()) {
                currentAmountIndex = when (outcome) {
                    "MENANG" -> 0
                    "KALAH" -> if (currentAmountIndex >= currentSequence.lastIndex) 0 else currentAmountIndex + 1
                    else -> currentAmountIndex
                }
                rebuildAmountColumns()
                prefs.edit().putString("amount_sequence", currentSequence.joinToString(","))
                    .putInt("amount_index", currentAmountIndex).apply()
                submitAmount(currentSequence[currentAmountIndex])
            }
        }
        amountStatusView = text("Pilih kolom nominal untuk menerapkan ke Stockity.", 10, 0xffaabbd0.toInt())
        amountControls.addView(amountStatusView)
        autoButton = Button(this).apply {
            textSize = 10f
            setOnClickListener {
                when {
                    autoSession.active -> autoStop("dihentikan pengguna")
                    multiplierSpinner.selectedItemPosition == 0 -> android.widget.Toast.makeText(
                        this@EngineAnalysisActivity, "Pilih pengali terlebih dahulu.",
                        android.widget.Toast.LENGTH_LONG).show()
                    DailyProfit.reached(dailyTotal(), dailyTarget()) -> android.widget.Toast.makeText(
                        this@EngineAnalysisActivity, "Target hari ini sudah tercapai.",
                        android.widget.Toast.LENGTH_LONG).show()
                    else -> autoStart()
                }
            }
        }
        amountControls.addView(autoButton)
        liveButton = Button(this).apply {
            textSize = 10f
            setOnClickListener {
                when {
                    autoSession.active && AutoOrderDemoClick.live -> autoStop("dihentikan pengguna")
                    autoSession.active -> android.widget.Toast.makeText(this@EngineAnalysisActivity,
                        "Hentikan sesi demo dulu.", android.widget.Toast.LENGTH_LONG).show()
                    multiplierSpinner.selectedItemPosition == 0 -> android.widget.Toast.makeText(
                        this@EngineAnalysisActivity, "Pilih pengali terlebih dahulu.",
                        android.widget.Toast.LENGTH_LONG).show()
                    DailyProfit.reached(liveDailyTotal(), dailyTarget()) -> android.widget.Toast.makeText(
                        this@EngineAnalysisActivity, "Target hari ini sudah tercapai.",
                        android.widget.Toast.LENGTH_LONG).show()
                    else -> confirmLiveStart(currentSequence)
                }
            }
        }
        amountControls.addView(liveButton)
        dailyView = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.WHITE)
        }
        amountControls.addView(dailyView)
        amountControls.addView(android.widget.EditText(this).apply {
            textSize = 12f
            setTextColor(Color.WHITE)
            setHintTextColor(Color.GRAY)
            hint = "Target harian (Rp), kosong = tanpa target"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            if (dailyTarget() > 0L) setText(dailyTarget().toString())
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: android.text.Editable?) {
                    prefs.edit().putLong("daily_target", s?.toString()?.toLongOrNull() ?: 0L).apply()
                    refreshDaily()
                }
            })
        })
        refreshDaily()
        AutoOrderDemoClick.clockLeadMillis = prefs.getLong("clock_lead_millis", 1_000L)
        amountControls.addView(Button(this).apply {
            textSize = 10f
            fun caption() = "KOREKSI WAKTU: ${AutoOrderDemoClick.clockLeadMillis / 1_000L} DTK"
            text = caption()
            setOnClickListener {
                // Berputar 0 -> 1 -> 2 -> 0 detik.
                AutoOrderDemoClick.clockLeadMillis =
                    (AutoOrderDemoClick.clockLeadMillis + 1_000L) % 3_000L
                prefs.edit().putLong("clock_lead_millis", AutoOrderDemoClick.clockLeadMillis).apply()
                text = caption()
            }
        })
        amountControls.addView(Button(this).apply {
            textSize = 10f
            text = "HASIL OTOMATIS: OFF"
            setOnClickListener {
                autoResultEnabled = !autoResultEnabled
                text = if (autoResultEnabled) "HASIL OTOMATIS: ON" else "HASIL OTOMATIS: OFF"
            }
        })
        autoLabel()
        rebuildAmountColumns()
        val amountFilter = IntentFilter(StockityAmountActions.ACTION_AMOUNT_RESULT)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(amountResultReceiver, amountFilter, RECEIVER_NOT_EXPORTED)
        else { @Suppress("DEPRECATION") registerReceiver(amountResultReceiver, amountFilter) }

        val resultContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(capturePreview, LinearLayout.LayoutParams(-1, dp(130)))
            addView(amountControls, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(4), dp(5), dp(4), dp(7)) })
            addView(resultView, LinearLayout.LayoutParams(-1, -2))
            addView(summaryTable, LinearLayout.LayoutParams(-1, -2))
            addView(scoreSettingRow, LinearLayout.LayoutParams(-1, dp(44)))
            addView(sidewaysFilterRow, LinearLayout.LayoutParams(-1, dp(48)))
            addView(screenshotSaveRow, LinearLayout.LayoutParams(-1, dp(48)))
            addView(engineStatsCard, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(6), dp(8), dp(6), dp(8)) })
            addView(outcomeRow, LinearLayout.LayoutParams(-1, dp(48)))
            addView(factorTable, LinearLayout.LayoutParams(-1, -2))
            addView(detailToggle, LinearLayout.LayoutParams(-1, -2))
            addView(resultDetailView, LinearLayout.LayoutParams(-1, -2))
        }

        renderProfessionalReport(prefs.getString("last_result", "Belum ada hasil scan.") ?: "Belum ada hasil scan.")
        val resultScroll = ScrollView(this).apply {
            isFillViewport = false
            addView(resultContent)
        }
        resultPanelView = resultPanel
        resultPanel.addView(resultScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        resultScroll.visibility = android.view.View.GONE
        resultPanel.minimumHeight = dp(34)
        resultPanel.setOnClickListener {
            resultPanelExpanded = !resultPanelExpanded
            resultScroll.visibility = if (resultPanelExpanded) android.view.View.VISIBLE else android.view.View.GONE
            resultHeading.visibility = if (resultPanelExpanded) android.view.View.VISIBLE else android.view.View.GONE
            resultPanel.layoutParams = resultPanel.layoutParams.apply {
                height = if (resultPanelExpanded) ((chartStageView?.height ?: resources.displayMetrics.heightPixels) * 0.42f).toInt() else dp(34)
                (this as? LinearLayout.LayoutParams)?.weight = 0f
            }
            resultPanel.requestLayout()
        }
        panelHandle.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    view.tag = event.rawY
                    true
                }
                android.view.MotionEvent.ACTION_UP -> {
                    val delta = event.rawY - ((view.tag as? Float) ?: event.rawY)
                    if (kotlin.math.abs(delta) > dp(12)) resultPanelExpanded = delta < 0
                    else resultPanelExpanded = !resultPanelExpanded
                    resultScroll.visibility = if (resultPanelExpanded) android.view.View.VISIBLE else android.view.View.GONE
                    resultHeading.visibility = if (resultPanelExpanded) android.view.View.VISIBLE else android.view.View.GONE
                    resultPanel.layoutParams = resultPanel.layoutParams.apply {
                        height = if (resultPanelExpanded) (resources.displayMetrics.heightPixels * 0.42f).toInt() else dp(34)
                        (this as? LinearLayout.LayoutParams)?.weight = 0f
                    }
                    resultPanel.requestLayout()
                    true
                }
                else -> true
            }
        }
        // Panel hasil berada di dalam area chart, bukan di atas kontrol transaksi Stockity.
        chartStage.addView(resultPanel, android.widget.FrameLayout.LayoutParams(
            -1, dp(42), Gravity.BOTTOM
        ).apply {
            bottomMargin = dp(8)
            marginStart = dp(12)
            marginEnd = dp(12)
        })

        // Kartu Engine floating mengikuti acuan visual: status aktif, kartu ENGINE, dan tombol scan bulat.
        val engineCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(9), dp(8), dp(10))
            background = GradientDrawable().apply {
                setColor(0xee061c2a.toInt())
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.rgb(0, 225, 220))
            }
            elevation = dp(9).toFloat()
        }
        val engineTitle = text("▣  ENGINE  ▾", 11, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(1), 0, dp(4))
            isClickable = true
            isFocusable = true
        }
        engineCard.addView(engineTitle, LinearLayout.LayoutParams(-1, dp(24)))
        engineCard.addView(scanButton, LinearLayout.LayoutParams(dp(70), dp(70)).apply {
            gravity = Gravity.CENTER
        })
        chartStage.addView(engineCard, android.widget.FrameLayout.LayoutParams(
            dp(92), dp(120), Gravity.END or Gravity.CENTER_VERTICAL
        ).apply { marginEnd = dp(12) })

        // Simpan posisi panel secara relatif agar tetap berada di dalam chart pada ukuran layar berbeda.
        val enginePositionPrefs = getSharedPreferences("engine_market_state", MODE_PRIVATE)
        chartStage.post {
            val savedX = enginePositionPrefs.getFloat("engine_card_x", -1f)
            val savedY = enginePositionPrefs.getFloat("engine_card_y", -1f)
            if (savedX >= 0f && savedY >= 0f) {
                val lp = engineCard.layoutParams as android.widget.FrameLayout.LayoutParams
                lp.gravity = Gravity.TOP or Gravity.START
                lp.leftMargin = (savedX * (chartStage.width - engineCard.width).coerceAtLeast(0)).toInt()
                lp.topMargin = (savedY * (chartStage.height - engineCard.height).coerceAtLeast(0)).toInt()
                engineCard.layoutParams = lp
            }
        }

        // Ketuk judul untuk buka/tutup; geser judul untuk memindahkan kartu Engine.
        var titleDownX = 0f
        var titleDownY = 0f
        var cardStartLeft = 0
        var cardStartTop = 0
        var titleDragging = false
        engineTitle.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    titleDownX = event.rawX
                    titleDownY = event.rawY
                    val loc = IntArray(2)
                    engineCard.getLocationOnScreen(loc)
                    val stageLoc = IntArray(2)
                    chartStage.getLocationOnScreen(stageLoc)
                    cardStartLeft = loc[0] - stageLoc[0]
                    cardStartTop = loc[1] - stageLoc[1]
                    titleDragging = false
                    view.parent?.requestDisallowInterceptTouchEvent(true)
                    true
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - titleDownX
                    val dy = event.rawY - titleDownY
                    if (titleDragging || kotlin.math.abs(dx) > dp(6) || kotlin.math.abs(dy) > dp(6)) {
                        titleDragging = true
                        val maxLeft = (chartStage.width - engineCard.width).coerceAtLeast(0)
                        val maxTop = (chartStage.height - engineCard.height).coerceAtLeast(0)
                        val left = (cardStartLeft + dx.toInt()).coerceIn(0, maxLeft)
                        val top = (cardStartTop + dy.toInt()).coerceIn(0, maxTop)
                        val lp = engineCard.layoutParams as android.widget.FrameLayout.LayoutParams
                        lp.gravity = Gravity.TOP or Gravity.START
                        lp.leftMargin = left
                        lp.topMargin = top
                        engineCard.layoutParams = lp
                    }
                    true
                }
                android.view.MotionEvent.ACTION_UP -> {
                    if (!titleDragging) {
                        // ENGINE hanya menampilkan/menyembunyikan panel hasil.
                        // Bingkai scan animasi, kartu floating, dan tombol SCAN tetap terlihat.
                        val showResultPanel = resultPanelView?.visibility != android.view.View.VISIBLE
                        engineTitle.text = if (showResultPanel) "▣  ENGINE  ▾" else "▣  ENGINE  ▴"
                        resultPanelView?.visibility = if (showResultPanel) android.view.View.VISIBLE else android.view.View.GONE
                        if (showResultPanel) {
                            resultPanelExpanded = false
                            resultPanelView?.layoutParams = resultPanelView?.layoutParams?.apply { height = dp(42) }
                            resultScroll.visibility = android.view.View.GONE
                            resultHeading.visibility = android.view.View.GONE
                        }
                        view.performClick()
                    } else {
                        val lp = engineCard.layoutParams as android.widget.FrameLayout.LayoutParams
                        val maxLeft = (chartStage.width - engineCard.width).coerceAtLeast(1)
                        val maxTop = (chartStage.height - engineCard.height).coerceAtLeast(1)
                        enginePositionPrefs.edit()
                            .putFloat("engine_card_x", lp.leftMargin.toFloat() / maxLeft)
                            .putFloat("engine_card_y", lp.topMargin.toFloat() / maxTop)
                            .apply()
                    }
                    titleDragging = false
                    true
                }
                android.view.MotionEvent.ACTION_CANCEL -> {
                    titleDragging = false
                    true
                }
                else -> true
            }
        }
        panelVisibilityButton = engineTitle

        // Activity Engine transparan berada di atas MainActivity, sehingga sentuhan tidak
        // otomatis menembus ke navigasi di belakangnya. Pasang hit-area transparan tepat
        // di atas navigasi asli; ikon/label tetap hanya milik MainActivity.
        val screen = android.widget.FrameLayout(this).apply {
            setBackgroundColor(Color.TRANSPARENT)
            addView(root, android.widget.FrameLayout.LayoutParams(-1, -1))
        }
        val navTouchLayer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.TRANSPARENT)
            val labels = listOf("BERANDA", "STOCKITY", "STRATEGI", "RIWAYAT", "PENGATURAN")
            labels.forEachIndexed { index, label ->
                addView(android.view.View(this@EngineAnalysisActivity).apply {
                    contentDescription = label
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        sendBroadcast(Intent(MainActivity.ACTION_ENGINE_NAVIGATE)
                            .setPackage(packageName)
                            .putExtra(MainActivity.EXTRA_ENGINE_PAGE, index))
                        finish()
                    }
                }, LinearLayout.LayoutParams(0, -1, 1f))
            }
        }
        screen.addView(navTouchLayer, android.widget.FrameLayout.LayoutParams(
            -1, dp(70), Gravity.BOTTOM
        ))
        setContentView(screen)
    }

    /**
     * Engine is a transparent Activity over the Stockity WebView. Forward normal chart
     * gestures to that same WebView; keep only the cyan frame's bottom resize handle local.
     */
    private var forwardingChartTouch = false
    private var resizingScanFrameTouch = false

    override fun dispatchTouchEvent(event: android.view.MotionEvent): Boolean {
        val stage = chartStageView
        if (event.actionMasked == android.view.MotionEvent.ACTION_DOWN) {
            forwardingChartTouch = false
            resizingScanFrameTouch = false
            if (stage != null && stage.isShown) {
                val stageLocation = IntArray(2)
                stage.getLocationOnScreen(stageLocation)
                val localX = event.rawX - stageLocation[0]
                val localY = event.rawY - stageLocation[1]
                val insideChart = localX >= 0f && localX <= stage.width &&
                    localY >= 0f && localY <= stage.height
                if (insideChart) {
                    fun hit(view: android.view.View?): Boolean {
                        if (view == null || view.visibility != android.view.View.VISIBLE) return false
                        val location = IntArray(2)
                        view.getLocationOnScreen(location)
                        return event.rawX >= location[0] && event.rawX <= location[0] + view.width &&
                            event.rawY >= location[1] && event.rawY <= location[1] + view.height
                    }
                    if (hit(scanButton) || hit(panelVisibilityButton) || hit(resultPanelView)) {
                        return super.dispatchTouchEvent(event)
                    }
                    val bottom = stage.height * (0.5f + scanBoxOffsetYFraction + scanBoxHeightFraction / 2f)
                    resizingScanFrameTouch =
                        kotlin.math.abs(localX - stage.width / 2f) <= dp(38) &&
                        localY >= bottom - dp(38) && localY <= bottom + dp(38)
                    if (!resizingScanFrameTouch) {
                        forwardingChartTouch = MainActivity.dispatchTouchToStockityWebView(event, window.decorView)
                        if (forwardingChartTouch) return true
                    }
                }
            }
        } else if (forwardingChartTouch) {
            val handled = MainActivity.dispatchTouchToStockityWebView(event, window.decorView)
            if (event.actionMasked == android.view.MotionEvent.ACTION_UP ||
                event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
                forwardingChartTouch = false
            }
            return handled
        } else if (resizingScanFrameTouch) {
            if (event.actionMasked == android.view.MotionEvent.ACTION_UP ||
                event.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
                resizingScanFrameTouch = false
            }
        }
        return super.dispatchTouchEvent(event)
    }

    override fun onStart() {
        super.onStart()
        val saved = getSharedPreferences("engine_market_state", MODE_PRIVATE)
        market = saved.getString("market", market) ?: market
        payout = saved.getString("payout", payout) ?: payout
        val filter = IntentFilter().apply {
            addAction(InternalMarketActions.ACTION_MARKET)
            addAction(InternalMarketActions.ACTION_STATUS)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(marketReceiver, filter, RECEIVER_NOT_EXPORTED)
        else { @Suppress("DEPRECATION") registerReceiver(marketReceiver, filter) }
    }

    override fun onStop() {
        autoStop("panel Engine ditutup")
        try { unregisterReceiver(marketReceiver) } catch (_: Exception) {}
        super.onStop()
    }

    private fun runIndependentScan() {
        if (busy) return
        if (AdaptiveFactorWeights.hasPending(prefs)) {
            android.widget.Toast.makeText(this, "Catat hasil WIN/LOSS/BATAL scan Engine terakhir terlebih dahulu.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        busy = true
        scanButton.text = "SCANNING..."
        scanShimmer.start()
        scanVisualState = "scanning"
        scanVisualSignal = "WAIT"
        scanAnimationPhase = 0f
        scanAnimationProgress = 0f
        scanPendingVisualState = null
        scanPendingVisualSignal = "WAIT"
        handler.removeCallbacks(scanAnimationTick)
        handler.post(scanAnimationTick)
        scanGuideView?.invalidate()
        scanButton.isEnabled = false
        status.text = "Memindai chart pada browser Stockity yang tetap tampil..."
        // MainActivity mempertahankan instance WebView dan EngineWebViewCapture saat
        // Engine tampil sebagai Activity transparan. Tidak ada perpindahan Activity.
        EngineWebViewCapture.request { frame, failure ->
            if (frame == null) {
                finishScan("GAGAL CAPTURE: ${failure ?: "WebView Stockity belum siap"}")
            } else {
                processCapturedFrame(frame)
            }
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
            // Deteksi Engine tidak menyaring garis waktu dan lingkaran hitung mundur, sehingga
            // keduanya bisa terhitung sebagai candle. Pakai hasil yang sudah disaring, sama dengan thumbnail.
            val detection = internalDetection
            showCaptureThumbnail(internalDetection.annotated ?: engineDetection.annotated ?: bitmap)
            if (detection.candles.isEmpty()) {
                finishScan("GAGAL DETEKSI: piksel chart tertangkap, tetapi kedua detektor belum menemukan candle. Tidak ada sinyal WAIT 50/50 yang dibuat.")
                return
            }
            val factorCandles = detection.candles.filterNot { it.clippedTop || it.clippedBottom }
            val analysis = EngineMarketAnalysis.evaluate(
                factorCandles, timer != null, timer ?: "",
                EngineMarketAnalysis.Config(temporaryMinAgeSeconds = 45, candlePeriodSeconds = 60,
                    phoneCandleAgeSeconds = age, minimumCandles = 16,
                    sidewaysFilterEnabled = prefs.getBoolean("engine_sideways_filter_enabled", true))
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
            // Empat indikator tambahan dihitung dari candle yang sama dan ikut voting Engine.
            val optionalFactorReadings = OptionalFactorAnalysis.evaluate(factorCandles)
            val displayedStrengths = linkedMapOf<String, Double>().apply {
                putAll(strengths)
                optionalFactorReadings.forEach { (name, reading) -> put(name, reading.strength) }
            }
            // Seluruh sepuluh faktor ikut voting; bila data indikator belum cukup, strength netral.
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
            val minimumScoreDifference = prefs.getInt("minimum_score_difference_points",
                Stage6Engine.DEFAULT_SCORE_DIFFERENCE_POINTS).coerceIn(1, 50)
            var decision = AdaptiveFactorWeights.evaluate(displayedStrengths, analysis.filterPassed,
                (60 - age).coerceIn(0, 59), minimumScoreDifference,
                Stage6Engine.MIN_BUY_SECONDS, prefs)
            if (market == "--" || payout == "--") decision = decision.copy(signal = "WAIT", waitReason = "Market/payout belum terbaca")
            AdaptiveFactorWeights.savePending(prefs, decision.signal, displayedStrengths)
            autoOrderClient.onSignal(market, decision.signal)
            AutoOrderDemoClick.onSignal(this, decision.signal)
            outcomeRow.visibility = if (AdaptiveFactorWeights.hasPending(prefs)) android.view.View.VISIBLE else android.view.View.GONE
            val completedVisualState = if (decision.signal == "BUY" || decision.signal == "SELL") "signal" else "neutral"
            if (scanAnimationProgress >= 1f || scanVisualState == "scan_waiting") {
                scanVisualState = completedVisualState
                scanVisualSignal = decision.signal
                scanPendingVisualState = null
                scanAnimationPhase = 0f
                handler.removeCallbacks(scanAnimationTick)
            } else {
                // Hasil sudah siap, tetapi hologram baru muncul setelah garis mencapai bawah.
                scanPendingVisualState = completedVisualState
                scanPendingVisualSignal = decision.signal
            }
            scanGuideView?.invalidate()
            val report = buildString {
                append("HASIL: ${decision.signal}\n")
                append("Market: $market  |  Payout: $payout\n")
                append("Score: ${"%.3f".format(Locale.US, decision.score)}  |  BUY ${"%.1f".format(Locale.US, decision.buy)}%  |  SELL ${"%.1f".format(Locale.US, decision.sell)}%\n")
                val trainingSamples = AdaptiveFactorWeights.sampleCount(prefs)
                append("Model 10 faktor • sampel Engine: $trainingSamples • ${if (trainingSamples < 20) "bobot awal seimbang" else "bobot adaptif aktif"}\n")
                append("BOBOT AKTIF\n")
                decision.factorWeights.forEach { (name, weight) -> append("$name: ${"%.1f".format(Locale.US, weight)}%\n") }
                append("Candle Engine: ${engineDetection.candles.size} | Detektor Internal: ${internalDetection.candles.size} | dipakai: Internal (tersaring)\n")
                append("Valid untuk faktor: ${factorCandles.size}\n")
                append("Capture: ${bitmap.width}x${bitmap.height} | piksel candle warna: $vividPixels (hijau $greenPixels / merah $redPixels)\n")
                if (detection.error != null) append("Diagnostik detektor: ${detection.error}\n")
                append("Timer: ${timerDisplay} | umur candle: ${age} dtk | sumber: ${timerSource} | status: terbaca\n")
                append("Status transaksi: ${if (timer == null) "OCR countdown tidak terbaca; umur dari jam HP" else "countdown OCR terbaca"}\n")
                append("Filter struktur: ${analysis.filterReason}\n")
                if (decision.waitReason.isNotBlank()) append("Alasan WAIT: ${decision.waitReason}\n")
                append("\nHASIL ANALISIS • 10 FAKTOR\n")
                displayedStrengths.forEach { (name, value) ->
                    append("$name: ${"%+.3f".format(Locale.US, value)}\n")
                }
                append("\nDETAIL NILAI MENTAH FAKTOR\n$factorDiagnostics")
                optionalFactorReadings.forEach { (name, reading) ->
                    append("$name: ${reading.detail}\n")
                }
                append("\nCATATAN: seluruh 10 faktor ikut voting. Bobot adaptif dilatih hanya dari hasil Engine yang dikonfirmasi WIN/LOSS; BATAL dan riwayat lama tanpa snapshot faktor tidak dipakai.\n")
                append("SILANG-PERIKSA ARAH ENGINE vs INTERNAL\n$directionDiff\n")
                append("\n${detection.validationLog()}")
            }
            prefs.edit().putString("last_result", report).putLong("last_scan_at", System.currentTimeMillis()).apply()
            renderProfessionalReport(report)
            finishScan("Scan selesai.")
        } catch (error: Exception) {
            finishScan("GAGAL ANALISIS: ${error.message ?: error.javaClass.simpleName}")
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

private fun renderProfessionalReport(raw: String) {
    factorTable.removeAllViews()
    summaryTable.removeAllViews()
    val summaryHeading = TextView(this).apply {
        text = "RINGKASAN HASIL SCAN"
        textSize = 11f
        setTextColor(Color.rgb(45, 205, 220))
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(dp(8), dp(8), dp(8), dp(8))
    }
    summaryTable.addView(summaryHeading)
    val heading = "HASIL ANALISIS • 10 FAKTOR"
    val detailHeading = "DETAIL NILAI MENTAH FAKTOR"
    val headingAt = raw.indexOf(heading)
    val detailAt = raw.indexOf(detailHeading, (headingAt + heading.length).coerceAtLeast(0))
    if (headingAt < 0 || detailAt <= headingAt) {
        resultView.text = raw
        summaryTable.visibility = android.view.View.GONE
        factorTable.visibility = android.view.View.GONE
        detailToggle.visibility = android.view.View.GONE
        resultDetailView.visibility = android.view.View.GONE
        return
    }
    val factorNamesForSummary = listOf(
        "Trend", "Price Action", "Support / Resistance", "Momentum", "Candlestick",
        "Bollinger + EMA", "RSI (14)", "MACD (12,26,9)", "Stochastic (14,3,3)", "ADX (14)"
    )
    // Bobot faktor tetap dibaca untuk kolom tabel, tetapi daftar bobot terpisah disembunyikan.
    val summaryLines = raw.substring(0, headingAt).lines()
        .map { it.trim() }
        .filter { line ->
            line.isNotBlank() &&
                !line.startsWith("HASIL ANALISIS") &&
                !line.startsWith("Model 10 faktor") &&
                !line.startsWith("BOBOT AKTIF") &&
                factorNamesForSummary.none { line.startsWith("$it:") }
        }
    summaryLines.forEach { line ->
        val splitAt = line.indexOf(':')
        val label = if (splitAt > 0) line.substring(0, splitAt).trim() else "INFO"
        val value = if (splitAt > 0) line.substring(splitAt + 1).trim() else line
        val row = android.widget.TableRow(this@EngineAnalysisActivity).apply {
            setBackgroundColor(0xff142438.toInt())
            addView(TextView(this@EngineAnalysisActivity).apply {
                text = label
                textSize = 10f
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(7), dp(6), dp(7))
            }, android.widget.TableRow.LayoutParams(0, -2, 1.0f))
            addView(TextView(this@EngineAnalysisActivity).apply {
                text = value
                textSize = 10f
                setTextColor(Color.rgb(210, 222, 235))
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), dp(7), dp(8), dp(7))
            }, android.widget.TableRow.LayoutParams(0, -2, 1.7f))
        }
        summaryTable.addView(row, android.widget.TableLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(1)
        })
    }
    val names = listOf(
        "Trend", "Price Action", "Support / Resistance", "Momentum", "Candlestick",
        "Bollinger + EMA", "RSI (14)", "MACD (12,26,9)", "Stochastic (14,3,3)", "ADX (14)"
    )
    val factorValues = raw.substring(headingAt + heading.length, detailAt)
        .lines().mapNotNull { line ->
            val name = names.firstOrNull { line.trimStart().startsWith("$it:") } ?: return@mapNotNull null
            val value = line.substringAfter(":").trim().toDoubleOrNull() ?: return@mapNotNull null
            name to value
        }.toMap()
    // Bobot berasal langsung dari bobot adaptif yang sama dengan keputusan Engine.
    val factorWeights = raw.substring(0, headingAt).lines().mapNotNull { line ->
        val trimmed = line.trim()
        val name = names.firstOrNull { trimmed.startsWith("$it:") } ?: return@mapNotNull null
        val weight = trimmed.substringAfter(":").trim().removeSuffix("%").toDoubleOrNull()
            ?: return@mapNotNull null
        name to weight
    }.toMap()
    val cyan = Color.rgb(45, 205, 220)
    val green = Color.rgb(65, 220, 145)
    val red = Color.rgb(255, 105, 105)
    val muted = Color.rgb(155, 178, 198)
    fun cell(value: String, color: Int, bold: Boolean = false): TextView =
        text(value, 11, color, bold).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(9), dp(7), dp(9))
        }
    fun addRow(label: String, weight: String, value: String, direction: String, color: Int, header: Boolean = false) {
        val row = android.widget.TableRow(this@EngineAnalysisActivity).apply {
            setBackgroundColor(if (header) 0xff1b3045.toInt() else 0xff142438.toInt())
            addView(cell(label, if (header) cyan else Color.WHITE, header), android.widget.TableRow.LayoutParams(0, -2, 1.45f))
            addView(cell(weight, if (header) cyan else Color.rgb(115, 205, 220), true), android.widget.TableRow.LayoutParams(0, -2, 0.62f))
            addView(cell(value, if (header) cyan else color, true), android.widget.TableRow.LayoutParams(0, -2, 0.68f))
            addView(cell(direction, if (header) cyan else color, true), android.widget.TableRow.LayoutParams(0, -2, 0.95f))
        }
        row.showDividers = LinearLayout.SHOW_DIVIDER_MIDDLE
        row.dividerDrawable = android.graphics.drawable.ColorDrawable(0xff38536a.toInt())
        factorTable.addView(row, android.widget.TableLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(1)
        })
    }
    addRow("FAKTOR", "BOBOT", "NILAI", "ARAH", cyan, true)
    names.forEach { name ->
        val value = factorValues[name] ?: return@forEach
        val direction = when {
            kotlin.math.abs(value) < 0.0005 -> "NETRAL"
            value > 0 -> "BULLISH"
            else -> "BEARISH"
        }
        val color = when (direction) {
            "BULLISH" -> green
            "BEARISH" -> red
            else -> muted
        }
        val weight = factorWeights[name]?.let { "%.1f%%".format(Locale.US, it) } ?: "--"
        addRow(name, weight, "%+.3f".format(Locale.US, value), direction, color)
    }
    resultView.text = heading
    summaryTable.visibility = android.view.View.VISIBLE
    resultDetailView.text = raw.substring(detailAt).substringAfter("\n", "")
    rawDetailsExpanded = false
    detailToggle.text = "DETAIL NILAI MENTAH FAKTOR    ▸"
    detailToggle.visibility = android.view.View.VISIBLE
    factorTable.visibility = android.view.View.VISIBLE
    resultDetailView.visibility = android.view.View.GONE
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
        if (!prefs.getBoolean("engine_save_screenshots_enabled", false)) return null
        if (Build.VERSION.SDK_INT < 29) {
            handler.post { status.text = "Penyimpanan screenshot memerlukan Android 10 atau lebih baru" }
            return null
        }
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

    private fun openScreenshotZoom() {
        val source = capturePreview.drawable ?: return
        val dialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = android.widget.FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        val image = ImageView(this).apply {
            setImageDrawable(source)
            scaleType = ImageView.ScaleType.MATRIX
            contentDescription = "Screenshot Engine, cubit untuk memperbesar dan geser untuk melihat detail"
        }
        val matrix = android.graphics.Matrix()
        val values = FloatArray(9)
        var lastX = 0f
        var lastY = 0f
        var dragging = false
        val detector = android.view.ScaleGestureDetector(this, object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: android.view.ScaleGestureDetector): Boolean {
                matrix.postScale(detector.scaleFactor, detector.scaleFactor, detector.focusX, detector.focusY)
                image.imageMatrix = matrix
                return true
            }
        })
        image.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { lastX = event.x; lastY = event.y; dragging = true }
                android.view.MotionEvent.ACTION_MOVE -> if (dragging && !detector.isInProgress && event.pointerCount == 1) {
                    matrix.postTranslate(event.x - lastX, event.y - lastY)
                    image.imageMatrix = matrix
                    lastX = event.x; lastY = event.y
                }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> dragging = false
            }
            true
        }
        root.addView(image, android.widget.FrameLayout.LayoutParams(-1, -1))
        val close = Button(this).apply {
            text = "✕"
            textSize = 20f
            setTextColor(Color.WHITE)
            setBackgroundColor(0x990d1b2a.toInt())
            setOnClickListener { dialog.dismiss() }
        }
        root.addView(close, android.widget.FrameLayout.LayoutParams(dp(52), dp(52), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(18); marginEnd = dp(16)
        })
        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawableResource(android.R.color.black)
        dialog.show()
        dialog.window?.setLayout(-1, -1)
        image.post {
            val drawable = image.drawable ?: return@post
            val vw = image.width.toFloat(); val vh = image.height.toFloat()
            if (vw <= 0f || vh <= 0f || drawable.intrinsicWidth <= 0 || drawable.intrinsicHeight <= 0) return@post
            val fit = minOf(vw / drawable.intrinsicWidth, vh / drawable.intrinsicHeight)
            val left = (vw - drawable.intrinsicWidth * fit) / 2f
            val top = (vh - drawable.intrinsicHeight * fit) / 2f
            matrix.setScale(fit, fit)
            matrix.postTranslate(left, top)
            image.imageMatrix = matrix
        }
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
            if (scanPendingVisualState == null) {
                busy = false
                handler.removeCallbacks(scanAnimationTick)
                if (scanVisualState == "scanning" || scanVisualState == "scan_waiting") scanVisualState = "idle"
                scanButton.isEnabled = true
                scanButton.text = "◎\nSCAN\nENGINE"
                scanShimmer.stop()
            } else {
                // Pertahankan animasi sampai garis selesai turun, lalu tampilkan sinyal.
                busy = true
                scanButton.isEnabled = false
            }
            scanGuideView?.invalidate()
            status.text = message
            // WAIT atau gagal capture: coba lagi nanti selama sesi masih aktif.
            if (autoSession.active && !autoAwaitingAmount && !AdaptiveFactorWeights.hasPending(prefs)) {
                handler.removeCallbacks(autoScanTick)
                handler.postDelayed(autoScanTick, 10_000L)
            }
        }
    }


    private inner class ScanButtonShimmerDrawable : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var phase = 0f
        private var animator: ValueAnimator? = null

        fun start() {
            if (animator?.isStarted == true) return
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1050L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    phase = it.animatedValue as Float
                    invalidateSelf()
                }
                start()
            }
        }

        fun stop() {
            animator?.cancel()
            animator = null
            phase = 0f
            invalidateSelf()
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.isEmpty) return
            val center = b.left + (b.width() + dp(90)) * phase - dp(45)
            paint.shader = LinearGradient(
                center - dp(42).toFloat(), 0f, center + dp(42).toFloat(), 0f,
                intArrayOf(Color.TRANSPARENT, 0x66FFFFFF, Color.TRANSPARENT),
                floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(RectF(b), dp(12).toFloat(), dp(12).toFloat(), paint)
            paint.shader = null
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha; invalidateSelf() }
        override fun setColorFilter(colorFilter: ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
        @Suppress("DEPRECATION")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(0, dp(5), 0, dp(5))
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
    override fun onDestroy() {
        autoStop("panel Engine ditutup")
        autoOrderClient.close()
        handler.removeCallbacks(scanAnimationTick)
        scanShimmer.stop()
        try { unregisterReceiver(amountResultReceiver) } catch (_: Exception) {}
        try { recognizer.close() } catch (_: Exception) {}
        super.onDestroy()
    }
}