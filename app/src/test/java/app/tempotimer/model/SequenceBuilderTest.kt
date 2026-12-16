package app.tempotimer.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SequenceBuilderTest {

    private val screenshot = TimerSettings(
        prepare = 7, work = 6, rest = 6, cycles = 15, sets = 2, restBetweenSets = 9, coolDown = 0, gap = 0,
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
        assertEquals(Interval(Phase.REST_BETWEEN_SETS, 9, 1, 15, totalSets = 2, totalCycles = 15), list[30])
        assertEquals(Interval(Phase.WORK, 6, 2, 1, totalSets = 2, totalCycles = 15), list[31])
        assertEquals(Phase.WORK, list.last().phase) // last set ends on work
    }

    @Test
    fun `closed-form count and duration hold across many settings`() {
        // Brute-force check of the formulas against the builder.
        for (p in listOf(0, 5)) for (w in listOf(1, 7)) for (r in listOf(0, 4))
            for (c in 1..6) for (sets in 1..4) for (b in listOf(0, 9)) for (cd in listOf(0, 3))
            for (g in listOf(0, 1, 3)) {
                val s = TimerSettings(p, w, r, c, sets, b, cd, gap = g)
                val list = SequenceBuilder.build(s)
                val one = { x: Int -> if (x > 0) 1 else 0 }
                val expectedCount = one(p) + sets * (c + (c - 1) * one(r)) + (sets - 1) * one(b) + one(cd)
                // Pauses: one before every non-Work interval except the first (prepare), i.e. one
                // after each Work that's followed by a rest, rest-between-sets or cool-down.
                val pauses = sets * (c - 1) * one(r) + (sets - 1) * one(b) + one(cd)
                val expectedTime = p + sets * (c * w + (c - 1) * r) + (sets - 1) * b + cd + pauses * g
                assertEquals("count for $s", expectedCount, SequenceBuilder.intervalCount(list))
                assertEquals("time for $s", expectedTime, SequenceBuilder.totalSeconds(list))
            }
    }

    @Test
    fun `exercises rotate through work intervals and restart each set`() {
        val s = TimerSettings(prepare = 0, work = 5, rest = 5, cycles = 4, sets = 2, restBetweenSets = 10,
            gap = 0, exercises = listOf("Push-ups", "Squats", "Burpees"))
        val work = SequenceBuilder.build(s).filter { it.phase == Phase.WORK }
        assertEquals(
            listOf("Push-ups", "Squats", "Burpees", "Push-ups", "Push-ups", "Squats", "Burpees", "Push-ups"),
            work.map { it.title },
        )
        // Rests keep their own label; exercises don't change the count or total time.
        val list = SequenceBuilder.build(s)
        assertEquals("Rest", list[1].title)
        assertEquals(SequenceBuilder.build(s.copy(exercises = emptyList())).size, list.size)
    }

    @Test
    fun `next exercise is the following work interval`() {
        val s = TimerSettings(prepare = 3, work = 5, rest = 5, cycles = 2, sets = 2, restBetweenSets = 10,
            gap = 0, exercises = listOf("Lunges", "Plank"))
        val list = SequenceBuilder.build(s) // Prep, Lunges, Rest, Plank, Between, Lunges, Rest, Plank
        assertEquals("Lunges", SequenceBuilder.nextExercise(list, 0))
        assertEquals("Plank", SequenceBuilder.nextExercise(list, 2))
        assertEquals("Lunges", SequenceBuilder.nextExercise(list, 4))
        assertEquals(null, SequenceBuilder.nextExercise(list, list.lastIndex))
    }

    @Test
    fun `no exercises means plain Work`() {
        assertEquals("Work", SequenceBuilder.build(TimerSettings(gap = 0))[1].title)
    }

    @Test
    fun `exercise names are cleaned and blanks dropped`() {
        val s = TimerSettings(exercises = listOf("  Jumping\n jacks ", "", "   ", "x".repeat(100))).sanitized()
        assertEquals(listOf("Jumping jacks", "x".repeat(MAX_EXERCISE_NAME)), s.exercises)
    }

    @Test
    fun `volumes are clamped`() {
        val s = TimerSettings(beepVolume = 150, voiceVolume = -5).sanitized()
        assertEquals(100, s.beepVolume)
        assertEquals(0, s.voiceVolume)
    }

    @Test
    fun `pauses come after work only, never before work`() {
        val list = SequenceBuilder.build(TimerSettings(prepare = 3, work = 5, rest = 4, cycles = 2, sets = 2,
            restBetweenSets = 9, coolDown = 5, gap = 1))
        assertEquals(
            listOf(
                Phase.PREPARE, Phase.WORK, Phase.PAUSE, Phase.REST, Phase.WORK,
                Phase.PAUSE, Phase.REST_BETWEEN_SETS,
                Phase.WORK, Phase.PAUSE, Phase.REST, Phase.WORK,
                Phase.PAUSE, Phase.COOL_DOWN,
            ),
            list.map { it.phase },
        )
        // Nothing ever pauses right before Work, and every pause follows Work.
        list.forEachIndexed { i, it ->
            if (it.phase == Phase.WORK && i > 0) assertTrue(list[i - 1].phase != Phase.PAUSE)
            if (it.phase == Phase.PAUSE) assertEquals(Phase.WORK, list[i - 1].phase)
        }
        // A pause carries the set/cycle of the interval it leads into.
        assertEquals(1, list[2].cycle)
        assertEquals(9, SequenceBuilder.intervalCount(list))
    }

    @Test
    fun `back-to-back work (rest 0) has no pause at all`() {
        val list = SequenceBuilder.build(TimerSettings(prepare = 0, rest = 0, cycles = 3, sets = 1, gap = 1))
        assertEquals(listOf(Phase.WORK, Phase.WORK, Phase.WORK), list.map { it.phase })
    }

    @Test
    fun `reference workout with a 1s pause after work is 6 minutes 33`() {
        val list = SequenceBuilder.build(screenshot.copy(gap = 1))
        assertEquals(60, SequenceBuilder.intervalCount(list))
        // 28 rests + 1 rest-between-sets each get a 1 s pause before them
        assertEquals(364 + 29, SequenceBuilder.totalSeconds(list))
        assertEquals("06:33", formatClock(SequenceBuilder.totalSeconds(list)))
    }

    @Test
    fun `gap defaults to 1 and is clamped`() {
        assertEquals(1, TimerSettings().gap)
        assertEquals(60, TimerSettings(gap = 500).sanitized().gap)
        assertEquals(0, TimerSettings(gap = -1).sanitized().gap)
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
