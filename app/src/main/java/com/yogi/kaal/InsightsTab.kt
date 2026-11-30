package com.yogi.kaal

import android.view.View
import android.widget.LinearLayout
import java.util.Calendar
import kotlin.math.log2

/** What makes your time fly or drag: activities, hours, moods, days, and a forecast. */
class InsightsTab(private val a: MainActivity) {

    fun build(): View {
        val (sv, col) = a.page()
        col.addView(a.header("Insights", "Your personal map of time"))
        val all = Data.answers()
        if (all.size < 3) {
            val c = a.card(C.CARD2)
            c.addView(a.label("⏳ Answer ${3 - all.size} more chime${if (3 - all.size == 1) "" else "s"}", 18f, C.TEXT, true))
            c.addView(a.label("Insights appear after 3 answers and get sharper every day. A week of chimes gives a clear picture of your time.", 14f, C.SUB))
            col.addView(c)
            col.addView(science())
            return sv
        }

        // overall
        val f = Stats.factor(all)
        val acc = Stats.accuracy(all)
        val o = a.card(C.CARD2)
        o.addView(a.label("${Stats.emoji(f)}  Overall, time ${Stats.word(f)}", 20f, C.TEXT, true))
        o.addView(a.resultRow("Felt ÷ real", Stats.x(f), if (f < 0.85) C.TEAL else if (f > 1.18) C.ORANGE else C.ACCENT))
        o.addView(a.resultRow("Typical guessing error", "${acc.toInt()} %"))
        o.addView(a.resultRow("Chimes answered", all.size.toString()))
        o.addView(a.resultRow("Chimes missed", Data.missed.toString()))
        val totalReal = all.sumOf { it.realMin }
        val totalFelt = all.sumOf { it.feltMin }
        o.addView(a.resultRow("Measured time", "${Stats.hm(totalReal)} felt like ${Stats.hm(totalFelt)}"))
        col.addView(o)

        // activities
        val tags = Stats.byTag(all)
        if (tags.isNotEmpty()) {
            col.addView(a.section("ACTIVITIES · 🟢 FLIES  ← 1× →  DRAGS 🟠"))
            val c = a.card()
            c.addView(FactorBars(a, tags), LinearLayout.LayoutParams(MATCH, WRAP))
            col.addView(c)
            val fly = tags.first()
            val drag = tags.last()
            if (fly.factor < 0.95) col.addView(a.note("🚀 Time flies most when: ${fly.name} (${Stats.x(fly.factor)}, ${fly.n} chimes)"))
            if (drag.factor > 1.05) col.addView(a.note("🐌 Time drags most when: ${drag.name} (${Stats.x(drag.factor)}, ${drag.n} chimes)"))
        } else col.addView(a.note("Tag activities when you answer: after 2 chimes with the same tag, it appears here."))

        // flow recipes and time thieves
        val good = all.filter { it.mood >= 4 && it.ratio < 0.85 }
        val thief = all.filter { it.mood <= 2 && it.ratio < 0.85 }
        if (good.isNotEmpty() || thief.isNotEmpty()) {
            col.addView(a.section("FLOW & TIME THIEVES"))
            if (good.isNotEmpty()) {
                val top = good.flatMap { it.tags }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).joinToString(", ") { it.key }
                col.addView(a.infoCard("🌊 Your flow recipe", listOf(
                    "Fast AND happy" to "${good.size} times",
                    "Usually while" to top.ifEmpty { "(no tags)" },
                    "Lost in it" to "${good.count { it.absorbed }} of ${good.size}"
                )))
            }
            if (thief.isNotEmpty()) {
                val top = thief.flatMap { it.tags }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(3).joinToString(", ") { it.key }
                col.addView(a.infoCard("🕳️ Time thieves", listOf(
                    "Fast but unhappy" to "${thief.size} times",
                    "Usually while" to top.ifEmpty { "(no tags)" },
                    "Hint" to "Time vanished and you didn't enjoy it. Often scrolling or worrying."
                )))
            }
        }

