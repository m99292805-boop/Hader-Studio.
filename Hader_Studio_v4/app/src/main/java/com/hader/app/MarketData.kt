package com.hader.app

import com.hader.app.Trading.Candle
import com.hader.app.Trading.Costs
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Downloads and validates price bars. */
object MarketData {
    fun fetch(symbol: String, interval: String, range: String): Pair<List<Candle>, Int> {
        val conn = URL("https://query1.finance.yahoo.com/v8/finance/chart/$symbol?interval=$interval&range=$range").openConnection() as HttpURLConnection
        conn.connectTimeout = 10000; conn.readTimeout = 10000
        conn.setRequestProperty("User-Agent", "Mozilla/5.0")
        try {
            check(conn.responseCode == 200) { "HTTP ${conn.responseCode}" }
            val chart = JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).getJSONObject("chart")
            check(chart.isNull("error")) { chart.optString("error") }
            val a = chart.getJSONArray("result").getJSONObject(0)
            val times = a.getJSONArray("timestamp")
            val q = a.getJSONObject("indicators").getJSONArray("quote").getJSONObject(0)
            val o = q.getJSONArray("open"); val h = q.getJSONArray("high"); val l = q.getJSONArray("low"); val c = q.getJSONArray("close")
            require(listOf(o.length(), h.length(), l.length(), c.length()).all { it == times.length() })
            // Exclude last bar conservatively: provider may still be updating it.
            val result = mutableListOf<Candle>()
            var skipped = 0
            var previous = 0L
            for (i in 0 until times.length() - 1) {
                Trading.checkCancellation()
                val timestamp = times.getLong(i)
                require(timestamp > previous) { "Duplicate or unordered timestamps" }
                previous = timestamp
                if (listOf(o,h,l,c).any { it.isNull(i) }) { skipped++; continue }
                val values = listOf(o.getDouble(i),h.getDouble(i),l.getDouble(i),c.getDouble(i))
                Trading.candle(times.getLong(i), values[0], values[1], values[2], values[3]).let { if (it == null) skipped++ else result.add(it) }
            }
            require(result.zipWithNext().all { it.first.time < it.second.time }) { "Duplicate or unordered timestamps" }
            return result to skipped
        } finally { conn.disconnect() }
    }
}
