package com.trades84.botstockity

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.widget.*
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.floor
import kotlin.math.pow

/** Calculator data is isolated in its own preferences; this screen never accesses trading CSV files. */
class AutomaticCalculatorActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("automatic_calculator_private", MODE_PRIVATE) }
    private val bg = Color.rgb(10,17,29)
    private val card = Color.rgb(22,34,52)
    private val cyan = Color.rgb(35,205,220)
    private val muted = Color.rgb(155,170,190)
    private val inputs = linkedMapOf<String,EditText>()
    private val outputs = linkedMapOf<String,TextView>()
    private lateinit var rounding: Spinner
    private lateinit var history: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val scroll = ScrollView(this).apply { setBackgroundColor(bg) }
        val root = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(16),dp(18),dp(16),dp(28)); setBackgroundColor(bg) }
        root.addView(label("HITUNG OTOMATIS",24,cyan,true))
        root.addView(label("TARGET • PROFIT • WITHDRAW • SIMULASI",11,muted))
        root.addView(panel("ESTIMASI WITHDRAW TERKUMPUL").apply {
            outputs["withdrawTotal"]=label("Rp 0",25,cyan,true); addView(outputs["withdrawTotal"])
            addView(label("Estimasi withdraw dari profit yang tercatat.",11,muted))
            addView(button("WITHDRAW SEKARANG") { withdrawNow() })
            addView(outline("BATALKAN WITHDRAW TERAKHIR") { cancelWithdraw() })
        })
        root.addView(panel("SALDO & SESI TRADING").apply {
            field(this,"Saldo awal hari ini","opening","0")
            for (i in 1..3) {
                field(this,"Saldo akhir Sesi "+i,"session"+i,"0")
                outputs["session"+i+"hint"]=label("Target sesi dihitung otomatis.",11,muted)
                addView(outputs["session"+i+"hint"])
            }
        })
        root.addView(panel("PENGATURAN TARGET & RISIKO").apply {
            field(this,"Withdraw (% profit)","withdrawPct","0",true)
            addView(label("Digenapkan ke",11,muted))
            rounding=Spinner(this@AutomaticCalculatorActivity).apply {
                adapter=ArrayAdapter(this@AutomaticCalculatorActivity,android.R.layout.simple_spinner_dropdown_item,listOf("1","100","1.000","10.000"))
                setSelection(prefs.getInt("rounding",0).coerceIn(0,3))
            }
            addView(rounding,LinearLayout.LayoutParams(-1,dp(46)))
            field(this,"Target harian (% dari saldo awal)","targetPct","0",true)
            field(this,"Entry minimum (Rp)","entryMin","0")
            field(this,"Payout (%)","payout","0",true)
            field(this,"Maks. entry per sesi","maxEntries","0",true)
            field(this,"Stop-loss harian (%)","stopLossPct","0",true)
            field(this,"Entry maks (% saldo)","entryMaxPct","0",true)
        })
        root.addView(panel("RINGKASAN HARI INI").apply {
            row(this,"Profit hari ini (3 sesi)","profit")
            row(this,"Profit (% dari saldo awal)","profitPct")
            row(this,"Target profit harian","target")
            row(this,"Saldo akhir target minimum","targetBalance")
            row(this,"Estimasi withdraw (dibulatkan)","withdraw")
            row(this,"Saldo akhir → saldo awal besok","tomorrow")
            row(this,"Batas stop-loss harian","stop")
            outputs["progress"]=label("Progress target: 0%",12,muted); addView(outputs["progress"])
            addView(button("SIMPAN HARI INI & LANJUT BESOK") { saveDay() })
        })
        root.addView(panel("SIMULASI TARGET").apply {
            field(this,"Target nominal (Rp)","simTarget","0")
            field(this,"Jumlah hari trading","simDays","0",true)
            field(this,"Modal (kosong = pakai saldo awal)","simCapital","")
            row(this,"Target harian (modal diputar)","compound")
            row(this,"Target harian (tanpa diputar)","simple")
            row(this,"Rata-rata profit per hari","average")
            addView(button("HITUNG SIMULASI") { calculate() })
            addView(outline("PAKAI SEBAGAI TARGET HARIAN") {
                val v=outputs["compound"]?.text?.toString()?.replace("%","")?.replace(",",".")?.toDoubleOrNull()
                if (v!=null && v.isFinite()) { inputs["targetPct"]?.setText(v.toString()); persist(); calculate() }
            })
        })
        root.addView(panel("RIWAYAT HARIAN").apply {
            history=label("Belum ada riwayat.",11,muted); addView(history)
            addView(outline("HAPUS TERAKHIR") { removeLast() })
            addView(outline("RESET SEMUA DATA HITUNG OTOMATIS") { resetAll() })
        })
        root.addView(label("Data panel ini disimpan terpisah, tidak membaca atau menulis CSV, dan tidak memengaruhi statistik sinyal. Hasil simulasi bukan jaminan profit. Withdraw estimasi tidak mengurangi saldo sebelum tombol Withdraw ditekan.",10,muted))
        scroll.addView(root); setContentView(scroll)
        migrateV557(); load(); renderHistory(); calculate()
    }

    override fun onPause() {
        if(::rounding.isInitialized) persist()
        super.onPause()
    }

    private fun panel(title:String)=LinearLayout(this).apply {
        orientation=LinearLayout.VERTICAL; setPadding(dp(15),dp(13),dp(15),dp(15))
        background=GradientDrawable().apply { setColor(card); cornerRadius=dp(15).toFloat(); setStroke(dp(1),Color.rgb(43,61,82)) }
        layoutParams=LinearLayout.LayoutParams(-1,-2).apply { topMargin=dp(12) }
        addView(label(title,14,cyan,true))
    }
    private fun field(parent:LinearLayout,title:String,key:String,default:String,decimal:Boolean=false) {
        parent.addView(label(title,11,muted))
        val e=EditText(this).apply {
            textSize=17f; setTextColor(Color.WHITE); setHintTextColor(muted); setSingleLine(true)
            inputType=if(decimal) InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_NUMBER
            setPadding(dp(12),dp(7),dp(12),dp(7))
            background=GradientDrawable().apply { setColor(Color.rgb(17,29,46)); cornerRadius=dp(10).toFloat(); setStroke(dp(1),Color.rgb(67,91,116)) }
            setText(prefs.getString(key,default))
        }
        inputs[key]=e; parent.addView(e,LinearLayout.LayoutParams(-1,dp(46)).apply { topMargin=dp(3); bottomMargin=dp(5) })
        e.setOnFocusChangeListener { _,focus -> if(!focus) { persist(); calculate() } }
    }
    private fun row(parent:LinearLayout,title:String,key:String) {
        val line=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL; setPadding(0,dp(7),0,dp(7)) }
        line.addView(label(title,11,muted),LinearLayout.LayoutParams(0,-2,1f))
        outputs[key]=label("—",15,Color.WHITE,true); line.addView(outputs[key]); parent.addView(line)
    }
    private fun calculate() {
        val start=num("opening")
        val goal=if(start>0) start*num("targetPct")/100.0 else 0.0
        var previousBalance=start
        var cumulativeProfit=0.0
        var targetReached=false
        for(i in 1..3) {
            val entered=num("session"+i)
            val hint=outputs["session"+i+"hint"]
            if(targetReached) {
                hint?.text="TARGET HARIAN SUDAH TERCAPAI ✓"
                hint?.setTextColor(Color.rgb(55,200,145))
                continue
            }
            if(i>1 && num("session"+(i-1))<=0.0) {
                hint?.text="Menunggu saldo akhir Sesi "+(i-1)+". Sisa target: "+money(maxOf(0.0,goal-cumulativeProfit))
                hint?.setTextColor(muted)
                continue
            }
            val remaining=maxOf(0.0,goal-cumulativeProfit)
            val sessionsLeft=4-i
            val sessionTarget=if(sessionsLeft>0) remaining/sessionsLeft else remaining
            val minBalance=previousBalance+sessionTarget
            val entryCap=start*num("entryMaxPct")/100.0
            val entryValue=if(entryCap>0) minOf(num("entryMin"),entryCap) else num("entryMin")
            if(entered>0.0) {
                val sessionProfit=entered-previousBalance
                cumulativeProfit+=sessionProfit
                if(cumulativeProfit>=goal && goal>0) {
                    targetReached=true
                    hint?.text="Profit: "+money(sessionProfit)+" • TARGET HARIAN TERCAPAI ✓"
                    hint?.setTextColor(Color.rgb(55,200,145))
                } else {
                    val left=maxOf(0.0,goal-cumulativeProfit)
                    hint?.text="Profit: "+money(sessionProfit)+" • Sisa target: "+money(left)+" • Saldo akhir min: "+money(minBalance)+" • Entry: "+money(entryValue)+" × "+num("maxEntries").toInt()
                    hint?.setTextColor(if(sessionProfit>=sessionTarget) Color.rgb(55,200,145) else muted)
                }
                previousBalance=entered
            } else {
                hint?.text="Target: "+money(sessionTarget)+" • Saldo akhir min: "+money(minBalance)+" • Entry: "+money(entryValue)+" × "+num("maxEntries").toInt()
                hint?.setTextColor(muted)
            }
        }
        val end=previousBalance
        val profit=if(start>0) cumulativeProfit else 0.0
        val pct=if(start>0) profit/start*100.0 else 0.0
        val wd=roundAmount(maxOf(0.0,profit)*num("withdrawPct")/100.0)
        put("profit",money(profit)); put("profitPct",String.format(Locale("id","ID"),"%.2f%%",pct))
        put("target",money(goal)); put("targetBalance",money(start+goal)); put("withdraw",money(wd))
        val alreadyWithdrawn=if(prefs.getBoolean("withdrawn",false)) prefs.getFloat("lastWithdraw",0f).toDouble() else 0.0
        put("tomorrow",money(end-alreadyWithdrawn))
        put("stop",money(if(start>0) start*(1-num("stopLossPct")/100.0) else 0.0))
        put("withdrawTotal","Rp "+money(prefs.getFloat("withdrawTotal",0f).toDouble()))
        val progress=if(goal>0) (profit/goal*100.0).coerceAtLeast(0.0) else 0.0
        outputs["progress"]?.text="Progress target: "+String.format(Locale("id","ID"),"%.1f%%",progress)
        val capital=num("simCapital").takeIf { it>0 } ?: start
        val target=num("simTarget"); val days=num("simDays").toInt().coerceAtLeast(1)
        val compound=if(capital>0 && target>0) ((target/capital).pow(1.0/days)-1)*100 else 0.0
        val simple=if(capital>0) ((target/capital-1)/days)*100 else 0.0
        put("compound",String.format(Locale("id","ID"),"%.2f%%",compound))
        put("simple",String.format(Locale("id","ID"),"%.2f%%",simple))
        put("average",money(if(capital>0) (target-capital)/days else 0.0))
    }
    private fun currentEnd():Double = (3 downTo 1).firstNotNullOfOrNull { num("session"+it).takeIf { v -> v>0 } } ?: num("opening")
    private fun currentProfit():Double {
        val start=num("opening")
        var base=start
        var profit=0.0
        for(i in 1..3) {
            val end=num("session"+i)
            if(end>0) { profit+=end-base; base=end } else break
        }
        return if(start>0) profit else 0.0
    }
    private fun withdrawNow() {
        if(prefs.getBoolean("withdrawn",false)) return
        val amount=roundAmount(maxOf(0.0,currentProfit())*num("withdrawPct")/100.0)
        prefs.edit().putFloat("withdrawTotal",prefs.getFloat("withdrawTotal",0f)+amount.toFloat())
            .putFloat("lastWithdraw",amount.toFloat()).putBoolean("withdrawn",true).apply()
        calculate()
    }
    private fun cancelWithdraw() {
        val total=(prefs.getFloat("withdrawTotal",0f)-prefs.getFloat("lastWithdraw",0f)).coerceAtLeast(0f)
        prefs.edit().putFloat("withdrawTotal",total).putFloat("lastWithdraw",0f).putBoolean("withdrawn",false).apply(); calculate()
    }
    private fun saveDay() {
        persist()
        val start=num("opening")
        val end=currentEnd()
        val profit=currentProfit()
        val alreadyWithdrawn=prefs.getBoolean("withdrawn",false)
        val wd=if(alreadyWithdrawn) prefs.getFloat("lastWithdraw",0f).toDouble()
            else roundAmount(maxOf(0.0,profit)*num("withdrawPct")/100.0)
        if(!alreadyWithdrawn) {
            prefs.edit().putFloat("withdrawTotal",prefs.getFloat("withdrawTotal",0f)+wd.toFloat())
                .putFloat("lastWithdraw",wd.toFloat()).putBoolean("withdrawn",true).apply()
        }
        val next=maxOf(0.0,end-wd)
        val record=System.currentTimeMillis().toString()+"|"+money(start)+"|"+money(end)+"|"+money(profit)+"|"+money(wd)+"|"+money(next)
        val old=prefs.getString("history","").orEmpty().lines().filter { it.isNotBlank() }
        prefs.edit().putString("history",(listOf(record)+old).take(100).joinToString("\n"))
            .putString("opening",if(next%1.0==0.0) next.toLong().toString() else next.toString())
            .putString("session1","0").putString("session2","0").putString("session3","0")
            .putBoolean("withdrawn",false).putFloat("lastWithdraw",0f).apply()
        inputs["opening"]?.setText(if(next%1.0==0.0) next.toLong().toString() else next.toString())
        for(i in 1..3) inputs["session"+i]?.setText("0")
        calculate(); renderHistory()
    }
    private fun removeLast() {
        val rows=prefs.getString("history","").orEmpty().lines().filter { it.isNotBlank() }.drop(1)
        prefs.edit().putString("history",rows.joinToString("\n")).apply(); renderHistory()
    }
    private fun resetAll() {
        val edit=prefs.edit().clear().putInt("calculator_schema",3)
        inputs.forEach { (k,e) ->
            e.setText("0")
            edit.putString(k,"0")
        }
        rounding.setSelection(0)
        edit.putInt("rounding",0).putFloat("withdrawTotal",0f).putFloat("lastWithdraw",0f)
            .putBoolean("withdrawn",false).putString("history","").apply()
        calculate()
        renderHistory()
    }
    private fun default(k:String)="0"
    private fun migrateV557() {
        // Schema upgrades must never clear existing user-entered calculator data.
        val edit=prefs.edit()
        listOf("opening","session1","session2","session3","withdrawPct","targetPct","entryMin","payout",
            "maxEntries","stopLossPct","entryMaxPct","simTarget","simDays","simCapital").forEach { key ->
            if(!prefs.contains(key)) edit.putString(key,"0")
        }
        if(!prefs.contains("withdrawTotal")) edit.putFloat("withdrawTotal",0f)
        if(!prefs.contains("lastWithdraw")) edit.putFloat("lastWithdraw",0f)
        if(!prefs.contains("withdrawn")) edit.putBoolean("withdrawn",false)
        if(!prefs.contains("history")) edit.putString("history","")
        edit.putInt("calculator_schema",3).apply()
    }
    private fun load() { inputs.forEach { (k,e)->e.setText(prefs.getString(k,e.text.toString())) } }
    private fun persist() {
        val edit=prefs.edit(); inputs.forEach { (k,e)->edit.putString(k,e.text.toString()) }
        edit.putInt("rounding",rounding.selectedItemPosition).apply()
    }
    private fun renderHistory() {
        val rows=prefs.getString("history","").orEmpty().lines().filter { it.isNotBlank() }
        history.text=if(rows.isEmpty()) "Belum ada riwayat." else rows.take(20).joinToString("\n") { r ->
            val p=r.split("|"); if(p.size>=5) java.text.SimpleDateFormat("dd/MM/yy HH:mm",Locale("id","ID")).format(java.util.Date(p[0].toLongOrNull()?:0L))+
                " • Awal "+p[1]+" • Akhir "+p[2]+"\nProfit "+p[3]+" • Est. WD "+p[4] else r
        }
    }
    private fun num(k:String):Double {
        val raw=inputs[k]?.text?.toString()?.trim().orEmpty()
        if(raw.isBlank()) return 0.0
        val normalized=when {
            raw.contains(",") -> raw.replace(".","").replace(",",".")
            Regex(".*\\.\\d{3}$").matches(raw) -> raw.replace(".","")
            else -> raw
        }
        return normalized.toDoubleOrNull() ?: 0.0
    }
    private fun roundAmount(v:Double):Double { val step=listOf(1.0,100.0,1000.0,10000.0)[rounding.selectedItemPosition.coerceIn(0,3)]; return floor(v/step)*step }
    private fun put(k:String,v:String) { outputs[k]?.text=v }
    private fun money(v:Double):String {
        val s=DecimalFormatSymbols(Locale("id","ID")).apply { groupingSeparator='.'; decimalSeparator=',' }
        return DecimalFormat("#,##0.##",s).format(v)
    }
    private fun label(v:String,size:Int,color:Int,bold:Boolean=false)=TextView(this).apply {
        text=v; textSize=size.toFloat(); setTextColor(color); setPadding(0,dp(4),0,dp(4)); if(bold) setTypeface(typeface,Typeface.BOLD)
    }
    private fun button(v:String,run:()->Unit)=Button(this).apply {
        text=v; isAllCaps=false; textSize=13f; setTextColor(Color.WHITE)
        background=GradientDrawable().apply { setColor(Color.rgb(0,115,145)); cornerRadius=dp(11).toFloat() }
        setOnClickListener { run() }; layoutParams=LinearLayout.LayoutParams(-1,dp(48)).apply { topMargin=dp(8) }
    }
    private fun outline(v:String,run:()->Unit)=Button(this).apply {
        text=v; isAllCaps=false; textSize=12f; setTextColor(Color.WHITE)
        background=GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius=dp(11).toFloat(); setStroke(dp(1),cyan) }
        setOnClickListener { run() }; layoutParams=LinearLayout.LayoutParams(-1,dp(44)).apply { topMargin=dp(7) }
    }
    private fun dp(v:Int)=(v*resources.displayMetrics.density+0.5f).toInt()
}
