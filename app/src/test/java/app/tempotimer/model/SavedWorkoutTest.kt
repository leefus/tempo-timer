package app.tempotimer.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedWorkoutTest {
    private fun w(id: String, name: String = id, s: TimerSettings = TimerSettings()) = SavedWorkout(id, name, s.structure())

    @Test fun `loading a workout keeps app-wide sound settings`() {
        val mine = TimerSettings(beepVolume = 42, voice = false, vibrate = false, duckMusic = false,
            customTempos = listOf(NamedTempo("x", Tempo(2, 0, 2, 0))))
        val workout = TimerSettings(work = 99, cycles = 3, exercises = listOf("Plank"), workMode = WorkMode.REPS, reps = 7)
        val loaded = mine.withStructureOf(workout)
        assertEquals(99, loaded.work); assertEquals(3, loaded.cycles); assertEquals(7, loaded.reps)
        assertEquals(listOf("Plank"), loaded.exercises)
        assertEquals(42, loaded.beepVolume); assertFalse(loaded.voice); assertFalse(loaded.vibrate)
        assertFalse(loaded.duckMusic); assertEquals(1, loaded.customTempos.size)
    }

    @Test fun `only structural changes count as unsaved`() {
        val saved = w("a", s = TimerSettings(work = 30))
        val editor = TimerSettings(work = 30)
        assertFalse(editor.differsFrom(saved))
        assertFalse("volume isn't part of a workout", editor.copy(beepVolume = 10, vibrate = false).differsFrom(saved))
        assertTrue(editor.copy(work = 31).differsFrom(saved))
        assertTrue(editor.copy(exercises = listOf("Squat")).differsFrom(saved))
        assertTrue(editor.copy(tempo = Tempo(3, 1, 1, 0)).differsFrom(saved))
    }

    @Test fun `list operations`() {
        val l = listOf(w("a"), w("b"), w("c"))
        assertEquals(listOf("b", "a", "c"), WorkoutList.move(l, "b", -1).map { it.id })
        assertEquals(l, WorkoutList.move(l, "a", -1))   // already first: unchanged
        assertEquals(l, WorkoutList.move(l, "c", +1))   // already last: unchanged
        assertEquals(listOf("a", "x", "b", "c"), WorkoutList.insertAfter(l, "a", w("x")).map { it.id })
        assertEquals(listOf("a", "b", "c", "x"), WorkoutList.insertAfter(l, null, w("x")).map { it.id })
        assertEquals(listOf("a", "c"), WorkoutList.remove(l, "b").map { it.id })
        assertEquals("a (2)", WorkoutList.uniqueName(l, "a"))
        assertEquals("new", WorkoutList.uniqueName(l, "new"))
        assertEquals("a (3)", WorkoutList.uniqueName(l + w("z", "a (2)"), "a"))
    }

    @Test fun `starters are valid and add up to the advertised times`() {
        val starters = Starters.list().associate { (k, t) -> k to t }
        for ((_, t) in starters) {
            assertEquals("${t.name} within limits", t.settings.sanitized().structure(), t.settings.structure())
            assertTrue("${t.name} has a note", t.note.isNotBlank())
        }
        fun total(key: String) = SequenceBuilder.totalSeconds(SequenceBuilder.build(starters.getValue(key).settings))
        assertEquals(10 + 8 * 20 + 7 * 10, total("tabata"))                  // 4:00 of work/rest + 10 s
        assertEquals(10 * 60 + 4 * 240 + 3 * 240 + 5 * 60, total("vo2max-4x4")) // 43:00
        assertEquals(50 * 60, total("zone2"))
        assertEquals(10 + 10 * 60, total("emom10"))
        // 5x5 @ 1-1-1-1: 5 sets of 20 s, 4 x 3 min rest, a 1 s pause after each of the first 4 sets + prep
        assertEquals(10 + 5 * 20 + 4 * 180 + 4, total("5x5"))
    }

    @Test fun `summary line`() {
        val s = TimerSettings(prepare = 7, work = 6, rest = 6, cycles = 15, sets = 2, restBetweenSets = 9, gap = 1)
        assertEquals("06:33 • 60 intervals • 2 sets", s.summary())
        // 12 reps x 5 s (3-1-1-0) = 60 s
        assertEquals("01:00 • 1 interval • 1 set • 12 × 3-1-1-0",
            TimerSettings(prepare = 0, cycles = 1, sets = 1, workMode = WorkMode.REPS, reps = 12, tempo = Tempo(3, 1, 1, 0)).summary())
    }
}
