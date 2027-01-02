package com.trades84.botstockity

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.animation.LinearInterpolator

/** Tampilan dan animasi panel Engine. Hanya visual; tidak menyentuh analisis. */
object EngineUiStyle {
    private const val KEY = "animasi_engine"
    private val cyan = Color.rgb(0, 225, 235)
    private val violet = Color.rgb(150, 80, 255)
    var on = true
        private set
    private val animators = ArrayList<ValueAnimator>()
    private val resets = ArrayList<() -> Unit>()

    private fun prefs(context: Context) = context.getSharedPreferences("engine_ui", Context.MODE_PRIVATE)
    fun load(context: Context) { on = prefs(context).getBoolean(KEY, true) }

    fun toggle(context: Context) {
        on = !on
        prefs(context).edit().putBoolean(KEY, on).apply()
        animators.forEach { if (on) it.start() else it.cancel() }
        if (!on) resets.forEach { it() }
    }

    fun label() = "✦ ANIMASI: ${if (on) "ON" else "OFF"}"

    private fun run(view: View, animator: ValueAnimator, reset: () -> Unit) {
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                animators.add(animator); resets.add(reset)
                if (on) animator.start()
            }
            override fun onViewDetachedFromWindow(v: View) {
                animator.cancel(); animators.remove(animator); resets.remove(reset)
            }
        })
    }

    /** Latar gradasi dengan bingkai yang berganti warna cyan-ungu. */
    fun frame(view: View, radiusDp: Int) {
        val d = view.resources.displayMetrics.density
        val shape = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xf20b2940.toInt(), 0xf2081726.toInt(), 0xf2140f30.toInt())).apply {
            cornerRadius = radiusDp * d
            setStroke((2 * d).toInt(), cyan)
        }
        view.background = shape
        val animator = ValueAnimator.ofObject(ArgbEvaluator(), cyan, violet).apply {
            duration = 1500
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
            addUpdateListener { shape.setStroke((2 * d).toInt(), it.animatedValue as Int) }
        }
        run(view, animator) { shape.setStroke((2 * d).toInt(), cyan) }
    }

    /** Garis radar berputar di sekeliling tombol SCAN ENGINE. */
    fun radar(button: View) {
        val d = button.resources.displayMetrics.density
        var angle = 0f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 3 * d; strokeCap = Paint.Cap.ROUND; color = Color.WHITE
        }
        val drawable = object : Drawable() {
            override fun draw(canvas: Canvas) {
                if (!on) return
                val box = RectF(bounds).apply { inset(3 * d, 3 * d) }
                canvas.drawArc(box, angle, 70f, false, paint)
                canvas.drawArc(box, angle + 180f, 35f, false, paint)
            }
            override fun setAlpha(alpha: Int) { paint.alpha = alpha }
            override fun setColorFilter(filter: ColorFilter?) { paint.colorFilter = filter }
            @Deprecated("Deprecated in Java")
            override fun getOpacity() = PixelFormat.TRANSLUCENT
        }
        button.overlay.add(drawable)
        button.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ -> drawable.setBounds(0, 0, r - l, b - t) }
        val animator = ValueAnimator.ofFloat(0f, 360f).apply {
            duration = 2200
            interpolator = LinearInterpolator()
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener { angle = it.animatedValue as Float; drawable.invalidateSelf() }
        }
        run(button, animator) { drawable.invalidateSelf() }
    }

    /** Baris tabel berbentuk kartu dengan garis warna sesuai arah. */
    fun row(row: View, accent: Int, header: Boolean, index: Int) {
        val d = row.resources.displayMetrics.density
        row.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(
            Color.argb(if (header) 110 else 75, Color.red(accent), Color.green(accent), Color.blue(accent)),
            0xff12233a.toInt(), 0xff12233a.toInt())).apply {
            cornerRadius = 9 * d
            setStroke((1 * d).toInt(), Color.argb(120, Color.red(accent), Color.green(accent), Color.blue(accent)))
        }
        if (!on) return
        row.alpha = 0f
        row.translationX = 40 * d
        row.animate().alpha(1f).translationX(0f).setStartDelay(index * 45L).setDuration(260L).start()
    }
}
