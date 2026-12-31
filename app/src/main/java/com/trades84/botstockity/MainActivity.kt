package com.trades84.botstockity

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.EditText
import android.text.InputType
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.os.Parcel
import android.util.Base64
import java.io.File
import java.lang.ref.WeakReference


private class DashboardNavIcon(context: Context, private val iconType: Int) : View(context) {
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private var active = false

    fun setActive(value: Boolean) {
        active = value
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val side = minOf(width, height).toFloat()
        if (side <= 0f) return
        val save = canvas.save()
        canvas.translate((width - side) / 2f, (height - side) / 2f)
        canvas.scale(side / 24f, side / 24f)
        iconPaint.color = if (active) Color.rgb(57, 213, 229) else Color.rgb(154, 170, 189)
        iconPaint.strokeWidth = 1.8f
        when (iconType) {
            0 -> {
                val roof = Path().apply {
                    moveTo(3.5f, 10.5f); lineTo(12f, 3.5f); lineTo(20.5f, 10.5f)
                    moveTo(5.5f, 9.5f); lineTo(5.5f, 20f); lineTo(18.5f, 20f); lineTo(18.5f, 9.5f)
                    moveTo(9.5f, 20f); lineTo(9.5f, 14f); lineTo(14.5f, 14f); lineTo(14.5f, 20f)
                }
                canvas.drawPath(roof, iconPaint)
            }
            1 -> {
                canvas.drawLine(4f, 20f, 4f, 4f, iconPaint)
                canvas.drawLine(4f, 20f, 21f, 20f, iconPaint)
                canvas.drawRoundRect(7f, 12f, 10.5f, 18f, 1f, 1f, iconPaint)
                canvas.drawRoundRect(12f, 8f, 15.5f, 18f, 1f, 1f, iconPaint)
                canvas.drawRoundRect(17f, 4.5f, 20.5f, 18f, 1f, 1f, iconPaint)
                val trend = Path().apply {
                    moveTo(6.5f, 10f); lineTo(11f, 6.5f); lineTo(14f, 8f); lineTo(19.5f, 3.5f)
                }
                canvas.drawPath(trend, iconPaint)
            }
            2 -> {
                canvas.drawArc(4f, 4f, 20f, 20f, 45f, 300f, false, iconPaint)
                val arrow = Path().apply {
                    moveTo(16.5f, 3.8f); lineTo(20.5f, 4.5f); lineTo(19.8f, 8.5f)
                }
                canvas.drawPath(arrow, iconPaint)
                canvas.drawLine(12f, 7.5f, 12f, 12f, iconPaint)
                canvas.drawLine(12f, 12f, 15.5f, 14.5f, iconPaint)
            }
            3 -> {
                canvas.drawCircle(12f, 12f, 3f, iconPaint)
                canvas.drawArc(4f, 4f, 20f, 20f, 210f, 250f, false, iconPaint)
                canvas.drawLine(12f, 2.5f, 12f, 6f, iconPaint)
                canvas.drawLine(17.5f, 7f, 20.5f, 4.5f, iconPaint)
                canvas.drawLine(17.5f, 17f, 20.5f, 19.5f, iconPaint)
            }
            4 -> {
                canvas.drawCircle(12f, 12f, 3f, iconPaint)
                canvas.drawArc(5f, 3f, 19f, 21f, 0f, 360f, false, iconPaint)
                canvas.drawOval(9f, 3f, 15f, 21f, iconPaint)
                canvas.drawLine(3.5f, 12f, 20.5f, 12f, iconPaint)
            }
            else -> {
                canvas.drawCircle(12f, 12f, 3f, iconPaint)
                val angles = floatArrayOf(0f, 45f, 90f, 135f, 180f, 225f, 270f, 315f)
                angles.forEach { angle ->
                    val radians = Math.toRadians(angle.toDouble())
                    val x1 = (12f + kotlin.math.cos(radians).toFloat() * 6f)
                    val y1 = (12f + kotlin.math.sin(radians).toFloat() * 6f)
                    val x2 = (12f + kotlin.math.cos(radians).toFloat() * 8.5f)
                    val y2 = (12f + kotlin.math.sin(radians).toFloat() * 8.5f)
                    canvas.drawLine(x1, y1, x2, y2, iconPaint)
                }
                canvas.drawCircle(12f, 12f, 9.5f, iconPaint)
            }
        }
        canvas.restoreToCount(save)
    }
}

private data class DashboardSignalStats(
    val wins: Int = 0,
    val losses: Int = 0,
    val cancelled: Int = 0,
    val totalSignals: Int = 0,
    val unclassified: Int = 0,
    val csvTotalSignals: Int = 0,
    val csvWins: Int = 0,
    val csvLosses: Int = 0,
    val csvCancelled: Int = 0,
    val legacyTotalSignals: Int = 0,
    val legacyWins: Int = 0,
    val legacyLosses: Int = 0,
    val legacyCancelled: Int = 0,
    val overCount: Boolean = false
)

