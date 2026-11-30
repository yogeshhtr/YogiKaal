package com.yogi.kaal

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Turn the dial to say how long it felt. One full turn = 60 minutes; keep turning for hours.
 * [value] is in [unit]s (minutes for chimes, seconds for games).
 */
@SuppressLint("ViewConstructor")
class DialView(ctx: Context, private val perTurn: Double = 60.0, private val maxValue: Double = 600.0, private val unit: String = "min") : View(ctx) {
    var value = 0.0
        set(v) { field = v.coerceIn(0.0, maxValue); invalidate(); onChange?.invoke(field) }
    var onChange: ((Double) -> Unit)? = null
    private val d = resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 18 * d; color = 0x22FFFFFF }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 18 * d; strokeCap = Paint.Cap.ROUND; color = C.ACCENT }
    private val knob = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.TEXT }
    private val big = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.TEXT; textSize = 34 * d; textAlign = Paint.Align.CENTER; isFakeBoldText = true }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.SUB; textSize = 12 * d; textAlign = Paint.Align.CENTER }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.ACCENT2 }
    private var lastAngle = Double.NaN
    private var lastTickUnit = -1

    private fun label(): String = if (unit == "min") Stats.hm(value) else String.format(java.util.Locale.US, "%.0f s", value)

    override fun onDraw(c: Canvas) {
        val r = minOf(width, height) / 2f - 16 * d
        val cx = width / 2f
        val cy = height / 2f
        val rect = RectF(cx - r, cy - r, cx + r, cy + r)
        c.drawArc(rect, 0f, 360f, false, track)
        val turns = (value / perTurn).toInt()
        val frac = (value % perTurn) / perTurn
        if (turns > 0) {
            arc.alpha = 110
            c.drawArc(rect, -90f, 360f, false, arc)
            arc.alpha = 255
        }
        c.drawArc(rect, -90f, (360 * frac).toFloat(), false, arc)
        val ang = -PI / 2 + 2 * PI * frac
        c.drawCircle(cx + r * cos(ang).toFloat(), cy + r * sin(ang).toFloat(), 13 * d, knob)
        // one small dot per full turn
        for (k in 0 until minOf(turns, 12)) {
            val a = -PI / 2 + 2 * PI * k / 12
            c.drawCircle(cx + (r - 30 * d) * cos(a).toFloat(), cy + (r - 30 * d) * sin(a).toFloat(), 4 * d, dot)
        }
        c.drawText(label(), cx, cy + 10 * d, big)
        c.drawText(if (unit == "min") "turn the ring · 1 turn = 1 hour" else "turn the ring · 1 turn = ${perTurn.toInt()} s", cx, cy + 32 * d, small)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val a = atan2((e.y - height / 2f).toDouble(), (e.x - width / 2f).toDouble())
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { lastAngle = a; parent?.requestDisallowInterceptTouchEvent(true) }
            MotionEvent.ACTION_MOVE -> {
                if (!lastAngle.isNaN()) {
                    var dA = a - lastAngle
                    if (dA > PI) dA -= 2 * PI
                    if (dA < -PI) dA += 2 * PI
                    value += dA / (2 * PI) * perTurn
                    val step = (value / (perTurn / 12)).toInt()
                    if (step != lastTickUnit) { lastTickUnit = step; performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
                }
                lastAngle = a
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> lastAngle = Double.NaN
        }
        return true
    }
}

/**
 * Two clocks in one: gold hands show real time; violet hands show how far the day has gone
 * in FELT time, running at today's measured speed.
 */
