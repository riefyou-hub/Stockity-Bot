package com.trades84.botstockity

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.app.ActivityManager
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
    val elapsedMs: Long,
    val method: String,
    val webViewAttached: Boolean,
    val webViewVisible: Boolean,
    val webViewX: Int,
    val webViewY: Int,
    val layerType: Int,
    val hardwareAccelerated: Boolean,
    val activityResumed: Boolean,
    val diagnosticSnapshot: String = ""
)

object EngineWebViewCapture {
    private data class Host(
        val activity: WeakReference<Activity>,
        val webView: WeakReference<WebView>,
        val bottomNavigation: WeakReference<View>?
    )
    private val mainHandler = Handler(Looper.getMainLooper())
    private val inFlight = AtomicBoolean(false)
    @Volatile private var host: Host? = null

    fun attach(activity: Activity, webView: WebView, bottomNavigation: View?) {
        host = Host(WeakReference(activity), WeakReference(webView),
            bottomNavigation?.let { WeakReference(it) })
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
                !webView.isShown || webView.contentHeight <= 0) {
                inFlight.set(false)
                callback(null, "WebView Stockity belum siap atau belum memiliki konten chart")
                return@post
            }
            val width = webView.width
            val height = webView.height
            val diagnosticLocation = IntArray(2)
            webView.getLocationInWindow(diagnosticLocation)
            val attachedAtCapture = webView.isAttachedToWindow
            val visibleAtCapture = webView.isShown
            val layerAtCapture = webView.layerType
            val hardwareAtCapture = webView.isHardwareAccelerated
            val resumedAtCapture = activity.hasWindowFocus() && !activity.isFinishing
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
                    callback(EngineWebViewFrame(bitmap, width, height, bitmap.height,
                        SystemClock.elapsedRealtime() - startedAt, "WebView.draw", attachedAtCapture,
                        visibleAtCapture, diagnosticLocation[0], diagnosticLocation[1], layerAtCapture,
                        hardwareAtCapture, resumedAtCapture), null)
                }
            }

            // Samakan pemetaan koordinat dengan InternalWebViewCapture yang sudah
            // dipakai panel produksi. getLocationInWindow() bukan koordinat lokal decor:
            // kurangi posisi decor sebelum membentuk sourceRect PixelCopy.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                deliver(null, "PixelCopy memerlukan Android 8.0 atau lebih baru")
                return@post
            }
            try {
                val location = IntArray(2)
                webView.getLocationInWindow(location)
                val viewLeft = location[0]
                val viewTop = location[1]
                val viewWidth = webView.width
                val viewHeight = webView.height
                var visibleHeight = viewHeight

                val nav = current.bottomNavigation?.get()
                if (nav != null && nav.visibility == View.VISIBLE &&
                    nav.isAttachedToWindow && nav.width > 0 && nav.height > 0) {
                    val navLocation = IntArray(2)
                    nav.getLocationInWindow(navLocation)
                    val navLeft = navLocation[0]
                    val navTop = navLocation[1]
                    val navRight = navLeft + nav.width
                    val navBottom = navTop + nav.height
                    val overlapsHorizontally = navLeft < viewLeft + viewWidth && navRight > viewLeft
                    val overlapsVertically = navTop < viewTop + viewHeight && navBottom > viewTop
                    val coversWebViewBottom = navBottom >= viewTop + viewHeight - 2
                    if (overlapsHorizontally && overlapsVertically && coversWebViewBottom) {
                        visibleHeight = (navTop - viewTop).coerceIn(1, viewHeight)
                    }
                }

                val decor = activity.window.decorView
                val decorLocation = IntArray(2)
                decor.getLocationInWindow(decorLocation)
                val leftInWindow = (viewLeft - decorLocation[0]).coerceAtLeast(0)
                val topInWindow = (viewTop - decorLocation[1]).coerceAtLeast(0)
                val rightInWindow = (leftInWindow + viewWidth).coerceAtMost(decor.width)
                val bottomInWindow = (topInWindow + visibleHeight).coerceAtMost(decor.height)
                val sourceRect = Rect(leftInWindow, topInWindow, rightInWindow, bottomInWindow)

                if (sourceRect.width() < 200 || sourceRect.height() < 200) {
                    deliver(null, "Area WebView Engine yang dapat ditangkap terlalu kecil: $sourceRect")
                    return@post
                }

                // WebView.draw() may omit hardware chart canvases; never silently treat it as a valid capture.
                fun reportPixelCopyFailure(reason: String) {
                    deliver(null, "$reason; fallback WebView.draw dinonaktifkan karena canvas chart tidak terjamin")
                }

                val bitmap = Bitmap.createBitmap(
                    sourceRect.width(), sourceRect.height(), Bitmap.Config.ARGB_8888
                )
                try {
                    PixelCopy.request(activity.window, sourceRect, bitmap, { result ->
                        if (result == PixelCopy.SUCCESS) {
                            inFlight.set(false)
                            callback(EngineWebViewFrame(bitmap, viewWidth, viewHeight,
                                sourceRect.height(), SystemClock.elapsedRealtime() - startedAt, "PixelCopy",
                                attachedAtCapture, visibleAtCapture, diagnosticLocation[0], diagnosticLocation[1],
                                layerAtCapture, hardwareAtCapture, resumedAtCapture), null)
                        } else {
                            bitmap.recycle()
                            val reason = when (result) {
                                PixelCopy.ERROR_TIMEOUT -> "PixelCopy timeout"
                                PixelCopy.ERROR_SOURCE_NO_DATA -> "PixelCopy belum menerima frame WebView"
                                PixelCopy.ERROR_SOURCE_INVALID -> "Sumber Window PixelCopy tidak valid"
                                PixelCopy.ERROR_DESTINATION_INVALID -> "Bitmap tujuan PixelCopy tidak valid"
                                else -> "PixelCopy gagal (kode $result)"
                            }
                            reportPixelCopyFailure(reason)
                        }
                    }, mainHandler)
                } catch (pixelCopyError: Exception) {
                    bitmap.recycle()
                    reportPixelCopyFailure("PixelCopy Engine gagal: ${pixelCopyError.message ?: pixelCopyError.javaClass.simpleName}")
                }
            } catch (error: Exception) {
                // Jika gagal sebelum PixelCopy dibuat, laporkan penyebab aslinya.
                deliver(null, "Capture Engine gagal: ${error.message ?: error.javaClass.simpleName}")
            }
        }
    }
}
