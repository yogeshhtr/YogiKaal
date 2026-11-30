package com.yogi.kaal

import android.annotation.SuppressLint
import android.media.AudioManager
import android.media.ToneGenerator
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import java.util.Random
import kotlin.math.sin

/** Four short games that measure your inner clock: its speed, its steadiness and its tempo. */
class TrainTab(private val a: MainActivity) {
    private val rnd = Random()

    fun build(): View {
        val (sv, col) = a.page()
        col.addView(a.header("Train", "Test the clock inside your head"))
        val games = Data.games()
        val speed = Stats.innerSpeed(games)
        val err = Stats.innerError(games)
        val bpm = Data.taps().takeLast(10).let { if (it.isEmpty()) Double.NaN else it.average() }

        val sum = a.card(C.CARD2)
        sum.addView(a.label("🧠 Your inner clock", 15f, C.ACCENT, true))
        if (speed.isNaN()) sum.addView(a.label("Play Hold or Guess a few times and Kaal will measure how fast your inner clock ticks.", 14f, C.TEXT))
        else {
            val pct = (speed - 1) * 100
            sum.addView(a.label(when {
                pct > 8 -> "Runs ${pct.toInt()}% FAST ⏩"
                pct < -8 -> "Runs ${(-pct).toInt()}% SLOW ⏪"
                else -> "Runs right on time ⚖️"
            }, 26f, C.TEXT, true))
            sum.addView(a.label(when {
                pct > 8 -> "Your head counts seconds quicker than the clock: you stop early and waiting feels long."
                pct < -8 -> "Your head counts slowly: you hold on too long and time slips away unnoticed."
                else -> "Your sense of seconds matches the clock well."
            }, 13f, C.SUB))
            sum.addView(a.resultRow("Typical error", if (err.isNaN()) "—" else "± ${err.toInt()} %"))
        }
        if (!bpm.isNaN()) sum.addView(a.resultRow("Your natural tempo", "${bpm.toInt()} beats/min" + when {
            bpm < 80 -> " (calm, slow)"
            bpm > 130 -> " (quick)"
            else -> ""
        }))
        sum.addView(a.resultRow("Games played", games.size.toString()))
        col.addView(sum)

        col.addView(a.section("GAMES"))
        col.addView(gameCard("✋", "Hold", "Hold the circle for exactly N seconds. No counting aloud!") { hold() })
        col.addView(gameCard("🔊", "Copy the sound", "Hear a tone, then hold for the same length.") { copy() })
        col.addView(gameCard("🫧", "How long was that?", "Watch the bubble, then guess how many seconds it lasted.") { guess() })
        col.addView(gameCard("🥁", "Your tempo", "Tap at whatever speed feels natural. Find your personal beat.") { tempo() })

        if (games.isNotEmpty()) {
            col.addView(a.section("RECENT RESULTS"))
            val c = a.card()
            for (g in games.take(12)) {
                val name = when (g.type) { "hold" -> "✋ Hold"; "copy" -> "🔊 Copy"; "guess" -> "🫧 Guess"; else -> g.type }
                val txt = when (g.type) {
                    "guess" -> "${sec(g.target)} → you said ${sec(g.result)}"
                    else -> "${sec(g.target)} → you held ${sec(g.result)}"
                }
                c.addView(a.resultRow("$name  $txt", Stats.x(g.speed), if (kotlin.math.abs(g.speed - 1) < 0.1) C.GREEN else C.TEXT))
            }
            col.addView(c)
        }
        col.addView(a.note("Science: most people's inner clock speeds up with caffeine, fever, stress and excitement, and slows when tired or calm. Try the games at different times of day."))
        return sv
    }

    private fun sec(v: Double) = String.format(Locale.US, if (v < 10) "%.1f s" else "%.0f s", v)

