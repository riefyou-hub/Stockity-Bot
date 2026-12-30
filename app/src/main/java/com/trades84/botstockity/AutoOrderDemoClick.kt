package com.trades84.botstockity

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebView
import org.json.JSONTokener

/** Perhitungan waktu murni untuk klik di awal candle M1 berikutnya. */
object AutoOrderDemoTiming {
    private const val MINUTE = 60_000L
    const val SETTLE_MILLIS = 400L
    const val WINDOW_MILLIS = 3_000L

    fun nextCandleStart(nowWall: Long): Long = (nowWall / MINUTE + 1L) * MINUTE

    /** 0 jika sekarang detik ke-45 s.d. 48 (sisa 15 dtk); selain itu jeda ke detik ke-45 berikutnya. */
    fun millisUntilScan(nowWall: Long): Long {
        val inCandle = nowWall % MINUTE
        return when {
            inCandle in 45_000L..48_000L -> 0L
            inCandle < 45_000L -> 45_000L - inCandle
            else -> MINUTE - inCandle + 45_000L
        }
    }

    fun insideWindow(nowWall: Long, candleStart: Long): Boolean =
        nowWall >= candleStart && nowWall - candleStart <= WINDOW_MILLIS

    fun expectedExpiry(candleStart: Long, zone: java.util.TimeZone = java.util.TimeZone.getDefault()): String =
        java.text.SimpleDateFormat("HH:mm", java.util.Locale.US)
            .apply { timeZone = zone }
            .format(java.util.Date(candleStart + MINUTE))
}

/**
 * Paling banyak satu klik per aktivasi, tanpa percobaan ulang.
 * Bawaan: KHUSUS AKUN DEMO. Mode RIIL ([live]) hanya menerima akun riil dan menerapkan batas nominal.
 */
internal object AutoOrderDemoClick {
    private val handler = Handler(Looper.getMainLooper())
    private var webViewProvider: (() -> WebView?)? = null
    private var scheduled = false

    /** Order terakhir yang diklik dan belum dicatat hasilnya. */
    var openStake = 0L
    var openReturn = 0L
    /** true jika order yang terbuka diklik di akun riil. */
    var openLive = false

    /** Mode RIIL. Hanya di memori; dimatikan saat sesi berhenti dan saat aplikasi dibuka ulang. */
    var live = false

    /** Batas nominal per order di mode RIIL. 0 = tidak ada batas yang diset, jadi klik ditolak. */
    var liveMaxStake = 0L

    /** Pemeriksaan tambahan sebelum klik RIIL (batas rugi sesi/harian). Mengembalikan alasan atau null. */
    var liveEntryCheck: ((Long) -> String?)? = null

    /** Selisih jam Stockity terhadap jam HP. Positif berarti Stockity lebih maju. */
    var clockLeadMillis = 1_000L

    fun stockityNow(): Long = System.currentTimeMillis() + clockLeadMillis

    /** Dipanggil setelah percobaan klik: true hanya jika tombol benar-benar diklik. */
    var listener: ((Boolean) -> Unit)? = null

    /** Jika diisi, hasil order dibaca: "MENANG", "KALAH", atau null bila tidak pasti. */
    var resultListener: ((String?) -> Unit)? = null
    private val resultHandler = Handler(Looper.getMainLooper())

    fun cancelResultWatch() {
        resultHandler.removeCallbacksAndMessages(null)
    }

    private fun watchResult(context: Context, direction: String, candleStart: Long, stake: Long) {
        cancelResultWatch()
        fun finish(outcome: String?, note: String) {
            log(context, direction, "HASIL: $note")
            resultListener?.invoke(outcome)
        }
        fun poll() {
            if (resultListener == null) return
            val webView = webViewProvider?.invoke()
            if (webView == null || stockityNow() > candleStart + 90_000L) {
                if (webView == null) {
                    finish(null, "TIDAK_TERBACA (WebView tidak ada), tekan WIN/LOSS manual")
                } else {
                    webView.evaluateJavascript(
                        "(function(){var d=window.__orderDebug;return d?'perubahan='+d.mut+" +
                            "' toast='+d.toast+' animasi='+d.anim+' layar='+document.visibilityState+" +
                            "' teks='+d.last:'perekam hilang';})()"
                    ) { raw -> finish(null, "TIDAK_TERBACA [$raw], tekan WIN/LOSS manual") }
                }
                return
            }
            webView.evaluateJavascript(
                "(function(){return JSON.stringify((window.__orderResults||[])" +
                    ".filter(function(r){return r.at>=${candleStart + 50_000L - clockLeadMillis};}));})()"
            ) { raw ->
                if (resultListener == null) return@evaluateJavascript
                val list = runCatching {
                    org.json.JSONArray(JSONTokener(raw).nextValue() as String)
                }.getOrNull()
                if (list == null || list.length() == 0) {
                    resultHandler.postDelayed({ poll() }, 1_000L)
                } else {
                    val item = list.getJSONObject(0)
                    val single = list.length() == 1 &&
                        Regex("^\\s*1(?!\\d)").containsMatchIn(item.optString("text"))
                    val outcome = if (single) AutoOrderResult.interpret(
                        item.optString("cls"), item.optString("amount"), stake) else null
                    if (outcome == "MENANG") {
                        openReturn = item.optString("amount").substringBefore(',')
                            .filter(Char::isDigit).toLongOrNull() ?: 0L
                    }
                    finish(outcome, outcome ?: "TIDAK_PASTI, tekan WIN/LOSS manual")
                }
            }
        }
        resultHandler.postDelayed({ poll() },
            (candleStart + 55_000L - stockityNow()).coerceAtLeast(0L))
    }

