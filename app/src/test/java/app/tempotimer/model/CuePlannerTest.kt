package app.tempotimer.model

import org.junit.Assert.assertEquals
import org.junit.Test

class CuePlannerTest {
    /** Sound/speech tests run with vibration off so they only compare what they're about. */
    private val s = TimerSettings(vibrate = false)
    /** Default settings (vibration on) for the vibration tests. */
    private val v = TimerSettings()
    private val work = Interval(Phase.WORK, 20, 1, 1)
    private val pushUps = Interval(Phase.WORK, 20, 1, 1, "Push-ups")
    private val rest = Interval(Phase.REST, 10, 1, 1)
    private val between = Interval(Phase.REST_BETWEEN_SETS, 60, 1, 8)
    private val prepare = Interval(Phase.PREPARE, 10, 1, 1)

    @Test fun `work start plays Go and stays quiet without a name`() =
        assertEquals(CuePlan(Sound.START, null), CuePlanner.phaseStart(work, previous = null, next = null, s))

    @Test fun `work start with a name says it after Go`() =
        assertEquals(CuePlan(Sound.START, "Push-ups", afterStart = true),
            CuePlanner.phaseStart(pushUps, previous = null, next = null, s))

    @Test fun `rest after work plays the stop sound`() =
        assertEquals(CuePlan(Sound.STOP, "Rest. Next: Squats"),
            CuePlanner.phaseStart(rest, previous = Phase.WORK, next = "Squats", s))

    @Test fun `rest between sets after work plays stop`() =
        assertEquals(Sound.STOP, CuePlanner.phaseStart(between, previous = Phase.WORK, next = null, s).sound)

    @Test fun `prepare is a normal phase beep`() =
        assertEquals(CuePlan(Sound.PHASE, "Prepare"), CuePlanner.phaseStart(prepare, previous = null, next = null, s))

    @Test fun `skipping from prepare into rest is not a stop`() =
        assertEquals(Sound.PHASE, CuePlanner.phaseStart(rest, previous = Phase.PREPARE, next = null, s).sound)

    private val pause = Interval(Phase.PAUSE, 1, 1, 2)

    @Test fun `pause after work plays stop immediately and says nothing`() =
        assertEquals(CuePlan(Sound.STOP, null), CuePlanner.phaseStart(pause, previous = Phase.WORK, next = null, s))

    @Test fun `pause after rest is silent`() =
        assertEquals(CuePlan(null, null), CuePlanner.phaseStart(pause, previous = Phase.REST, next = null, s))

    @Test fun `rest after a pause - no second beep, voice still announces`() =
        assertEquals(CuePlan(null, "Rest. Next: Squats"),
            CuePlanner.phaseStart(rest, previous = Phase.PAUSE, next = "Squats", s))

    @Test fun `work after a pause still gets the start sound`() =
        assertEquals(CuePlan(Sound.START, "Push-ups", afterStart = true),
            CuePlanner.phaseStart(pushUps, previous = Phase.PAUSE, next = null, s))

    @Test fun `beeps off - voice covers work start`() =
        assertEquals(CuePlan(null, "Work"),
            CuePlanner.phaseStart(work, previous = null, next = null, s.copy(beeps = false)))

    @Test fun `voice off - sounds only`() =
        assertEquals(CuePlan(Sound.START, null),
            CuePlanner.phaseStart(pushUps, previous = null, next = null, s.copy(voice = false)))

    @Test fun `announce next can be turned off`() =
        assertEquals("Rest", CuePlanner.phaseStart(rest, Phase.WORK, "Squats", s.copy(announceNext = false)).speech)

    // --- Vibration ---------------------------------------------------------------------

    @Test fun `work start buzzes long, even with beeps off`() {
        assertEquals(Haptic.START, CuePlanner.phaseStart(work, previous = Phase.PAUSE, next = null, v).haptic)
        assertEquals(Haptic.START, CuePlanner.phaseStart(work, null, null, v.copy(beeps = false)).haptic)
    }

    @Test fun `work end buzzes twice, whether a pause or a rest follows`() {
        assertEquals(Haptic.STOP, CuePlanner.phaseStart(pause, previous = Phase.WORK, next = null, v).haptic)
        assertEquals(Haptic.STOP, CuePlanner.phaseStart(rest, previous = Phase.WORK, next = null, v).haptic)
    }

    @Test fun `other changes do not buzz`() {
        assertEquals(null, CuePlanner.phaseStart(prepare, null, null, v).haptic)
        assertEquals(null, CuePlanner.phaseStart(rest, previous = Phase.PAUSE, next = null, v).haptic)
        assertEquals(null, CuePlanner.phaseStart(pause, previous = Phase.REST, next = null, v).haptic)
    }

    @Test fun `countdown ticks and finish buzzes`() {
        assertEquals(Haptic.TICK, CuePlanner.countdown(v).haptic)
        assertEquals(Haptic.DONE, CuePlanner.finished(endedWork = true, v).haptic)
    }

    @Test fun `vibrate off means no buzzes anywhere`() {
        val off = v.copy(vibrate = false)
        assertEquals(null, CuePlanner.phaseStart(work, null, null, off).haptic)
        assertEquals(null, CuePlanner.phaseStart(rest, Phase.WORK, null, off).haptic)
        assertEquals(null, CuePlanner.countdown(off).haptic)
        assertEquals(null, CuePlanner.finished(true, off).haptic)
    }

    @Test fun `patterns are distinct`() {
        assertEquals(Haptic.entries.size, Haptic.entries.map { it.timings.toList() }.toSet().size)
    }

    @Test fun `finishing on work plays stop, otherwise done`() {
        assertEquals(Sound.STOP to "Workout complete", CuePlanner.finished(endedWork = true, s).let { it.sound to it.speech })
        assertEquals(Sound.DONE to "Workout complete", CuePlanner.finished(endedWork = false, s).let { it.sound to it.speech })
    }
}
