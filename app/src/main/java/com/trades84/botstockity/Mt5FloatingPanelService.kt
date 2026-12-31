package com.trades84.botstockity

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** MT5 visual shell only. No live market feed or order execution is connected. */
class Mt5FloatingPanelService : Service() {
    private lateinit var wm: WindowManager
    private var panel: View? = null
    private var mode = FULL
    private var restoreMode = FULL
    private var tab = "Analisis"

    override fun onCreate() { super.onCreate(); wm = getSystemService(WINDOW_SERVICE) as WindowManager }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        mode = intent?.getIntExtra(EXTRA_MODE, mode) ?: mode
        render()
        return START_NOT_STICKY
    }

    private fun render() {
        panel?.let { runCatching { wm.removeView(it) } }
        val v = when (mode) { MIN -> bubble(); COMPACT -> compact(); else -> full() }
        panel = v
        val p = WindowManager.LayoutParams(
            if (mode == FULL) -1 else if (mode == COMPACT) dp(220) else dp(76),
            if (mode == FULL) -1 else if (mode == COMPACT) dp(54) else dp(76),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = if (mode == MIN) (resources.displayMetrics.widthPixels - dp(88)).coerceAtLeast(dp(8)) else dp(12)
            y = if (mode == FULL) 0 else dp(80)
        }
        runCatching { wm.addView(v, p) }.onFailure {
            Toast.makeText(this, "Izinkan tampil di atas aplikasi lain untuk panel MT5", Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    private fun bubble() = MiniBubble().apply {
        contentDescription = "MT5 Floating Panel — kembali ke panel"
        setOnClickListener { mode = restoreMode; render() }
        drag()
    }

    private inner class MiniBubble : View(this@Mt5FloatingPanelService) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d = minOf(width, height).toFloat()
            val cx = width / 2f
            val cy = height / 2f

            // Circular dark badge and cyan outline from the approved MT5 reference.
            p.shader = null
            p.style = Paint.Style.FILL
            p.color = DARK
            canvas.drawCircle(cx, cy, d * .485f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = d * .022f
            p.color = CYAN
            canvas.drawCircle(cx, cy, d * .485f, p)

            // Five glossy MT5 petals, arranged and proportioned like the reference artwork.
            val petals = listOf(
                Triple(-.015f, -.235f, Color.rgb(0, 196, 111)),  // green, top
                Triple(.225f, -.045f, Color.rgb(255, 171, 0)),   // amber, upper-right
                Triple(.155f, .205f, Color.rgb(0, 139, 224)),    // blue, lower-right
                Triple(-.105f, .235f, Color.rgb(0, 112, 202)),   // deep blue, bottom
                Triple(-.245f, .105f, Color.rgb(255, 204, 0))    // yellow, left
            )
            val radius = d * .145f
            petals.forEach { (ox, oy, color) ->
                val x = cx + ox * d
                val y = cy + oy * d
                p.style = Paint.Style.FILL
                p.color = color
                canvas.drawCircle(x, y, radius, p)
                p.color = Color.argb(72, 255, 255, 255)
                canvas.drawCircle(x - radius * .28f, y - radius * .38f, radius * .34f, p)
            }

            // White center disc and the dark numeral 5.
            p.color = Color.WHITE
            canvas.drawCircle(cx, cy - d * .015f, d * .155f, p)
            p.color = Color.rgb(7, 24, 42)
            p.textAlign = Paint.Align.CENTER
            p.typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
            p.textSize = d * .205f
            canvas.drawText("5", cx, cy + d * .055f, p)

            // MT5 wordmark sits below the emblem, inside the cyan ring.
            p.color = Color.WHITE
            p.textSize = d * .155f
            p.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            canvas.drawText("MT5", cx, cy + d * .365f, p)
        }
    }

    private fun compact() = row().apply {
        background = bg(DARK, 22, CYAN, 2)
        setPadding(dp(5), dp(3), dp(4), dp(3))
        gravity = Gravity.CENTER_VERTICAL
        addView(CompactLogo(), LinearLayout.LayoutParams(dp(30), dp(30)))
        addView(col().apply {
            gravity = Gravity.CENTER_VERTICAL
            addView(label("EURUSD     M1      78%", 12, WHITE, true))
            addView(row().apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(label("BUY", 17, GREEN, true))
                addView(CompactStrength(), LinearLayout.LayoutParams(dp(58), dp(23)))
            })
        }, LinearLayout.LayoutParams(0, -1, 1f).apply { leftMargin = dp(4) })
        addView(compactButton("⛶") { restoreMode = COMPACT; mode = FULL; render() })
        addView(spaceW(2))
        addView(compactButton("×") { restoreMode = COMPACT; mode = MIN; render() })
        drag()
    }

    private fun compactButton(text: String, click: () -> Unit) = label(text, 17, WHITE, true).apply {
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(dp(30), dp(34))
        background = bg(BUTTON, 9, BORDER, 1)
        setOnClickListener { click() }
    }

    private inner class CompactLogo : View(this@Mt5FloatingPanelService) {
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val d=minOf(width,height).toFloat()
            val p=Paint(3)
            p.color=CYAN; p.style=Paint.Style.STROKE; p.strokeWidth=dp(2).toFloat()
            canvas.drawCircle(width/2f,height/2f,d*.48f,p)
            // Draw the MT5 mark centered inside the cyan ring.
            val cx=width/2f; val cy=height/2f
            p.style=Paint.Style.FILL
            val colors=listOf(Color.rgb(255,205,0),Color.rgb(0,145,240),Color.rgb(0,205,112),Color.rgb(0,125,210))
            val offsets=listOf(-.24f to .08f,.22f to .10f,-.03f to -.24f,.02f to .24f)
            offsets.forEachIndexed { i,o -> p.color=colors[i]; canvas.drawCircle(cx+o.first*width,cy+o.second*height,width*.15f,p) }
            p.color=WHITE; canvas.drawCircle(cx,cy,width*.18f,p)
            p.color=DARK; p.textAlign=Paint.Align.CENTER; p.typeface=Typeface.DEFAULT_BOLD; p.textSize=width*.27f
            canvas.drawText("5",cx,cy+width*.10f,p)
        }
    }

    private inner class CompactStrength : View(this@Mt5FloatingPanelService) {
        private val p=Paint(3)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val hs=listOf(7,10,13,16,19); val bw=dp(6).toFloat(); val gap=dp(2).toFloat()
            hs.forEachIndexed { i,h ->
                p.color=GREEN
                val left=i*(bw+gap)
                canvas.drawRoundRect(left,height-dp(h).toFloat(),left+bw,height.toFloat(),dp(1).toFloat(),dp(1).toFloat(),p)
            }
        }
    }

    private fun full(): View {
        val root = col().apply {
            // Match the rounded outer frame in the MT5 reference instead of square screen edges.
            background = bg(DARK, 20, CYAN, 2)
            clipToOutline = true
            setPadding(dp(12), dp(10), dp(12), dp(10))
        }
        val header = row().apply {
            addView(Mt5Logo(), LinearLayout.LayoutParams(dp(46), dp(46)))
            addView(col().apply {
                addView(label("MT5 FLOATING PANEL", 17, WHITE, true))
                addView(label("MetaTrader 5 • Floating Assistant", 12, WHITE))
            }, LinearLayout.LayoutParams(0, dp(48), 1f))
            addView(headerButton("⛶") { restoreMode = FULL; mode = COMPACT; render() })
            addView(headerButton("—") { restoreMode = FULL; mode = MIN; render() })
            addView(headerButton("×") { stopSelf() })
        }
        root.addView(header)
        root.addView(space(8))
        root.addView(row().apply {
            listOf("Analisis", "Order", "Setting", "Log").forEach { name ->
                addView(tabButton(name, tab == name) { tab = name; render() },
                    LinearLayout.LayoutParams(0, dp(44), 1f))
            }
        })
        root.addView(space(10))

        when (tab) {
            "Analisis" -> {
                root.addView(signalCard())
                root.addView(space(10))
                root.addView(factorCard())
                root.addView(space(10))
                root.addView(controlCard())
                root.addView(space(8))
                root.addView(row().apply {
                    addView(toolActionButton("Scan", "scan") { inactive() }, LinearLayout.LayoutParams(0, dp(52), 1f))
                    addView(spaceW(7))
                    addView(toolActionButton("Auto", "auto") { inactive() }, LinearLayout.LayoutParams(0, dp(52), 1f))
                    addView(spaceW(7))
                    addView(toolActionButton("Stop", "stop") { inactive() }, LinearLayout.LayoutParams(0, dp(52), 1f))
                })
            }
            "Order" -> root.addView(infoCard("ORDER MT5", "Koneksi akun MT5 belum diaktifkan.\nTampilan order akan tersedia setelah sumber data terhubung."))
            "Setting" -> root.addView(infoCard("SETTING MT5", "Mode tampilan: Fullscreen, Compact, dan Icon Floating.\nKoneksi akun belum aktif."))
            else -> root.addView(infoCard("LOG MT5", "Log aktivitas akan tampil setelah koneksi data MT5 diaktifkan."))
        }
        val footer = label("●  Panel MT5 siap — data chart belum terhubung", 12, GREEN).apply {
            setPadding(dp(8), dp(12), dp(4), dp(6))
        }
        root.addView(space(8))
        root.addView(footer)
        return root
    }

    private fun signalCard() = row().apply {
        background = bg(CARD, 14, BORDER, 2)
        setPadding(dp(14), dp(12), dp(12), dp(12))
        val left = col().apply {
            addView(label("SINYAL SAAT INI", 15, WHITE, true))
            addView(label("BUY ↗", 43, GREEN, true))
            addView(label("Kekuatan:", 13, WHITE))
            addView(StrengthBars(), LinearLayout.LayoutParams(dp(118), dp(28)))
        }
        addView(left, LinearLayout.LayoutParams(0, -2, 1f))
        addView(col().apply {
            background = bg(PANEL, 12, BORDER, 1)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(detailLine("Pair", "EURUSD", "pair"))
            addView(detailLine("TF", "M1", "tf"))
            addView(detailLine("Trend", "Uptrend", "trend"))
            addView(detailLine("Faktor", "7 / 10", "factor"))
        }, LinearLayout.LayoutParams(0, -2, 1.05f))
    }

    private fun factorCard() = col().apply {
        background = bg(PANEL, 14, BORDER, 2)
        addView(label("10 FAKTOR ANALYSIS                         ⌄", 17, CYAN, true).apply {
            setPadding(dp(14), dp(12), dp(10), dp(12))
        })
        val names = listOf("Trend", "Momentum", "Volume", "Volatilitas", "Candle Pattern",
            "MA / EMA", "RSI", "Stochastic", "Support/Resist", "Market Strength")
        val grid = row()
        for (side in 0..1) {
            val column = col()
            names.drop(side * 5).take(5).forEachIndexed { index, name ->
                val active = name != "Stochastic"
                column.addView(row().apply {
                    background = bg(if (index % 2 == 0) PANEL else CARD, 4, BORDER, 1)
                    setPadding(dp(7), 0, dp(7), 0)
                    addView(FactorGlyph(name), LinearLayout.LayoutParams(dp(22), dp(20)))
                    addView(label(name, 13, WHITE), LinearLayout.LayoutParams(0, -1, 1f))
                    addView(StatusMark(active), LinearLayout.LayoutParams(dp(22), dp(22)))
                }, LinearLayout.LayoutParams(-1, dp(32)))
            }
            grid.addView(column, LinearLayout.LayoutParams(0, -2, 1f))
            if (side == 0) grid.addView(spaceW(6))
        }
        addView(grid)
    }

    private fun controlCard() = col().apply {
        background = bg(CARD, 12, BORDER, 2)
        addView(label("KONTROL", 17, CYAN, true).apply {
            background = bg(PANEL, 8, BORDER, 1)
            setPadding(dp(12), dp(8), dp(8), dp(8))
        })
        addView(row().apply {
            addView(AutoOrderSwitch(), LinearLayout.LayoutParams(dp(38), dp(24)))
            addView(label("Auto Order (MT5)", 14, WHITE), LinearLayout.LayoutParams(0, dp(42), 1f))
            addView(label("OFF", 14, WHITE, true))
            addView(label("ⓘ", 17, WHITE, true).apply { gravity = Gravity.CENTER; setPadding(dp(10), 0, dp(4), 0) })
        }.apply { setPadding(dp(10), 0, dp(10), 0) })
        addView(row().apply {
            listOf("Lot" to "0.01", "SL (pips)" to "50", "TP (pips)" to "100").forEach { item ->
                addView(col().apply {
                    addView(label(item.first, 12, WHITE))
                    addView(row().apply {
                        background = bg(PANEL, 7, BORDER, 1)
                        addView(label(item.second, 16, WHITE, true).apply {
                            gravity = Gravity.CENTER
                            setPadding(dp(3), 0, dp(3), 0)
                        }, LinearLayout.LayoutParams(0, dp(38), 1f))
                        addView(controlStep("−") { inactive() })
                        addView(controlStep("+") { inactive() })
                    })
                }, LinearLayout.LayoutParams(0, -2, 1f))
            }
        })
        addView(space(8))
        addView(row().apply {
            addView(actionButton("↗  BUY", GREEN) { inactive() }, LinearLayout.LayoutParams(0, dp(56), 1f))
            addView(spaceW(8))
            addView(actionButton("↘  SELL", RED) { inactive() }, LinearLayout.LayoutParams(0, dp(56), 1f))
        })
        setPadding(dp(2), dp(2), dp(2), dp(8))
    }

    private inner class NavigationGlyph(private val kind: String) : View(this@Mt5FloatingPanelService) {
        private val p = Paint(3).apply { style = Paint.Style.STROKE; strokeWidth = dp(2).toFloat(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas); p.color = if (tab == kind) CYAN else WHITE
            val l=dp(3).toFloat(); val t=dp(3).toFloat(); val r=width-dp(3).toFloat(); val b=height-dp(3).toFloat()
            when(kind) {
                "Analisis" -> { val path=Path().apply { moveTo(l,b-dp(2)); lineTo(l+dp(5),b-dp(8)); lineTo(l+dp(9),b-dp(5)); lineTo(r,t+dp(1)) }; canvas.drawPath(path,p); canvas.drawLine(r-dp(5),t+dp(1),r,t+dp(1),p); canvas.drawLine(r,t+dp(1),r,t+dp(6),p) }
                "Order" -> { for(i in 0..2) { val y=t+i*dp(6); canvas.drawRect(l,y,l+dp(3),y+dp(3),p); canvas.drawLine(l+dp(7),y+dp(1),r,y+dp(1),p) } }
                "Setting" -> { canvas.drawCircle((l+r)/2,(t+b)/2,dp(6).toFloat(),p); canvas.drawCircle((l+r)/2,(t+b)/2,dp(2).toFloat(),p); for(i in 0..7) { val a=i*Math.PI/4; val x1=(width/2+ kotlin.math.cos(a)*dp(7)).toFloat(); val y1=(height/2+ kotlin.math.sin(a)*dp(7)).toFloat(); val x2=(width/2+ kotlin.math.cos(a)*dp(9)).toFloat(); val y2=(height/2+ kotlin.math.sin(a)*dp(9)).toFloat(); canvas.drawLine(x1,y1,x2,y2,p) } }
                else -> { canvas.drawPath(Path().apply { moveTo(l+dp(3),t); lineTo(r-dp(3),t); lineTo(r,b); lineTo(l,b); close(); moveTo(l+dp(3),t+dp(5)); lineTo(r-dp(3),t+dp(5)) },p); canvas.drawLine(l+dp(4),t+dp(10),r-dp(4),t+dp(10),p) }
            }
        }
    }

    private inner class DetailGlyph(private val kind: String) : View(this@Mt5FloatingPanelService) {
        private val p = Paint(3).apply { color=WHITE; style=Paint.Style.STROKE; strokeWidth=dp(2).toFloat(); strokeCap=Paint.Cap.ROUND; strokeJoin=Paint.Join.ROUND }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas); val l=dp(3).toFloat(); val t=dp(3).toFloat(); val r=width-dp(3).toFloat(); val b=height-dp(3).toFloat()
            when(kind) {
                "pair" -> {
                    val w=dp(5).toFloat(); val mid=(l+r)/2f
                    val top=Path().apply { moveTo(mid,t); lineTo(r,t+dp(5)); lineTo(mid,t+dp(10)); lineTo(l,t+dp(5)); close() }
                    canvas.drawPath(top,p)
                    canvas.drawLine(l,t+dp(9),mid,t+dp(14),p); canvas.drawLine(mid,t+dp(14),r,t+dp(9),p)
                    canvas.drawLine(l,t+dp(13),mid,t+dp(18),p); canvas.drawLine(mid,t+dp(18),r,t+dp(13),p)
                }
                "tf" -> { canvas.drawCircle((l+r)/2,(t+b)/2,dp(7).toFloat(),p); canvas.drawLine((l+r)/2,(t+b)/2,(l+r)/2,t+dp(4),p); canvas.drawLine((l+r)/2,(t+b)/2,r-dp(4),(t+b)/2,p) }
                "trend" -> { val path=Path().apply { moveTo(l,b-dp(2)); lineTo(l+dp(5),b-dp(7)); lineTo(l+dp(9),b-dp(5)); lineTo(r,t+dp(1)) }; canvas.drawPath(path,p); canvas.drawLine(r-dp(5),t+dp(1),r,t+dp(1),p) }
                else -> { for(i in 0..3) { val x=l+i*dp(4); val h=dp(5+i*3).toFloat(); canvas.drawRect(x,b-h,x+dp(2),b,p) } }
            }
        }
    }

    private inner class AutoOrderSwitch : View(this@Mt5FloatingPanelService) {
        private val paint = Paint(3)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            paint.color = Color.rgb(75, 105, 128)
            paint.style = Paint.Style.FILL
            val h = height.toFloat()
            canvas.drawRoundRect(0f, 0f, width.toFloat(), h, h/2f, h/2f, paint)
            paint.color = WHITE
            canvas.drawCircle(h/2f, h/2f, h*.39f, paint)
        }
        init { contentDescription = "Auto Order OFF" }
    }

    private inner class StatusMark(private val active: Boolean) : View(this@Mt5FloatingPanelService) {
        private val paint = Paint(3)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f; val cy = height / 2f; val radius = dp(9).toFloat()
            paint.color = if (active) GREEN else Color.rgb(145, 158, 171)
            paint.style = Paint.Style.FILL
            if (active) {
                canvas.drawCircle(cx, cy, radius, paint)
                paint.color = WHITE; paint.strokeWidth = dp(2).toFloat()
                paint.style = Paint.Style.STROKE
                val path = Path().apply { moveTo(cx-dp(4),cy); lineTo(cx-dp(1),cy+dp(3)); lineTo(cx+dp(5),cy-dp(4)) }
                canvas.drawPath(path, paint)
            } else {
                paint.strokeWidth = dp(2).toFloat()
                canvas.drawLine(cx-dp(5),cy,cx+dp(5),cy,paint)
            }
        }
    }

    private inner class FactorGlyph(private val factor: String) : View(this@Mt5FloatingPanelService) {
        private val paint = Paint(3).apply { color = CYAN; style = Paint.Style.STROKE; strokeWidth = dp(2).toFloat(); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val l=dp(3).toFloat(); val t=dp(3).toFloat(); val r=width-dp(3).toFloat(); val b=height-dp(3).toFloat()
            when (factor) {
                "Trend", "Momentum", "Market Strength" -> {
                    val base=b-dp(1)
                    for(i in 0..3) { val x=l+i*dp(4); val h=dp(4+i*2).toFloat(); canvas.drawRoundRect(x,base-h,x+dp(2),base,dp(1).toFloat(),dp(1).toFloat(),paint) }
                }
                "Volume" -> { canvas.drawCircle((l+r)/2,(t+b)/2,dp(5).toFloat(),paint); canvas.drawLine(l,b,r,t,paint) }
                "Volatilitas" -> { val p=Path().apply { moveTo(l,b); lineTo(l+dp(4),t+dp(5)); lineTo(l+dp(8),b-dp(4)); lineTo(r,t) }; canvas.drawPath(p,paint) }
                "Candle Pattern" -> for(i in 0..2) { val x=l+i*dp(5); canvas.drawLine(x,(t+b)/2-dp(7),x,(t+b)/2+dp(7),paint); canvas.drawRect(x-dp(1),t+dp(4),x+dp(2),b-dp(4),paint) }
                "MA / EMA" -> { val p=Path().apply { moveTo(l,b-dp(2)); cubicTo(l+dp(5),t,l+dp(8),b,l+dp(13),t+dp(2)) }; canvas.drawPath(p,paint) }
                "RSI" -> { canvas.drawArc(RectF(l,t,r,b),180f,180f,false,paint); canvas.drawLine(l,(t+b)/2,r,(t+b)/2,paint) }
                "Stochastic" -> { canvas.drawLine(l,t+dp(4),r,b-dp(3),paint); canvas.drawLine(l,b-dp(3),r,t+dp(4),paint) }
                else -> { canvas.drawRect(l,t,r,b,paint); canvas.drawLine(l,(t+b)/2,r,(t+b)/2,paint) }
            }
        }
    }

    private inner class StrengthBars : View(this@Mt5FloatingPanelService) {
        private val paint=Paint(3)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val heights=listOf(10,14,18,22,26,30)
            val gap=dp(5).toFloat(); val barW=dp(8).toFloat()
            heights.forEachIndexed { i,h ->
                val x=dp(3)+i*(barW+gap); val top=height-dp(h).toFloat()
                paint.color=if(i==5) Color.rgb(91,108,123) else GREEN
                canvas.drawRoundRect(x,top,x+barW,height-dp(2).toFloat(),dp(1).toFloat(),dp(1).toFloat(),paint)
            }
        }
    }

    private inner class Mt5Logo : View(this@Mt5FloatingPanelService) {
        private val paint=Paint(3)
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val s=minOf(width,height).toFloat(); val cx=width/2f; val cy=height/2f
            paint.style=Paint.Style.FILL
            paint.setShadowLayer(s*.06f,0f,s*.025f,Color.BLACK)
            val petals=listOf(
                Triple(-.28f,.10f,Color.rgb(255,205,0)),
                Triple(.25f,.12f,Color.rgb(0,145,240)),
                Triple(-.04f,-.29f,Color.rgb(0,205,112)),
                Triple(.02f,.29f,Color.rgb(0,125,210)),
                Triple(.30f,-.13f,Color.rgb(255,175,0))
            )
            petals.forEach { (x,y,color) ->
                paint.color=color
                canvas.drawCircle(cx+x*s,cy+y*s,s*.205f,paint)
                paint.color=Color.argb(85,255,255,255)
                canvas.drawCircle(cx+x*s-s*.045f,cy+y*s-s*.055f,s*.07f,paint)
            }
            paint.clearShadowLayer()
            paint.color=Color.WHITE
            canvas.drawCircle(cx,cy,s*.255f,paint)
            paint.color=Color.rgb(12,35,55); paint.textAlign=Paint.Align.CENTER
            paint.typeface=Typeface.create("sans-serif-black",Typeface.BOLD); paint.textSize=s*.38f
            canvas.drawText("5",cx,cy+s*.135f,paint)
        }
    }

    private fun infoCard(title: String, body: String) = col().apply {
        background = bg(CARD, 14, BORDER, 2); setPadding(dp(16), dp(14), dp(16), dp(18))
        addView(label(title, 18, CYAN, true))
        addView(label(body, 15, WHITE).apply { setPadding(0, dp(14), 0, dp(10)) })
    }

    private fun headerButton(text: String, click: () -> Unit) = label(text, 18, WHITE, true).apply {
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(dp(38), dp(40))
        background = bg(BUTTON, 8, BORDER, 1)
        setOnClickListener { click() }
    }

    private fun controlStep(text: String, click: () -> Unit) = label(text, 17, WHITE, true).apply {
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(dp(30), dp(36))
        background = bg(BUTTON, 6, BORDER, 1)
        setOnClickListener { click() }
    }

    private fun detailLine(title: String, value: String, glyph: String) = row().apply {
        addView(DetailGlyph(glyph), LinearLayout.LayoutParams(dp(22), dp(22)))
        addView(label(title, 14, WHITE), LinearLayout.LayoutParams(dp(65), -1))
        addView(label(": $value", 14, WHITE), LinearLayout.LayoutParams(0, -1, 1f))
    }

    private fun tabButton(text: String, selected: Boolean, click: () -> Unit) =
        row().apply {
            gravity = Gravity.CENTER
            addView(NavigationGlyph(text), LinearLayout.LayoutParams(dp(22), dp(22)))
            addView(label(text, 13, if (selected) CYAN else WHITE, true))
            background = bg(if (selected) Color.rgb(10, 65, 79) else PANEL, 10,
                if (selected) CYAN else BORDER, 1)
            setOnClickListener { click() }
        }

    private fun toolActionButton(title: String, kind: String, click: () -> Unit) = row().apply {
        gravity = Gravity.CENTER
        background = bg(BUTTON, 9, BORDER, 1)
        addView(ToolActionGlyph(kind), LinearLayout.LayoutParams(dp(20), dp(20)))
        addView(label(title, 15, WHITE, true).apply { setPadding(dp(5),0,0,0) })
        setOnClickListener { click() }
    }

    private inner class ToolActionGlyph(private val kind: String) : View(this@Mt5FloatingPanelService) {
        private val p=Paint(3).apply { color=WHITE; style=Paint.Style.STROKE; strokeWidth=dp(2).toFloat(); strokeCap=Paint.Cap.ROUND; strokeJoin=Paint.Join.ROUND }
        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx=width/2f; val cy=height/2f; val r=dp(7).toFloat()
            when(kind) {
                "scan" -> {
                    val path=Path().apply { moveTo(cx-r,cy-r); lineTo(cx+r,cy); lineTo(cx-r,cy+r); close() }
                    p.style=Paint.Style.FILL; canvas.drawPath(path,p); p.style=Paint.Style.STROKE
                }
                "auto" -> {
                    val rect=RectF(cx-r,cy-r,cx+r,cy+r)
                    canvas.drawArc(rect,35f,285f,false,p)
                    canvas.drawLine(cx+r-dp(1),cy-r-dp(1),cx+r,cy-dp(5),p)
                    canvas.drawLine(cx+r-dp(1),cy-r-dp(1),cx+r-dp(6),cy-r+dp(1),p)
                }
                else -> {
                    p.style=Paint.Style.FILL
                    canvas.drawRect(cx-r*.7f,cy-r*.7f,cx+r*.7f,cy+r*.7f,p)
                    p.style=Paint.Style.STROKE
                }
            }
        }
    }

    private fun actionButton(text: String, color: Int, click: () -> Unit) =
        label(text, 22, WHITE, true).apply {
            gravity = Gravity.CENTER
            background = bg(color, 12, color, 1)
            setOnClickListener { click() }
        }

    private fun btn(text: String, click: () -> Unit) = label(text, 15, WHITE, true).apply {
        gravity = Gravity.CENTER
        setPadding(dp(9), dp(8), dp(9), dp(8))
        background = bg(BUTTON, 9, BORDER, 1)
        setOnClickListener { click() }
    }

    private fun inactive() {
        Toast.makeText(this, "Belum aktif: koneksi data/eksekusi MT5 belum dipasang.", Toast.LENGTH_SHORT).show()
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            textSize = size.toFloat()
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = true
        }

    private fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
    private fun col() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun space(h: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(h)) }
    private fun spaceW(w: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(w), 1) }
    private fun bg(color: Int, radius: Int, stroke: Int, width: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(width), stroke)
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    private fun View.drag() {
        var x0=0f; var y0=0f; var px=0; var py=0; var moved=false
        setOnTouchListener { view,event ->
            val params=view.layoutParams as? WindowManager.LayoutParams ?: return@setOnTouchListener false
            when(event.action) {
                MotionEvent.ACTION_DOWN -> { x0=event.rawX; y0=event.rawY; px=params.x; py=params.y; moved=false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx=event.rawX-x0; val dy=event.rawY-y0
                    if(kotlin.math.abs(dx)>dp(5)||kotlin.math.abs(dy)>dp(5)) moved=true
                    if(moved) { params.x=(px+(event.rawX-x0).toInt()).coerceIn(0,(resources.displayMetrics.widthPixels-view.width).coerceAtLeast(0)); params.y=(py+(event.rawY-y0).toInt()).coerceIn(0,(resources.displayMetrics.heightPixels-view.height).coerceAtLeast(0)); runCatching { wm.updateViewLayout(view,params) } }
                    true
                }
                MotionEvent.ACTION_UP -> { if(!moved) view.performClick(); true }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    override fun onDestroy() {
        panel?.let { runCatching { wm.removeView(it) } }; panel = null; super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val EXTRA_MODE = "mt5_panel_mode"
        const val MIN = 0; const val COMPACT = 1; const val FULL = 2
        private val DARK = Color.rgb(7, 20, 37)
        private val PANEL = Color.rgb(15, 35, 57)
        private val CARD = Color.rgb(10, 27, 46)
        private val BUTTON = Color.rgb(29, 54, 78)
        private val BORDER = Color.rgb(58, 105, 139)
        private val CYAN = Color.rgb(0, 224, 242)
        private val GREEN = Color.rgb(46, 245, 87)
        private val RED = Color.rgb(239, 54, 65)
        private val WHITE = Color.WHITE
    }
}
