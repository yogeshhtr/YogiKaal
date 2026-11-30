package com.yogi.kaal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Random
import java.util.TimeZone

class KaalTest {
    private val min = 60_000L

    private fun ans(at: Long, realMin: Int, feltMin: Double, tags: List<String> = emptyList(), mood: Int = 3) =
        Answer(at, at - realMin * min, feltMin, tags, mood, 1, false)

    @Test fun ratiosAndAverages() {
        val a = ans(10_000_000L, 60, 30.0)
        assertEquals(60.0, a.realMin, 1e-9)
        assertEquals(0.5, a.ratio, 1e-9)
        // 2× slow and 2× fast average to exactly 1× (geometric mean)
        val f = Stats.factor(listOf(ans(10_000_000L, 60, 120.0), ans(20_000_000L, 60, 30.0)))
        assertEquals(1.0, f, 1e-12)
        assertTrue(Stats.factor(emptyList()).isNaN())
    }

    @Test fun encodeDecode() {
        val a = Answer(1_700_000_000_000L, 1_699_990_000_000L, 42.5, listOf("💼 Work", "📱 Phone"), 4, 2, true)
        assertEquals(a, Answer.decode(a.encode()))
        val g = Game(5L, "hold", 20.0, 17.5)
        assertEquals(g, Game.decode(g.encode()))
    }

    @Test fun byTag() {
        val list = listOf(
            ans(1 * 3_600_000L, 60, 30.0, listOf("🎮 Gaming")),
            ans(2 * 3_600_000L, 60, 40.0, listOf("🎮 Gaming")),
            ans(3 * 3_600_000L, 60, 120.0, listOf("⏳ Waiting")),
            ans(4 * 3_600_000L, 60, 90.0, listOf("⏳ Waiting")),
            ans(5 * 3_600_000L, 60, 60.0, listOf("💼 Work"))   // only 1: left out
        )
        val g = Stats.byTag(list)
        assertEquals(2, g.size)
        assertEquals("🎮 Gaming", g.first().name)   // flies most → first
        assertEquals("⏳ Waiting", g.last().name)
        assertTrue(g.first().factor < 1 && g.last().factor > 1)
    }

    @Test fun byHourAndPredict() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.timeInMillis = 0
        cal.set(2025, 0, 1, 14, 0, 0)
        val t14 = cal.timeInMillis
        cal.set(2025, 0, 1, 9, 0, 0)
        val t9 = cal.timeInMillis
        val list = listOf(ans(t14, 60, 120.0), ans(t14 + 86_400_000L, 60, 120.0), ans(t9, 60, 60.0), ans(t9 + 86_400_000L, 60, 60.0))
        val hours = Stats.byHour(list, cal)
        assertEquals(2.0, hours[14]!!.factor, 1e-9)
        assertEquals(1.0, hours[9]!!.factor, 1e-9)
        val p14 = Stats.predict(list, 14, null, cal)
        val p9 = Stats.predict(list, 9, null, cal)
        assertTrue(p14 > p9)
        assertTrue(p14 < 2.0)        // shrunk towards the overall average
        assertEquals(Stats.factor(list), Stats.predict(list, 3, null, cal), 1e-12)   // no data at 3:00 → overall
    }

    @Test fun dayTotals() {
        val day = 86_400_000L * 100
        val list = listOf(ans(day + 10 * 3_600_000L, 60, 90.0), ans(day + 12 * 3_600_000L, 120, 60.0), ans(day - 5 * min, 30, 30.0))
        val (felt, real) = Stats.day(list, day)
        assertEquals(150.0, felt, 1e-9)
        assertEquals(180.0, real, 1e-9)
    }

    @Test fun accuracy() {
        val list = listOf(ans(1L * 3_600_000, 60, 66.0), ans(2L * 3_600_000, 60, 30.0), ans(3L * 3_600_000, 60, 60.0))
        assertEquals(10.0, Stats.accuracy(list), 1e-9)   // errors 10 %, 50 %, 0 % → median 10 %
    }

    @Test fun innerClock() {
        // held 16 s for 20 s (fast clock 1.25×) and guessed 25 s for 20 s (fast 1.25×)
        val g = listOf(Game(1, "hold", 20.0, 16.0), Game(2, "guess", 20.0, 25.0))
        assertEquals(1.25, Stats.innerSpeed(g), 1e-9)
        val (bpm, cv) = Stats.tempo(listOf(0L, 700L, 1300L, 1900L, 2500L, 3100L))
        assertEquals(100.0, bpm, 1e-9)
        assertEquals(0.0, cv, 1e-9)
    }

    @Test fun words() {
        assertEquals("flew by", Stats.word(0.5))
        assertEquals("felt about right", Stats.word(1.0))
        assertEquals("crawled", Stats.word(2.0))
        assertEquals("1 h 25 min", Stats.hm(85.0))
        assertEquals("45 min", Stats.hm(45.0))
        assertEquals("2 h", Stats.hm(120.0))
        assertEquals(365.0, Stats.yearFeelsLike(10.0), 1e-9)
        assertEquals(1.0, Stats.feltLifeShare(80.0), 1e-9)
    }

    @Test fun chimeTimes() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val rnd = Random(1)
        for (startHour in listOf(3, 8, 12, 21, 23)) {
            cal.timeInMillis = 0
            cal.set(2025, 5, 10, startHour, 30, 0)
            val now = cal.timeInMillis
            repeat(200) {
                val t = Chimes.nextTime(now, 8, 22, 45, 150, rnd, cal)
                cal.timeInMillis = t
                val h = cal.get(Calendar.HOUR_OF_DAY)
                assertTrue("hour $h from start $startHour", h in 8 until 22)
                assertTrue(t > now)
                assertTrue(t - now <= 36 * 3_600_000L)
            }
        }
    }
}
