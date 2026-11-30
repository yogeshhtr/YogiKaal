package com.yogi.kaal

import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar

/** The dual clock, today's felt length, and the chime question. */
class NowTab(private val a: MainActivity) {

    private fun dayStart(now: Long = System.currentTimeMillis()): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = now
        c.set(Calendar.HOUR_OF_DAY, 0); c.set(Calendar.MINUTE, 0); c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun build(): View {
        Data.expireStale()
        return if (Data.pending != 0L) question() else home()
    }

    // ------------------------------------------------------------ home

    private fun home(): View {
        val (sv, col) = a.page()
        col.addView(a.header("Kaal", "Your clock measures time. This one measures how it feels."))
        val all = Data.answers()
        val today = all.filter { it.chime >= dayStart() }
        val todayF = if (today.isNotEmpty()) Stats.factor(today) else if (all.isNotEmpty()) Stats.factor(all) else 1.0

        // dual clock
        val clockCard = a.card(C.CARD2)
        val clock = KaalClockView(a)
        clock.factor = todayF
        // the felt clock starts drifting from your waking hour
        val wakeToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, Chimes.wake); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        clock.dayStart = if (System.currentTimeMillis() > wakeToday) wakeToday else System.currentTimeMillis()
        clockCard.addView(clock, LinearLayout.LayoutParams(MATCH, a.dp(250)))
        val legend = a.label("", 14f, C.TEXT)
        legend.gravity = Gravity.CENTER
        clockCard.addView(legend, LinearLayout.LayoutParams(MATCH, WRAP).also { it.setMargins(0, a.dp(8), 0, 0) })
        col.addView(clockCard)
        fun fmt(msOfDay: Long): String {
            val m = ((msOfDay / 60000) % 1440).toInt()
            return String.format(java.util.Locale.US, "%d:%02d", m / 60, m % 60)
        }
        a.ticker = {
            clock.invalidate()
            val c = Calendar.getInstance()
            val real = (c.get(Calendar.HOUR_OF_DAY) * 3600L + c.get(Calendar.MINUTE) * 60L) * 1000L
            legend.text = "🟡 Real ${fmt(real)}    🟣 Felt ${fmt(clock.feltNow())}\n" +
                (if (all.isEmpty()) "The violet clock will start drifting once you answer chimes." else
                    "Since ${Chimes.wake}:00 your day runs at ${Stats.x(todayF)}: time ${Stats.word(todayF)} ${Stats.emoji(todayF)}")
        }

        // today
        if (today.isNotEmpty()) {
            val (felt, real) = Stats.day(all, dayStart())
            col.addView(a.infoCard("Today", listOf(
                "Chimes answered" to today.size.toString(),
                "Measured stretch" to Stats.hm(real),
                "It felt like" to "${Stats.hm(felt)}  ${Stats.emoji(felt / real)}",
                "Time today" to Stats.word(felt / real),
                "Best guess" to today.minByOrNull { kotlin.math.abs(it.log) }?.let { "${Stats.hm(it.feltMin)} for ${Stats.hm(it.realMin)}" }.orEmpty()
            ), "📅"))
        }

        // chime status
        val st = a.card()
        val on = Chimes.enabled
        st.addView(a.label(if (on) "🔔 Chimes are ON" else "🔕 Chimes are off", 17f, if (on) C.ACCENT else C.SUB, true))
        st.addView(a.label(
            if (on) "A chime rings at random between ${Chimes.wake}:00 and ${Chimes.sleep}:00, every ${Chimes.minGap}–${Chimes.maxGap} min. " +
                "When it rings, don't look at any clock: tap it and guess how long since the last one."
            else "Turn chimes on and Kaal will ring at random moments to learn how your time feels.", 13f, C.SUB))
        if (!a.canNotify()) st.addView(a.label("⚠️ Notifications are blocked: chimes can't ring. Tap to allow.", 13f, C.ORANGE).also { it.setOnClickListener { a.askNotify() } })
        val row = a.hbox()
        row.addView(a.pill(if (on) "Turn off" else "🔔 Turn chimes on", if (on) C.KEY_OP else C.ACCENT) {
            Store.setBool("on", !on)
            if (!on) a.askNotify()
            Chimes.schedule(a)
            a.show(0)
        }.lin(0, WRAP, 1f, r = a.dp(6)))
        row.addView(a.pill("▶ Start chain now", C.KEY_OP) {
            Data.anchor = System.currentTimeMillis()
            Data.pending = 0
            if (!Chimes.enabled) { Store.setBool("on", true); a.askNotify() }
            Chimes.schedule(a)
            a.toast("Chain started. Forget about the time now… ⏳")
            a.show(0)
        }.lin(0, WRAP, 1f))
        st.addView(row.lin(t = a.dp(10)))
        col.addView(st)

