package com.trades84.botstockity

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import android.view.View
import android.webkit.WebView
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/** Capture Engine mandiri dari instance WebView Stockity yang sama, termasuk canvas hardware/WebGL. */
data class EngineWebViewFrame(
    val bitmap: Bitmap,
    val webViewWidth: Int,
    val webViewHeight: Int,
    val capturedHeight: Int,
    val elapsedMs: Long
)

object EngineWebViewCapture {
    private data class Host(val activity: WeakReference<Activity>, val webView: WeakReference<WebView>)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val inFlight = AtomicBoolean(false)
    @Volatile private var host: Host? = null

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
        if (Looper.myLooper() == Looper.getMainLooper()) action.run() else mainHandler.post(action)
    }

    private fun captureOnMain(current: Host, callback: (EngineWebViewFrame?, String?) -> Unit) {
        if (!inFlight.compareAndSet(false, true)) {
            callback(null, "Tangkapan Engine lain masih berjalan")
            return
        }
        val activity = current.activity.get()
        val webView = current.webView.get()
        if (activity == null || webView == null || activity.isFinishing ||
            (Build.VERSION.SDK_INT >= 17 && activity.isDestroyed)) {
            inFlight.set(false)
            callback(null, "Activity/WebView Engine tidak tersedia")
            return
        }

        webView.post {
            val startedAt = SystemClock.elapsedRealtime()
            if (!webView.isAttachedToWindow || webView.width <= 0 || webView.height <= 0 ||
                webView.visibility != View.VISIBLE || webView.contentHeight <= 0) {
                inFlight.set(false)
                callback(null, "WebView Stockity belum siap atau belum memiliki konten chart")
                return@post
            }
            val width = webView.width
            val height = webView.height
            val output = try { Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888) }
                catch (error: Exception) {
                    inFlight.set(false)
                    callback(null, "Gagal menyiapkan bitmap Engine: ${error.message}")
                    return@post
                }

            fun deliver(bitmap: Bitmap?, error: String?) {
                inFlight.set(false)
                if (bitmap == null) {
                    if (!output.isRecycled) output.recycle()
                    callback(null, error ?: "Capture chart kosong")
                } else {
                    callback(EngineWebViewFrame(bitmap, width, height, height,
                        SystemClock.elapsedRealtime() - startedAt), null)
                }
            }

            // Canvas Stockity dirender melalui hardware acceleration. webView.draw(Canvas)
            // dapat menghasilkan bitmap kosong untuk canvas/WebGL; PixelCopy membaca buffer
            // Window MainActivity yang tetap hidup di belakang halaman Engine.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val location = IntArray(2)
                webView.getLocationInWindow(location)
                val sourceRect = Rect(location[0], location[1],
                    location[0] + width, location[1] + height)
                try {
                    PixelCopy.request(activity.window, sourceRect, output, { result ->
                        if (result == PixelCopy.SUCCESS) deliver(output, null)
                        else {
                            // Fallback untuk perangkat yang tidak dapat PixelCopy Window.
                            try {
                                val fallback = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                                webView.draw(Canvas(fallback))
                                deliver(fallback, null)
                            } catch (error: Exception) {
                                deliver(null, "PixelCopy gagal ($result), fallback gagal: ${error.message}")
                            }
                        }
                    }, mainHandler)
                } catch (error: Exception) {
                    try {
                        val fallback = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        webView.draw(Canvas(fallback))
                        deliver(fallback, null)
                    } catch (fallbackError: Exception) {
                        deliver(null, "Capture Engine gagal: ${fallbackError.message ?: error.message}")
                    }
                }
            } else {
                try {
                    webView.draw(Canvas(output))
                    deliver(output, null)
                } catch (error: Exception) {
                    deliver(null, "Render WebView Engine gagal: ${error.message}")
                }
            }
        }
    }
}
