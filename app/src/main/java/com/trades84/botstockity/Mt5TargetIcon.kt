package com.trades84.botstockity

import android.content.Context
import android.graphics.*
import android.view.View

/** Ikon target cyan, sama dengan ikon panel penuh. badge = bulatan untuk mode minim. */
class Mt5TargetIcon(context: Context, private val badge: Boolean) : View(context) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cyan = Color.rgb(0, 220, 255)

    override fun onDraw(c: Canvas) {
        val d = minOf(width, height).toFloat()
        val x = width / 2f
        var y = height / 2f
        var r = d * .36f
        p.strokeCap = Paint.Cap.ROUND
        if (badge) {
            p.style = Paint.Style.FILL; p.color = Color.rgb(4, 20, 38); c.drawCircle(x, y, d * .47f, p)
            p.style = Paint.Style.STROKE; p.strokeWidth = d * .03f; p.color = cyan
            p.setShadowLayer(d * .05f, 0f, 0f, cyan); c.drawCircle(x, y, d * .47f, p)
            y -= d * .1f
            r = d * .21f
        }
        p.style = Paint.Style.STROKE; p.color = cyan; p.strokeWidth = r * .16f
        p.setShadowLayer(r * .25f, 0f, 0f, cyan)
        c.drawCircle(x, y, r, p); c.drawCircle(x, y, r * .45f, p)
        c.drawLine(x - r * 1.3f, y, x - r * .75f, y, p); c.drawLine(x + r * .75f, y, x + r * 1.3f, y, p)
        c.drawLine(x, y - r * 1.3f, x, y - r * .75f, p); c.drawLine(x, y + r * .75f, x, y + r * 1.3f, p)
        p.clearShadowLayer()
        if (badge) {
            p.style = Paint.Style.FILL; p.color = Countdown.color(); p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.DEFAULT_BOLD; p.textSize = d * .17f
            c.drawText("${Countdown.left()}s", x, height / 2f + d * .33f, p)
            postInvalidateDelayed(250)
        }
    }
}
