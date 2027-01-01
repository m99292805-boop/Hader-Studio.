package com.hader.app

import com.hader.app.Trading.Candle
import com.hader.app.Trading.Costs
import java.util.Locale

/** Runs the strategies and writes the Arabic summary. */
object Report {
    private fun date(t: Long) = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = java.util.TimeZone.getTimeZone("UTC")
    }.format(java.util.Date(t*1000))

    private fun quality(b: List<Candle>, maxGap: Long): String {
        val gaps=b.zipWithNext().count { it.second.time-it.first.time>maxGap }
        return "فجوات زمنية كبيرة مرصودة: $gaps (قد تشمل العطل؛ ليست سجلاً كاملاً للبيانات المفقودة)\n"
    }
    private fun fmt(r: Trading.Result): String = String.format(Locale.US, "صفقات: %d | ربح الصفقات: %s | معامل الربح: %s | هبوط: %.2f%% | صافي: %.2f%%", r.trades, r.winRate?.let { "%.2f%%".format(Locale.US,it) } ?: "غير متاح", r.profitFactor?.let { "%.2f".format(Locale.US,it) } ?: "غير معرّف", r.drawdown, r.net)
    /** Later-period net result for nearby parameters. Big swings suggest overfitting. */
    private fun sensitivity(b: List<Candle>, costs: Costs, variants: List<Pair<String, (Int) -> Int>>): String =
        "حساسية المعلمات: " + variants.joinToString(" ، ") { (name, signal) ->
            "$name: %.1f%%".format(Locale.US, Trading.simulate(b, b.size*8/10, b.size, costs, signal).net)
        } + "\n"

    private fun section(title: String, b: List<Candle>, costs: Costs, signal: (Int) -> Int,
                        curves: MutableList<Pair<String, List<Double>>>): String {
        val split = b.size*8/10
        val later = Trading.simulate(b,split,b.size,costs,signal)
        curves.add(title to later.curve)
        return "\n$title\n${b.size} شمعة، ${date(b.first().time)} إلى ${date(b.last().time)}\n" +
            "الفترة الأولى: ${fmt(Trading.simulate(b,200,split,costs,signal))}\n" +
            "الفترة اللاحقة: ${fmt(later)}\n" +
            "الاستقرار على 4 فترات: " + Trading.stability(b,costs,signal).joinToString(" ، ") { "%.1f%%".format(Locale.US, it) } + "\n" +
            "المقارنة (شراء واحتفاظ بالفترة اللاحقة): %.2f%%\n".format(Locale.US, Trading.buyAndHold(b,split,b.size,costs))
    }

    private fun attempt(block: () -> String): String =
        try { block() } catch (e: java.util.concurrent.CancellationException) { throw e } catch (e: Exception) { "\nتعذر الاختبار: ${e.message ?: e.javaClass.simpleName}\n" }

    fun build(name: String, curves: MutableList<Pair<String, List<Double>>> = mutableListOf(),
               onStep: (String) -> Unit = {}): String {
        Trading.checkCancellation()
        val (symbol, cost) = Trading.markets[Trading.marketKey(name)] ?: return "اختر ذهب، يورو أو نفط"
        val costs = Costs(cost/2, cost/2, 0.0, 0.00005)
        onStep("عم جيب البيانات اليومية (1 من 2)")
        val daily = attempt {
            val (b, skipped) = MarketData.fetch(symbol, "1d", "5y")
            require(b.size >= 400) { "البيانات اليومية غير كافية" }
            "\nشموع ناقصة أو خربانة (يومي): $skipped\n" + quality(b,4*86400L) +
            section("سوينج: متوسطات 50/200", b, costs, Trading.emaSignal(b,50,200), curves) +
                sensitivity(b, costs, listOf(40 to 160, 50 to 200, 60 to 240).map { (f, s) -> "$f/$s" to Trading.emaSignal(b,f,s) }) +
                section("سوينج: اختراق 20 يوم", b, costs, Trading.breakoutSignal(b), curves) +
                sensitivity(b, costs, listOf(15, 20, 25).map { "$it" to Trading.breakoutSignal(b,it) })
        }
        Trading.checkCancellation()
        onStep("عم جيب بيانات 5 دقائق (2 من 2)")
        val scalp = attempt {
            val (b, skipped) = MarketData.fetch(symbol, "5m", "60d")
            require(b.size >= 400) { "بيانات 5 دقائق غير كافية" }
            "\nشموع ناقصة أو خربانة (5 دقائق): $skipped\n" + quality(b,86400L) +
            section("سكالبينج: متوسطات 9/21 (5 دقائق)", b, costs, Trading.emaSignal(b,9,21), curves) +
                sensitivity(b, costs, listOf(7 to 17, 9 to 21, 11 to 26).map { (f, s) -> "$f/$s" to Trading.emaSignal(b,f,s) })
        }
        return "محاكاة تاريخية فقط (المصدر: Yahoo)، بتكاليف افتراضية ومخاطرة 1% للصفقة، وقاعدة منع فتح صفقات بعد خسارة يومية 3% محسوبة عند الإغلاق (ليست ضماناً للخسارة القصوى)، وتبييت 0.005% لليلة\n" + daily + scalp + "\nليس تنبؤاً أو نصيحة مالية."
    }
}
