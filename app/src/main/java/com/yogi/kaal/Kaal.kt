package com.yogi.kaal

import java.util.Calendar
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * One check-in: when the chime rang, when the previous (answered) chime rang,
 * and how long the gap FELT. ratio > 1: time dragged · ratio < 1: time flew.
 */
data class Answer(
    val chime: Long,
    val prev: Long,
    val feltMin: Double,
    val tags: List<String>,
    val mood: Int,        // 1 … 5
    val pace: Int,        // 0 bored · 1 normal · 2 busy
    val absorbed: Boolean
) {
    val realMin: Double get() = (chime - prev) / 60000.0
    val ratio: Double get() = feltMin / realMin
    val log: Double get() = log2(ratio)

    fun encode(): String = listOf(chime, prev, feltMin, tags.joinToString(","), mood, pace, if (absorbed) 1 else 0).joinToString("|")

    companion object {
        fun decode(s: String): Answer? = try {
            val p = s.split('|')
            Answer(p[0].toLong(), p[1].toLong(), p[2].toDouble(), p[3].split(',').filter { it.isNotEmpty() },
                p[4].toInt(), p[5].toInt(), p[6] == "1")
        } catch (_: Exception) { null }
    }
}

/** One inner-clock game result. speed > 1 = your inner clock runs fast. */
data class Game(val at: Long, val type: String, val target: Double, val result: Double) {
    /** hold/copy: target/produced · guess: guessed/real · tempo: ms per beat (no speed) */
    val speed: Double get() = when (type) {
        "hold", "copy" -> target / result
        "guess" -> result / target
        else -> Double.NaN
    }

    fun encode() = "$at|$type|$target|$result"

    companion object {
        fun decode(s: String): Game? = try {
            val p = s.split('|')
            Game(p[0].toLong(), p[1], p[2].toDouble(), p[3].toDouble())
        } catch (_: Exception) { null }
    }
}

/** A group of answers summarised as one dilation factor. */
class Group(val name: String, val factor: Double, val n: Int, val spread: Double)

/** All the maths: pure functions, so they are unit-tested. */
object Stats {

    /** Geometric mean of felt/real (the right average for ratios). */
    fun factor(list: List<Answer>): Double =
        if (list.isEmpty()) Double.NaN else 2.0.pow(list.map { it.log }.average())

    fun spread(list: List<Answer>): Double {
        if (list.size < 2) return 0.0
        val m = list.map { it.log }.average()
        return sqrt(list.sumOf { (it.log - m) * (it.log - m) } / (list.size - 1))
    }

    fun byTag(list: List<Answer>, minN: Int = 2): List<Group> {
        val tags = list.flatMap { it.tags }.distinct()
        return tags.map { t ->
            val sub = list.filter { t in it.tags }
            Group(t, factor(sub), sub.size, spread(sub))
        }.filter { it.n >= minN }.sortedBy { it.factor }
    }

    /** Hour (0–23) of the chime → factor (NaN when no data). */
    fun byHour(list: List<Answer>, cal: Calendar = Calendar.getInstance()): Array<Group?> {
        val out = arrayOfNulls<Group>(24)
        val groups = list.groupBy { a -> cal.timeInMillis = a.chime; cal.get(Calendar.HOUR_OF_DAY) }
        for ((h, sub) in groups) out[h] = Group("$h", factor(sub), sub.size, spread(sub))
        return out
    }

    fun byMood(list: List<Answer>) = (1..5).mapNotNull { m ->
        val sub = list.filter { it.mood == m }
        if (sub.isEmpty()) null else Group(MOODS[m - 1], factor(sub), sub.size, spread(sub))
    }

    fun byPace(list: List<Answer>) = (0..2).mapNotNull { p ->
        val sub = list.filter { it.pace == p }
        if (sub.isEmpty()) null else Group(PACES[p], factor(sub), sub.size, spread(sub))
    }

    /** Typical size of your guessing error, in % (median). */
    fun accuracy(list: List<Answer>): Double {
        if (list.isEmpty()) return Double.NaN
        val e = list.map { abs(it.feltMin - it.realMin) / it.realMin * 100 }.sorted()
        return e[e.size / 2]
    }

    /** Felt and real minutes of the answered chain within one calendar day. */
    fun day(list: List<Answer>, dayStart: Long): Pair<Double, Double> {
        val sub = list.filter { it.chime >= dayStart && it.chime < dayStart + 86_400_000L }
        return sub.sumOf { it.feltMin } to sub.sumOf { it.realMin }
    }