        if (all.size in 1..2) col.addView(a.note("After 3 chimes Insights starts showing what makes your time fly or drag."))
        if (all.isEmpty()) {
            col.addView(a.section("HOW IT WORKS"))
            col.addView(a.note(
                "1. Turn chimes on. Kaal rings 6–12 times a day at random.\n" +
                    "2. When it rings, without looking at a clock, turn the dial: how long since the last chime?\n" +
                    "3. Tag what you were doing and how you felt.\n" +
                    "4. Kaal compares your guess with the real gap. Over days it learns what makes YOUR time fly or drag, " +
                    "which hours stretch, and how long your days really feel.\n\n" +
                    "Meanwhile, train your inner clock on the Train tab."))
        }
        return sv
    }

    // ------------------------------------------------------------ the question

    private fun question(): View {
        a.hideClock(true)
        a.questionOpen = true
        val (sv, col) = a.page()
        val first = Data.pendingStartsChain()
        col.addView(a.header("🔔 The chime rang", if (first) "This one starts today's chain" else "Don't look at any clock!"))
        if (first) {
            val c = a.card(C.CARD2)
            c.addView(a.label("This chime is the starting point. At the next chime Kaal will ask how long the gap felt.\n\nNow forget about time and carry on with your day. 🌿", 15f, C.TEXT))
            col.addView(c)
            col.addView(a.pill("OK, chain started") {
                Data.anchor = Data.pending
                Data.pending = 0
                Chimes.clearNote(a)
                a.show(0)
            }.lin(l = a.dp(16), t = a.dp(12), r = a.dp(16)))
            return sv
        }

        val q = a.card(C.CARD2)
        q.addView(a.label("How long since the previous chime?", 17f, C.TEXT, true))
        q.addView(a.label("Go with your feeling. Turn the ring clockwise.", 13f, C.SUB))
        val dial = DialView(a, 60.0, 600.0, "min")
        dial.value = Store.int("last_guess", 60).toDouble()
        q.addView(dial, LinearLayout.LayoutParams(MATCH, a.dp(270)))
        val adj = a.hbox()
        adj.gravity = Gravity.CENTER
        for ((lab, d) in listOf("−10" to -10.0, "−1" to -1.0, "+1" to 1.0, "+10" to 10.0)) {
            adj.addView(a.chip(lab, false) { dial.value = dial.value + d })
        }
        q.addView(adj)
        col.addView(q)

        // what were you doing
        col.addView(a.section("WHAT WERE YOU DOING? (tap all that fit)"))
        val chosen = LinkedHashSet<String>()
        val custom = Store.list("custom_tags")
        val tagBox = a.vbox()
        tagBox.setPadding(a.dp(14), 0, a.dp(14), 0)
        fun drawTags() {
            tagBox.removeAllViews()
            var r = a.hbox()
            var w = 0
            for (t in Stats.TAGS + custom + "＋ Add") {
                if (w >= 3) { tagBox.addView(r); r = a.hbox(); w = 0 }
                r.addView(a.chip(t, t in chosen) {
                    if (t == "＋ Add") {
                        val e = a.input("New activity (e.g. 🎸 Guitar)")
                        androidx.appcompat.app.AlertDialog.Builder(a).setTitle("Add an activity").setView(a.padded(e))
                            .setPositiveButton("Add") { _, _ ->
                                val s = e.text.toString().trim()
                                if (s.isNotEmpty() && s !in custom) { custom.add(s); Store.setList("custom_tags", custom); chosen.add(s) }
                                drawTags()
                            }.setNegativeButton("Cancel", null).show()
                    } else {
                        if (t in chosen) chosen.remove(t) else chosen.add(t)
                        drawTags()
                    }
                })
                w++
            }
            tagBox.addView(r)
        }
        drawTags()
        col.addView(tagBox)

        col.addView(a.section("HOW DID YOU FEEL?"))
        var mood = 0
        val moodRow = a.hbox()
        moodRow.setPadding(a.dp(14), 0, a.dp(14), 0)
        fun drawMood() {
            moodRow.removeAllViews()
            Stats.MOODS.forEachIndexed { i, m -> moodRow.addView(a.chip(m.substringBefore(' '), mood == i + 1) { mood = i + 1; drawMood() }) }
        }
        drawMood()
        col.addView(moodRow)

        var pace = -1
        val paceRow = a.hbox()
        paceRow.setPadding(a.dp(14), 0, a.dp(14), 0)
        fun drawPace() {
            paceRow.removeAllViews()
            Stats.PACES.forEachIndexed { i, p -> paceRow.addView(a.chip(p, pace == i) { pace = i; drawPace() }) }
        }
        drawPace()
        col.addView(a.hscroll(paceRow))

        var absorbed = false
        var glanced = false
        val flags = a.hbox()
        flags.setPadding(a.dp(14), 0, a.dp(14), 0)
        fun drawFlags() {
            flags.removeAllViews()
            flags.addView(a.chip("🌊 I was lost in it", absorbed) { absorbed = !absorbed; drawFlags() })
            flags.addView(a.chip("👀 I saw a clock", glanced) { glanced = !glanced; drawFlags() })
        }
        drawFlags()
        col.addView(a.hscroll(flags))

        val result = a.vbox()
        val save = a.pill("✓ Reveal the real time") {}
        save.setOnClickListener {
            val p = Data.pending
            if (p == 0L) { a.show(0); return@setOnClickListener }
            if (mood == 0) { a.toast("Pick how you felt"); return@setOnClickListener }
            if (dial.value < 1) { a.toast("Turn the dial to your guess"); return@setOnClickListener }
            val ans = Answer(p, Data.anchor, dial.value, chosen.toList(), mood, if (pace < 0) 1 else pace, absorbed)
            if (!glanced) Data.addAnswer(ans)
            Store.setInt("last_guess", dial.value.toInt())
            Data.anchor = p
            Data.pending = 0
            Chimes.clearNote(a)
            a.hideClock(false)
            save.visibility = View.GONE
            reveal(result, ans, glanced)
        }
        col.addView(save.lin(l = a.dp(16), t = a.dp(14), r = a.dp(16), b = a.dp(6)))
        col.addView(result)
        col.addView(a.pill("Skip this chime", C.KEY_OP) {
            Data.anchor = Data.pending
            Data.pending = 0
            Chimes.clearNote(a)
            a.show(0)
        }.lin(l = a.dp(16), t = a.dp(6), r = a.dp(16), b = a.dp(12)))
        a.onLeave = { a.hideClock(false) }
        return sv
    }

    private fun reveal(box: LinearLayout, ans: Answer, glanced: Boolean) {
        val f = ans.ratio
        val c = a.card(C.CARD2)
        c.gravity = Gravity.CENTER_HORIZONTAL
        val e = a.label(Stats.emoji(f), 48f)
        e.gravity = Gravity.CENTER
        c.addView(e, LinearLayout.LayoutParams(MATCH, WRAP))
        val t = a.label("You felt ${Stats.hm(ans.feltMin)}\nIt was really ${Stats.hm(ans.realMin)}", 20f, C.TEXT, true)
        t.gravity = Gravity.CENTER
        c.addView(t, LinearLayout.LayoutParams(MATCH, WRAP))
        val w = a.label("Time ${Stats.word(f)} · ${Stats.x(f)}", 16f, if (f < 0.85) C.TEAL else if (f > 1.18) C.ORANGE else C.ACCENT, true)
        w.gravity = Gravity.CENTER
        c.addView(w, LinearLayout.LayoutParams(MATCH, WRAP).also { it.setMargins(0, a.dp(6), 0, 0) })
        val line = when {
            glanced -> "Not counted, because you saw a clock. Thanks for being honest!"
            f < 0.6 && ans.absorbed -> "Deep flow: your mind stopped counting. That's the good kind of fast."
            f < 0.6 && ans.mood <= 2 -> "Fast but not happy: a 'time thief'? Insights will watch for it."
            f > 1.6 && ans.pace == 0 -> "Boredom stretches time: an empty mind keeps checking the clock."
            f > 1.6 -> "A long-feeling stretch. New or hard experiences make memories that feel longer."
            f in 0.9..1.1 -> "Spot on! Your inner clock was in tune."
            else -> "Saved. Every answer sharpens your time map."
        }
        val l = a.label(line, 14f, C.SUB)
        l.gravity = Gravity.CENTER
        c.addView(l, LinearLayout.LayoutParams(MATCH, WRAP).also { it.setMargins(0, a.dp(8), 0, 0) })
        box.addView(c)
        box.addView(a.pill("Done") { a.show(0) }.lin(l = a.dp(16), t = a.dp(8), r = a.dp(16)))
    }

    @Suppress("unused")
    private fun tv(s: String): TextView = a.label(s)
}
