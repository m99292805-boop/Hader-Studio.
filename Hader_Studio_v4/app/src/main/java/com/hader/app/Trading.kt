package com.hader.app

import java.util.Locale
import kotlin.math.*

/** Historical simulation only. No brokerage connection or live orders. */
object Trading {
    data class Candle(val time: Long, val open: Double, val high: Double, val low: Double, val close: Double) {
        init {
            require(time > 0 && listOf(open, high, low, close).all { it.isFinite() && it > 0 })
            require(high >= maxOf(open, close, low) && low <= minOf(open, close, high))
        }
    }
    data class Costs(val halfSpread: Double, val slip: Double, val fee: Double, val nightly: Double = 0.0) {
        init { require(listOf(halfSpread, slip, fee, nightly).all { it.isFinite() && it >= 0 }) }
    }
    data class Result(val trades: Int, val winRate: Double?, val profitFactor: Double?, val drawdown: Double, val net: Double,
        val curve: List<Double> = emptyList())
    internal val markets = mapOf("ذهب" to ("GC=F" to 0.0003), "GOLD" to ("GC=F" to 0.0003),
        "يورو" to ("EURUSD=X" to 0.0001), "EUR" to ("EURUSD=X" to 0.0001),
        "نفط" to ("CL=F" to 0.0005), "OIL" to ("CL=F" to 0.0005))

    /** Returns null for an inconsistent bar from the provider. */
    fun candle(time: Long, o: Double, h: Double, l: Double, c: Double): Candle? =
        try { Candle(time, o, h, l, c) } catch (e: IllegalArgumentException) { null }

    private fun ema(b: List<Candle>, period: Int): DoubleArray {
        require(period > 0 && b.size >= period)
        val out = DoubleArray(b.size) { Double.NaN }
        out[period-1] = (0 until period).map { b[it].close }.average()
        val alpha = 2.0 / (period+1.0)
        for (i in period until b.size) { if (i % 256 == 0) checkCancellation(); out[i] = alpha*b[i].close + (1-alpha)*out[i-1] }
        return out
    }

    private fun atr(b: List<Candle>, period: Int = 14): DoubleArray {
        require(period > 0 && b.size > period)
        val out = DoubleArray(b.size) { Double.NaN }
        val tr = DoubleArray(b.size)
        tr[0] = b[0].high-b[0].low
        for (i in 1 until b.size) { if (i % 256 == 0) checkCancellation(); tr[i] = maxOf(b[i].high-b[i].low, abs(b[i].high-b[i-1].close), abs(b[i].low-b[i-1].close)) }
        out[period-1] = (0 until period).map { tr[it] }.average()
        for (i in period until b.size) out[i] = (out[i-1]*(period-1)+tr[i])/period
        return out
    }

    /** One position at a time; unit notional, no leverage. Costs are illustrative, not broker quotes. */
    fun emaSignal(b: List<Candle>, fast: Int, slow: Int): (Int) -> Int {
        require(fast in 1 until slow)
        val f=ema(b,fast); val s=ema(b,slow)
        return { i -> if (i < slow-1) 0 else if (f[i]>s[i]) 1 else if (f[i]<s[i]) -1 else 0 }
    }

    fun breakoutSignal(b: List<Candle>, n: Int = 20): (Int) -> Int = { i ->
        if (i < n) 0 else {
            val last = b.subList(i-n, i)
            if (b[i].close > last.maxOf { it.high }) 1 else if (b[i].close < last.minOf { it.low }) -1 else 0
        }
    }

