package app.tempotimer.model

import app.tempotimer.engine.RunState
import app.tempotimer.log.model.Measure
import app.tempotimer.log.model.SetStats
import app.tempotimer.log.model.SetType
import app.tempotimer.log.model.WeekStats
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

/** Logic added with the 1.17 redesign: plain-words counter, time left, units, weekly totals. */
class RedesignTest {
    private fun at(y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0): Long =
        Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, min) }.timeInMillis

    @Test fun `counter in plain words, set part only when there are several sets`() {
        val two = TimerSettings(prepare = 5, work = 20, rest = 10, cycles = 8, sets = 2, restBetweenSets = 30, gap = 0)
        val list = SequenceBuilder.build(two)
        fun st(i: Int, s: TimerSettings = two, l: List<Interval> = list) =
            RunState(active = true, intervals = l, index = i, remainingMs = 1000, totalSets = s.sets, totalCycles = s.cycles, settings = s)
        val work3 = list.withIndex().filter { it.value.phase == Phase.WORK }[2].index
        assertEquals("Round 3 of 8 · Set 1 of 2", st(work3).counterText)
        assertEquals("Round 8 of 8 · Set 2 of 2", st(list.size).counterText)       // finished
        val one = two.copy(sets = 1); val l1 = SequenceBuilder.build(one)
        assertEquals("Round 1 of 8", st(0, one, l1).counterText)                     // prepare
    }

    @Test fun `time left counts the rest of the workout`() {
        val s = TimerSettings(prepare = 10, work = 20, rest = 10, cycles = 2, sets = 1, coolDown = 0, gap = 0)
        val list = SequenceBuilder.build(s)                                          // 10 + 20 + 10 + 20 = 60 s
        val start = RunState(active = true, intervals = list, index = 0, remainingMs = 10_000, settings = s)
        assertEquals(60, start.remainingTotalSeconds)
        val mid = RunState(active = true, intervals = list, index = 1, remainingMs = 5_500, settings = s)
        assertEquals(36, mid.remainingTotalSeconds)                                  // 5.5 + 10 + 20 = 35.5, rounded up
    }

    @Test fun `settings show minutes and seconds`() {
        assertEquals("0:06", formatMinSec(6)); assertEquals("1:30", formatMinSec(90)); assertEquals("10:00", formatMinSec(600))
    }

    @Test fun `week starts on Monday at midnight`() {
        val monday = at(2026, 12, 21)
        assertEquals(monday, WeekStats.startOfWeek(at(2026, 12, 23, 18, 30)))       // Wednesday
        assertEquals(monday, WeekStats.startOfWeek(at(2026, 12, 21, 0, 30)))        // Monday itself
        assertEquals(monday, WeekStats.startOfWeek(at(2026, 12, 27, 23, 59)))       // Sunday
    }

    @Test fun `weekly totals use the logger's volume rules`() {
        val bench = Measure.WEIGHT_REPS to listOf(
            SetStats(SetType.WARMUP, 20.0, 10, true),                               // warm-up: not counted
            SetStats(SetType.NORMAL, 60.0, 8, true),
            SetStats(SetType.NORMAL, 60.0, 8, false),                                // not ticked
        )
        val row = Measure.PER_SIDE to listOf(SetStats(SetType.NORMAL, 20.0, 10, true))   // both sides
        val w = WeekStats.of(listOf(
            Triple(0L, 45 * 60_000L, listOf(bench, row)),
            Triple(0L, null, emptyList()),                                           // no end time: no minutes
        ))
        assertEquals(2, w.workouts); assertEquals(45, w.minutes)
        assertEquals(60.0 * 8 + 20.0 * 10 * 2, w.volumeKg, 0.001); assertEquals(2, w.sets)
    }
}