@SuppressLint("ViewConstructor")
class KaalClockView(ctx: Context) : View(ctx) {
    var factor = 1.0
    var dayStart = 0L
    private val d = resources.displayMetrics.density
    private val face = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF; style = Paint.Style.FILL }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x55FFFFFF; style = Paint.Style.STROKE; strokeWidth = 2 * d }
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.SUB; strokeWidth = 2 * d; strokeCap = Paint.Cap.ROUND }
    private val real = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.ACCENT; strokeCap = Paint.Cap.ROUND }
    private val felt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.ACCENT2; strokeCap = Paint.Cap.ROUND }
    private val drift = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x339F8CFF; style = Paint.Style.FILL }

    /** Felt clock time in ms since midnight. */
    fun feltNow(now: Long = System.currentTimeMillis()): Long {
        val start = if (dayStart == 0L) now else dayStart
        val cal = Calendar.getInstance()
        cal.timeInMillis = start
        val startOfDay = start - (cal.get(Calendar.HOUR_OF_DAY) * 3_600_000L + cal.get(Calendar.MINUTE) * 60_000L + cal.get(Calendar.SECOND) * 1000L)
        return (start - startOfDay) + ((now - start) * factor).toLong()
    }

    private fun hand(c: Canvas, cx: Float, cy: Float, len: Float, turns: Double, p: Paint, w: Float) {
        val a = -PI / 2 + 2 * PI * turns
        p.strokeWidth = w
        c.drawLine(cx, cy, cx + len * cos(a).toFloat(), cy + len * sin(a).toFloat(), p)
    }

    override fun onDraw(c: Canvas) {
        val r = minOf(width, height) / 2f - 6 * d
        val cx = width / 2f
        val cy = height / 2f
        c.drawCircle(cx, cy, r, face)
        c.drawCircle(cx, cy, r, rim)
        for (k in 0 until 12) {
            val a = 2 * PI * k / 12
            val inner = if (k % 3 == 0) r - 16 * d else r - 9 * d
            c.drawLine(cx + inner * cos(a).toFloat(), cy + inner * sin(a).toFloat(), cx + (r - 3 * d) * cos(a).toFloat(), cy + (r - 3 * d) * sin(a).toFloat(), tick)
        }
        val cal = Calendar.getInstance()
        val realMs = (cal.get(Calendar.HOUR_OF_DAY) * 3600 + cal.get(Calendar.MINUTE) * 60 + cal.get(Calendar.SECOND)) * 1000L
        val feltMs = feltNow()
        // shaded wedge between the real and the felt minute hand: the drift
        val rm = (realMs % 3_600_000L) / 3_600_000.0 * 360 - 90
        val fm = (feltMs % 3_600_000L) / 3_600_000.0 * 360 - 90
        var sweep = (fm - rm).toFloat()
        if (sweep > 180) sweep -= 360f
        if (sweep < -180) sweep += 360f
        c.drawArc(RectF(cx - r * 0.8f, cy - r * 0.8f, cx + r * 0.8f, cy + r * 0.8f), rm.toFloat(), sweep, true, drift)
        hand(c, cx, cy, r * 0.5f, (feltMs % 43_200_000L) / 43_200_000.0, felt, 7 * d)
        hand(c, cx, cy, r * 0.78f, (feltMs % 3_600_000L) / 3_600_000.0, felt, 4 * d)
        hand(c, cx, cy, r * 0.5f, (realMs % 43_200_000L) / 43_200_000.0, real, 7 * d)
        hand(c, cx, cy, r * 0.82f, (realMs % 3_600_000L) / 3_600_000.0, real, 4 * d)
        hand(c, cx, cy, r * 0.88f, (realMs % 60_000L) / 60_000.0, real, 1.5f * d)
        c.drawCircle(cx, cy, 6 * d, real)
    }
}

/** Horizontal bars of factors around 1× (left = flies, right = drags). */
@SuppressLint("ViewConstructor")
class FactorBars(ctx: Context, private val groups: List<Group>) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.TEXT; textSize = 12 * d }
    private val num = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.SUB; textSize = 11 * d; textAlign = Paint.Align.RIGHT }
    private val mid = Paint().apply { color = 0x66FFFFFF; strokeWidth = d }
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    val rowH get() = 28 * d

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (groups.size * rowH + 8 * d).toInt())
    }

    override fun onDraw(c: Canvas) {
        val labelW = width * 0.38f
        val numW = 44 * d
        val left = labelW
        val right = width - numW
        val center = (left + right) / 2
        val half = (right - left) / 2
        groups.forEachIndexed { i, g ->
            val y = i * rowH + 4 * d
            c.drawText(g.name.take(18), 0f, y + rowH * 0.62f, txt)
            val lg = kotlin.math.log2(g.factor).coerceIn(-1.5, 1.5) / 1.5   // ±1.5 doublings fills the bar
            bar.color = if (lg < 0) C.TEAL else C.ORANGE
            val x2 = center + (lg * half).toFloat()
            c.drawRoundRect(RectF(minOf(center, x2), y + rowH * 0.25f, maxOf(center, x2), y + rowH * 0.75f), 4 * d, 4 * d, bar)
            c.drawText(Stats.x(g.factor), width.toFloat() - 2 * d, y + rowH * 0.62f, num)
        }
        c.drawLine(center, 0f, center, height.toFloat(), mid)
    }
}

/** 24 vertical bars: how time feels at each hour. */
@SuppressLint("ViewConstructor")
class HourBars(ctx: Context, private val hours: Array<Group?>) : View(ctx) {
    private val d = resources.displayMetrics.density
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val axis = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = C.SUB; textSize = 9 * d; textAlign = Paint.Align.CENTER }
    private val mid = Paint().apply { color = 0x66FFFFFF; strokeWidth = d }

    override fun onDraw(c: Canvas) {
        val w = width / 24f
        val center = (height - 14 * d) / 2
        val half = center - 4 * d
        c.drawLine(0f, center, width.toFloat(), center, mid)
        for (h in 0 until 24) {
            val g = hours[h]
            if (g != null) {
                val lg = kotlin.math.log2(g.factor).coerceIn(-1.5, 1.5) / 1.5
                bar.color = if (lg < 0) C.TEAL else C.ORANGE
                val y2 = center - (lg * half).toFloat()
                c.drawRect(h * w + w * 0.15f, minOf(center, y2), h * w + w * 0.85f, maxOf(center, y2) + 1, bar)
            }
            if (h % 3 == 0) c.drawText("$h", h * w + w / 2, height - 2 * d, axis)
        }
    }
}