    /** Hanya di memori: selalu OFF setelah aplikasi dibuka ulang. */
    var armed = false
        private set

    fun attach(provider: () -> WebView?) {
        webViewProvider = provider
    }

    fun detach() {
        arm(false)
        live = false
        liveEntryCheck = null
        webViewProvider = null
    }

    /** Mematikan saklar juga membatalkan klik yang masih terjadwal. */
    fun arm(value: Boolean) {
        armed = value
        if (!value) {
            handler.removeCallbacksAndMessages(null)
            scheduled = false
        }
    }

    fun onSignal(context: Context, direction: String) {
        if (!armed || scheduled) return
        if (direction != AutoOrderSignal.BUY && direction != AutoOrderSignal.SELL) return
        val app = context.applicationContext
        val now = stockityNow()
        val start = AutoOrderDemoTiming.nextCandleStart(now)
        scheduled = true
        log(app, direction, "DIJADWALKAN " + time(start))
        handler.postDelayed({ execute(app, direction, start) },
            start - now + AutoOrderDemoTiming.SETTLE_MILLIS)
    }

    private fun execute(context: Context, direction: String, candleStart: Long) {
        if (!armed || !scheduled) return
        // Aktivasi dipakai SEBELUM apa pun, supaya tidak pernah ada klik kedua.
        armed = false
        scheduled = false
        if (!AutoOrderDemoTiming.insideWindow(stockityNow(), candleStart)) {
            log(context, direction, "DITOLAK: TERLAMBAT")
            listener?.invoke(false)
            return
        }
        val webView = webViewProvider?.invoke()
        val amount = context.getSharedPreferences("auto_order_simulation", Context.MODE_PRIVATE)
            .getString("lastAppliedAmount", null)?.filter(Char::isDigit).orEmpty()
        if (webView == null || amount.isEmpty()) {
            log(context, direction,
                if (webView == null) AutoOrderSimulationDecision.WEBVIEW_NOT_READY
                else AutoOrderSimulationDecision.AMOUNT_NOT_APPLIED)
            listener?.invoke(false)
            return
        }
        val liveNow = live
        if (liveNow) {
            val stake = amount.toLongOrNull() ?: 0L
            val refusal = when {
                liveMaxStake <= 0L -> "BATAS_RIIL_BELUM_DISET"
                stake <= 0L || stake > liveMaxStake -> "NOMINAL_MELEBIHI_BATAS_RIIL"
                else -> liveEntryCheck?.invoke(stake)
                    ?: if (liveEntryCheck == null) "PENGAMAN_RIIL_TIDAK_AKTIF" else null
            }
            if (refusal != null) {
                log(context, direction, "DITOLAK: $refusal")
                listener?.invoke(false)
                return
            }
        }
        val buttonClass = if (direction == AutoOrderSignal.BUY) "analytics-call" else "analytics-put"
        val expiry = AutoOrderDemoTiming.expectedExpiry(candleStart)
        webView.evaluateJavascript(script(buttonClass, amount, expiry, liveNow)) { raw ->
            val result = runCatching { JSONTokener(raw).nextValue() as String }.getOrNull()
                ?: "TIDAK_PASTI: periksa Stockity secara manual"
            log(context, direction, "$amount | $result")
            if (result.startsWith("TERKLIK")) {
                openStake = amount.toLong()
                openReturn = 0L
                openLive = liveNow
            }
            listener?.invoke(result.startsWith("TERKLIK"))
            if (result.startsWith("TERKLIK") && resultListener != null) {
                watchResult(context, direction, candleStart, amount.toLong())
            }
        }
    }

