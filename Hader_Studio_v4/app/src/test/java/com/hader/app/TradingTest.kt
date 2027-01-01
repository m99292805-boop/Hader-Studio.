package com.hader.app

import org.junit.Assert.*
import org.junit.Test

class TradingTest {
    private val free = Trading.Costs(0.0, 0.0, 0.0)
    // synthetic prices, used only to check the arithmetic
    private fun flat(n: Int) = MutableList(n) { Trading.Candle(it + 1L, 100.0, 101.0, 99.0, 100.0) }
    private fun once(at: Int, side: Int): (Int) -> Int = { if (it == at) side else 0 }

    @Test fun longHitsTarget() {
        val b = flat(30)
        b[21] = Trading.Candle(22, 100.0, 107.0, 99.5, 106.0)
        val r = Trading.simulate(b, 20, 30, free, once(19, 1))
        assertEquals(1, r.trades)
        assertEquals(2.0, r.net, 1e-9) // 1/3 size: 1% risk, 2:1 reward
    }

    @Test fun stopWinsWhenBothTouched() {
        val b = flat(30)
        b[21] = Trading.Candle(22, 100.0, 107.0, 96.0, 100.0)
        assertEquals(-1.0, Trading.simulate(b, 20, 30, free, once(19, 1)).net, 1e-9)
    }

    @Test fun shortGainsWhenPriceFalls() {
        val b = flat(30)
        b[21] = Trading.Candle(22, 100.0, 100.5, 93.0, 94.0)
        assertEquals(2.0, Trading.simulate(b, 20, 30, free, once(19, -1)).net, 1e-9)
    }

    @Test fun curveEndsAtNet() {
        val r = Trading.simulate(flat(30), 20, 30, Trading.Costs(0.001, 0.0, 0.0), once(19, 1))
        assertEquals(10, r.curve.size)
        assertEquals(r.net, 100 * (r.curve.last() - 1), 1e-9)
    }

    @Test fun dailyLossLimitStopsNewTrades() {
        val b = flat(40).mapIndexed { i, c -> if (i < 20) c else c.copy(low = 96.0) }
        assertEquals(4, Trading.simulate(b, 20, 40, free) { 1 }.trades)
    }

    @Test fun overnightCostIsCharged() {
        val b = flat(30).mapIndexed { i, c -> c.copy(time = (i + 1) * 86400L) }
        val r = Trading.simulate(b, 20, 30, Trading.Costs(0.0, 0.0, 0.0, 0.001), once(19, 1))
        assertEquals(100 * (Math.pow(1 - 0.001 / 3, 9.0) - 1), r.net, 1e-9)
    }

    @Test fun csvHasOneRowPerPoint() {
        assertEquals("strategy,bar,equity\n\"a\",1,1.000000\n\"a\",2,1.500000\n",
            Trading.csv(listOf("a" to listOf(1.0, 1.5))))
    }

    @Test fun baseline() {
        assertEquals(0.0, Trading.buyAndHold(flat(30), 0, 30, free), 1e-9)
    }

    @Test fun costsReduceResult() {
        val r = Trading.simulate(flat(30), 20, 30, Trading.Costs(0.001, 0.0, 0.0), once(19, 1))
        assertTrue(r.net < 0)
    }

    @Test fun futureBarsDoNotChangeEarlierResults() {
        val b = MutableList(300) { val p = 100 + 10 * kotlin.math.sin(it / 9.0); Trading.Candle(it + 1L, p, p + 1, p - 1, p) }
        val changed = b.toMutableList()
        for (i in 250 until 300) changed[i] = Trading.Candle(i + 1L, 500.0, 501.0, 499.0, 500.0)
        fun run(x: List<Trading.Candle>) = listOf(
            Trading.simulate(x, 50, 250, free, Trading.emaSignal(x, 9, 21)),
            Trading.simulate(x, 50, 250, free, Trading.breakoutSignal(x)))
        assertEquals(run(b), run(changed))
    }

    @Test fun badCandleIsSkipped() = assertNull(Trading.candle(1, 100.0, 99.0, 98.0, 100.0))

    @Test fun arabicNamesWithArticle() {
        assertEquals("ذهب", Trading.marketKey("الذهب"))
        assertEquals("GOLD", Trading.marketKey(" gold "))
    }

    @Test fun csvEscapesQuotes() {
        val q = 34.toChar().toString(); assertTrue(Trading.csv(listOf(("a"+q+"b") to listOf(1.0))).contains(q+"a"+q+q+"b"+q))
    }

    @Test fun interruptedSimulationStops() {
        val bars=flat(30)
        Thread.currentThread().interrupt()
        try {
            try {
                Trading.simulate(bars,20,30,free,once(19,1))
                throw AssertionError("Cancellation not propagated")
            } catch (expected: java.util.concurrent.CancellationException) { }
        } finally { Thread.interrupted() }
    }

    @Test fun invalidCostsRejected() {
        try {
            Trading.Costs(-1.0,0.0,0.0)
            throw AssertionError("Negative costs accepted")
        } catch (expected: IllegalArgumentException) { }
    }
}
