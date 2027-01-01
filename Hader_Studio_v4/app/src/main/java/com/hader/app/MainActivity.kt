package com.hader.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.AlarmClock
import android.speech.RecognizerIntent
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** Native, offline-first shell. Market reports are historical research only. */
class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("hader", MODE_PRIVATE) }
    private val executor = Executors.newSingleThreadExecutor()
    private var task: Future<*>? = null
    private var generation = 0
    private var running = false
    private var page = "home"
    private var report = ""
    private var lastError = ""
    private var curves: List<Pair<String,List<Double>>> = emptyList()
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var progress: ProgressBar
    private val light get() = prefs.getBoolean("light", false)
    private val bg get() = color(if(light) "#F1F5F9" else "#0B1220")
    private val surface get() = color(if(light) "#FFFFFF" else "#182438")
    private val ink get() = color(if(light) "#172033" else "#F1F5F9")
    private val muted get() = color(if(light) "#475569" else "#B4C4D8")
    private val accent get() = color("#087F83")
    private fun color(s:String)=Color.parseColor(s)
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun shape(c:Int,r:Int=20)=GradientDrawable().apply { setColor(c); cornerRadius=dp(r).toFloat() }
    private fun label(t:String,size:Float=16f, tone:Int=ink)=TextView(this).apply {
        text=t; textSize=size; setTextColor(tone); gravity=Gravity.START
    }
    private fun heading(t:String)=label(t,26f).apply { setTypeface(typeface,Typeface.BOLD); setPadding(0,dp(16),0,dp(12)) }
    private fun panel(t:String):TextView {
        val v=label(t,16f); v.setPadding(dp(18),dp(18),dp(18),dp(18)); v.background=shape(surface)
        v.setTextIsSelectable(true)
        root.addView(v,LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(12) })
        return v
    }
    private fun button(t:String, action:()->Unit) {
        root.addView(Button(this).apply {
            text=t; isAllCaps=false; setTextColor(Color.WHITE); background=shape(accent,14)
            setOnClickListener { action() }
        },LinearLayout.LayoutParams(-1,dp(54)).apply { bottomMargin=dp(10) })
    }
    private fun field(hintText:String)=EditText(this).apply {
        hint=hintText; setTextColor(ink); setHintTextColor(muted); setSingleLine(true)
        setPadding(dp(16),dp(12),dp(16),dp(12)); background=shape(surface,14)
        root.addView(this,LinearLayout.LayoutParams(-1,dp(58)).apply { bottomMargin=dp(12) })
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        report=savedInstanceState?.getString("report") ?: prefs.getString("last","") ?: ""
        val saved=entries()
        for(i in 0 until saved.length()) {
            val item=saved.optJSONObject(i) ?: continue
            if(item.optString("text") == report) {
                curves=readCurves(item)
                break
            }
        }
        show(savedInstanceState?.getString("page") ?: "home")
    }
    override fun onSaveInstanceState(outState:Bundle) {
        outState.putString("report",report); outState.putString("page",page)
        super.onSaveInstanceState(outState)
    }
    override fun onDestroy() {
        generation++; running=false; task?.cancel(true); executor.shutdownNow(); super.onDestroy()
    }
    @Deprecated("Android back callback")
    override fun onBackPressed() {
        if(page!="home") show("home") else super.onBackPressed()
    }
    private fun show(next:String) {
        page=next
        root=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(20),dp(24),dp(20),dp(24)) }
        val scroll=ScrollView(this).apply { setBackgroundColor(bg); fitsSystemWindows=true; addView(root) }
        setContentView(scroll)
        val nav=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        listOf("home" to "⌂","analysis" to "◉","results" to "▥","history" to "◷","settings" to "⚙").forEach { (key,title)->
            nav.addView(Button(this).apply {
                text=title; contentDescription=tr(key); isAllCaps=false; setTextColor(if(page==key) Color.WHITE else ink)
                background=shape(if(page==key) accent else surface,12); setOnClickListener { show(key) }
            },LinearLayout.LayoutParams(0,dp(48),1f).apply { marginEnd=dp(4) })
        }
        root.addView(nav)
        root.addView(heading("HADER • ${tr(next)}"))
        when(next) {
            "home" -> home()
            "analysis" -> analysis()
            "results" -> results()
            "history" -> history()
            "settings" -> settings()
        }
    }
    private fun tr(k:String):String {
        val en=prefs.getBoolean("english",false)
        val map=if(en) mapOf("home" to "Home","analysis" to "Research","results" to "Results","history" to "History","settings" to "Settings",
            "welcome" to "Your private research workspace","intro" to "Historical simulations only. Results are not forecasts. No real orders or account connections.",
            "start" to "Start historical research","assistant" to "Smart local assistant","hint" to "Ask for help or enter a command","send" to "Run command","voice" to "Voice input",
            "markets" to "Choose a market","gold" to "Gold","eur" to "Euro","oil" to "Oil","cancel" to "Cancel research","ready" to "Ready",
            "empty" to "No report yet.","share" to "Share report","export" to "Export curves as CSV","language" to "Switch to Arabic","theme" to "Switch theme",
            "privacy" to "Privacy & version","local" to "History is stored locally. Market data is requested from an unofficial Yahoo endpoint. Speech recognition uses your device service. No AI model is connected.",
            "historyEmpty" to "No saved experiments.","clear" to "Clear history","help" to "Try: help, research gold, open calculator, alarm 7:30, search Android, dial 123. Research is historical only.",
            "unknown" to "Command not recognized. Type help.","running" to "Fetching and validating historical data…","cancelled" to "Cancellation requested.","shareEmpty" to "Nothing to export.",
            "privacyTitle" to "Hader Studio • 1.0","research" to "Run research","back" to "Back to home")
        else mapOf("home" to "الرئيسية","analysis" to "التحليل","results" to "النتائج","history" to "السجل","settings" to "الإعدادات",
            "welcome" to "مساحتك الخاصة للبحث","intro" to "محاكاة تاريخية فقط. النتائج ليست تنبؤات. لا توجد أوامر حقيقية أو حسابات متصلة.",
            "start" to "ابدأ التحليل التاريخي","assistant" to "المساعد المحلي الذكي","hint" to "اكتب سؤالاً أو أمراً","send" to "نفّذ الأمر","voice" to "الإدخال الصوتي",
            "markets" to "اختر السوق","gold" to "الذهب","eur" to "اليورو","oil" to "النفط","cancel" to "إلغاء التحليل","ready" to "جاهز",
            "empty" to "لا يوجد تقرير بعد.","share" to "مشاركة التقرير","export" to "تصدير المنحنيات CSV","language" to "Switch to English","theme" to "تغيير الوضع",
            "privacy" to "الخصوصية والإصدار","local" to "السجل محفوظ محلياً. الأسعار تُطلب من مصدر Yahoo غير رسمي. التعرف الصوتي يعتمد على خدمة الجهاز. لا يوجد نموذج ذكاء اصطناعي متصل.",
            "historyEmpty" to "لا توجد تجارب محفوظة.","clear" to "مسح السجل","help" to "جرّب: مساعدة، حلل ذهب، افتح الحاسبة، منبه 7:30، ابحث أندرويد، اتصل 123. التحليل تاريخي فقط.",
            "unknown" to "ما فهمت الأمر. اكتب مساعدة.","running" to "عم نجيب البيانات التاريخية ونتحقق منها…","cancelled" to "تم طلب الإلغاء.","shareEmpty" to "لا يوجد محتوى للتصدير.",
            "privacyTitle" to "حاضر ستوديو • 1.0","research" to "تشغيل البحث","back" to "العودة للرئيسية")
        return map[k] ?: k
    }
    private fun home() {
        root.addView(heading(tr("welcome")))
        panel(tr("intro"))
        button(tr("start")) { show("analysis") }
        root.addView(heading(tr("assistant")))
        val input=field(tr("hint"))
        button(tr("send")) { command(input.text.toString()) }
        button(tr("voice")) { voice() }
        if(report.isNotEmpty()) button(tr("results")) { show("results") }
    }
    private fun analysis() {
        panel(tr("intro"))
        root.addView(heading(tr("markets")))
        listOf("ذهب" to "gold","يورو" to "eur","نفط" to "oil").forEach { (market,k)->
            button(tr(k)) { analyze(market) }
        }
        progress=ProgressBar(this).apply { visibility=if(running) View.VISIBLE else View.GONE }
        root.addView(progress)
        status=panel(if(running) tr("running") else lastError.ifEmpty { tr("ready") })
        button(tr("cancel")) { cancel() }
        if(report.isNotEmpty()) button(tr("results")) { show("results") }
    }
    private fun analyze(market:String) {
        if(running) { toast(tr("running")); return }
        show("analysis")
        lastError=""; running=true
        val id=++generation
        progress.visibility=View.VISIBLE; status.text=tr("running")
        task=executor.submit {
            try {
                val local=mutableListOf<Pair<String,List<Double>>>()
                val result=Report.build(market,local) { step -> runOnUiThread { if(id==generation && page=="analysis") status.text=step } }
                runOnUiThread {
                    if(id!=generation || isFinishing || isDestroyed) return@runOnUiThread
                    running=false; task=null; lastError=""
                    report=result; curves=local.toList()
                    prefs.edit().putString("last",result).apply()
                    if(curves.isNotEmpty()) save(market,result,curves)
                    show("results")
                }
            } catch(e:Exception) {
                runOnUiThread {
                    if(id==generation && !isFinishing && !isDestroyed) {
                        running=false; task=null
                        lastError=e.message ?: tr("unknown")
                        if(page=="analysis") { progress.visibility=View.GONE; status.text=lastError }
                    }
                }
            }
        }
    }
    private fun cancel() {
        generation++; running=false; task?.cancel(true); task=null; lastError=tr("cancelled")
        if(page=="analysis") { progress.visibility=View.GONE; status.text=lastError }
    }
    private fun results() {
        panel(if(report.isEmpty()) tr("empty") else report)
        curves.forEach { (name,data)->
            root.addView(heading(name))
            root.addView(ChartView(this,data),LinearLayout.LayoutParams(-1,dp(180)))
        }
        button(tr("share")) { if(report.isNotEmpty()) share(report) else toast(tr("shareEmpty")) }
        button(tr("export")) { if(curves.isNotEmpty()) share(Trading.csv(curves)) else toast(tr("shareEmpty")) }
    }
    private fun entries(): JSONArray {
        return try { JSONArray(prefs.getString("history","[]") ?: "[]") }
        catch (_: org.json.JSONException) { JSONArray() }
    }
    private fun readCurves(item: JSONObject): List<Pair<String,List<Double>>> {
        val a=item.optJSONArray("curves") ?: return emptyList()
        return (0 until a.length()).mapNotNull { j ->
            val c=a.optJSONObject(j) ?: return@mapNotNull null
            val v=c.optJSONArray("values") ?: return@mapNotNull null
            val name=c.optString("name","")
            val values=(0 until v.length()).mapNotNull { k -> v.optDouble(k).takeIf { it.isFinite() } }
            if(name.isBlank() || values.size != v.length()) null else name to values
        }
    }
    private fun save(market:String,text:String, data:List<Pair<String,List<Double>>>) {
        val old=entries(); val list=JSONArray()
        val chart=JSONArray()
        data.forEach { (name,values)-> chart.put(JSONObject().put("name",name).put("values",JSONArray(values))) }
        list.put(JSONObject().put("title","$market • ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date())}").put("text",text).put("curves",chart).put("schema",1))
        for(i in 0 until old.length()) { if(list.length() >= 20) break; old.optJSONObject(i)?.let { list.put(it) } }
        prefs.edit().putString("history",list.toString()).apply()
    }
    private fun history() {
        val list=entries()
        if(list.length()==0) panel(tr("historyEmpty"))
        for(i in 0 until list.length()) {
            val item=list.optJSONObject(i) ?: continue
            button(item.optString("title","Report")) {
                report=item.optString("text",""); prefs.edit().putString("last",report).apply()
                curves=readCurves(item)
                show("results")
            }
        }
        button(tr("clear")) { AlertDialog.Builder(this).setMessage(tr("clear")).setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok) { _,_->prefs.edit().remove("history").remove("last").apply(); report=""; curves=emptyList(); show("history") }.show() }
    }
    private fun settings() {
        button(tr("language")) { prefs.edit().putBoolean("english",!prefs.getBoolean("english",false)).apply(); show("settings") }
        button(tr("theme")) { prefs.edit().putBoolean("light",!light).apply(); show("settings") }
        root.addView(heading(tr("privacyTitle"))); panel(tr("local"))
    }
    private fun command(raw:String) {
        val c=raw.trim(); val low=c.lowercase(Locale.ROOT)
        when {
            low in listOf("help","مساعدة","شو بتعمل") -> panel(tr("help"))
            low.startsWith("حلل") || low.startsWith("research") -> {
                val m=when { low.contains("gold") || low.contains("ذهب")->"ذهب"; low.contains("euro") || low.contains("يورو")->"يورو"; low.contains("oil") || low.contains("نفط")->"نفط"; else->"" }
                if(m.isEmpty()) toast(tr("markets")) else analyze(m)
            }
            low.startsWith("ابحث ") || low.startsWith("search ") -> external(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/search?q="+Uri.encode(c.substringAfter(' ')))))
            low.startsWith("اتصل ") || low.startsWith("dial ") -> external(Intent(Intent.ACTION_DIAL,Uri.parse("tel:"+Uri.encode(c.substringAfter(' ')))))
            low.startsWith("منبه ") || low.startsWith("alarm ") -> {
                val parts=c.substringAfter(' ').split(":"); val h=parts.getOrNull(0)?.toIntOrNull(); val m=parts.getOrNull(1)?.toIntOrNull()
                if(h!=null && m!=null && h in 0..23 && m in 0..59) external(Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR,h).putExtra(AlarmClock.EXTRA_MINUTES,m)) else toast(tr("unknown"))
            }
            low.startsWith("افتح ") || low.startsWith("open ") -> {
                val name=c.substringAfter(' '); val query=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                val app=packageManager.queryIntentActivities(query,0).firstOrNull { it.loadLabel(packageManager).toString().contains(name,true) }
                val intent=app?.let { packageManager.getLaunchIntentForPackage(it.activityInfo.packageName) }
                if(intent!=null) external(intent) else toast(tr("unknown"))
            }
            else -> toast(tr("unknown"))
        }
    }
    private fun external(i:Intent) { try { startActivity(i) } catch(e:Exception) { toast(tr("unknown")) } }
    private fun voice() {
        val i=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE,if(prefs.getBoolean("english",false)) "en-US" else "ar")
        try { startActivityForResult(i,1) } catch(e:Exception) { toast(tr("unknown")) }
    }
    override fun onActivityResult(req:Int,res:Int,data:Intent?) {
        super.onActivityResult(req,res,data)
        if(req==1 && res==RESULT_OK) data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { command(it) }
    }
    private fun share(s:String) { external(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,s),tr("share"))) }
    private fun toast(s:String) { Toast.makeText(this,s,Toast.LENGTH_SHORT).show() }
}