        // hours
        val hours = Stats.byHour(all)
        col.addView(a.section("HOURS OF THE DAY (🟢 flies · 🟠 drags)"))
        val hc = a.card()
        hc.addView(HourBars(a, hours), LinearLayout.LayoutParams(MATCH, a.dp(120)))
        val filled = hours.withIndex().filter { it.value != null && it.value!!.n >= 2 }
        if (filled.isNotEmpty()) {
            val slow = filled.maxByOrNull { it.value!!.factor }!!
            val fast = filled.minByOrNull { it.value!!.factor }!!
            hc.addView(a.label("Longest-feeling hour: ${slow.index}:00 (${Stats.x(slow.value!!.factor)}) · fastest: ${fast.index}:00 (${Stats.x(fast.value!!.factor)})", 13f, C.SUB).lin(t = a.dp(6)))
        }
        col.addView(hc)

        // mood & pace
        val moods = Stats.byMood(all)
        val paces = Stats.byPace(all)
        col.addView(a.section("MOOD, PACE AND ABSORPTION"))
        val mc = a.card()
        mc.addView(FactorBars(a, moods + paces + listOfNotNull(
            all.filter { it.absorbed }.takeIf { it.isNotEmpty() }?.let { Group("🌊 Lost in it", Stats.factor(it), it.size, 0.0) },
            all.filter { !it.absorbed }.takeIf { it.isNotEmpty() }?.let { Group("🧭 Aware of time", Stats.factor(it), it.size, 0.0) }
        )), LinearLayout.LayoutParams(MATCH, WRAP))
        col.addView(mc)

        // days
        val days = all.groupBy { dayKey(it.chime) }.entries.sortedBy { it.key }.takeLast(10)
        if (days.size >= 2) {
            col.addView(a.section("LAST DAYS"))
            col.addView(a.card().also { c ->
                c.addView(FactorBars(a, days.map { (k, v) ->
                    val cal = Calendar.getInstance(); cal.timeInMillis = v.first().chime
                    Group(String.format(java.util.Locale.US, "%ta %<td %<tb", cal), Stats.factor(v), v.size, 0.0)
                }), LinearLayout.LayoutParams(MATCH, WRAP))
            })
        }

        // forecast
        val now = Calendar.getInstance()
        val h0 = now.get(Calendar.HOUR_OF_DAY)
        val upcoming = (h0 until minOf(24, Chimes.sleep)).map { h -> Group("$h:00", Stats.predict(all, h), 0, 0.0) }
        if (upcoming.isNotEmpty()) {
            col.addView(a.section("FORECAST FOR THE REST OF TODAY"))
            col.addView(a.card().also { c ->
                c.addView(FactorBars(a, upcoming), LinearLayout.LayoutParams(MATCH, WRAP))
                val slowest = upcoming.maxByOrNull { it.factor }!!
                if (slowest.factor > 1.1) c.addView(a.label("💡 ${slowest.name} will probably drag. Plan something absorbing or new for then.", 13f, C.SUB).lin(t = a.dp(6)))
            })
        }

        // felt age
        val by = Store.int("birth_year", 0)
        if (by in 1900..2025) {
            val age = Calendar.getInstance().get(Calendar.YEAR) - by + 0.5
            val y = Stats.yearFeelsLike(age)
            col.addView(a.infoCard("🎂 Your felt age (a theory)", listOf(
                "Age" to "${age.toInt()}",
                "This year feels like" to if (age > 10) "${y.toInt()} days felt at age 10" else "a long year",
                "Felt share of an 80-year life" to "${(Stats.feltLifeShare(age) * 100).toInt()} %",
                "How to stretch time" to "New places, new skills, fewer copy-paste days: novelty makes memories, and memories make time feel long."
            )))
        } else col.addView(a.note("Add your birth year in Settings to see your 'felt age'."))

        col.addView(science())
        return sv
    }

    private fun dayKey(ms: Long): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = ms
        return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR)
    }

    private fun science(): View {
        val c = a.card()
        c.addView(a.label("🔬 The science behind Kaal", 15f, C.ACCENT, true))
        c.addView(a.label(
            "• Attention: the more you watch time, the longer it feels (the 'watched pot'). Absorbed in something, you stop counting and time flies.\n" +
                "• Emotion: fear and excitement speed up the inner clock; boredom makes every minute heavy.\n" +
                "• Memory: looking back, a week full of new things feels LONG, while a week of routine shrinks to nothing (the 'holiday paradox').\n" +
                "• Age: each year is a smaller part of the life you've lived, so years seem to speed up (Janet's idea).\n\n" +
                "Kaal measures the moment-to-moment feeling. Ratios are averaged geometrically, so 2× slow and 2× fast balance out.", 13f, C.SUB))
        return c
    }

    @Suppress("unused")
    private fun l(v: Double) = log2(v)
}
