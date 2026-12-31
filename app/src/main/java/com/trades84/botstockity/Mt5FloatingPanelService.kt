package com.trades84.botstockity

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** MT5 visual shell only. No live market feed or order execution is connected. */
class Mt5FloatingPanelService : Service() {
    private lateinit var wm: WindowManager
    private var panel: View? = null
    private var mode = FULL
    private var tab = "Analisis"

    override fun onCreate() { super.onCreate(); wm = getSystemService(WINDOW_SERVICE) as WindowManager }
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
        ).apply {
            gravity = if (mode == FULL) Gravity.TOP or Gravity.START else Gravity.TOP or Gravity.END
            x = 12; y = if (mode == FULL) 0 else 80
        }
        runCatching { wm.addView(v, p) }.onFailure {
            Toast.makeText(this, "Izinkan tampil di atas aplikasi lain untuk panel MT5", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    private fun bubble() = label("⑤\nMT5", 18, CYAN, true).apply {
        gravity = Gravity.CENTER; setPadding(18, 14, 18, 14); background = bg(DARK, 60, CYAN, 2)
        setOnClickListener { mode = COMPACT; render() }; drag()
    }

    private fun compact() = row().apply {
        background = bg(DARK, 18, CYAN, 2); setPadding(10, 8, 8, 8)
        addView(label("⑤", 25, CYAN, true))
        addView(col().apply {
            addView(label("EURUSD     M1       78%", 13, WHITE, true))
            addView(label("BUY   ▂▅▆▇", 19, GREEN, true))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        addView(btn("⛶") { mode = FULL; render() })
        addView(btn("×") { mode = MIN; render() })
        drag()
    }

    private fun full(): View {
        val root = col().apply {
            background = bg(DARK, 0, CYAN, 2)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val header = row().apply {
            addView(col().apply {
                addView(label("⑤  MT5 FLOATING PANEL", 17, WHITE, true))
                addView(label("     MetaTrader 5 • Floating Assistant", 12, WHITE))
            }, LinearLayout.LayoutParams(0, dp(48), 1f))
            addView(headerButton("⛶") { mode = COMPACT; render() })
            addView(headerButton("—") { mode = MIN; render() })
            addView(headerButton("×") { stopSelf() })
        }
        root.addView(header)
        root.addView(space(8))
        root.addView(row().apply {
            listOf("⌁  Analisis", "☷  Order", "⚙  Setting", "▤  Log").forEach { item ->
                val name = item.substringAfter("  ")
                addView(tabButton(item, tab == name) { tab = name; render() },
                    LinearLayout.LayoutParams(0, dp(44), 1f))
            }
        })
        root.addView(space(10))

        when (tab) {
            "Analisis" -> {
                root.addView(signalCard())
                root.addView(space(10))
                root.addView(factorCard())
                root.addView(space(10))
                root.addView(controlCard())
                root.addView(space(8))
                root.addView(row().apply {
                    addView(btn("▶  Scan") { inactive() }, LinearLayout.LayoutParams(0, dp(52), 1f))
                    addView(spaceW(7))
                    addView(btn("⟳  Auto") { inactive() }, LinearLayout.LayoutParams(0, dp(52), 1f))
                    addView(spaceW(7))
                    addView(btn("■  Stop") { inactive() }, LinearLayout.LayoutParams(0, dp(52), 1f))
                })
            }
            "Order" -> root.addView(infoCard("ORDER MT5", "Koneksi akun MT5 belum diaktifkan.\nTampilan order akan tersedia setelah sumber data terhubung."))
            "Setting" -> root.addView(infoCard("SETTING MT5", "Mode tampilan: Fullscreen, Compact, dan Icon Floating.\nKoneksi akun belum aktif."))
            else -> root.addView(infoCard("LOG MT5", "Log aktivitas akan tampil setelah koneksi data MT5 diaktifkan."))
        }
        val footer = label("●  Panel MT5 siap — data chart belum terhubung", 12, GREEN).apply {
            setPadding(dp(8), dp(12), dp(4), dp(6))
        }
        root.addView(space(8))
        root.addView(footer)
        return root
    }

    private fun signalCard() = row().apply {
        background = bg(CARD, 14, BORDER, 2)
        setPadding(dp(14), dp(12), dp(12), dp(12))
        val left = col().apply {
            addView(label("SINYAL SAAT INI", 15, WHITE, true))
            addView(label("BUY ↗", 43, GREEN, true))
            addView(label("Kekuatan:", 13, WHITE))
            addView(label("▮ ▮ ▮ ▮ ▮ ▯", 22, GREEN, true))
        }
        addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        addView(col().apply {
            background = bg(PANEL, 12, BORDER, 1)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(label("◈  Pair       : EURUSD", 14, WHITE))
            addView(label("◷  TF         : M1", 14, WHITE))
            addView(label("⌁  Trend      : Uptrend", 14, WHITE))
            addView(label("▥  Faktor     : 7 / 10", 14, WHITE))
        }, LinearLayout.LayoutParams(0, -2, 1.05f))
    }

    private fun factorCard() = col().apply {
        background = bg(PANEL, 14, BORDER, 2)
        addView(label("10 FAKTOR ANALYSIS                         ⌄", 17, CYAN, true).apply {
            setPadding(dp(14), dp(12), dp(10), dp(12))
        })
        val names = listOf("Trend", "Momentum", "Volume", "Volatilitas", "Candle Pattern",
            "MA / EMA", "RSI", "Stochastic", "Support/Resist", "Market Strength")
        val grid = row()
        for (side in 0..1) {
            val column = col()
            names.drop(side * 5).take(5).forEachIndexed { index, name ->
                val status = if (name == "Stochastic") "—" else "✓"
                column.addView(row().apply {
                    background = bg(if (index % 2 == 0) PANEL else CARD, 4, BORDER, 1)
                    setPadding(dp(8), 0, dp(8), 0)
                    addView(label("▥  $name", 13, WHITE), LinearLayout.LayoutParams(0, -1, 1f))
                    addView(label(status, 15, if (status == "✓") GREEN else Color.LTGRAY, true).apply {
                        gravity = Gravity.CENTER
                    })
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
            addView(label("◯  Auto Order (MT5)", 14, WHITE), LinearLayout.LayoutParams(0, dp(42), 1f))
            addView(label("OFF   ⓘ", 14, WHITE, true))
        }.apply { setPadding(dp(10), 0, dp(10), 0) })
        addView(row().apply {
            listOf("Lot" to "0.01", "SL (pips)" to "50", "TP (pips)" to "100").forEach { item ->
                addView(col().apply {
                    addView(label(item.first, 12, WHITE))
                    addView(row().apply {
                        background = bg(PANEL, 7, BORDER, 1)
                        addView(label(item.second, 14, WHITE, true), LinearLayout.LayoutParams(0, dp(36), 1f))
                        addView(controlStep("−") { inactive() })
                        addView(controlStep("+") { inactive() })
                    })
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }
        })
        addView(space(8))
        addView(row().apply {
            addView(actionButton("↗  BUY", GREEN) { inactive() }, LinearLayout.LayoutParams(0, dp(56), 1f))
            addView(spaceW(8))
            addView(actionButton("↘  SELL", RED) { inactive() }, LinearLayout.LayoutParams(0, dp(56), 1f))
        })
        setPadding(dp(2), dp(2), dp(2), dp(8))
    }

    private fun infoCard(title: String, body: String) = col().apply {
        background = bg(CARD, 14, BORDER, 2); setPadding(dp(16), dp(14), dp(16), dp(18))
        addView(label(title, 18, CYAN, true))
        addView(label(body, 15, WHITE).apply { setPadding(0, dp(14), 0, dp(10)) })
    }

    private fun headerButton(text: String, click: () -> Unit) = label(text, 18, WHITE, true).apply {
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(dp(38), dp(40))
        background = bg(BUTTON, 8, BORDER, 1)
        setOnClickListener { click() }
    }

    private fun controlStep(text: String, click: () -> Unit) = label(text, 17, WHITE, true).apply {
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(dp(30), dp(36))
        background = bg(BUTTON, 6, BORDER, 1)
        setOnClickListener { click() }
    }

    private fun tabButton(text: String, selected: Boolean, click: () -> Unit) =
        label(text, 13, if (selected) CYAN else WHITE, true).apply {
            gravity = Gravity.CENTER
            background = bg(if (selected) Color.rgb(10, 65, 79) else PANEL, 10,
                if (selected) CYAN else BORDER, 1)
            setOnClickListener { click() }
        }

    private fun actionButton(text: String, color: Int, click: () -> Unit) =
        label(text, 22, WHITE, true).apply {
            gravity = Gravity.CENTER
            background = bg(color, 12, color, 1)
            setOnClickListener { click() }
        }

    private fun btn(text: String, click: () -> Unit) = label(text, 15, WHITE, true).apply {
        gravity = Gravity.CENTER
        setPadding(dp(9), dp(8), dp(9), dp(8))
        background = bg(BUTTON, 9, BORDER, 1)
        setOnClickListener { click() }
    }

    private fun inactive() {
        Toast.makeText(this, "Belum aktif: koneksi data/eksekusi MT5 belum dipasang.", Toast.LENGTH_SHORT).show()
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
        var x0 = 0f; var y0 = 0f; var px = 0; var py = 0
        setOnTouchListener { view, event ->
            val params = view.layoutParams as? WindowManager.LayoutParams ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { x0 = event.rawX; y0 = event.rawY; px = params.x; py = params.y; true }
                MotionEvent.ACTION_MOVE -> {
                    params.x = px + (x0 - event.rawX).toInt()
                    params.y = py + (event.rawY - y0).toInt()
                    runCatching { wm.updateViewLayout(view, params) }; true
                }
                else -> true
            }
        }
    }

    override fun onDestroy() {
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
