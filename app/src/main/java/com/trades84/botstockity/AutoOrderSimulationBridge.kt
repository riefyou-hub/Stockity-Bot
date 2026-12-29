package com.trades84.botstockity

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.webkit.WebView
import org.json.JSONObject

/*
 * Tahap B2: simulasi Auto Order. Hanya membaca DOM. Tidak ada aksi pada halaman.
 */

internal const val ACTION_SIMULATION_REQUEST = "com.trades84.botstockity.action.AUTO_ORDER_SIM_REQUEST"
internal const val ACTION_SIMULATION_RESULT = "com.trades84.botstockity.action.AUTO_ORDER_SIM_RESULT"
private const val EXTRA_SIGNAL_ID = "signal_id"
private const val EXTRA_DIRECTION = "direction"
private const val EXTRA_SIGNAL_AT = "signal_at"
private const val EXTRA_RESULT = "result"
private const val EXTRA_AMOUNT_USED = "amount_used"

private fun Context.registerInternal(receiver: BroadcastReceiver, action: String) {
    val filter = IntentFilter(action)
    if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
    else {
        @Suppress("UnspecifiedRegisterReceiverFlag")
        registerReceiver(receiver, filter)
    }
}

/** Logika murni (tanpa Android) untuk sisi pengirim, agar bisa diuji. */
class AutoOrderSimulationSession(private val timeoutMillis: Long = 3_000L) {
    private val guard = AutoOrderDuplicateGuard()
    private val pending = AutoOrderSimulationPendingRequests()

    /** Null jika arah tidak valid, sinyal ganda, atau masih ada yang menunggu. */
    fun begin(market: String, direction: String, nowWall: Long, nowElapsed: Long): AutoOrderSimulationPendingRequest? {
        val signal = AutoOrderSignal(market, direction, nowWall / 60_000L, nowWall)
        val key = signal.deduplicationKey() ?: return null
        if (!guard.tryReserve(signal)) return null
        val request = AutoOrderSimulationPendingRequest(
            key, direction.trim().uppercase(), nowWall, nowElapsed + timeoutMillis
        )
        pending.add(request)
        return request
    }

    /** Null untuk ID tak dikenal atau balasan terlambat. */
    fun complete(signalId: String, nowElapsed: Long): AutoOrderSimulationPendingRequest? {
        val request = pending.complete(signalId) ?: return null
        guard.releaseAfterConfirmedResult(signalId)
        return request.takeIf { nowElapsed < it.deadlineAtMillis }
    }

    fun expire(nowElapsed: Long): List<AutoOrderSimulationPendingRequest> =
        pending.expire(nowElapsed).onEach { guard.releaseAfterConfirmedResult(it.signalId) }

    fun clear(): List<AutoOrderSimulationPendingRequest> =
        pending.clear().onEach { guard.releaseAfterConfirmedResult(it.signalId) }
}

/** Sisi pengirim: dipakai InternalOverlayService dan EngineAnalysisActivity. */
internal class AutoOrderSimulationClient(private val context: Context, private val source: String) {
    private val handler = Handler(Looper.getMainLooper())
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ignored: Context?, intent: Intent?) {
            if (intent?.action != ACTION_SIMULATION_RESULT) return
            val signalId = intent.getStringExtra(EXTRA_SIGNAL_ID) ?: return
            val request = session.complete(signalId, SystemClock.elapsedRealtime()) ?: return
            log(
                request,
                intent.getStringExtra(EXTRA_RESULT) ?: AutoOrderSimulationDecision.WEBVIEW_NOT_READY,
                intent.getStringExtra(EXTRA_AMOUNT_USED).orEmpty()
            )
        }
    }

    fun start() {
        if (registered) return
        context.registerInternal(receiver, ACTION_SIMULATION_RESULT)
        registered = true
    }

    fun onSignal(market: String, direction: String) {
        if (!enabled || !registered) return
        val request = session.begin(
            market, direction, System.currentTimeMillis(), SystemClock.elapsedRealtime()
        ) ?: return
        log(request, "MENUNGGU", "")
        context.sendBroadcast(
            Intent(ACTION_SIMULATION_REQUEST).setPackage(context.packageName)
                .putExtra(EXTRA_SIGNAL_ID, request.signalId)
                .putExtra(EXTRA_DIRECTION, request.direction)
                .putExtra(EXTRA_SIGNAL_AT, request.signalAtMillis)
        )
        handler.postDelayed({
            session.expire(SystemClock.elapsedRealtime()).forEach {
                log(it, AutoOrderSimulationDecision.WEBVIEW_NOT_READY, "")
            }
        }, 3_050L)
    }

    fun close() {
        handler.removeCallbacksAndMessages(null)
        session.clear().forEach { log(it, "DITOLAK: DIBATALKAN", "") }
        if (registered) {
            runCatching { context.unregisterReceiver(receiver) }
            registered = false
        }
    }

    private fun log(request: AutoOrderSimulationPendingRequest, result: String, amount: String) {
        val prefs = context.getSharedPreferences(LOG_PREFS, Context.MODE_PRIVATE)
        val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        val line = "$time | $source | ${request.direction} | ${amount.ifEmpty { "-" }} | ${request.signalId} | $result"
        prefs.edit().putString(LOG_KEY, prependLogLine(prefs.getString(LOG_KEY, "").orEmpty(), line)).apply()
        android.util.Log.i("AutoOrderSim", line)
    }

    companion object {
        /** Hanya di memori: selalu OFF setelah aplikasi dibuka ulang. Saklar dibuat di B3. */
        @Volatile var enabled: Boolean = false

        /** Satu sesi untuk seluruh proses, supaya dua sumber sinyal tidak mengirim ganda. */
        private val session = AutoOrderSimulationSession()

        const val LOG_PREFS = "auto_order_simulation_log"
        const val LOG_KEY = "lines"
    }
}

