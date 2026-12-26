package com.trades84.botstockity

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Dedicated UI for EA/VPS signal intake.
 *
 * The future VPS bridge can publish an in-app broadcast using ACTION_VPS_SIGNAL
 * with market, direction, duration and received_at extras. This screen does not
 * perform market analysis or execute trades.
 */
class VpsSignalActivity : Activity() {
    private val backgroundColor = Color.rgb(10, 17, 29)
    private val cardColor = Color.rgb(22, 34, 52)
    private val cyan = Color.rgb(35, 205, 220)
    private val muted = Color.rgb(155, 170, 190)
    private val prefs by lazy { getSharedPreferences("vps_signal_panel", MODE_PRIVATE) }

    private var connectionValue: TextView? = null
    private var receiveValue: TextView? = null
    private var marketValue: TextView? = null
    private var directionValue: TextView? = null
    private var durationValue: TextView? = null
    private var timeValue: TextView? = null
    private var signalStatusValue: TextView? = null
    private var receiveButton: Button? = null
    private var signalReceiverRegistered = false

    private val signalReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != ACTION_VPS_SIGNAL) return
            if (!prefs.getBoolean(KEY_RECEIVING, true)) return
            marketValue?.text = intent.getStringExtra(EXTRA_MARKET).orEmpty().ifBlank { "--" }
            directionValue?.text = intent.getStringExtra(EXTRA_DIRECTION).orEmpty()
                .uppercase().ifBlank { "--" }
            durationValue?.text = intent.getStringExtra(EXTRA_DURATION).orEmpty().ifBlank { "--" }
            timeValue?.text = intent.getStringExtra(EXTRA_RECEIVED_AT).orEmpty().ifBlank { "Baru diterima" }
            signalStatusValue?.text = "Sinyal diterima dari penghubung VPS"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(20))
            setBackgroundColor(backgroundColor)
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }

        root.addView(text("PANEL VPS", 25, cyan, true))
        root.addView(text("Penerimaan sinyal dari EA buatan sendiri di VPS", 12, muted))

        val connectionCard = card("KONEKSI VPS")
        connectionValue = text("BELUM TERHUBUNG", 16, Color.rgb(255, 190, 90), true)
        connectionCard.addView(connectionValue)
        connectionCard.addView(text(
            "Penghubung EA/VPS belum dikonfigurasi. Panel ini belum menerima data melalui internet.",
            11, muted
        ))
        root.addView(connectionCard)

        val controlCard = card("PENERIMAAN SINYAL")
        receiveValue = text("", 15, cyan, true)
        controlCard.addView(receiveValue)
        receiveButton = button("") {
            val enabled = !prefs.getBoolean(KEY_RECEIVING, true)
            prefs.edit().putBoolean(KEY_RECEIVING, enabled).apply()
            refreshReceiveState()
        }
        controlCard.addView(receiveButton)
        root.addView(controlCard)
        refreshReceiveState()

        val latestCard = card("SINyal TERAKHIR".uppercase())
        signalStatusValue = text("Belum ada sinyal yang diterima", 12, muted)
        latestCard.addView(signalStatusValue)
        latestCard.addView(divider())
        marketValue = addDataRow(latestCard, "Market", "--")
        directionValue = addDataRow(latestCard, "Arah", "--")
        durationValue = addDataRow(latestCard, "Durasi", "--")
        timeValue = addDataRow(latestCard, "Waktu diterima", "--")
        root.addView(latestCard)

        root.addView(text(
            "Catatan: Panel VPS hanya menerima dan menampilkan sinyal EA. Analisis, rumus, faktor, panel internal, panel eksternal, dan CSV tidak diubah.",
            11, muted
        ).apply { setPadding(dp(4), dp(12), dp(4), 0) })

        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        if (!signalReceiverRegistered) {
            val filter = IntentFilter(ACTION_VPS_SIGNAL)
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(signalReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else {
                @Suppress("DEPRECATION")
                registerReceiver(signalReceiver, filter)
            }
            signalReceiverRegistered = true
        }
    }

    override fun onPause() {
        if (signalReceiverRegistered) {
            try { unregisterReceiver(signalReceiver) } catch (_: Exception) {}
            signalReceiverRegistered = false
        }
        super.onPause()
    }

    private fun refreshReceiveState() {
        val enabled = prefs.getBoolean(KEY_RECEIVING, true)
        receiveValue?.text = if (enabled) "PENERIMAAN: AKTIF" else "PENERIMAAN: NONAKTIF"
        receiveButton?.text = if (enabled) "NONAKTIFKAN PENERIMAAN" else "AKTIFKAN PENERIMAAN"
    }

    private fun addDataRow(parent: LinearLayout, title: String, initial: String): TextView {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(7))
        }
        row.addView(text(title, 12, muted), LinearLayout.LayoutParams(0, -2, 1f))
        val value = text(initial, 13, Color.WHITE, true)
        row.addView(value)
        parent.addView(row)
        return value
    }

    private fun card(title: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(15), dp(13), dp(15), dp(15))
        background = GradientDrawable().apply {
            setColor(cardColor)
            cornerRadius = dp(14).toFloat()
        }
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }
        addView(text(title, 12, cyan, true))
    }

    private fun divider(): View = View(this).apply {
        setBackgroundColor(Color.rgb(49, 65, 84))
        layoutParams = LinearLayout.LayoutParams(-1, dp(1)).apply {
            topMargin = dp(5)
            bottomMargin = dp(3)
        }
    }

    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        textSize = 13f
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply {
            setColor(Color.rgb(0, 115, 145))
            cornerRadius = dp(11).toFloat()
        }
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(9) }
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(2), dp(5), dp(2), dp(5))
        }

    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()

    companion object {
        const val ACTION_VPS_SIGNAL = "com.riefyou.stockitybot.action.VPS_SIGNAL"
        const val EXTRA_MARKET = "market"
        const val EXTRA_DIRECTION = "direction"
        const val EXTRA_DURATION = "duration"
        const val EXTRA_RECEIVED_AT = "received_at"
        private const val KEY_RECEIVING = "receiving_enabled"
    }
}
