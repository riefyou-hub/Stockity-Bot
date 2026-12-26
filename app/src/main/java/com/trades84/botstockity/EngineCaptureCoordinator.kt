package com.trades84.botstockity

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import java.util.UUID

/** One in-flight Engine capture request; callback is delivered on the main thread. */
object EngineCaptureCoordinator {
    data class Result(val requestId: String, val bitmap: Bitmap?, val failure: String?, val diagnostics: String = "")

    private val handler = Handler(Looper.getMainLooper())
    private var activeId: String? = null
    private var callback: ((Result) -> Unit)? = null
    private var timeout: Runnable? = null

    @Synchronized
    fun begin(onResult: (Result) -> Unit): String? {
        if (activeId != null) return null
        val id = UUID.randomUUID().toString()
        activeId = id
        callback = onResult
        val expiry = Runnable { complete(id, null, "Batas waktu capture Engine 6 detik terlampaui") }
        timeout = expiry
        handler.postDelayed(expiry, 6000L)
        return id
    }

    fun complete(requestId: String, bitmap: Bitmap?, failure: String?, diagnostics: String = "") {
        val deliver: ((Result) -> Unit)?
        synchronized(this) {
            if (activeId != requestId) {
                bitmap?.takeIf { !it.isRecycled }?.recycle()
                return
            }
            timeout?.let(handler::removeCallbacks)
            timeout = null
            activeId = null
            deliver = callback
            callback = null
        }
        handler.post { deliver?.invoke(Result(requestId, bitmap, failure, diagnostics)) }
    }

    @Synchronized
    fun cancel(requestId: String, reason: String = "Permintaan capture dibatalkan") {
        if (activeId != requestId) return
        complete(requestId, null, reason)
    }

    @Synchronized
    fun isActive(): Boolean = activeId != null
}
