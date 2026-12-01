package app.tempotimer.model

import org.junit.Assert.assertEquals
import org.junit.Test

class CuePlannerTest {
    private val s = TimerSettings()
    private val work = Interval(Phase.WORK, 20, 1, 1)
    private val pushUps = Interval(Phase.WORK, 20, 1, 1, "Push-ups")
    private val rest = Interval(Phase.REST, 10, 1, 1)
    private val between = Interval(Phase.REST_BETWEEN_SETS, 60, 1, 8)
    private val prepare = Interval(Phase.PREPARE, 10, 1, 1)

    @Test fun `work start plays Go and stays quiet without a name`() =
        assertEquals(CuePlan(Sound.START, null), CuePlanner.phaseStart(work, endedWork = false, next = null, s))

    @Test fun `work start with a name says it after Go`() =
        assertEquals(CuePlan(Sound.START, "Push-ups", afterStart = true),
            CuePlanner.phaseStart(pushUps, endedWork = false, next = null, s))

    @Test fun `rest after work plays the stop sound`() =
        assertEquals(CuePlan(Sound.STOP, "Rest. Next: Squats"),
            CuePlanner.phaseStart(rest, endedWork = true, next = "Squats", s))

    @Test fun `rest between sets after work plays stop`() =
        assertEquals(Sound.STOP, CuePlanner.phaseStart(between, endedWork = true, next = null, s).sound)

    @Test fun `prepare is a normal phase beep`() =
        assertEquals(CuePlan(Sound.PHASE, "Prepare"), CuePlanner.phaseStart(prepare, endedWork = false, next = null, s))

    @Test fun `skipping from prepare into rest is not a stop`() =
        assertEquals(Sound.PHASE, CuePlanner.phaseStart(rest, endedWork = false, next = null, s).sound)

    @Test fun `beeps off - voice covers work start`() =
        assertEquals(CuePlan(null, "Work"),
            CuePlanner.phaseStart(work, endedWork = false, next = null, s.copy(beeps = false)))

    @Test fun `voice off - sounds only`() =
        assertEquals(CuePlan(Sound.START, null),
            CuePlanner.phaseStart(pushUps, endedWork = false, next = null, s.copy(voice = false)))

    @Test fun `announce next can be turned off`() =
        assertEquals("Rest", CuePlanner.phaseStart(rest, true, "Squats", s.copy(announceNext = false)).speech)

    @Test fun `finishing on work plays stop, otherwise done`() {
        assertEquals(CuePlan(Sound.STOP, "Workout complete"), CuePlanner.finished(endedWork = true, s))
        assertEquals(CuePlan(Sound.DONE, "Workout complete"), CuePlanner.finished(endedWork = false, s))
    }
}
