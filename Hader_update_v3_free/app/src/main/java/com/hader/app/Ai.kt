package com.hader.app

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Optional online answers through the Gemini API, using the user's own key. */
object Ai {
    fun ask(key: String, history: List<Pair<String, String>>, question: String, report: String): String {
        val messages = JSONArray()
        fun add(role: String, text: String) = messages.put(JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", text))))
        history.takeLast(6).forEach { (q, a) -> add("user", q); add("model", a) }
        add("user", question)
        val system = "You are Hader, a friendly assistant inside the Hader Studio app. Reply in the user's language and dialect, " +
            "briefly and clearly, in plain text without Markdown. Say when you are unsure. You have no live data. " +
            "Never promise trading profit. Latest historical simulation report, if any:\n" + report.take(6000)
        val body = JSONObject().put("contents", messages)
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent"
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"; c.doOutput = true
            c.connectTimeout = 15000; c.readTimeout = 60000
            c.setRequestProperty("content-type", "application/json")
            c.setRequestProperty("x-goog-api-key", key)
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            check(c.responseCode == 200) { "HTTP ${c.responseCode}" }
            val parts = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                .getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
            val text = (0 until parts.length()).joinToString("") { parts.getJSONObject(it).optString("text") }
            check(text.isNotBlank()) { "Empty reply" }
            return text
        } finally { c.disconnect() }
    }
}