class MainActivity : Activity() {
    private val bg = Color.rgb(10, 17, 29)
    private val card = Color.rgb(22, 34, 52)
    private val cyan = Color.rgb(35, 205, 220)
    private val muted = Color.rgb(155, 170, 190)
    private var statusView: TextView? = null
    private lateinit var updateManager: UpdateManager
    private val dashboardHandler = Handler(Looper.getMainLooper())
    private var dashboardStatsRunnable: Runnable? = null
    private var dashboardWinValue: TextView? = null
    private var dashboardLossValue: TextView? = null
    private var dashboardTotalValue: TextView? = null
    private var dashboardWinRateValue: TextView? = null
    private var dashboardCancelledValue: TextView? = null
    private var dashboardUnclassifiedValue: TextView? = null
    private val dashboardSourcePrefs by lazy { getSharedPreferences("dashboard_signal_stats_settings", MODE_PRIVATE) }
    private var stockityWebView: WebView? = null
    private val autoOrderResponder by lazy {
        AutoOrderSimulationResponder(this, AUTO_ORDER_PREFS, LAST_APPLIED_AMOUNT) { stockityWebView }
    }
    private var bottomNavigation: LinearLayout? = null
    private var stockityNavVisible = true
    private var currentPage = 0
    private var engineCaptureRequestInProgress = false
    private var engineCapturePreviousPage = 0
    private var navigateToPage: ((Int) -> Unit)? = null
    private val engineNavigationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_ENGINE_NAVIGATE) {
                navigateToPage?.invoke(intent.getIntExtra(EXTRA_ENGINE_PAGE, 0).coerceIn(0, 4))
            }
        }
    }
    private var stockityStateRestored = false
    private var stockityFirstLoadDone = false
    private val stockityReaderHandler = Handler(Looper.getMainLooper())
    private val stockityWebViewReader by lazy { StockityWebViewReader(this) }
    private val stockityReadLoop = object : Runnable {
        override fun run() {
            if (currentPage != 1) return
            stockityWebView?.let { stockityWebViewReader.read(it) }
            stockityReaderHandler.postDelayed(this, 1000L)
        }
    }

    private val amountActionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != StockityAmountActions.ACTION_SET_AMOUNT) return
            getSharedPreferences(AUTO_ORDER_PREFS, MODE_PRIVATE).edit().remove(LAST_APPLIED_AMOUNT).apply()
            val amount = intent.getLongExtra(StockityAmountActions.EXTRA_AMOUNT, -1L)
            val maxAmount = intent.getLongExtra(StockityAmountActions.EXTRA_MAX, StockityAmountActions.DEFAULT_MAX_AMOUNT.toLong())
            val webView = stockityWebView
            if (amount < StockityAmountActions.MIN_AMOUNT || amount > maxAmount ||
                !StockityAmountActions.isAllowedTradingUrl(webView?.url)) {
                sendAmountResult(false, "Ditolak: halaman bukan /trading atau nominal di luar batas.")
                return
            }
            val script = """
                (function(target){
                  const expected=String(target);
                  const report=(ok,actual,reason)=>AndroidAmountResult.postMessage(JSON.stringify({
                    ok:!!ok,actual:String(actual||''),expected:expected,reason:String(reason||'unknown')
                  }));
                  try {
                    const url=new URL(location.href);
                    const visible=e=>{
                      if(!e||!e.isConnected)return false;
                      const r=e.getBoundingClientRect(),s=getComputedStyle(e);
                      return r.width>0&&r.height>0&&s.display!=='none'&&s.visibility!=='hidden'&&Number(s.opacity||1)>0;
                    };
                    // Header Stockity tersusun dari beberapa elemen bersarang.
                    // Validasi teks halaman agar tidak gagal karena beberapa ancestor cocok.
                    const pageText=String(document.body?.innerText||'').replace(/\\s+/g,' ').trim();
                    const demo=/\\bAkun\\s+demo\\b/i.test(pageText);
                    const real=/\\bAkun\\s+(?:real|riil)\\b/i.test(pageText);
                    if(url.origin!=='https://stockitymob.com'||url.pathname!=='/trading'||!demo||real){
                      report(false,'',url.origin!=='https://stockitymob.com'||url.pathname!=='/trading'?'wrong-page':'demo-account-not-confirmed');return 'rejected';
                    }
                    const inputs=[...document.querySelectorAll('way-input-controls.amount input')].filter(visible);
                    if(inputs.length!==1){report(false,'','visible-selector-count-'+inputs.length);return 'rejected';}
                    const input=inputs[0];
                    if(!(input instanceof HTMLInputElement)||input.disabled||input.readOnly){
                      report(false,'','input-not-editable');return 'rejected';
                    }
                    const desired=input.type==='number'?expected:'Rp'+expected;
                    input.focus();
                    const setter=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value')?.set;
                    if(!setter){report(false,'','native-value-setter-unavailable');return 'rejected';}
                    setter.call(input,desired);
                    input.dispatchEvent(new InputEvent('input',{bubbles:true,composed:true,inputType:'insertText',data:desired}));
                    input.dispatchEvent(new Event('change',{bubbles:true,composed:true}));
                    input.dispatchEvent(new Event('blur',{bubbles:false,composed:true}));
                    input.blur();
                    let checks=0,stable=0,last='';
                    const verify=()=>{
                      const current=[...document.querySelectorAll('way-input-controls.amount input')].filter(visible);
                      if(current.length!==1){report(false,last,'input-replaced-or-ambiguous');return;}
                      const active=current[0];
                      const actual=String(active.value||'').replace(/\\D/g,'');
                      stable=actual===expected?stable+1:0;last=actual;checks++;
                      if(stable>=3){report(true,actual,'verified-stable');return;}
                      if(checks>=16){report(false,actual,actual===expected?'value-not-stable':'mismatch');return;}
                      setTimeout(verify,150);
                    };
                    setTimeout(verify,180);
                    return 'pending';
                  } catch(error) {
                    report(false,'','exception-'+String(error&&error.message||error));return 'exception';
                  }
                })(TARGET_VALUE)
            """.trimIndent().replace("TARGET_VALUE", amount.toString())
            webView?.evaluateJavascript(script) { raw ->
                if (raw == null || raw == "null") {
                    sendAmountResult(false, "Gagal: JavaScript verifikasi nominal tidak dapat dijalankan.")
                }
            } ?: sendAmountResult(false, "Gagal: WebView tidak tersedia.")
        }
    }

    private fun sendAmountResult(success: Boolean, message: String) {
        sendBroadcast(Intent(StockityAmountActions.ACTION_AMOUNT_RESULT).setPackage(packageName)
            .putExtra(StockityAmountActions.EXTRA_SUCCESS, success)
            .putExtra(StockityAmountActions.EXTRA_MESSAGE, message))
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == StockityAccessibilityService.ACTION_STATUS) {
                statusView?.text = "Status: " + (intent.getStringExtra("status") ?: "--")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        updateManager = UpdateManager(this)
        if (savedInstanceState == null) AutoOrderSimulationClient.enabled = false
        autoOrderResponder.start()
        if (savedInstanceState == null) AutoOrderDemoClick.arm(false)
        AutoOrderDemoClick.attach { stockityWebView }
        val amountFilter = IntentFilter(StockityAmountActions.ACTION_SET_AMOUNT)
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(amountActionReceiver, amountFilter, RECEIVER_NOT_EXPORTED)
        else { @Suppress("DEPRECATION") registerReceiver(amountActionReceiver, amountFilter) }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(bg)
        }
        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(20))
            setBackgroundColor(bg)
        }
        val homeSections = mutableListOf<android.view.View>()
        val analysisSections = mutableListOf<android.view.View>()
        val historySections = mutableListOf<android.view.View>()
        val settingsSections = mutableListOf<android.view.View>()
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(12))
        }
        header.addView(label("BOT STOCKITY", 27, cyan))
        statusView = label("●  SIAP DIGUNAKAN", 13, cyan)
        val appVersion = packageManager.getPackageInfo(packageName, 0).versionName ?: "--"
                lateinit var domDiagnosticSection: LinearLayout
        var developerTapCount = 0
        var developerLastTapAt = 0L
        val versionLabel = label("VERSI $appVersion  |  RIEFYOU EDITION", 11, muted)
        versionLabel.setOnClickListener {
            val now = android.os.SystemClock.elapsedRealtime()
            developerTapCount = if (now - developerLastTapAt > 2500L) 1 else developerTapCount + 1
            developerLastTapAt = now
            if (developerTapCount >= 7) {
                developerTapCount = 0
                domDiagnosticSection.visibility = View.VISIBLE
                android.widget.Toast.makeText(this@MainActivity, "Mode developer DOM aktif", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        header.addView(versionLabel)
        header.addView(label("Developed by RiefYou", 11, cyan))
        homeSections.add(header)

        val statsSection = sectionBox("STATISTIK SINYAL")
        statsSection.addView(label("SUMBER DATA", 10, muted))
        val statsSourceSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("EKSTERNAL", "INTERNAL"))
            setSelection(if (dashboardSourcePrefs.getString("source_mode", "EKSTERNAL") == "INTERNAL") 1 else 0)
        }
        statsSection.addView(statsSourceSpinner, LinearLayout.LayoutParams(-1, dp(48)))
        statsSourceSpinner.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                val mode = if (position == 1) "INTERNAL" else "EKSTERNAL"
                if (dashboardSourcePrefs.getString("source_mode", "EKSTERNAL") != mode) {
                    dashboardSourcePrefs.edit().putString("source_mode", mode).apply()
                    refreshDashboardStats()
                }
            }
        }
        val resultCards = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
        fun metricCard(title: String, valueColor: Int): Pair<LinearLayout, TextView> {
            val cardView = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(13), dp(12), dp(13), dp(12))
                background = GradientDrawable().apply {
                    setColor(Color.rgb(17, 29, 46))
                    cornerRadius = dp(13).toFloat()
                    setStroke(dp(1), Color.rgb(43, 61, 82))
                }
            }
            cardView.addView(label(title, 11, muted))
            val valueView = TextView(this).apply {
                text = "0"
                textSize = 27f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(valueColor)
                setPadding(dp(1), dp(3), dp(1), dp(1))
            }
            cardView.addView(valueView)
            return cardView to valueView
        }
        val (winCard, winValue) = metricCard("WIN", Color.rgb(54, 214, 154))
        val (lossCard, lossValue) = metricCard("LOSS", Color.rgb(255, 119, 125))
        resultCards.addView(winCard, LinearLayout.LayoutParams(0, dp(91), 1f).apply {
            marginEnd = dp(6)
        })
        resultCards.addView(lossCard, LinearLayout.LayoutParams(0, dp(91), 1f).apply {
            marginStart = dp(6)
        })
        statsSection.addView(resultCards)

        val (totalCard, totalValue) = metricCard("TOTAL SINYAL  •  BUY + SELL", Color.rgb(66, 201, 224))
        totalCard.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) }
        val totalFooter = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        totalFooter.addView(label("Win rate hasil selesai", 11, muted), LinearLayout.LayoutParams(0, -2, 1f))
        val winRateValue = TextView(this).apply {
            text = "—"
            textSize = 15f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.rgb(54, 214, 154))
            setPadding(dp(2), dp(4), dp(2), dp(2))
        }
        totalFooter.addView(winRateValue)
        totalCard.addView(totalFooter)
        statsSection.addView(totalCard)

        val auditCards = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) }
        }
        val (cancelCard, cancelValue) = metricCard("BATAL", Color.rgb(231, 180, 86))
        val (unknownCard, unknownValue) = metricCard("BELUM TERKLASIFIKASI", Color.rgb(185, 195, 210))
        auditCards.addView(cancelCard, LinearLayout.LayoutParams(0, dp(82), 1f).apply { marginEnd = dp(6) })
        auditCards.addView(unknownCard, LinearLayout.LayoutParams(0, dp(82), 1f).apply { marginStart = dp(6) })
        statsSection.addView(auditCards)
        dashboardWinValue = winValue
        dashboardLossValue = lossValue
        dashboardTotalValue = totalValue
        dashboardWinRateValue = winRateValue
        dashboardCancelledValue = cancelValue
        dashboardUnclassifiedValue = unknownValue
        homeSections.add(statsSection)
        refreshDashboardStats()

        val updateSection = sectionBox("PEMBARUAN APLIKASI")
        updateSection.addView(actionButton("CEK PEMBARUAN") { updateManager.checkManually() })
        settingsSections.add(updateSection)

        domDiagnosticSection = sectionBox("DOM READ-ONLY DIAGNOSTIC")
        domDiagnosticSection.visibility = View.GONE
        domDiagnosticSection.addView(label("Hanya membaca elemen DOM. Tidak mengubah nilai, tidak menekan kontrol, dan tidak mengirim order.", 11, muted))
        domDiagnosticSection.addView(actionButton("AMBIL SNAPSHOT A") { captureDomDiagnosticSnapshot(false) })
        domDiagnosticSection.addView(actionButton("AMBIL SNAPSHOT B + DIFF") { captureDomDiagnosticSnapshot(true) })
        settingsSections.add(domDiagnosticSection)


        val accessSection = sectionBox("AKSES & IZIN APLIKASI")
        accessSection.addView(actionButton("AKTIFKAN IZIN OVERLAY") {
            if (!Settings.canDrawOverlays(this@MainActivity)) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + packageName)))
            } else {
                statusView?.text = "●  Izin overlay sudah aktif"
            }
        })
        accessSection.addView(actionButton("PENGATURAN ACCESSIBILITY") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        settingsSections.add(accessSection)
        val soundPrefs = getSharedPreferences("auto_scan_settings", MODE_PRIVATE)
        val soundSection = sectionBox("SUARA SINYAL")
        lateinit var soundToggle: Button
        soundToggle = actionButton("SUARA SINYAL: ON") {
            val enabled = !soundPrefs.getBoolean("signal_sound_enabled", true)
            soundPrefs.edit().putBoolean("signal_sound_enabled", enabled).apply()
            soundToggle.text = if (enabled) "SUARA SINYAL: ON" else "SUARA SINYAL: OFF"
            statusView?.text = if (enabled) "Status: Nada sinyal diaktifkan" else "Status: Nada sinyal dimatikan"
        }
        soundToggle.text = if (soundPrefs.getBoolean("signal_sound_enabled", true)) "SUARA SINYAL: ON" else "SUARA SINYAL: OFF"
        soundSection.addView(soundToggle)
        settingsSections.add(soundSection)

        val simulationSection = sectionBox("SIMULASI AUTO ORDER (DEMO)")
        simulationSection.addView(label("SIMULASI hanya memeriksa dan mencatat. KLIK DEMO menekan tombol satu kali di akun demo, pada awal candle berikutnya.", 11, muted))
        val simulationLog = label("", 11, muted)
        simulationLog.setTextIsSelectable(true)
        var demoClickToggle: Button? = null
        fun demoClickText() = if (AutoOrderDemoClick.armed) "KLIK DEMO (1x): ON" else "KLIK DEMO (1x): OFF"
        fun refreshSimulationLog() {
            demoClickToggle?.text = demoClickText()
            simulationLog.text = getSharedPreferences(AutoOrderSimulationClient.LOG_PREFS, MODE_PRIVATE)
                .getString(AutoOrderSimulationClient.LOG_KEY, "").orEmpty().ifEmpty { "Belum ada catatan." }
        }
        fun simulationText() = if (AutoOrderSimulationClient.enabled) "SIMULASI: ON" else "SIMULASI: OFF"
        lateinit var simulationToggle: Button
        simulationToggle = actionButton(simulationText()) {
            AutoOrderSimulationClient.enabled = !AutoOrderSimulationClient.enabled
            simulationToggle.text = simulationText()
        }
        simulationSection.addView(simulationToggle)
        demoClickToggle = actionButton(demoClickText()) {
            AutoOrderDemoClick.arm(!AutoOrderDemoClick.armed)
            demoClickToggle?.text = demoClickText()
        }
        simulationSection.addView(demoClickToggle)
        simulationSection.addView(actionButton("MUAT ULANG LOG") { refreshSimulationLog() })
        simulationSection.addView(actionButton("HAPUS LOG") {
            getSharedPreferences(AutoOrderSimulationClient.LOG_PREFS, MODE_PRIVATE).edit()
                .remove(AutoOrderSimulationClient.LOG_KEY).apply()
            refreshSimulationLog()
        })
        simulationSection.addView(actionButton("REKAM HASIL ORDER") {
            OrderResultRecorder.start(this, stockityWebView)
        })
        simulationSection.addView(actionButton("SALIN REKAMAN HASIL") {
            OrderResultRecorder.copy(this, stockityWebView)
        })
        simulationSection.addView(simulationLog)
        refreshSimulationLog()
        settingsSections.add(simulationSection)

        val weightSection = sectionBox("BOBOT ADAPTIF ENGINE")
        val enginePrefs = getSharedPreferences("engine_analysis_state", MODE_PRIVATE)
        val weightInfo = label("", 11, muted)
        fun refreshWeightInfo() {
            weightInfo.text = "Sampel WIN/LOSS tersimpan: ${AdaptiveFactorWeights.sampleCount(enginePrefs)}"
        }
        var resetArmed = false
        lateinit var resetButton: Button
        resetButton = actionButton("RESET BOBOT") {
            if (!resetArmed) {
                // Ketuk dua kali agar tidak terhapus tanpa sengaja.
                resetArmed = true
                resetButton.text = "KETUK LAGI UNTUK HAPUS"
                resetButton.postDelayed({ resetArmed = false; resetButton.text = "RESET BOBOT" }, 4_000L)
            } else {
                resetArmed = false
                enginePrefs.edit().remove("adaptive_engine_factor_history_v1")
                    .remove("adaptive_engine_pending_scan_v1").apply()
                resetButton.text = "RESET BOBOT"
                refreshWeightInfo()
            }
        }
        weightSection.addView(weightInfo)
        weightSection.addView(actionButton("MUAT ULANG JUMLAH SAMPEL") { refreshWeightInfo() })
        weightSection.addView(resetButton)
        refreshWeightInfo()
        settingsSections.add(weightSection)

        // Migrasi preferensi lama tetap dijalankan agar nilai tersimpan tetap kompatibel
        // dengan pengaturan umur candle/kedaluwarsa pada dialog sinyal INTERNAL dan EKSTERNAL.
        val validityPrefs = getSharedPreferences("signal_validity_settings", MODE_PRIVATE)
        listOf("m1", "m5").forEach { tf ->
            val ageEnabledKey = "candle_age_enabled_$tf"
            val ageSecondsKey = "candle_age_seconds_$tf"
            val expiryEnabledKey = "expiry_enabled_$tf"
            val expirySecondsKey = "expiry_seconds_$tf"
            if (!validityPrefs.contains(ageEnabledKey)) validityPrefs.edit()
                .putBoolean(ageEnabledKey, validityPrefs.getBoolean("candle_age_enabled", true)).apply()
            if (!validityPrefs.contains(ageSecondsKey)) validityPrefs.edit()
                .putInt(ageSecondsKey, validityPrefs.getInt("candle_age_seconds", 45).coerceIn(1, 59)).apply()
            if (!validityPrefs.contains(expiryEnabledKey)) validityPrefs.edit()
                .putBoolean(expiryEnabledKey, validityPrefs.getBoolean("expiry_enabled", true)).apply()
            if (!validityPrefs.contains(expirySecondsKey)) validityPrefs.edit()
                .putInt(expirySecondsKey, validityPrefs.getInt("expiry_seconds", 10).coerceIn(1, 59)).apply()
        }

        val panelSection = sectionBox("PANEL ANALISIS")
        panelSection.addView(actionButton("PANEL EKSTERNAL") {
            if (Settings.canDrawOverlays(this@MainActivity)) {
                startService(Intent(this@MainActivity, OverlayService::class.java))
            } else {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + packageName)))
            }
        })
        panelSection.addView(actionButton("PANEL INTERNAL") {
            if (Settings.canDrawOverlays(this@MainActivity)) {
                // Masuk ke tab Stockity Browser internal terlebih dahulu.
                // WebView persisten akan dipakai pembaca DOM/OCR yang sama.
                getSharedPreferences(InternalOverlayService.PREFS_HOST, MODE_PRIVATE)
                    .edit().putBoolean(InternalOverlayService.KEY_PANEL_ENABLED, true).apply()
                bottomNavigation?.getChildAt(1)?.performClick()
                startService(Intent(this@MainActivity, InternalOverlayService::class.java)
                    .putExtra("open_stockity_internal", true)
                    .putExtra("start_mini_panel", true))
            } else {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + packageName)))
            }
        })
        panelSection.addView(actionButton("ENGINE ANALYSIS") {
            // Engine berjalan sebagai overlay transparan di atas WebView Stockity yang sama.
            // Pastikan host browser aktif dahulu; halaman Strategi sendiri menyembunyikan browser.
            navigateToPage?.invoke(1)
            startActivity(Intent(this@MainActivity, EngineAnalysisActivity::class.java))
        })
        panelSection.addView(actionButton("PANEL MT5 FLOATING") {
            if (Settings.canDrawOverlays(this@MainActivity)) {
                startService(Intent(this@MainActivity, Mt5FloatingPanelService::class.java)
                    .putExtra(Mt5FloatingPanelService.EXTRA_MODE, Mt5FloatingPanelService.FULL))
            } else {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + packageName)))
                android.widget.Toast.makeText(this@MainActivity,
                    "Aktifkan izin tampil di atas aplikasi, lalu tekan PANEL MT5 FLOATING.",
                    android.widget.Toast.LENGTH_LONG).show()
            }
        })
        analysisSections.add(panelSection)
        body.layoutParams = android.view.ViewGroup.LayoutParams(
            android.view.ViewGroup.LayoutParams.MATCH_PARENT,
            android.view.ViewGroup.LayoutParams.MATCH_PARENT
        )
        val historySection = sectionBox("ANALISIS PERFORMA & RIWAYAT")
        historySection.addView(label(
            "Ringkasan hasil SCAN, WIN/LOSS, SCORE, faktor aktif, dan riwayat sinyal dari log lokal.",
            11, muted
        ))
        historySection.addView(actionButton("BUKA ANALISIS & RIWAYAT") {
            startActivity(Intent(this@MainActivity, PerformanceAnalysisActivity::class.java))
        })
        val calculatorSection = sectionBox("HITUNG OTOMATIS")
        calculatorSection.addView(label(
            "Hitung saldo, target profit harian, tiga sesi trading, estimasi withdraw, batas risiko, simulasi modal, dan riwayat harian secara terpisah dari statistik sinyal.",
            11, muted
        ))
        calculatorSection.addView(actionButton("BUKA HITUNG OTOMATIS") {
            startActivity(Intent(this@MainActivity, AutomaticCalculatorActivity::class.java))
        })
        historySections.add(historySection)
        historySections.add(calculatorSection)

        val pages = listOf(homeSections, emptyList(), analysisSections, historySections, settingsSections)
        val navLabels = listOf("BERANDA", "STOCKITY", "STRATEGI", "RIWAYAT", "PENGATURAN")
        scroll.addView(body)
        val webView = createPersistentStockityWebView()
        stockityWebView = webView
        activeStockityTouchTarget = WeakReference(webView)
        val browserHost = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(8, 13, 22))
            addView(webView, FrameLayout.LayoutParams(-1, -1))
            var touchDownX = 0f
            var touchDownY = 0f
            var lastTapAt = 0L
            var lastTapX = 0f
            var lastTapY = 0f
            val touchSlop = ViewConfiguration.get(this@MainActivity).scaledTouchSlop.toFloat()
            val doubleTapTimeout = ViewConfiguration.getDoubleTapTimeout().toLong()
            webView.setOnTouchListener { _, event ->
                var handledSwipeBack = false
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        touchDownX = event.x
                        touchDownY = event.y
                    }
                    MotionEvent.ACTION_UP -> {
                        val dx = event.x - touchDownX
                        val dy = event.y - touchDownY
                        val swipeBackThreshold = maxOf(touchSlop * 2f, dp(56).toFloat())
                        if (dx < -swipeBackThreshold && kotlin.math.abs(dx) > kotlin.math.abs(dy) * 1.25f) {
                            // Geser ke kiri menjalankan Back hanya di browser Stockity internal.
                            lastTapAt = 0L
                            if (webView.canGoBack()) {
                                webView.goBack()
                                handledSwipeBack = true
                            }
                        } else if (kotlin.math.abs(dx) <= touchSlop && kotlin.math.abs(dy) <= touchSlop) {
                            val now = event.eventTime
                            val closeToLastTap = kotlin.math.abs(event.x - lastTapX) <= dp(48) &&
                                kotlin.math.abs(event.y - lastTapY) <= dp(48)
                            if (now - lastTapAt in 1..doubleTapTimeout && closeToLastTap) {
                                // Double-tap hanya diterima pada elemen grafik, bukan kontrol transaksi.
                                val density = resources.displayMetrics.density
                                val x = (event.x / density).toInt()
                                val y = (event.y / density).toInt()
                                webView.evaluateJavascript(
                                    "(function(x,y){var e=document.elementFromPoint(x,y);for(var i=0;e&&i<6;i++,e=e.parentElement){var t=((e.tagName||'')+' '+(e.id||'')+' '+(e.className||'')).toLowerCase();if(e.tagName==='CANVAS'||/chart|candle|tradingview|highcharts|kline/.test(t))return 'chart';if(/button|input|select|textarea/.test((e.tagName||'').toLowerCase()))return 'control';}return 'other';})($x,$y)"
                                ) { result ->
                                    if (result?.trim('"') == "chart") {
                                        stockityNavVisible = true
                                        bottomNavigation?.visibility = View.VISIBLE
                                    }
                                }
                                lastTapAt = 0L
                            } else {
                                lastTapAt = now
                                lastTapX = event.x
                                lastTapY = event.y
                                // Tap tunggal menyembunyikan navigasi; double-tap menampilkannya kembali.
                                stockityNavVisible = false
                                bottomNavigation?.visibility = View.GONE
                            }
                        }
                    }
                    MotionEvent.ACTION_CANCEL -> Unit
                }
                handledSwipeBack
            }


        }
        val contentContainer = FrameLayout(this).apply {
            addView(scroll, FrameLayout.LayoutParams(-1, -1))
            addView(browserHost, FrameLayout.LayoutParams(-1, -1))
            browserHost.visibility = View.GONE
        }
        val root = FrameLayout(this).apply {
            setBackgroundColor(bg)
        }
        root.addView(contentContainer, FrameLayout.LayoutParams(-1, -1))
        val bottomNav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(5), dp(7), dp(7))
            setBackgroundColor(Color.rgb(13, 23, 39))
            elevation = dp(10).toFloat()
        }
        lateinit var navItems: List<LinearLayout>
        lateinit var navIcons: List<DashboardNavIcon>
        fun showPage(index: Int) {
            currentPage = index
            val inStockity = index == 1
            val inSharedBrowser = index == 1
            updateInternalPanelHostVisibility(inStockity)
            if (inSharedBrowser) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            scroll.visibility = if (inSharedBrowser) View.GONE else View.VISIBLE
            browserHost.visibility = if (inSharedBrowser) View.VISIBLE else View.GONE
            if (inSharedBrowser) {
                ensureStockityLoaded()
                stockityReaderHandler.removeCallbacks(stockityReadLoop)
                stockityReaderHandler.post(stockityReadLoop)
            } else {
                stockityReaderHandler.removeCallbacks(stockityReadLoop)
            }
            if (!inSharedBrowser) {
                body.removeAllViews()
                pages[index].forEach { body.addView(it) }
            }
            bottomNavigation?.visibility = View.VISIBLE
            stockityNavVisible = true
            navItems.forEachIndexed { itemIndex, item ->
                val selected = itemIndex == index
                item.setBackground(GradientDrawable().apply {
                    setColor(if (selected) Color.rgb(22, 48, 68) else Color.TRANSPARENT)
                    cornerRadius = dp(10).toFloat()
                })
                item.alpha = if (selected) 1f else 0.82f
                navIcons[itemIndex].setActive(selected)
                (item.getChildAt(1) as TextView).setTextColor(
                    if (selected) cyan else Color.rgb(154, 170, 189)
                )
            }
            val contentParams = contentContainer.layoutParams as FrameLayout.LayoutParams
            contentParams.bottomMargin = if (inSharedBrowser) 0 else dp(70)
            contentContainer.layoutParams = contentParams
            if (!inSharedBrowser) scroll.scrollTo(0, 0)
        }
        navigateToPage = { index -> showPage(index) }
        val engineNavFilter = IntentFilter(ACTION_ENGINE_NAVIGATE)
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(engineNavigationReceiver, engineNavFilter, RECEIVER_NOT_EXPORTED)
        else { @Suppress("DEPRECATION") registerReceiver(engineNavigationReceiver, engineNavFilter) }
        navIcons = listOf(0, 1, 2, 4, 5).mapIndexed { index, iconType ->
            DashboardNavIcon(this, iconType).apply {
                layoutParams = LinearLayout.LayoutParams(dp(25), dp(25))
                contentDescription = navLabels[index]
            }
        }
        navItems = navLabels.mapIndexed { index, title ->
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(3), dp(7), dp(3), dp(7))
                layoutParams = LinearLayout.LayoutParams(0, dp(62), 1f).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
                addView(navIcons[index])
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 9.5f
                    letterSpacing = 0.015f
                    gravity = Gravity.CENTER
                    setPadding(0, dp(4), 0, 0)
                    setTextColor(Color.rgb(154, 170, 189))
                })
                setOnClickListener { showPage(index) }
                isClickable = true
                isFocusable = true
            }
        }
        navItems.forEach { bottomNav.addView(it) }
        bottomNavigation = bottomNav
        root.addView(bottomNav, FrameLayout.LayoutParams(-1, dp(70), Gravity.BOTTOM))
        showPage(intent.getIntExtra("open_page_after_engine", 0).coerceIn(0, 4))
        setContentView(root)
        val splash = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(bg)
        }
        val mark = TextView(this).apply {
            text = "BS"
            textSize = 42f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(0, 170, 195), Color.rgb(22, 75, 112))
            ).apply { cornerRadius = dp(28).toFloat() }
            elevation = dp(12).toFloat()
        }
        splash.addView(mark, LinearLayout.LayoutParams(dp(112), dp(112)))
        splash.addView(TextView(this).apply {
            text = "BOT STOCKITY"
            textSize = 23f
            letterSpacing = 0.08f
            setTextColor(cyan)
            gravity = Gravity.CENTER
            setPadding(0, dp(20), 0, dp(4))
        })
        splash.addView(TextView(this).apply {
            text = "PEMBACA MARKET"
            textSize = 11f
            letterSpacing = 0.18f
            setTextColor(muted)
            gravity = Gravity.CENTER
        })
        root.addView(splash, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        splash.alpha = 0f
        splash.scaleX = 0.94f
        splash.scaleY = 0.94f
        splash.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(380).withEndAction {
            splash.postDelayed({
                splash.animate().alpha(0f).scaleX(1.04f).scaleY(1.04f)
                    .setDuration(320).withEndAction { root.removeView(splash) }.start()
            }, 650)
        }.start()
    }

    private fun captureDomDiagnosticSnapshot(showDiff: Boolean) {
        val webView = stockityWebView
        if (webView == null || !webView.url.orEmpty().contains("stockity", ignoreCase = true)) {
            android.widget.Toast.makeText(this, "Buka Stockity di tab STOCKITY terlebih dahulu.", android.widget.Toast.LENGTH_LONG).show()
            return
        }
        val prefs = getSharedPreferences("stockity_dom_diagnostic_readonly", MODE_PRIVATE)
        val script = """
            (function(){
              const visible=e=>{const r=e.getBoundingClientRect(),s=getComputedStyle(e);return r.width>0&&r.height>0&&s.visibility!=='hidden'&&s.display!=='none'&&Number(s.opacity)!==0;};
              const clean=v=>String(v||'').replace(/[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}/ig,'[EMAIL]').replace(/(?:\\+?\\d[\\d\\s().-]{7,}\\d)/g,'[PHONE]').replace(/\\s+/g,' ').trim().slice(0,100);
              const txt=e=>clean(e&&(e.innerText||e.textContent));
              const domPath=e=>{
                const parts=[];let n=e;
                while(n&&n.nodeType===1&&n!==document.documentElement){
                  let index=1, sibling=n;
                  while((sibling=sibling.previousElementSibling)) if(sibling.tagName===n.tagName) index++;
                  parts.unshift(n.tagName.toLowerCase()+':nth-of-type('+index+')');
                  n=n.parentElement;
                }
                return parts.join('>');
              };
              const parentContext=e=>{
                const result=[];let p=e.parentElement;
                for(let depth=1;p&&depth<=3;depth++,p=p.parentElement){
                  result.push({depth,tag:p.tagName.toLowerCase(),className:clean(typeof p.className==='string'?p.className:''),text:txt(p)});
                }
                return result;
              };
              const controls=[...document.querySelectorAll('input,button,select,textarea,[role="button"],[role="spinbutton"],[contenteditable="true"]')].filter(visible).map(e=>{
                const r=e.getBoundingClientRect(),tag=e.tagName.toLowerCase(),type=(e.getAttribute('type')||'').toLowerCase();
                const aria=clean(e.getAttribute('aria-label')),name=clean(e.getAttribute('name')),placeholder=clean(e.getAttribute('placeholder'));
                const labels=[...(e.labels||[])].map(x=>txt(x)).join(' ');
                const className=typeof e.className==='string'?e.className:'';
                const context=[e.id||'',className,aria,name,placeholder,labels,txt(e),parentContext(e).map(p=>p.className+' '+p.text).join(' ')].join(' ');
                const targetAmountInput=tag==='input'&&className.split(/\\s+/).includes('input-controls_input-lower__2ePca');
                const amountLike=targetAmountInput||/amount|jumlah|nominal|stake|investment|nilai transaksi/i.test(context);
                const rawValue=(e.value!==undefined?String(e.value):'');
                const safeValue=amountLike&&type!=='password'&&type!=='email'&&!/[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}/i.test(rawValue)&&!/(?:\\+?\\d[\\d\\s().-]{7,}\\d)/.test(rawValue)?rawValue:undefined;
                return {key:domPath(e),domPath:domPath(e),tag,id:clean(e.id),className:clean(className),name,type,role:clean(e.getAttribute('role')),ariaLabel:aria,placeholder,label:labels,text:txt(e),value:safeValue,parentContext:parentContext(e),disabled:!!e.disabled,readOnly:!!e.readOnly,rect:{x:Math.round(r.x),y:Math.round(r.y),width:Math.round(r.width),height:Math.round(r.height)}};
              });
              const frames=[...document.querySelectorAll('iframe')].map(f=>({title:clean(f.title),name:clean(f.name),srcOrigin:(()=>{try{return new URL(f.src,location.href).origin}catch(_){return 'unavailable'}})()}));
              let shadowHosts=0;[...document.querySelectorAll('*')].forEach(e=>{if(e.shadowRoot)shadowHosts++});
              return JSON.stringify({capturedAt:new Date().toISOString(),origin:location.origin,path:location.pathname,title:clean(document.title),readyState:document.readyState,controls,frames,shadowHosts});
            })()
        """.trimIndent()
        webView.evaluateJavascript(script) { raw ->
            val snapshot = try { org.json.JSONTokener(raw ?: "null").nextValue() as? String } catch (_: Exception) { null }
            if (snapshot.isNullOrBlank()) {
                android.widget.Toast.makeText(this, "Snapshot DOM gagal dibaca.", android.widget.Toast.LENGTH_LONG).show()
                return@evaluateJavascript
            }
            if (!showDiff) {
                prefs.edit().putString("snapshot_A", snapshot).apply()
                android.widget.Toast.makeText(this, "Snapshot A tersimpan. Sekarang ubah nominal secara manual.", android.widget.Toast.LENGTH_LONG).show()
                return@evaluateJavascript
            }
            val baseline = prefs.getString("snapshot_A", null)
            if (baseline.isNullOrBlank()) {
                android.widget.Toast.makeText(this, "Snapshot A belum ada. Ambil Snapshot A dahulu.", android.widget.Toast.LENGTH_LONG).show()
                return@evaluateJavascript
            }
            val report = try {
                val a=org.json.JSONObject(baseline); val b=org.json.JSONObject(snapshot)
                val before=a.optJSONArray("controls")?:org.json.JSONArray()
                val after=b.optJSONArray("controls")?:org.json.JSONArray()
                val oldMap=mutableMapOf<String,String>(); val newMap=mutableMapOf<String,String>()
                for(i in 0 until before.length()){val item=before.optJSONObject(i)?:continue;oldMap[item.optString("key")]=item.toString()}
                for(i in 0 until after.length()){val item=after.optJSONObject(i)?:continue;newMap[item.optString("key")]=item.toString()}
                val keys=DomDiagnosticDiff.changedKeys(oldMap,newMap)
                val changes=keys.map{key->"KEY: "+key+"\nA: "+(oldMap[key] ?: "<absent>")+"\nB: "+(newMap[key] ?: "<absent>")}
                "DOM READ-ONLY DIFF\nURL: "+b.optString("origin")+b.optString("path")+"\nIFRAMES: "+b.optJSONArray("frames")+"\nSHADOW HOSTS: "+b.optInt("shadowHosts")+"\nCHANGED CONTROLS ("+changes.size+"):\n"+changes.joinToString("\n\n")+"\n\nSNAPSHOT B:\n"+snapshot
            } catch(e:Exception) { "Diff gagal: "+e.message+"\nSNAPSHOT A:\n"+baseline+"\nSNAPSHOT B:\n"+snapshot }
            val scroll=ScrollView(this).apply{addView(TextView(this@MainActivity).apply{text=report;textSize=11f;setTextIsSelectable(true);setPadding(dp(14),dp(12),dp(14),dp(12))})}
            android.app.AlertDialog.Builder(this).setTitle("Diagnostik DOM — read-only").setView(scroll)
                .setPositiveButton("BAGIKAN"){_,_->startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{type="text/plain";putExtra(Intent.EXTRA_TEXT,report)},"Kirim diagnostik DOM"))}
                .setNegativeButton("TUTUP",null).show()
        }
    }

    private fun createPersistentStockityWebView(): WebView {
        val webView = WebView(this)
        webView.settings.javaScriptEnabled = true
        webView.addJavascriptInterface(object {
            @android.webkit.JavascriptInterface
            fun postMessage(payload: String) {
                val parsed = runCatching { org.json.JSONObject(payload) }.getOrNull()
                val success = parsed?.optBoolean("ok", false) == true
                val actual = parsed?.optString("actual", "") ?: ""
                val expected = parsed?.optString("expected", "") ?: ""
                val reason = parsed?.optString("reason", "unknown") ?: "unknown"
                val verified = success && actual.isNotEmpty() && actual == expected
                runOnUiThread {
                    if (verified) {
                        getSharedPreferences(AUTO_ORDER_PREFS, MODE_PRIVATE).edit()
                            .putString(LAST_APPLIED_AMOUNT, actual).apply()
                    }
                    sendAmountResult(verified, if (verified) "Berhasil: nominal terverifikasi Rp$actual." else "Gagal: nominal mismatch. Target Rp$expected, terbaca Rp${actual.ifEmpty { "tidak terbaca" }} ($reason).")
                }
            }
        }, "AndroidAmountResult")

        webView.settings.domStorageEnabled = true
        webView.settings.databaseEnabled = true
        webView.settings.javaScriptCanOpenWindowsAutomatically = false
        webView.settings.setSupportMultipleWindows(false)
        webView.settings.allowFileAccess = false
        webView.settings.allowContentAccess = false
        webView.settings.setGeolocationEnabled(false)
        webView.settings.setSupportZoom(false)
        webView.settings.builtInZoomControls = false
        webView.settings.displayZoomControls = false
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(webView, true)
        WebView.setWebContentsDebuggingEnabled((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0)
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = false

            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                stockityReaderHandler.removeCallbacks(stockityReadLoop)
                super.onPageStarted(view, url, favicon)
            }

            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                getSharedPreferences("stockity_browser", MODE_PRIVATE).edit().putString("last_url", url).apply()
                if (currentPage == 1) {
                    stockityReaderHandler.removeCallbacks(stockityReadLoop)
                    stockityReaderHandler.post(stockityReadLoop)
                }
            }
        }
        webView.webChromeClient = WebChromeClient()
        val saved = getSharedPreferences("stockity_browser", MODE_PRIVATE).getString("web_state", null)
        var restored = false
        if (!saved.isNullOrBlank()) {
            try {
                val bytes = Base64.decode(saved, Base64.DEFAULT)
                val parcel = Parcel.obtain()
                parcel.unmarshall(bytes, 0, bytes.size)
                parcel.setDataPosition(0)
                val state = parcel.readBundle(javaClass.classLoader)
                parcel.recycle()
                if (state != null && webView.restoreState(state) != null) restored = true
            } catch (_: Exception) { }
        }
        stockityStateRestored = restored
        return webView
    }

    private fun ensureStockityLoaded() {
        val webView = stockityWebView ?: return
        if (stockityStateRestored || stockityFirstLoadDone) return
        stockityFirstLoadDone = true
        val lastUrl = getSharedPreferences("stockity_browser", MODE_PRIVATE).getString("last_url", null)
        webView.loadUrl(lastUrl ?: STOCKITY_START_URL)
    }

    private fun saveStockityWebViewState() {
        val webView = stockityWebView ?: return
        try {
            val state = Bundle()
            webView.saveState(state)
            val parcel = Parcel.obtain()
            parcel.writeBundle(state)
            val bytes = parcel.marshall()
            parcel.recycle()
            getSharedPreferences("stockity_browser", MODE_PRIVATE).edit()
                .putString("web_state", Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
            CookieManager.getInstance().flush()
        } catch (_: Exception) { }
    }

    private fun toggleStockityNavigation() {
        if (currentPage != 1) return
        stockityNavVisible = !stockityNavVisible
        bottomNavigation?.visibility = if (stockityNavVisible) View.VISIBLE else View.GONE
    }

    override fun onSaveInstanceState(outState: Bundle) {
        saveStockityWebViewState()
        super.onSaveInstanceState(outState)
    }

    private fun updateInternalPanelHostVisibility(visible: Boolean) {
        // Hide/show the in-process WindowManager view synchronously; the service intent
        // remains as a state synchronization fallback and does not stop SCAN or WebView.
        InternalOverlayService.setHostVisibleImmediately(visible)
        if (!InternalOverlayService.isRunning) return
        startService(Intent(this, InternalOverlayService::class.java)
            .setAction(InternalOverlayService.ACTION_SET_HOST_VISIBLE)
            .putExtra(InternalOverlayService.EXTRA_HOST_VISIBLE, visible))
    }

    override fun onResume() {
        super.onResume()
        handleEngineCaptureIntent()
        stockityWebView?.let { webView ->
            InternalWebViewCapture.attach(this, webView, bottomNavigation)
            EngineWebViewCapture.attach(this, webView, bottomNavigation)
        }
        updateInternalPanelHostVisibility(currentPage == 1)
        if (currentPage == 1) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onUserLeaveHint() {
        // Android calls this as the user leaves for Home/Recents/app switching.
        updateInternalPanelHostVisibility(false)
        super.onUserLeaveHint()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleEngineCaptureIntent()
    }

    private fun handleEngineCaptureIntent() {
        val requestId = intent?.takeIf { it.action == ACTION_ENGINE_CAPTURE_REQUEST }
            ?.getStringExtra(EXTRA_ENGINE_CAPTURE_REQUEST_ID) ?: return
        if (engineCaptureRequestInProgress) return
        engineCaptureRequestInProgress = true
        engineCapturePreviousPage = currentPage
        navigateToPage?.invoke(1)
        val webView = stockityWebView
        if (webView == null) {
            finishEngineCaptureRequest(requestId, null, "WebView Stockity belum dibuat")
            return
        }
        // Wait for two compositor frames, then retry only Engine requests whose
        // PixelCopy result is technically successful but contains no chart pixels.
        captureEngineFrameWithRetry(requestId, webView, 1)
    }

    private fun captureEngineFrameWithRetry(requestId: String, webView: WebView, attempt: Int) {
        if (!engineCaptureRequestInProgress || !EngineCaptureCoordinator.isActive()) return
        webView.postOnAnimation {
            webView.postOnAnimation {
                if (!webView.isAttachedToWindow || !webView.isShown ||
                    webView.width <= 0 || webView.height <= 0 || webView.windowToken == null) {
                    finishEngineCaptureRequest(requestId, null, "WebView Stockity belum attached/visible/layout (percobaan $attempt)")
                    return@postOnAnimation
                }
                InternalWebViewCapture.request { frame, failure ->
                    if (frame == null) {
                        if (attempt < 3 && engineCaptureRequestInProgress) {
                            stockityReaderHandler.postDelayed({
                                captureEngineFrameWithRetry(requestId, webView, attempt + 1)
                            }, 180L)
                        } else {
                            finishEngineCaptureRequest(requestId, null,
                                failure ?: "PixelCopy gagal setelah 3 percobaan: kemungkinan scan Internal sedang berjalan")
                        }
                    } else {
                        val middlePixels = countEngineCaptureMiddlePixels(frame.bitmap)
                        if (middlePixels < 20 && attempt < 3 && engineCaptureRequestInProgress) {
                            frame.bitmap.recycle()
                            stockityReaderHandler.postDelayed({
                                captureEngineFrameWithRetry(requestId, webView, attempt + 1)
                            }, 180L)
                        } else if (middlePixels < 20) {
                            finishEngineCaptureRequest(requestId, null,
                                "GAGAL CAPTURE: PixelCopy menghasilkan frame gelap setelah 3 percobaan (piksel warna pita tengah=$middlePixels)")
                            frame.bitmap.recycle()
                        } else {
                            finishEngineCaptureRequest(requestId, frame.bitmap, null)
                        }
                    }
                }
            }
        }
    }

    /** Sampling ringan hanya untuk validasi frame Engine; tidak mengubah bitmap atau detektor Internal. */
    private fun countEngineCaptureMiddlePixels(bitmap: android.graphics.Bitmap): Int {
        val hsv = FloatArray(3)
        var count = 0
        val left = (bitmap.width * 0.03f).toInt().coerceAtLeast(0)
        val right = (bitmap.width * 0.97f).toInt().coerceAtMost(bitmap.width)
        val top = (bitmap.height * 0.10f).toInt()
        val bottom = (bitmap.height * 0.90f).toInt()
        val stepX = (bitmap.width / 240).coerceAtLeast(1)
        val stepY = (bitmap.height / 240).coerceAtLeast(1)
        for (y in top until bottom step stepY) for (x in left until right step stepX) {
            android.graphics.Color.colorToHSV(bitmap.getPixel(x, y), hsv)
            if (hsv[1] >= 0.35f && hsv[2] >= 0.25f &&
                (hsv[0] in 75f..165f || hsv[0] <= 22f || hsv[0] >= 338f)) count++
        }
        return count
    }

    private fun finishEngineCaptureRequest(requestId: String, bitmap: android.graphics.Bitmap?, failure: String?) {
        engineCaptureRequestInProgress = false
        val webView = stockityWebView
        val location = IntArray(2)
        webView?.getLocationInWindow(location)
        val diagnostics = if (webView == null) "WebView tidak tersedia saat capture" else
            "WebView attached=${webView.isAttachedToWindow}, visible=${webView.isShown}, " +
            "ukuran=${webView.width}x${webView.height}, posisi=${location[0]},${location[1]}, " +
            "layerType=${webView.layerType}, hardwareAccelerated=${webView.isHardwareAccelerated}, " +
            "activityResumed=${!isFinishing && !isDestroyed}"
        EngineCaptureCoordinator.complete(requestId, bitmap, failure, diagnostics)
        navigateToPage?.invoke(engineCapturePreviousPage.coerceIn(0, 4))
        // Return to the existing Engine screen instance; do not recreate the browser Activity.
        startActivity(Intent(this, EngineAnalysisActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        intent?.action = null
        intent?.removeExtra(EXTRA_ENGINE_CAPTURE_REQUEST_ID)
    }

    override fun onPause() {
        updateInternalPanelHostVisibility(false)
        window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        InternalWebViewCapture.detach(this)
        saveStockityWebViewState()
        super.onPause()
    }

    override fun onDestroy() {
        navigateToPage = null
        try { unregisterReceiver(engineNavigationReceiver) } catch (_: Exception) {}
        try { unregisterReceiver(amountActionReceiver) } catch (_: Exception) {}
        autoOrderResponder.close()
        AutoOrderDemoClick.detach()
        stockityReaderHandler.removeCallbacks(stockityReadLoop)
        InternalWebViewCapture.detach(this)
        EngineWebViewCapture.detach(this)
        stockityWebViewReader.close()
        val destroyedWebView = stockityWebView
        destroyedWebView?.apply { stopLoading(); removeAllViews(); destroy() }
        stockityWebView = null
        if (activeStockityTouchTarget?.get() === destroyedWebView) activeStockityTouchTarget = null
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        val filter = IntentFilter().apply {
            addAction(StockityAccessibilityService.ACTION_STATUS)
        }
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        else {
            @Suppress("DEPRECATION")
            registerReceiver(receiver, filter)
        }
        updateManager.register()
        updateManager.installDownloadedApk()
        updateManager.checkAutomatically()
        refreshDashboardStats()
        dashboardStatsRunnable?.let { dashboardHandler.removeCallbacks(it) }
        dashboardStatsRunnable = object : Runnable {
            override fun run() {
                refreshDashboardStats()
                dashboardHandler.postDelayed(this, 5000L)
            }
        }.also { dashboardHandler.postDelayed(it, 5000L) }
        // Minta AccessibilityService membaca ulang window aktif setiap dashboard dibuka.
        sendBroadcast(Intent(StockityAccessibilityService.ACTION_RECHECK).setPackage(packageName))
        if (StockityAccessibilityService.instance != null) {
            statusView?.text = "●  PEMBACA MARKET TERHUBUNG"
        } else {
            statusView?.text = "●  MEMULIHKAN KONEKSI PEMBACA MARKET"
        }
    }

    override fun onStop() {
        dashboardStatsRunnable?.let { dashboardHandler.removeCallbacks(it) }
        dashboardStatsRunnable = null
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        updateManager.unregister()
        super.onStop()
    }

    private fun refreshDashboardStats() {
        val mode = dashboardSourcePrefs.getString("source_mode", "EKSTERNAL") ?: "EKSTERNAL"
        val stats = readDashboardSignalStats(mode)
        dashboardWinValue?.text = stats.wins.toString()
        dashboardLossValue?.text = stats.losses.toString()
        dashboardTotalValue?.text = stats.totalSignals.toString()
        dashboardCancelledValue?.text = stats.cancelled.toString()
        dashboardUnclassifiedValue?.text = stats.unclassified.toString()
        val completed = stats.wins + stats.losses
        dashboardWinRateValue?.text = if (completed > 0) {
            "%.1f%%".format(java.util.Locale.US, stats.wins * 100.0 / completed)
        } else "—"

    }

    private fun readDashboardSignalStats(mode: String): DashboardSignalStats {
        return try {
            val filename = if (mode == "INTERNAL") "internal_stockity_signal_log.csv" else "stockity_signal_log.csv"
            val file = File(filesDir, filename)
            val records = if (file.exists() && file.length() > 0L) {
                parseDashboardCsv(file.readText(Charsets.UTF_8))
            } else emptyList()
            val header = records.firstOrNull()
                ?.mapIndexed { index, name -> name.trim() to index }?.toMap().orEmpty()
            fun field(row: List<String>, name: String): String =
                header[name]?.let { row.getOrNull(it).orEmpty().trim() }.orEmpty()

            val signals = linkedMapOf<String, String>()
            val outcomes = linkedMapOf<String, String>()
            records.drop(1).forEach { row ->
                val event = field(row, "eventType").uppercase(java.util.Locale.US)
                val id = field(row, "scanId")
                if (id.isBlank()) return@forEach
                when (event) {
                    "SCAN" -> {
                        val signal = field(row, "signal").uppercase(java.util.Locale.US)
                        if (signal == "BUY" || signal == "SELL" || signal == "WAIT") signals[id] = signal
                    }
                    "OUTCOME" -> {
                        val primary = field(row, "outcome").uppercase(java.util.Locale.US)
                        val shifted = field(row, "outcomeMode").uppercase(java.util.Locale.US)
                        val outcome = if (primary in setOf("MENANG", "KALAH", "BATAL")) primary
                            else shifted.takeIf { it in setOf("MENANG", "KALAH", "BATAL") }.orEmpty()
                        if (outcome.isNotBlank()) outcomes[id] = outcome
                    }
                }
            }

            val buy = signals.values.count { it == "BUY" }
            val sell = signals.values.count { it == "SELL" }
            val wait = signals.values.count { it == "WAIT" }
            val wins = signals.filter { it.value == "BUY" || it.value == "SELL" }
                .count { outcomes[it.key] == "MENANG" }
            val losses = signals.filter { it.value == "BUY" || it.value == "SELL" }
                .count { outcomes[it.key] == "KALAH" }
            val cancelled = signals.filter { it.value == "BUY" || it.value == "SELL" }
                .count { outcomes[it.key] == "BATAL" }
            val totalSignals = buy + sell
            val classified = wins + losses + cancelled
            DashboardSignalStats(
                wins = wins,
                losses = losses,
                cancelled = cancelled,
                totalSignals = totalSignals,
                unclassified = (totalSignals - classified).coerceAtLeast(0),
                csvTotalSignals = totalSignals,
                csvWins = wins,
                csvLosses = losses,
                csvCancelled = cancelled,
                legacyTotalSignals = 0,
                legacyWins = 0,
                legacyLosses = 0,
                legacyCancelled = 0,
                overCount = classified > totalSignals
            )
        } catch (_: Exception) {
            DashboardSignalStats()
        }
    }

    private fun parseDashboardCsv(source: String): List<List<String>> {
        val records = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var index = 0
        while (index < source.length) {
            val char = source[index]
            when {
                char == '"' && quoted && index + 1 < source.length && source[index + 1] == '"' -> {
                    field.append('"')
                    index++
                }
                char == '"' -> quoted = !quoted
                char == ',' && !quoted -> {
                    row.add(field.toString())
                    field.setLength(0)
                }
                (char == '\n' || char == '\r') && !quoted -> {
                    if (char == '\r' && index + 1 < source.length && source[index + 1] == '\n') index++
                    row.add(field.toString())
                    field.setLength(0)
                    if (row.any { it.isNotEmpty() }) records.add(row.toList())
                    row.clear()
                }
                else -> field.append(char)
            }
            index++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row.add(field.toString())
            if (row.any { it.isNotEmpty() }) records.add(row.toList())
        }
        return records
    }

    private fun sectionBox(title: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(16))
        background = GradientDrawable().apply {
            setColor(card)
            cornerRadius = dp(14).toFloat()
        }
        val lp = LinearLayout.LayoutParams(-1, -2)
        lp.setMargins(0, dp(10), 0, 0)
        layoutParams = lp
        addView(label(title, 13, cyan))
    }

    private fun actionButton(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        textSize = 14f
        setTextColor(Color.WHITE)
        isAllCaps = false
        val buttonColor = Color.rgb(0, 115, 145)
        val shape = GradientDrawable().apply {
            setColor(buttonColor)
            cornerRadius = dp(12).toFloat()
        }
        val rippleMask = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = dp(12).toFloat()
        }
        background = RippleDrawable(
            ColorStateList.valueOf(Color.argb(75, 220, 250, 255)),
            shape,
            rippleMask
        )
        stateListAnimator = null
        setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> view.animate()
                    .scaleX(0.975f).scaleY(0.975f).alpha(0.92f)
                    .setDuration(75L).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.animate()
                    .scaleX(1f).scaleY(1f).alpha(1f)
                    .setDuration(130L).start()
            }
            false
        }
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply {
            topMargin = dp(7)
        }
    }

    private fun label(value: String, size: Int, color: Int) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        setPadding(dp(2), dp(5), dp(2), dp(5))
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        @Volatile private var activeStockityTouchTarget: WeakReference<WebView>? = null

        /** Forward chart gestures from the transparent Engine activity to the existing Stockity WebView. */
        fun dispatchTouchToStockityWebView(event: MotionEvent, sourceView: View): Boolean {
            val target = activeStockityTouchTarget?.get() ?: return false
            if (!target.isAttachedToWindow || !target.isShown) return false
            val sourceLocation = IntArray(2)
            val targetLocation = IntArray(2)
            sourceView.getLocationOnScreen(sourceLocation)
            target.getLocationOnScreen(targetLocation)
            val forwarded = MotionEvent.obtain(event)
            forwarded.offsetLocation(
                (sourceLocation[0] - targetLocation[0]).toFloat(),
                (sourceLocation[1] - targetLocation[1]).toFloat()
            )
            return try { target.dispatchTouchEvent(forwarded) } finally { forwarded.recycle() }
        }

        const val ACTION_ENGINE_NAVIGATE = "com.trades84.botstockity.ENGINE_NAVIGATE"
        const val EXTRA_ENGINE_PAGE = "engine_navigation_page"
        const val ACTION_ENGINE_CAPTURE_REQUEST = "com.trades84.botstockity.ENGINE_CAPTURE_REQUEST"
        const val EXTRA_ENGINE_CAPTURE_REQUEST_ID = "engine_capture_request_id"
        private const val AUTO_ORDER_PREFS = "auto_order_simulation"
        private const val LAST_APPLIED_AMOUNT = "lastAppliedAmount"
        private const val STOCKITY_START_URL = "https://stockity-mr.com/auth?invite_code=8a7c5dcebfbb153fe2789f292b8dccd1#SignUp"
    }
}