    /** signal(i) may read bars up to i only; it is executed at the open of bar i+1. */
    fun simulate(b: List<Candle>, from: Int, to: Int, costs: Costs, signal: (Int) -> Int): Result {
        require(from >= 14 && to in (from+1)..b.size)
        val a=atr(b)
        var equity=1.0; var size=0.0; var peak=1.0; var dd=0.0; var entry=0.0; var side=0; var stop=0.0; var target=0.0
        val pnl=mutableListOf<Double>()
        val curve=mutableListOf<Double>()
        var day=-1L; var dayStart=1.0; var swap=0.0
        fun fill(price: Double, direction: Int): Double = price*(1+direction*(costs.halfSpread+costs.slip))
        fun close(price: Double) {
            val exit=fill(price,-side)
            val ret=side*(exit/entry-1)-2*costs.fee
            equity *= 1+ret*size; pnl.add(ret*size - swap); swap=0.0; side=0
        }
        for(i in from until to) {
            checkCancellation()
            val bar=b[i]
            val today=bar.time/86400 // UTC day
            if (today != day) {
                if (side != 0) { val paid=size*costs.nightly*(today-day); equity *= 1-paid; swap += paid }
                day=today; dayStart=equity
            }
            // Signal uses only previous completed bar; execution starts at this open.
            if(side==0 && a[i-1].isFinite() && equity > dayStart*0.97) { // no new trades after a 3% daily loss
                val sig=signal(i-1)
                require(sig in -1..1) { "Invalid signal" }
                if(sig!=0) { side=sig; entry=fill(bar.open,side); stop=entry-side*a[i-1]*1.5; target=entry+side*a[i-1]*3.0
                    size=minOf(1.0, 0.01*entry/(a[i-1]*1.5)) } // risk about 1% to the stop, no leverage
            }
            if(side!=0) {
                val gapStop=if(side==1) bar.open<=stop else bar.open>=stop
                val gapTarget=if(side==1) bar.open>=target else bar.open<=target
                val hitStop=if(side==1) bar.low<=stop else bar.high>=stop
                val hitTarget=if(side==1) bar.high>=target else bar.low<=target
                when {
                    gapStop || gapTarget -> close(bar.open)
                    hitStop -> close(stop) // conservative when both are touched
                    hitTarget -> close(target)
                    i==to-1 -> close(bar.close)
                }
            }
            val marked=if(side==0) equity else equity*(1+size*(side*(fill(bar.close,-side)/entry-1)-2*costs.fee))
            curve.add(marked); peak=maxOf(peak,marked); dd=maxOf(dd,1-marked/peak)
        }
        require(equity.isFinite() && equity > 0) { "Invalid simulated equity" }
        val wins=pnl.count { it>0 }; val gains=pnl.filter { it>0 }.sum(); val losses=-pnl.filter { it<0 }.sum()
        return Result(pnl.size, if(pnl.isEmpty()) null else 100.0*wins/pnl.size, if(losses>0) gains/losses else null, 100*dd, 100*(equity-1), curve)
    }
    /** Baseline: buy at the first open, sell at the last close, full size. */
    fun buyAndHold(b: List<Candle>, from: Int, to: Int, costs: Costs): Double {
        val c = costs.halfSpread + costs.slip
        return 100 * (b[to-1].close*(1-c) / (b[from].open*(1+c)) - 1 - 2*costs.fee)
    }

    /** Equity curves of the later period: 1.0 is the starting capital. */
    fun csv(curves: List<Pair<String, List<Double>>>): String =
        "strategy,bar,equity\n" + curves.joinToString("") { (name, values) ->
            values.withIndex().joinToString("") { (i, v) -> "\"${name.replace("\"", "\"\"")}\",${i+1},%.6f\n".format(Locale.US, v) }
        }

    fun checkCancellation() { if (Thread.currentThread().isInterrupted) throw java.util.concurrent.CancellationException("Cancelled") }

    fun marketKey(name: String): String = name.trim().removePrefix("ال").uppercase(Locale.ROOT)

    /** Same fixed rules on 4 consecutive periods; nothing is re-optimised. */
    fun stability(b: List<Candle>, costs: Costs, signal: (Int) -> Int): List<Double> {
        val step = (b.size-200)/4
        return (0 until 4).map { k -> simulate(b, 200+k*step, if (k == 3) b.size else 200+(k+1)*step, costs, signal).net }
    }


}
