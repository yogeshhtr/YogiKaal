package com.yogi.kaal

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar
import java.util.Random

/** Saved data: answers, games and the chime chain. */
object Data {
    fun answers(): List<Answer> = Store.list("answers").mapNotNull { Answer.decode(it) }
    fun addAnswer(a: Answer) = Store.push("answers", a.encode(), 5000)
    fun games(): List<Game> = Store.list("games").mapNotNull { Game.decode(it) }
    fun addGame(g: Game) = Store.push("games", g.encode(), 2000)
    fun taps(): List<Double> = Store.list("tempo").mapNotNull { it.toDoubleOrNull() }

    /** The chime waiting for an answer (0 = none). */
    var pending: Long
        get() = Store.str("pending", "0").toLongOrNull() ?: 0L
        set(v) = Store.setStr("pending", v.toString())

    /** The last chime you answered: the start of the gap you're asked about. */
    var anchor: Long
        get() = Store.str("anchor", "0").toLongOrNull() ?: 0L
        set(v) = Store.setStr("anchor", v.toString())

    var missed: Int
        get() = Store.int("missed")
        set(v) = Store.setInt("missed", v)

    /** A chime more than 30 min old is too stale to answer honestly. */
    const val ANSWER_WINDOW = 30 * 60_000L

    /** A gap over 8 h (overnight) starts a new chain instead of asking. */
    const val CHAIN_BREAK = 8 * 3_600_000L

    /** Is the waiting chime the first of a chain (nothing to compare with)? */
    fun pendingStartsChain(): Boolean {
        val p = pending
        val a = anchor
        return a == 0L || p - a > CHAIN_BREAK || p <= a
    }

    /** Drops a pending chime that waited too long. */
    fun expireStale(now: Long = System.currentTimeMillis()) {
        val p = pending
        if (p != 0L && now - p > ANSWER_WINDOW) {
            pending = 0
            missed = missed + 1
        }
    }
}

object Chimes {
    const val CHANNEL = "chime"
    private const val NOTE_ID = 42

    val enabled get() = Store.bool("on", false)
    val wake get() = Store.int("wake", 8)
    val sleep get() = Store.int("sleep", 22)
    val minGap get() = Store.int("gap_min", 45)
    val maxGap get() = Store.int("gap_max", 150)

    /**
     * When the next chime rings: a random gap, but only inside waking hours.
     * Pure, so it is unit-tested.
     */
    fun nextTime(now: Long, wake: Int, sleep: Int, minGap: Int, maxGap: Int, rnd: Random, cal: Calendar = Calendar.getInstance()): Long {
        val lo = minOf(minGap, maxGap).coerceAtLeast(5)
        val hi = maxOf(minGap, maxGap).coerceAtLeast(lo + 1)
        val t = now + (lo + rnd.nextInt(hi - lo + 1)) * 60_000L
        cal.timeInMillis = t
        val h = cal.get(Calendar.HOUR_OF_DAY)
        if (h in wake until sleep) return t
        // move to the next morning (or this morning, if it's before waking time)
        cal.timeInMillis = now
        if (cal.get(Calendar.HOUR_OF_DAY) >= wake) cal.add(Calendar.DAY_OF_YEAR, 1)
        cal.set(Calendar.HOUR_OF_DAY, wake)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis + (10 + rnd.nextInt(50)) * 60_000L
    }

    private fun pi(c: Context): PendingIntent =
        PendingIntent.getBroadcast(c, 1, Intent(c, ChimeReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun schedule(c: Context) {
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        if (!enabled) { am.cancel(pi(c)); Store.setStr("next", "0"); return }
        val t = nextTime(System.currentTimeMillis(), wake, sleep, minGap, maxGap, Random())
        Store.setStr("next", t.toString())
        // inexact is fine: the real ring time is recorded when it rings
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi(c))
    }

    fun channel(c: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Kaal chimes", NotificationManager.IMPORTANCE_HIGH)
            ch.description = "Random moments asking how long the last gap felt"
            ch.enableVibration(true)
            (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
    }

    /** The chime rings: remember when, ask the question, plan the next one. */
    fun ring(c: Context) {
        val now = System.currentTimeMillis()
        if (Data.pending != 0L) Data.missed = Data.missed + 1
        Data.pending = now
        Store.setInt("chimes", Store.int("chimes") + 1)
        val first = Data.pendingStartsChain()
        channel(c)
        val open = PendingIntent.getActivity(c, 2, Intent(c, MainActivity::class.java).putExtra("answer", true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(if (first) "⏳ Kaal chain starts" else "⏳ How long did that feel?")
            .setContentText(if (first) "Tap to start today's time chain." else "Don't look at a clock! Tap and guess the time since the last chime.")
            .setShowWhen(false)           // the notification must not reveal the time
            .setAutoCancel(true)
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setTimeoutAfter(Data.ANSWER_WINDOW)
            .build()
        try { NotificationManagerCompat.from(c).notify(NOTE_ID, n) } catch (_: SecurityException) {}
        schedule(c)
    }

    fun clearNote(c: Context) {
        NotificationManagerCompat.from(c).cancel(NOTE_ID)
    }
}

class ChimeReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        if (Chimes.enabled) Chimes.ring(c)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        Store.init(c)
        Chimes.schedule(c)
    }
}