/** Baris terbaru di atas, dibatasi [limit] baris. */
fun prependLogLine(current: String, line: String, limit: Int = 50): String =
    (listOf(line.replace('\n', ' ')) + current.split('\n').filter { it.isNotEmpty() })
        .take(limit).joinToString("\n")

/** Sisi penerima: dimiliki MainActivity, pemilik WebView Stockity. */
internal class AutoOrderSimulationResponder(
    private val context: Context,
    private val prefsName: String,
    private val amountKey: String,
    private val webViewProvider: () -> WebView?
) {
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ignored: Context?, intent: Intent?) {
            if (intent?.action != ACTION_SIMULATION_REQUEST) return
            validate(intent)
        }
    }

    fun start() {
        if (registered) return
        context.registerInternal(receiver, ACTION_SIMULATION_REQUEST)
        registered = true
    }

    fun close() {
        if (!registered) return
        runCatching { context.unregisterReceiver(receiver) }
        registered = false
    }

    private fun validate(intent: Intent) {
        val signalId = intent.getStringExtra(EXTRA_SIGNAL_ID) ?: return
        val direction = intent.getStringExtra(EXTRA_DIRECTION).orEmpty()
        val signalAt = intent.getLongExtra(EXTRA_SIGNAL_AT, -1L)
        val amount = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
            .getString(amountKey, null)

        fun reply(result: String) {
            context.sendBroadcast(
                Intent(ACTION_SIMULATION_RESULT).setPackage(context.packageName)
                    .putExtra(EXTRA_SIGNAL_ID, signalId)
                    .putExtra(EXTRA_RESULT, result)
                    .putExtra(EXTRA_AMOUNT_USED, amount.orEmpty())
            )
        }

        if (direction != AutoOrderSignal.BUY && direction != AutoOrderSignal.SELL) {
            reply("DITOLAK: ARAH_TIDAK_VALID")
            return
        }
        val fresh = AutoOrderSignal("-", direction, 0L, signalAt).isFresh(System.currentTimeMillis())
        if (!fresh) {
            reply("DITOLAK: SINYAL_KEDALUWARSA")
            return
        }
        val webView = webViewProvider()
        if (webView == null) {
            reply(AutoOrderSimulationDecision.WEBVIEW_NOT_READY)
            return
        }
        val buttonClass = if (direction == AutoOrderSignal.BUY) "analytics-call" else "analytics-put"
        webView.evaluateJavascript(readOnlyScript(buttonClass)) { raw ->
            val json = runCatching { JSONObject(raw) }.getOrNull()
            if (json == null) {
                reply(AutoOrderSimulationDecision.WEBVIEW_NOT_READY)
                return@evaluateJavascript
            }
            val header = json.optString("header")
            reply(
                AutoOrderSimulationDecision.decide(
                    AutoOrderSimulationChecks(
                        webViewReady = true,
                        resultPresent = true,
                        allowedOriginAndPath = StockityAmountActions.isAllowedTradingUrl(json.optString("url")),
                        demoAccount = header.contains("Akun demo") &&
                            StockityAmountActions.isAllowedAccountHeader(header),
                        lastAppliedAmount = amount,
                        amountInputCount = json.optInt("inputCount", 0),
                        amountInputDigits = json.optString("inputValue"),
                        tradingButtonCount = json.optInt("buttonCount", 0),
                        tradingButtonVisible = json.optBoolean("visible", false),
                        tradingButtonEnabled = json.optBoolean("enabled", false)
                    )
                )
            )
        }
    }

    private fun readOnlyScript(buttonClass: String) = """
        (function(){
          const url = location.origin + location.pathname;
          const header = document.querySelector('platform-layout-header');
          const inputs = document.querySelectorAll('way-input-controls.amount input');
          const buttons = document.querySelectorAll('trading-buttons vui-button.$buttonClass button');
          let visible = false, enabled = false;
          if (buttons.length === 1) {
            const b = buttons[0], host = b.closest('vui-button');
            const r = b.getBoundingClientRect(), s = getComputedStyle(b);
            visible = r.width > 0 && r.height > 0 && s.display !== 'none' && s.visibility !== 'hidden';
            enabled = !b.disabled && b.getAttribute('aria-disabled') !== 'true' &&
              !(host && /disabled/i.test(host.className));
          }
          return {
            url: url,
            header: header ? header.innerText : '',
            inputCount: inputs.length,
            inputValue: inputs.length === 1 ? inputs[0].value : '',
            buttonCount: buttons.length,
            visible: visible,
            enabled: enabled
          };
        })()
    """.trimIndent()
}