    /**
     * Expected factor for a given hour and activity: the overall factor nudged by what that
     * hour and that activity usually do, each trusted more as it gets more data.
     */
    fun predict(list: List<Answer>, hour: Int, tag: String? = null, cal: Calendar = Calendar.getInstance()): Double {
        if (list.isEmpty()) return 1.0
        val base = list.map { it.log }.average()
        var logF = base
        val h = byHour(list, cal)[hour]
        if (h != null) logF += (log2(h.factor) - base) * h.n / (h.n + 3.0)
        if (tag != null) {
            val sub = list.filter { tag in it.tags }
            if (sub.isNotEmpty()) logF += (sub.map { it.log }.average() - base) * sub.size / (sub.size + 3.0)
        }
        return 2.0.pow(logF)
    }

    /** "flew", "dragged"… for a factor. */
    fun word(f: Double): String = when {
        f.isNaN() -> "—"
        f < 0.6 -> "flew by"
        f < 0.85 -> "went quickly"
        f <= 1.18 -> "felt about right"
        f <= 1.6 -> "dragged"
        else -> "crawled"
    }

    fun emoji(f: Double): String = when {
        f.isNaN() -> "⏳"
        f < 0.6 -> "🚀"
        f < 0.85 -> "🕊️"
        f <= 1.18 -> "⚖️"
        f <= 1.6 -> "🐢"
        else -> "🐌"
    }

    /** "1.25×" */
    fun x(f: Double): String = if (f.isNaN()) "—" else String.format(java.util.Locale.US, "%.2f×", f)

    /** "1 h 25 min" */
    fun hm(min: Double): String {
        val m = Math.round(min).toInt()
        return when {
            m < 60 -> "$m min"
            m % 60 == 0 -> "${m / 60} h"
            else -> "${m / 60} h ${m % 60} min"
        }
    }

    // ------------------------------------------------------------ inner clock

    /** Geometric-mean inner clock speed from hold and guess games. */
    fun innerSpeed(games: List<Game>): Double {
        val s = games.filter { it.type == "hold" || it.type == "guess" }.map { it.speed }.filter { it > 0 && !it.isInfinite() }
        return if (s.isEmpty()) Double.NaN else 2.0.pow(s.map { log2(it) }.average())
    }

    /** How steady the inner clock is: typical error % (lower = steadier). */
    fun innerError(games: List<Game>): Double {
        val e = games.filter { it.type == "hold" || it.type == "guess" || it.type == "copy" }
            .map { abs(it.speed - 1) * 100 }.sorted()
        return if (e.isEmpty()) Double.NaN else e[e.size / 2]
    }

    /** Natural tapping tempo (beats per minute) and steadiness (CV %) from tap times in ms. */
    fun tempo(taps: List<Long>): Pair<Double, Double> {
        if (taps.size < 3) return Double.NaN to Double.NaN
        val gaps = taps.zipWithNext { a, b -> (b - a).toDouble() }.drop(1)   // first gap is a warm-up
        val m = gaps.average()
        val sd = sqrt(gaps.sumOf { (it - m) * (it - m) } / maxOf(1, gaps.size - 1))
        return 60000.0 / m to 100 * sd / m
    }

    // ------------------------------------------------------------ felt age

    /**
     * Janet's idea: a year feels as long as it is compared with the life lived so far.
     * Returns how many "age-10 days" one year feels like now.
     */
    fun yearFeelsLike(age: Double): Double = 365.0 * 10.0 / age.coerceAtLeast(1.0)

    /** Share of an [span]-year life already lived, measured in felt time (log scale from age 1). */
    fun feltLifeShare(age: Double, span: Double = 80.0): Double =
        (ln(age.coerceIn(1.0, span)) / ln(span)).coerceIn(0.0, 1.0)

    val MOODS = listOf("😞 Low", "🙁 Meh", "😐 Okay", "🙂 Good", "😄 Great")
    val PACES = listOf("😴 Bored / waiting", "🙂 Normal", "⚡ Busy")
    val TAGS = listOf(
        "💼 Work", "📚 Study", "🗣️ Meeting", "📱 Phone", "📺 TV / video", "📖 Reading", "🍳 Cooking", "🍽️ Eating",
        "🚌 Travel", "🏃 Exercise", "🧹 Chores", "💬 Talking", "⏳ Waiting", "🛋️ Resting", "🎨 Creating", "🙏 Prayer",
        "🎮 Gaming", "🌳 Outdoors", "👨‍👩‍👧 Family", "🛒 Shopping"
    )
}
