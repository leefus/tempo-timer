package app.tempotimer.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TempoTest {
    private val t3110 = Tempo(3, 1, 1, 0)

    @Test fun `notation and totals`() {
        assertEquals("1-1-1-1", Tempo.DEFAULT.notation)
        assertEquals(4, Tempo.DEFAULT.total)
        assertEquals("3-1-X-0", Tempo(3, 1, 4, 0, explosive = true).notation)
        assertEquals(5, Tempo(3, 1, 4, 0, explosive = true).total) // X counts as 1 s
    }

    @Test fun `parse round-trips and rejects junk`() {
        for (p in PRESET_TEMPOS) assertEquals(p.tempo, Tempo.parse(p.tempo.notation))
        assertEquals(Tempo(3, 1, 1, 0, explosive = true), Tempo.parse("3-1-x-0"))
        assertNull(Tempo.parse("3110"))
        assertNull(Tempo.parse("3-1-1"))
        assertNull(Tempo.parse("a-1-1-0"))
        assertNull(Tempo.parse("11-0-1-0")) // over the 10 s limit
    }

    @Test fun `sanitize clamps, normalises X, and never allows a 0 s rep`() {
        assertEquals(Tempo(10, 0, 1, 0), Tempo(50, -2, 1, 0).sanitized())
        assertEquals(Tempo(3, 1, 1, 0, explosive = true), Tempo(3, 1, 7, 0, explosive = true).sanitized())
        assertEquals(1, Tempo(0, 0, 0, 0).sanitized().total)
    }

    @Test fun `sequence order depends on starting movement, zero parts skipped`() {
        assertEquals(
            listOf(RepPart.DOWN to 3, RepPart.BOTTOM_HOLD to 1, RepPart.UP to 1),
            t3110.sequence(StartWith.LOWERING),
        )
        assertEquals(
            listOf(RepPart.UP to 1, RepPart.DOWN to 3, RepPart.BOTTOM_HOLD to 1),
            t3110.sequence(StartWith.LIFTING),
        )
    }

    @Test fun `rep clock walks through 3-1-1-0 correctly`() {
        fun at(ms: Long) = RepClock.at(ms, t3110, StartWith.LOWERING, reps = 10)
        assertEquals(RepPosition(1, RepPart.DOWN, 0, 3), at(0))
        assertEquals(RepPosition(1, RepPart.DOWN, 0, 1), at(2_999))
        assertEquals(RepPosition(1, RepPart.BOTTOM_HOLD, 1, 1), at(3_000))
        assertEquals(RepPosition(1, RepPart.UP, 2, 1), at(4_000))
        assertEquals(RepPosition(2, RepPart.DOWN, 0, 3), at(5_000))
        assertEquals(RepPosition(10, RepPart.UP, 2, 1), at(49_999))
        assertEquals(RepPosition(10, RepPart.UP, 2, 1), at(50_000)) // clamped: never "rep 11"
    }

    @Test fun `rep clock invariants hold for every tempo shape`() {
        for (d in 0..3) for (b in 0..2) for (u in 0..3) for (tp in 0..2) for (x in listOf(false, true))
            for (start in StartWith.entries) for (reps in listOf(1, 3)) {
                val tempo = Tempo(d, b, u, tp, x).sanitized()
                val seq = tempo.sequence(start)
                var changes = 0
                var last: Pair<Int, Int>? = null
                for (ms in 0 until reps * tempo.total * 1000L step 250) {
                    val p = RepClock.at(ms, tempo, start, reps)
                    assertTrue("rep in range for $tempo", p.rep in 1..reps)
                    assertTrue("seconds left in range for $tempo @$ms", p.partSecondsLeft in 1..tempo[p.part])
                    val key = p.rep to p.partIndex
                    if (key != last) { changes++; last = key }
                }
                // Every part of every rep is visited exactly once, in order.
                assertEquals("parts visited for $tempo $start x$reps", reps * seq.size, changes)
            }
    }

    @Test fun `reps mode sets the work length`() {
        val s = TimerSettings(prepare = 0, cycles = 2, sets = 1, rest = 30, gap = 0,
            workMode = WorkMode.REPS, reps = 10, tempo = t3110)
        assertEquals(50, s.workSeconds)
        val list = SequenceBuilder.build(s)
        assertEquals(listOf(50, 30, 50), list.map { it.seconds })
        assertEquals(20, s.copy(workMode = WorkMode.TIME).workSeconds) // time mode untouched
    }

    @Test fun `rep cues map to distinct sounds and vibrations`() {
        val s = TimerSettings()
        assertEquals(Sound.REP_UP to Haptic.REP_UP, CuePlanner.repPart(RepPart.UP, s).let { it.sound to it.haptic })
        assertEquals(Sound.REP_DOWN to Haptic.REP_DOWN, CuePlanner.repPart(RepPart.DOWN, s).let { it.sound to it.haptic })
        assertEquals(Sound.REP_HOLD to Haptic.REP_HOLD, CuePlanner.repPart(RepPart.TOP_HOLD, s).let { it.sound to it.haptic })
        val off = CuePlanner.repPart(RepPart.UP, s.copy(beeps = false, vibrate = false))
        assertNull(off.sound); assertNull(off.haptic)
    }
}