    private fun gameCard(icon: String, name: String, sub: String, open: () -> Unit): View {
        val c = a.card()
        val r = a.hbox()
        r.addView(a.label(icon, 28f).lin(WRAP, WRAP, r = a.dp(14)))
        val t = a.vbox()
        t.addView(a.label(name, 17f, C.TEXT, true))
        t.addView(a.label(sub, 13f, C.SUB))
        r.addView(t.lin(0, WRAP, 1f))
        c.addView(r)
        c.setOnClickListener { c.tick(); open() }
        return c
    }

    private fun page(title: String): Pair<ScrollView, LinearLayout> {
        val (sv, col) = a.page()
        val head = a.hbox()
        head.setPadding(a.dp(10), a.dp(10), a.dp(10), 0)
        val bk = a.label("←", 24f, C.ACCENT, true)
        bk.setPadding(a.dp(10), a.dp(2), a.dp(14), a.dp(2))
        bk.setOnClickListener { a.show(1) }
        head.addView(bk)
        head.addView(a.label(title, 22f, C.TEXT, true))
        col.addView(head)
        a.openSub(sv) { a.show(1) }
        return sv to col
    }

    /** A big round pad you press and hold. */
    private fun pad(text: String): TextView {
        val p = a.label(text, 20f, C.BG, true)
        p.gravity = Gravity.CENTER
        p.background = rounded(C.ACCENT, a.dpf(130f))
        return p
    }

    private fun result(box: LinearLayout, title: String, speed: Double, detail: String) {
        box.removeAllViews()
        val c = a.card(C.CARD2)
        c.gravity = Gravity.CENTER_HORIZONTAL
        val pct = (speed - 1) * 100
        val t = a.label(title, 22f, C.TEXT, true)
        t.gravity = Gravity.CENTER
        c.addView(t, LinearLayout.LayoutParams(MATCH, WRAP))
        val v = a.label(when {
            kotlin.math.abs(pct) < 3 -> "🎯 Almost perfect!"
            pct > 0 -> "Your clock ran ${String.format(Locale.US, "%.0f", pct)}% fast"
            else -> "Your clock ran ${String.format(Locale.US, "%.0f", -pct)}% slow"
        }, 17f, if (kotlin.math.abs(pct) < 8) C.GREEN else C.ACCENT, true)
        v.gravity = Gravity.CENTER
        c.addView(v, LinearLayout.LayoutParams(MATCH, WRAP))
        val d = a.label(detail, 13f, C.SUB)
        d.gravity = Gravity.CENTER
        c.addView(d, LinearLayout.LayoutParams(MATCH, WRAP))
        box.addView(c)
    }

    // ------------------------------------------------------------ hold

