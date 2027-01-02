package com.hader.app

import android.content.Context
import android.graphics.*
import android.os.SystemClock
import android.view.View
import java.util.Calendar
import kotlin.math.*

enum class Mood { IDLE, TALK, THINK, HAPPY, SAD, SLEEP }

/** Original robot companion in a small room, drawn in code (no image files). */
class BuddyView(context: Context) : View(context) {
    var mood = Mood.IDLE
        set(value) { field = value; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun Canvas.box(l: Float, t: Float, r: Float, b: Float, c: String, round: Float = 3f) {
        p.style = Paint.Style.FILL; p.color = Color.parseColor(c); drawRoundRect(l, t, r, b, round, round, p)
    }
    private fun Canvas.dot(x: Float, y: Float, r: Float, c: String) {
        p.style = Paint.Style.FILL; p.color = Color.parseColor(c); drawCircle(x, y, r, p)
    }
    private fun Canvas.stroke(x1: Float, y1: Float, x2: Float, y2: Float, c: String, w: Float) {
        p.style = Paint.Style.STROKE; p.strokeWidth = w; p.strokeCap = Paint.Cap.ROUND
        p.color = Color.parseColor(c); drawLine(x1, y1, x2, y2, p)
    }

    override fun onDraw(canvas: Canvas) {
        val t = SystemClock.uptimeMillis() / 1000f
        val night = Calendar.getInstance().get(Calendar.HOUR_OF_DAY).let { it < 6 || it >= 18 }
        // The room is designed on a 200 x 160 grid and scaled to fit.
        val s = min(width / 200f, height / 160f)
        canvas.save()
        canvas.translate((width - 200 * s) / 2, (height - 160 * s) / 2)
        canvas.scale(s, s)
        canvas.box(0f, 0f, 200f, 160f, "#243452", 12f)
        canvas.box(0f, 125f, 200f, 160f, "#5B4636", 0f)
        // Window follows the real time of day.
        canvas.box(14f, 20f, 60f, 70f, "#E2E8F0")
        canvas.box(17f, 23f, 57f, 67f, if (night) "#0F172A" else "#7DD3FC")
        canvas.dot(45f, 35f, 6f, if (night) "#F8FAFC" else "#FACC15")
        // Wall screen with a moving decorative line (not market data).
        canvas.box(135f, 22f, 188f, 58f, "#020617")
        for (i in 0 until 8) canvas.stroke(139f + i * 6, 40f + 8 * sin(t + i), 145f + i * 6, 40f + 8 * sin(t + i + 1), "#22D3EE", 1.5f)

        val jump = if (mood == Mood.HAPPY) abs(sin(t * 6)) * 14 else 0f
        val y = sin(t * 2) * 1.5f - jump
        canvas.box(72f, 136f, 128f, 142f, "#33000000", 8f)
        canvas.stroke(90f, 118f + y, 88f, 136f - jump, "#94A3B8", 6f)
        canvas.stroke(110f, 118f + y, 112f, 136f - jump, "#94A3B8", 6f)
        canvas.box(80f, 84f + y, 120f, 122f + y, "#0EA5A8", 14f)
        canvas.dot(100f, 101f + y, 5f, if (mood == Mood.SAD) "#F87171" else "#A7F3D0")
        val wave = if (mood == Mood.HAPPY || mood == Mood.TALK) sin(t * 8) * 8 else 0f
        canvas.stroke(81f, 94f + y, 66f, 110f + y - if (mood == Mood.HAPPY) 32f else 0f, "#94A3B8", 5f)
        val hand = if (mood == Mood.THINK) 82f else 110f - wave - if (mood == Mood.HAPPY) 32f else 0f
        canvas.stroke(119f, 94f + y, if (mood == Mood.THINK) 112f else 134f, hand + y, "#94A3B8", 5f)
        // Head and face
        canvas.stroke(100f, 40f + y, 100f, 30f + y, "#94A3B8", 3f)
        canvas.dot(100f, 28f + y, 4f, if (mood == Mood.THINK && sin(t * 10) > 0) "#FACC15" else "#F97316")
        canvas.box(72f, 40f + y, 128f, 83f + y, "#E2E8F0", 18f)
        canvas.box(78f, 47f + y, 122f, 76f + y, "#0F172A", 12f)
        val shut = mood == Mood.SLEEP || t % 3.5f < 0.15f
        val look = if (mood == Mood.THINK) sin(t * 3) * 3 else 0f
        for (x in listOf(90f, 110f)) {
            if (shut) canvas.stroke(x - 4, 58f + y, x + 4, 58f + y, "#22D3EE", 2.5f)
            else canvas.dot(x + look, 57f + y, 4.5f, "#22D3EE")
        }
        val mouth = if (mood == Mood.TALK) 1.5f + abs(sin(t * 12)) * 3 else 1.2f
        if (mood == Mood.SAD) canvas.stroke(94f, 70f + y, 106f, 70f + y, "#22D3EE", 2f)
        else canvas.box(93f, 67f + y, 107f, 67f + y + mouth * 2, "#22D3EE", 4f)
        if (mood == Mood.SLEEP) {
            p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textSize = 12f
            canvas.drawText("z z z", 128f, 36f - (t * 5) % 10, p)
        }
        canvas.restore()
        postInvalidateOnAnimation()
    }
}
