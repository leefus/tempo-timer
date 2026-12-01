package app.tempotimer.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SequenceBuilderTest {

    private val screenshot = TimerSettings(
        prepare = 7, work = 6, rest = 6, cycles = 15, sets = 2, restBetweenSets = 9, coolDown = 0,
    )

    @Test
    fun `matches the reference screenshot totals`() {
        val list = SequenceBuilder.build(screenshot)
        assertEquals(60, list.size)
        assertEquals(364, SequenceBuilder.totalSeconds(list))
        assertEquals("06:04", formatClock(SequenceBuilder.totalSeconds(list)))
    }

    @Test
    fun `interval 31 is rest between sets, labelled set 1 cycle 15`() {
        val list = SequenceBuilder.build(screenshot)
        assertEquals(Interval(Phase.REST_BETWEEN_SETS, 9, 1, 15), list[30])
        assertEquals(Interval(Phase.WORK, 6, 2, 1), list[31])
        assertEquals(Phase.WORK, list.last().phase) // last set ends on work
    }

    @Test
    fun `closed-form count and duration hold across many settings`() {
        // Brute-force check of the formulas against the builder.
        for (p in listOf(0, 5)) for (w in listOf(1, 7)) for (r in listOf(0, 4))
            for (c in 1..6) for (sets in 1..4) for (b in listOf(0, 9)) for (cd in listOf(0, 3)) {
                val s = TimerSettings(p, w, r, c, sets, b, cd)
                val list = SequenceBuilder.build(s)
                val one = { x: Int -> if (x > 0) 1 else 0 }
                val expectedCount = one(p) + sets * (c + (c - 1) * one(r)) + (sets - 1) * one(b) + one(cd)
                val expectedTime = p + sets * (c * w + (c - 1) * r) + (sets - 1) * b + cd
                assertEquals("count for $s", expectedCount, list.size)
                assertEquals("time for $s", expectedTime, SequenceBuilder.totalSeconds(list))
            }
    }

    @Test
    fun `settings are clamped`() {
        val s = TimerSettings(work = 0, cycles = 0, sets = 500).sanitized()
        assertEquals(1, s.work)
        assertEquals(1, s.cycles)
        assertEquals(MAX_COUNT, s.sets)
    }

    @Test
    fun `formatting`() {
        assertEquals("45", formatDuration(45))
        assertEquals("1:30", formatDuration(90))
        assertEquals("1:00:05", formatClock(3605))
    }
}
