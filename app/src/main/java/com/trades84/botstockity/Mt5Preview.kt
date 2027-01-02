package com.trades84.botstockity

import android.content.Context
import android.graphics.*
import android.os.Build
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowInsets

object Mt5Preview {
    /** Nomori candle tutup yang dipakai analisis (1..N), lalu potong ke area chart. */
    fun numbered(source: Bitmap, candles: List<DetectedCandle>): Bitmap {
        val used = candles.dropLast(1).filterNot { it.clipped }
        if (used.isEmpty()) return source
        val copy = source.copy(Bitmap.Config.ARGB_8888, true)
        val c = Canvas(copy)
        val gaps = used.zipWithNext { a, b -> b.centerX - a.centerX }.sorted()
        val gap = if (gaps.isEmpty()) 16f else gaps[gaps.size / 2]
        val box = Paint().apply { style = Paint.Style.STROKE; strokeWidth = 1f; color = Color.YELLOW }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD
            textSize = (gap * .85f).coerceIn(10f, 20f); setShadowLayer(3f, 0f, 0f, Color.BLACK)
        }
        used.forEachIndexed { i, k ->
            c.drawRect(k.leftX - 1f, k.topY.toFloat(), k.rightX + 2f, k.bottomY + 1f, box)
            // Selang-seling atas/bawah supaya angka tidak bertumpuk.
            val y = if (i % 2 == 0) k.topY - 5f else k.bottomY + text.textSize + 3f
            c.drawText("${i + 1}", k.centerX, y, text)
        }
        val left = (used.minOf { it.leftX } - 30).coerceAtLeast(0)
        val top = (used.minOf { it.topY } - 50).coerceAtLeast(0)
        val right = (candles.maxOf { it.rightX } + 30).coerceAtMost(copy.width)
        val bottom = (used.maxOf { it.bottomY } + 50).coerceAtMost(copy.height)
        return Bitmap.createBitmap(copy, left, top, right - left, bottom - top)
    }
}

/** Preview layar penuh: cubit untuk memperbesar, geser untuk berpindah. */
class Mt5ZoomView(context: Context, private val image: Bitmap, private val onClose: () -> Unit) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private var zoom = 1f
    private var dx = 0f
    private var dy = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var moved = false
    private val close = RectF()
    private val pinch = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean {
            val next = (zoom * d.scaleFactor).coerceIn(1f, 8f)
            val k = next / zoom
            dx = (dx - (d.focusX - width / 2f)) * k + (d.focusX - width / 2f)
            dy = (dy - (d.focusY - height / 2f)) * k + (d.focusY - height / 2f)
            zoom = next
            invalidate()
            return true
        }
    })

    override fun onDraw(c: Canvas) {
        c.drawColor(Color.rgb(2, 10, 22))
        if (image.isRecycled) return
        val k = minOf(width / image.width.toFloat(), height * .85f / image.height) * zoom
        val w = image.width * k
        val h = image.height * k
        val x = width / 2f + dx - w / 2
        val y = height / 2f + dy - h / 2
        c.drawBitmap(image, null, RectF(x, y, x + w, y + h), p)
        val top = if (Build.VERSION.SDK_INT >= 30)
            rootWindowInsets?.getInsets(WindowInsets.Type.systemBars())?.top?.toFloat() ?: 0f else 0f
        val u = width / 832f
        close.set(width - 230f * u, top + 20f * u, width - 20f * u, top + 110f * u)
        p.color = Color.rgb(150, 5, 45); c.drawRoundRect(close, 20f * u, 20f * u, p)
        p.color = Color.WHITE; p.textSize = 34f * u; p.textAlign = Paint.Align.CENTER
        c.drawText("TUTUP ×", close.centerX(), close.centerY() + 12f * u, p)
        p.textSize = 26f * u
        c.drawText("Cubit untuk memperbesar, geser untuk berpindah", width / 2f, height - 40f * u, p)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        pinch.onTouchEvent(e)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastX = e.x; lastY = e.y; moved = false }
            MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> moved = true
            MotionEvent.ACTION_MOVE -> if (e.pointerCount == 1 && !pinch.isInProgress) {
                // Setelah cubit, titik acuan diambil ulang supaya gambar tidak melompat.
                if (kotlin.math.hypot(e.x - lastX, e.y - lastY) < 200f) {
                    if (kotlin.math.hypot(e.x - lastX, e.y - lastY) > 4f) moved = true
                    dx += e.x - lastX; dy += e.y - lastY
                    invalidate()
                }
                lastX = e.x; lastY = e.y
            }
            MotionEvent.ACTION_UP -> if (!moved && close.contains(e.x, e.y)) { performClick(); onClose() }
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}
