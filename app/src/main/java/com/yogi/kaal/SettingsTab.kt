package com.yogi.kaal

import android.content.Intent
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Chime hours and frequency, your birth year, export and reset. */
class SettingsTab(private val a: MainActivity) {

    fun build(): View {
        val (sv, col) = a.page()
        col.addView(a.header("Settings", "Make Kaal fit your day"))

        val c = a.card(C.CARD2)
        c.addView(a.label("🔔 Chimes", 15f, C.ACCENT, true))
        c.addView(a.resultRow("Status", if (Chimes.enabled) "On" else "Off", if (Chimes.enabled) C.GREEN else C.SUB))
        c.addView(a.fieldLabel("Ring only between"))
        val hours = (0..23).map { "$it:00" }
        val row = a.hbox()
        row.addView(a.picker(hours, Chimes.wake) { v ->
            if (v >= Chimes.sleep) { a.toast("Start must be before the end"); a.show(3); return@picker }
            Store.setInt("wake", v); Chimes.schedule(a)
        }.lin(0, WRAP, 1f, r = a.dp(6)))
        row.addView(a.picker(hours, Chimes.sleep) { v ->
            if (v <= Chimes.wake) { a.toast("End must be after the start"); a.show(3); return@picker }
            Store.setInt("sleep", v); Chimes.schedule(a)
        }.lin(0, WRAP, 1f))
        c.addView(row)
        c.addView(a.fieldLabel("How often"))
        val freqs = listOf(Triple("Often (every 20–60 min)", 20, 60), Triple("Normal (every 45–150 min)", 45, 150),
            Triple("Rare (every 2–4 h)", 120, 240))
        val cur = freqs.indexOfFirst { it.second == Chimes.minGap && it.third == Chimes.maxGap }.let { if (it < 0) 1 else it }
        c.addView(a.picker(freqs.map { it.first }, cur) { i ->
            Store.setInt("gap_min", freqs[i].second); Store.setInt("gap_max", freqs[i].third); Chimes.schedule(a)
        })
        c.addView(a.label("Random gaps matter: if chimes were regular, you'd learn the rhythm instead of feeling time.", 12f, C.SUB).lin(t = a.dp(6)))
        c.addView(a.pill("🔔 Ring a test chime now", C.KEY_OP) {
            a.askNotify()
            Chimes.ring(a)
            a.toast("Check the notification")
        }.lin(t = a.dp(10)))
        col.addView(c)

        val b = a.card()
        b.addView(a.label("🎂 Birth year (optional)", 15f, C.ACCENT, true))
        b.addView(a.label("Only used for the 'felt age' card. Stays on this phone.", 12f, C.SUB))
        val years = listOf("Not set") + (2020 downTo 1930).map { it.toString() }
        val by = Store.int("birth_year", 0)
        b.addView(a.picker(years, if (by == 0) 0 else years.indexOf(by.toString()).coerceAtLeast(0)) { i ->
            Store.setInt("birth_year", if (i == 0) 0 else years[i].toInt())
        })
        col.addView(b)

        val d = a.card()
        d.addView(a.label("📦 Your data", 15f, C.ACCENT, true))
        val n = Data.answers().size
        d.addView(a.resultRow("Chime answers", n.toString()))
        d.addView(a.resultRow("Game results", Data.games().size.toString()))
        val r2 = a.hbox()
        r2.addView(a.pill("📤 Export CSV", C.KEY_OP) { export() }.lin(0, WRAP, 1f, r = a.dp(6)))
        r2.addView(a.pill("🗑 Reset", C.KEY_OP) {
            AlertDialog.Builder(a).setTitle("Delete all Kaal data?")
                .setMessage("Your $n answers and all game results will be deleted. This can't be undone.")
                .setPositiveButton("Delete") { _, _ ->
                    for (k in listOf("answers", "games", "tempo")) Store.setList(k, emptyList())
                    Data.anchor = 0; Data.pending = 0; Data.missed = 0
                    a.toast("Deleted"); a.show(3)
                }.setNegativeButton("Cancel", null).show()
        }.lin(0, WRAP, 1f))
        d.addView(r2.lin(t = a.dp(8)))
        col.addView(d)

        col.addView(a.note("Yogi Kaal works offline. No account, no ads, no internet permission: your time stays yours."))
        return sv
    }

    private fun export() {
        val f = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val sb = StringBuilder("chime_time,previous_chime,real_min,felt_min,ratio,mood,pace,absorbed,activities\n")
        for (x in Data.answers().reversed()) {
            sb.append("${f.format(Date(x.chime))},${f.format(Date(x.prev))},${"%.1f".format(Locale.US, x.realMin)},${"%.1f".format(Locale.US, x.feltMin)}," +
                "${"%.3f".format(Locale.US, x.ratio)},${x.mood},${x.pace},${x.absorbed},\"${x.tags.joinToString("; ")}\"\n")
        }
        sb.append("\ngame_time,game,target_s,result_s,speed\n")
        for (g in Data.games().reversed()) sb.append("${f.format(Date(g.at))},${g.type},${g.target},${g.result},${"%.3f".format(Locale.US, g.speed)}\n")
        try {
            a.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_TEXT, sb.toString())
                .putExtra(Intent.EXTRA_SUBJECT, "Yogi Kaal data"), "Export"))
        } catch (_: Exception) { a.toast("Nothing to share with") }
    }

    @Suppress("unused")
    private fun spacer(): View = View(a).also { it.layoutParams = LinearLayout.LayoutParams(MATCH, a.dp(8)) }
}
