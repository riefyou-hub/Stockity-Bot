package com.trades84.botstockity

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import android.webkit.WebView
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/** Capture Engine mandiri langsung dari instance WebView Stockity yang dipakai Browser Internal. */
data class EngineWebViewFrame(
    val bitmap: Bitmap,
    val webViewWidth: Int,
    val webViewHeight: Int,
    val capturedHeight: Int,
    val elapsedMs: Long
)

object EngineWebViewCapture {
    private data class Host(
        val activity: WeakReference<Activity>,
        val webView: WeakReference<WebView>
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val inFlight = AtomicBoolean(false)

    @Volatile
    private var host: Host? = null

    fun attach(activity: Activity, webView: WebView, bottomNavigation: View?) {
        host = Host(WeakReference(activity), WeakReference(webView))
    }

    fun detach(activity: Activity) {
        val current = host ?: return
        if (current.activity.get() === activity) host = null
    }

    fun request(callback: (EngineWebViewFrame?, String?) -> Unit) {
        val current = host
        if (current == null) {
            callback(null, "WebView Engine belum terhubung")
            return
        }
        val action = Runnable { captureOnMain(current, callback) }
        if (Looper.myLooper() == Looper.getMainLooper()) action.run()
        else mainHandler.post(action)
    }

    private fun captureOnMain(
        current: Host,
        callback: (EngineWebViewFrame?, String?) -> Unit
    ) {
        if (!inFlight.compareAndSet(false, true)) {
            callback(null, "Tangkapan Engine lain masih berjalan")
            return
        }

        val activity = current.activity.get()
        val webView = current.webView.get()
        if (activity == null || webView == null || activity.isFinishing ||
            (android.os.Build.VERSION.SDK_INT >= 17 && activity.isDestroyed)) {
            inFlight.set(false)
            callback(null, "Activity/WebView Engine tidak tersedia")
            return
        }

        webView.post {
            val startedAt = SystemClock.elapsedRealtime()
            var bitmap: Bitmap? = null
            try {
                // Activity Main berada di belakang EngineAnalysisActivity. Karena itu
                // jangan memakai isShown/PixelCopy Window: keduanya dapat gagal saat
                // Window browser tidak menjadi Window terdepan. Render instance WebView
                // yang sama langsung ke bitmap khusus Engine.
                if (!webView.isAttachedToWindow || webView.width <= 0 || webView.height <= 0 ||
                    webView.visibility != View.VISIBLE || webView.contentHeight <= 0) {
                    inFlight.set(false)
                    callback(null, "WebView Stockity belum siap atau belum memiliki konten chart")
                    return@post
                }

                val width = webView.width
                val height = webView.height
                bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                webView.draw(Canvas(bitmap))
                val captured = bitmap
                bitmap = null
                inFlight.set(false)
                callback(
                    EngineWebViewFrame(
                        bitmap = captured,
                        webViewWidth = width,
                        webViewHeight = height,
                        capturedHeight = height,
                        elapsedMs = SystemClock.elapsedRealtime() - startedAt
                    ),
                    null
                )
            } catch (error: Exception) {
                bitmap?.recycle()
                inFlight.set(false)
                callback(null, "Render WebView Engine gagal: ${error.message ?: error.javaClass.simpleName}")
            }
        }
    }
}