    @SuppressLint("ClickableViewAccessibility")
    private fun hold() {
        val (_, col) = page("✋ Hold")
        val targets = doubleArrayOf(5.0, 10.0, 15.0, 20.0, 30.0, 45.0, 60.0)
        var target = targets[rnd.nextInt(targets.size)]
        val ask = a.label("", 18f, C.TEXT, true)
        ask.gravity = Gravity.CENTER
        ask.setPadding(a.dp(20), a.dp(10), a.dp(20), a.dp(10))
        col.addView(ask, LinearLayout.LayoutParams(MATCH, WRAP))
        col.addView(a.note("Press and hold the circle. Let go when you think the time is up. The screen won't help you!"))
        val p = pad("HOLD")
        val box = a.vbox()
        fun setAsk() { ask.text = "Hold for exactly ${target.toInt()} seconds" }
        setAsk()
        var t0 = 0L
        p.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { t0 = e.eventTime; p.text = "…"; p.alpha = 0.6f; v.parent?.requestDisallowInterceptTouchEvent(true) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    p.alpha = 1f
                    p.text = "HOLD"
                    val held = (e.eventTime - t0) / 1000.0
                    if (held >= 0.5 && t0 > 0) {
                        val g = Game(System.currentTimeMillis(), "hold", target, held)
                        Data.addGame(g)
                        result(box, "You held ${sec(held)} for ${target.toInt()} s", g.speed,
                            if (g.speed > 1) "You let go early: your inner seconds were short." else "You held on too long: your inner seconds were long.")
                        target = targets[rnd.nextInt(targets.size)]
                        setAsk()
                    }
                    t0 = 0L
                }
            }
            true
        }
        col.addView(p, LinearLayout.LayoutParams(a.dp(240), a.dp(240)).also { it.gravity = Gravity.CENTER_HORIZONTAL; it.setMargins(0, a.dp(16), 0, a.dp(16)) })
        col.addView(box)
    }

    // ------------------------------------------------------------ copy

    @SuppressLint("ClickableViewAccessibility")
    private fun copy() {
        val (_, col) = page("🔊 Copy the sound")
        col.addView(a.note("Tap Play and listen. When the tone stops, press and hold the circle for the same length of time. Turn the volume up."))
        var heard = 0.0
        var ready = false
        val box = a.vbox()
        val p = pad("▶ PLAY")
        var tone: ToneGenerator? = null
        var t0 = 0L
        p.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    if (!ready) {
                        heard = 2.0 + rnd.nextInt(110) / 10.0
                        p.text = "🔊 listen…"
                        p.alpha = 0.6f
                        box.removeAllViews()
                        try {
                            tone?.release()
                            tone = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
                            tone?.startTone(ToneGenerator.TONE_DTMF_5, (heard * 1000).toInt())
                        } catch (_: Exception) { a.toast("Can't play sound on this phone") }
                        a.handler.postDelayed({
                            ready = true
                            p.alpha = 1f
                            p.text = "HOLD\nsame length"
                        }, (heard * 1000).toLong() + 250)
                    } else {
                        t0 = e.eventTime
                        p.text = "…"
                        p.alpha = 0.6f
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (ready && t0 > 0) {
                        val held = (e.eventTime - t0) / 1000.0
                        if (held >= 0.3) {
                            val g = Game(System.currentTimeMillis(), "copy", heard, held)
                            Data.addGame(g)
                            result(box, "Tone ${sec(heard)} · you held ${sec(held)}", g.speed, "This tests your memory for time, not just counting.")
                            ready = false
                            p.alpha = 1f
                            p.text = "▶ PLAY"
                        }
                        t0 = 0L
                    }
                }
            }
            true
        }
        col.addView(p, LinearLayout.LayoutParams(a.dp(240), a.dp(240)).also { it.gravity = Gravity.CENTER_HORIZONTAL; it.setMargins(0, a.dp(16), 0, a.dp(16)) })
        col.addView(box)
        a.onLeave = { try { tone?.release() } catch (_: Exception) {} }
    }

    // ------------------------------------------------------------ guess

    private fun guess() {
        val (_, col) = page("🫧 How long was that?")
        col.addView(a.note("Tap Start and simply watch the bubble breathe. Don't count! When it disappears, guess how long it was there."))
        val bubble = pad("")
        bubble.background = rounded(C.ACCENT2, a.dpf(130f))
        bubble.visibility = View.INVISIBLE
        col.addView(bubble, LinearLayout.LayoutParams(a.dp(200), a.dp(200)).also { it.gravity = Gravity.CENTER_HORIZONTAL; it.setMargins(0, a.dp(16), 0, a.dp(16)) })
        val dial = DialView(a, 60.0, 180.0, "s")
        val answer = a.vbox()
        val box = a.vbox()
        var real = 0.0
        var start = 0L
        val startBtn = a.pill("▶ Start") {}
        startBtn.setOnClickListener {
            real = 4.0 + rnd.nextInt(370) / 10.0
            start = System.nanoTime()
            startBtn.visibility = View.GONE
            answer.visibility = View.GONE
            box.removeAllViews()
            bubble.visibility = View.VISIBLE
            a.ticker = {
                val t = (System.nanoTime() - start) / 1e9
                val s = 0.85f + 0.15f * sin(t * 1.3).toFloat()
                bubble.scaleX = s
                bubble.scaleY = s
                if (t >= real) {
                    a.ticker = null
                    bubble.visibility = View.INVISIBLE
                    dial.value = 0.0
                    answer.visibility = View.VISIBLE
                }
            }
        }
        col.addView(startBtn.lin(l = a.dp(16), r = a.dp(16)))
        answer.addView(a.label("How many seconds was the bubble there?", 16f, C.TEXT, true).also { it.gravity = Gravity.CENTER }, LinearLayout.LayoutParams(MATCH, WRAP))
        answer.addView(dial, LinearLayout.LayoutParams(MATCH, a.dp(260)))
        val adj = a.hbox()
        adj.gravity = Gravity.CENTER
        for ((lab, d) in listOf("−5" to -5.0, "−1" to -1.0, "+1" to 1.0, "+5" to 5.0)) adj.addView(a.chip(lab, false) { dial.value = dial.value + d })
        answer.addView(adj)
        answer.addView(a.pill("✓ That long") {
            if (dial.value < 1) { a.toast("Turn the dial"); return@pill }
            val g = Game(System.currentTimeMillis(), "guess", real, dial.value)
            Data.addGame(g)
            result(box, "It was ${sec(real)} · you said ${sec(dial.value)}", g.speed,
                if (g.speed > 1) "You overestimated: watching and waiting makes time feel longer." else "You underestimated: time slipped by.")
            answer.visibility = View.GONE
            startBtn.visibility = View.VISIBLE
            startBtn.text = "▶ Again"
        }.lin(l = a.dp(16), t = a.dp(8), r = a.dp(16)))
        answer.visibility = View.GONE
        col.addView(answer)
        col.addView(box)
    }

    // ------------------------------------------------------------ tempo

    @SuppressLint("ClickableViewAccessibility")
    private fun tempo() {
        val (_, col) = page("🥁 Your tempo")
        col.addView(a.note("Tap the circle 20 times at a speed that feels natural and comfortable, like a slow walk. Don't try to be fast."))
        val p = pad("TAP\n0 / 20")
        val box = a.vbox()
        val taps = ArrayList<Long>()
        p.setOnTouchListener { v, e ->
            if (e.actionMasked == MotionEvent.ACTION_DOWN) {
                v.parent?.requestDisallowInterceptTouchEvent(true)
                v.tick()
                taps.add(e.eventTime)
                p.text = "TAP\n${taps.size} / 20"
                if (taps.size >= 21) {
                    val (bpm, cv) = Stats.tempo(taps)
                    Store.push("tempo", bpm.toString(), 100)
                    box.removeAllViews()
                    val c = a.card(C.CARD2)
                    c.addView(a.label("${bpm.toInt()} beats per minute", 24f, C.ACCENT, true))
                    c.addView(a.label("Steadiness: ${String.format(Locale.US, "%.0f", 100 - cv.coerceAtMost(100.0))} / 100", 15f, C.TEXT))
                    c.addView(a.label(when {
                        bpm < 70 -> "A slow, calm natural beat. Slow-tempo people often find waiting easier."
                        bpm > 140 -> "A fast natural beat. Fast-tempo people often feel time dragging when things are slow."
                        else -> "Around the typical human tempo (about 100 beats per minute, ~600 ms per tap)."
                    }, 13f, C.SUB))
                    box.addView(c)
                    taps.clear()
                    p.text = "TAP\n0 / 20"
                }
            }
            true
        }
        col.addView(p, LinearLayout.LayoutParams(a.dp(240), a.dp(240)).also { it.gravity = Gravity.CENTER_HORIZONTAL; it.setMargins(0, a.dp(16), 0, a.dp(16)) })
        col.addView(box)
    }
}
