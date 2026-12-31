package com.trades84.botstockity

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** MT5-only UI shell. No Stockity engine, factor, signal, or order code is called. */
class Mt5FloatingPanelService : Service() {
    private lateinit var wm: WindowManager
    private var panel: View? = null
    private var mode = FULL
    private var tab = "Analisis"

    override fun onCreate() { super.onCreate(); wm = getSystemService(WINDOW_SERVICE) as WindowManager; render() }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        mode = intent?.getIntExtra(EXTRA_MODE, mode) ?: mode
        render()
        return START_NOT_STICKY
    }
    private fun render() {
        panel?.let { runCatching { wm.removeView(it) } }
        val v = when (mode) { MIN -> bubble(); COMPACT -> compact(); else -> full() }
        panel = v
        val p = WindowManager.LayoutParams(
            if (mode == FULL) -1 else -2, if (mode == FULL) -1 else -2,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply { gravity = if (mode == FULL) Gravity.TOP or Gravity.START else Gravity.TOP or Gravity.END; x = 16; y = 80 }
        runCatching { wm.addView(v, p) }.onFailure {
            Toast.makeText(this, "Izinkan tampil di atas aplikasi lain untuk panel MT5", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }
    private fun bubble() = label("⑤\nMT5", 18, CYAN, true).apply {
        gravity = Gravity.CENTER; setPadding(18, 14, 18, 14); background = bg(DARK, 60, CYAN)
        setOnClickListener { mode = COMPACT; render() }; drag()
    }
    private fun compact() = row().apply {
        background = bg(DARK, 18, CYAN); setPadding(10, 8, 8, 8)
        addView(label("⑤", 25, CYAN, true))
        addView(col().apply { addView(label("EURUSD    M1      78%", 13, Color.WHITE, true)); addView(label("BUY   ▂▅▆▇", 19, GREEN, true)) }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(btn("⛶") { mode = FULL; render() }); addView(btn("×") { mode = MIN; render() })
        drag()
    }
    private fun full(): View = col().apply {
        background = bg(DARK, 0, CYAN); setPadding(12, 10, 12, 10)
        addView(row().apply {
            addView(label("⑤  MT5 FLOATING PANEL\n     MetaTrader 5 • Floating Assistant", 17, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
            addView(btn("⛶") { mode = COMPACT; render() }); addView(btn("—") { mode = MIN; render() }); addView(btn("×") { stopSelf() })
        })
        addView(row().apply { listOf("Analisis", "Order", "Setting", "Log").forEach { addView(btn(it) { tab = it; render() }, LinearLayout.LayoutParams(0, -2, 1f)) } })
        when (tab) {
            "Analisis" -> {
                addView(col().apply {
                    background = bg(Color.rgb(13, 29, 49), 14, Color.rgb(65, 105, 139)); setPadding(14, 12, 14, 12)
                    addView(label("SINYAL SAAT INI", 14, Color.WHITE, true))
                    addView(label("BUY ↗", 38, GREEN, true))
                    addView(label("Kekuatan: ▮ ▮ ▮ ▮ ▮ ▯\nPair : EURUSD     TF : M1\nTrend : Uptrend   Faktor : 7 / 10", 14, Color.WHITE))
                })
                addView(title("10 FAKTOR ANALYSIS"))
                val factors = listOf("Trend", "Momentum", "Volume", "Volatilitas", "Candle Pattern", "MA / EMA", "RSI", "Stochastic", "Support/Resist", "Market Strength")
                val grid = row()
                for (half in 0..1) grid.addView(col().apply {
                    factors.drop(half * 5).take(5).forEach { addView(label("◉  $it       ●", 13, GREEN).apply { setPadding(8, 6, 4, 6) }) }
                }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(grid)
                addView(title("KONTROL"))
                addView(label("Auto Order (MT5)     OFF", 15, Color.WHITE).apply { setPadding(8, 10, 8, 10) })
                addView(row().apply { listOf("Lot\n0.01", "SL (pips)\n50", "TP (pips)\n100").forEach { addView(label(it, 14, Color.WHITE), LinearLayout.LayoutParams(0, -2, 1f)) } })
                addView(row().apply { addView(btn("↗ BUY") { inactive() }, LinearLayout.LayoutParams(0, -2, 1f)); addView(btn("↘ SELL") { inactive() }, LinearLayout.LayoutParams(0, -2, 1f)) })
                addView(row().apply { listOf("▶ Scan", "⟳ Auto", "■ Stop").forEach { addView(btn(it) { inactive() }, LinearLayout.LayoutParams(0, -2, 1f)) } })
            }
            "Order" -> addView(label("Order MT5\nKoneksi akun belum diaktifkan.", 16, Color.WHITE))
            "Setting" -> addView(label("Setting Panel MT5\nFullscreen • Compact • Minimized", 16, Color.WHITE))
            else -> addView(label("Log panel MT5 akan tampil setelah koneksi data diaktifkan.", 16, Color.WHITE))
        }
        addView(label("●  Panel MT5 siap — data chart belum terhubung", 12, GREEN).apply { setPadding(8, 12, 4, 4) })
    }
    private fun inactive() { Toast.makeText(this, "Belum aktif: koneksi data/eksekusi MT5 belum dipasang.", Toast.LENGTH_SHORT).show() }
    private fun title(s: String) = label(s, 16, CYAN, true).apply { background = bg(Color.rgb(19, 43, 68), 8, Color.rgb(50, 86, 118)); setPadding(10, 10, 10, 10) }
    private fun btn(s: String, f: () -> Unit) = label(s, 14, Color.WHITE, true).apply { gravity = Gravity.CENTER; setPadding(9, 11, 9, 11); background = bg(Color.rgb(29, 54, 78), 9, Color.rgb(66, 100, 132)); setOnClickListener { f() } }
    private fun label(s: String, z: Int, c: Int, bold: Boolean = false) = TextView(this).apply { text = s; textSize = z.toFloat(); setTextColor(c); if (bold) setTypeface(typeface, 1); gravity = Gravity.CENTER_VERTICAL }
    private fun row() = LinearLayout(this).apply { orientation = 0; gravity = Gravity.CENTER_VERTICAL }
    private fun col() = LinearLayout(this).apply { orientation = 1 }
    private fun bg(c: Int, r: Int, s: Int) = GradientDrawable().apply { setColor(c); cornerRadius = r.toFloat(); setStroke(2, s) }
    private fun View.drag() {
        var x0 = 0f; var y0 = 0f; var px = 0; var py = 0
        setOnTouchListener { v, e ->
            val p = v.layoutParams as? WindowManager.LayoutParams ?: return@setOnTouchListener false
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { x0 = e.rawX; y0 = e.rawY; px = p.x; py = p.y; true }
                MotionEvent.ACTION_MOVE -> { p.x = px + (x0 - e.rawX).toInt(); p.y = py + (e.rawY - y0).toInt(); runCatching { wm.updateViewLayout(v, p) }; true }
                else -> true
            }
        }
    }
    override fun onDestroy() { panel?.let { runCatching { wm.removeView(it) } }; panel = null; super.onDestroy() }
    override fun onBind(intent: Intent?): IBinder? = null
    companion object {
        const val EXTRA_MODE = "mt5_panel_mode"
        const val MIN = 0; const val COMPACT = 1; const val FULL = 2
        private val DARK = Color.rgb(7, 20, 37); private val CYAN = Color.rgb(0, 224, 242); private val GREEN = Color.rgb(46, 245, 87)
    }
}