    /** Pemeriksaan akun. RIIL menolak jika teks header bukan akun riil/real atau memuat "Akun demo". */
    private fun accountCheck(live: Boolean) = if (live) """
          if (!/Akun\s+(real|riil)/i.test(text) || /Akun\s+demo/.test(text))
            return 'DITOLAK: BUKAN_AKUN_RIIL [' + text.replace(/\s+/g, ' ').replace(/\d/g, '#').slice(0, 40) + ']';
    """ else """
          if (!/Akun\s+demo/.test(text) || /Akun\s+(real|riil)/i.test(text))
            return 'DITOLAK: BUKAN_AKUN_DEMO';
    """

    /** Semua pemeriksaan dan klik berada dalam satu eksekusi JavaScript. */
    private fun script(buttonClass: String, amount: String, expiry: String, live: Boolean) = """
        (function(){
          if (location.origin !== 'https://stockitymob.com' || location.pathname !== '/trading')
            return 'DITOLAK: HALAMAN_TIDAK_DIIZINKAN';
          const head = document.querySelector('platform-layout-header');
          const text = head ? head.innerText : '';
          ${accountCheck(live)}
          const inputs = document.querySelectorAll('way-input-controls.amount input');
          if (inputs.length !== 1 || inputs[0].value.replace(/\D/g, '') !== '$amount')
            return 'DITOLAK: NOMINAL_TIDAK_COCOK';
          const times = document.querySelectorAll('trading-binary-time-input input');
          if (times.length !== 1) return 'DITOLAK: KOLOM_WAKTU_TIDAK_TEPAT_SATU';
          if (times[0].value !== '$expiry')
            return 'DITOLAK: WAKTU ' + times[0].value + ' BUKAN $expiry';
          const buttons = document.querySelectorAll('trading-buttons vui-button.$buttonClass button');
          if (buttons.length !== 1) return 'DITOLAK: TOMBOL_TRADING_TIDAK_TEPAT_SATU';
          const b = buttons[0], host = b.closest('vui-button');
          if (!b.getClientRects().length || getComputedStyle(b).visibility === 'hidden')
            return 'DITOLAK: TOMBOL_TRADING_TIDAK_TERLIHAT';
          if (b.disabled || b.getAttribute('aria-disabled') === 'true' || /disabled/i.test(host.className))
            return 'DITOLAK: TOMBOL_TRADING_NONAKTIF';
          if (window.__orderObserver) window.__orderObserver.disconnect();
          window.__orderResults = [];
          const dbg = window.__orderDebug = {mut: 0, toast: 0, anim: 0, last: ''};
          const done = new Set();
          function check(node) {
            const el = node && (node.nodeType === 1 ? node : node.parentElement);
            if (!el) return;
            const sel = 'trading-app-option-toast';
            const found = new Set(el.querySelectorAll(sel));
            const up = el.closest(sel);
            if (up) found.add(up);
            found.forEach(t => {
              dbg.toast++;
              const anim = t.querySelector('platform-ui-lottie-player');
              const main = t.querySelector('main') || t;
              const text = (main.innerText || main.textContent || '').trim();
              dbg.last = text.slice(0, 60);
              if (!anim) return;
              dbg.anim++;
              const cls = anim.getAttribute('class') || '';
              const money = text.match(/Rp\s?[\d.]+(,\d+)?/);
              if (!money || !/(^|\s)(win\d*|lose)(\s|${'$'})/.test(cls)) return;
              const key = cls + money[0];
              if (done.has(key)) return;
              done.add(key);
              window.__orderResults.push({at: Date.now(), cls: cls, amount: money[0], text: text});
            });
          }
          window.__orderObserver = new MutationObserver(list => list.forEach(m => {
            dbg.mut++;
            if (m.type === 'childList') m.addedNodes.forEach(check);
            else check(m.target);
          }));
          window.__orderObserver.observe(document.body, {childList: true, subtree: true,
            characterData: true, attributes: true, attributeFilter: ['class']});
          b.click();
          return 'TERKLIK (cek apakah order muncul)';
        })()
    """.trimIndent()

    private fun time(millis: Long) =
        java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date(millis))

    fun log(context: Context, direction: String, result: String) {
        val prefs = context.getSharedPreferences(AutoOrderSimulationClient.LOG_PREFS, Context.MODE_PRIVATE)
        val line = "${time(System.currentTimeMillis())} | ${if (live) "KLIK-RIIL" else "KLIK-DEMO"} | $direction | $result"
        prefs.edit().putString(
            AutoOrderSimulationClient.LOG_KEY,
            prependLogLine(prefs.getString(AutoOrderSimulationClient.LOG_KEY, "").orEmpty(), line)
        ).apply()
        android.widget.Toast.makeText(context, line, android.widget.Toast.LENGTH_LONG).show()
    }
}
