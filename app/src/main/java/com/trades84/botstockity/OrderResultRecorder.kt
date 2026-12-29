package com.trades84.botstockity

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.webkit.WebView
import android.widget.Toast
import org.json.JSONTokener

/** Diagnostik HANYA BACA untuk mengenali tampilan hasil order. Tidak menekan atau mengisi apa pun. */
object OrderResultRecorder {
    private val START = """
        (function(){
          if (window.__resultObserver) window.__resultObserver.disconnect();
          const log = window.__resultLog = [];
          let last = '';
          function record(node) {
            const el = node && (node.nodeType === 1 ? node : node.parentElement);
            if (!el || el.closest('platform-layout-header, script, style')) return;
            const text = (el.innerText || '').replace(/\s+/g, ' ').trim().slice(0, 160)
              .replace(/\S+@\S+/g, '[email]').replace(/\d{10,}/g, '[angka]');
            const cls = String(el.getAttribute('class') || '').slice(0, 120);
            const tag = el.tagName.toLowerCase();
            if (!/Rp|deal|trade|toast|notif|result|win|los/i.test(text + ' ' + cls + ' ' + tag)) return;
            const path = [];
            for (let p = el; p && p !== document.body && path.length < 4; p = p.parentElement)
              path.push(p.tagName.toLowerCase() + (p.classList[0] ? '.' + p.classList[0] : ''));
            const line = path.join(' < ') + ' | ' + cls + ' | ' + text;
            if (line === last) return;
            last = line;
            log.push(new Date().toTimeString().slice(0, 8) + ' | ' + line);
            if (log.length > 120) log.shift();
          }
          window.__resultObserver = new MutationObserver(list => list.forEach(m => {
            if (m.type === 'characterData') record(m.target);
            else m.addedNodes.forEach(record);
          }));
          window.__resultObserver.observe(document.body,
            {childList: true, subtree: true, characterData: true});
          return 'MULAI';
        })()
    """.trimIndent()

    private const val READ =
        "(function(){return window.__resultLog ? window.__resultLog.join('\\n') : 'BELUM_DIREKAM';})()"

    fun start(context: Context, webView: WebView?) {
        if (webView == null) return toast(context, "Buka tab Stockity dulu.")
        webView.evaluateJavascript(START) { toast(context, "Rekaman hasil order dimulai.") }
    }

    fun copy(context: Context, webView: WebView?) {
        if (webView == null) return toast(context, "Buka tab Stockity dulu.")
        webView.evaluateJavascript(READ) { raw ->
            val text = runCatching { JSONTokener(raw).nextValue() as String }.getOrNull().orEmpty()
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("hasil order", text))
            toast(context, if (text.isEmpty()) "Rekaman kosong." else "Rekaman disalin (${text.length} karakter).")
        }
    }

    private fun toast(context: Context, message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
}
