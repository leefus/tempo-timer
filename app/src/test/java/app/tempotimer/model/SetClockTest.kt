package app.tempotimer.model

import app.tempotimer.model.SetClock.Cue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetClockTest {
    /** Steps the clock every 50 ms like the app does and collects the cues it would play. */
    private fun run(spec: SetClock.Spec, untilMs: Long): List<Cue> {
        val out = mutableListOf<Cue>()
        var before: SetClock.Snapshot? = null
        var t = 0L
        while (t <= untilMs) {
            val now = SetClock.at(t, spec)
            out += SetClock.cues(before, now, spec)
            before = now
            if (now.finished) break
            t += 50
        }
        return out
    }

    @Test fun `timed set - get ready 3 2 1, go, 3 2 1 at the end, stop`() {
        val spec = SetClock.Spec(SetClock.Kind.COUNTDOWN, seconds = 5)
        assertEquals(
            listOf(Cue.Tick, Cue.Tick, Cue.Tick, Cue.Start, Cue.Tick, Cue.Tick, Cue.Tick, Cue.Stop),
            run(spec, 20_000),
        )
        val s = SetClock.at(3_000 + 1_200, spec)
        assertNull(s.leadIn)
        assertEquals(4, s.display)          // 5 s set, 1.2 s in: shows 4 (rounded up)
        assertTrue(SetClock.at(8_000, spec).finished)
        assertEquals(5, SetClock.at(500, spec).display) // during get-ready it shows the set's time
    }

    @Test fun `short timed set does not double-beep at go`() {
        // 2 s set: starts at 2 (no tick on top of the start sound), then ticks at 1.
        val spec = SetClock.Spec(SetClock.Kind.COUNTDOWN, seconds = 2)
        assertEquals(listOf(Cue.Tick, Cue.Tick, Cue.Tick, Cue.Start, Cue.Tick, Cue.Stop), run(spec, 20_000))
    }

    @Test fun `rep set with tempo - a cue per part, stop after the planned reps`() {
        // 2-0-1-0, lowering first: Down 2 s, Up 1 s. 2 reps = 6 s.
        val spec = SetClock.Spec(SetClock.Kind.COUNT_UP, tempo = Tempo(2, 0, 1, 0), reps = 2)
        assertEquals(
            listOf(
                Cue.Tick, Cue.Tick, Cue.Tick, Cue.Start,  // get ready, go (= rep 1 down)
                Cue.Part(RepPart.UP),                      // 2 s
                Cue.Part(RepPart.DOWN),                    // 3 s: rep 2
                Cue.Part(RepPart.UP),                      // 5 s
                Cue.Stop,                                  // 6 s: reps done
            ),
            run(spec, 3_000 + 20_000),
        )
        val mid = SetClock.at(3_000 + 3_500, spec)
        assertEquals(2, mid.rep?.rep)
        assertEquals(RepPart.DOWN, mid.rep?.part)
        val after = SetClock.at(3_000 + 9_000, spec)
        assertNull(after.rep)
        assertTrue(after.repsDone)
        assertEquals(9, after.display)       // keeps counting up after the reps
        assertFalse(after.finished)          // only you end a rep set (by ticking it)
    }

    @Test fun `rep set without tempo just counts up`() {
        val spec = SetClock.Spec(SetClock.Kind.COUNT_UP, reps = 10)
        assertEquals(listOf(Cue.Tick, Cue.Tick, Cue.Tick, Cue.Start), run(spec, 3_000 + 30_000))
        assertEquals(65, SetClock.at(3_000 + 65_400, spec).display)
        assertFalse(SetClock.at(3_000 + 65_400, spec).repsDone)
    }

    @Test fun `tempo with unknown reps keeps cueing`() {
        val spec = SetClock.Spec(SetClock.Kind.COUNT_UP, tempo = Tempo(1, 0, 1, 0), reps = 0)
        assertEquals(31, SetClock.at(3_000 + 60_500, spec).rep?.rep)
        assertFalse(SetClock.at(3_000 + 60_500, spec).repsDone)
    }

    @Test fun `program tempo text is understood`() {
        assertEquals("3-0-1-0", SetClock.parseTempo("3010")?.notation)
        assertEquals("3-1-X-0", SetClock.parseTempo("31x0")?.notation)
        assertEquals("3-1-1-0", SetClock.parseTempo("3-1-1-0")?.notation)
        assertNull(SetClock.parseTempo("0000"))    // a rep can't take 0 s
        assertNull(SetClock.parseTempo("30100"))
        assertNull(SetClock.parseTempo("slow"))
        assertNull(SetClock.parseTempo(null))
    }

    @Test fun `straight after a rest - no get-ready and no second go`() {
        val spec = SetClock.Spec(SetClock.Kind.COUNTDOWN, seconds = 4, leadInSec = 0, announceStart = false)
        assertNull(SetClock.at(0, spec).leadIn)
        assertEquals(4, SetClock.at(0, spec).display)
        assertEquals(listOf(Cue.Tick, Cue.Tick, Cue.Tick, Cue.Stop), run(spec, 20_000))
        val reps = SetClock.Spec(SetClock.Kind.COUNT_UP, tempo = Tempo(1, 0, 1, 0), reps = 1, leadInSec = 0, announceStart = false)
        assertEquals(listOf(Cue.Part(RepPart.UP), Cue.Stop), run(reps, 10_000))
    }

    @Test fun `a clock read just before the start still shows 3, not 4`() {
        val spec = SetClock.Spec(SetClock.Kind.COUNTDOWN, seconds = 30)
        assertEquals(3, SetClock.at(-80, spec).leadIn)
    }
}
