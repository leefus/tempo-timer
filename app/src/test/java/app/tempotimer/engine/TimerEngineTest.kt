package app.tempotimer.engine

import android.os.Looper
import app.tempotimer.model.Phase
import app.tempotimer.model.RepPart
import app.tempotimer.model.StartWith
import app.tempotimer.model.Tempo
import app.tempotimer.model.TimerSettings
import app.tempotimer.model.WorkMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.time.Duration

/**
 * Plays real workouts through the real engine in simulated time (Robolectric controls
 * the Android clock), recording every cue. The closest thing to watching it on a phone.
 */
@RunWith(RobolectricTestRunner::class)
@LooperMode(LooperMode.Mode.PAUSED)
@Config(sdk = [35])
class TimerEngineTest {
    private val cues = mutableListOf<Pair<Long, Cue>>()
    private var collector: Job? = null
    private var t0 = 0L

    @Before fun listen() {
        collector = MainScope().launch { TimerEngine.cues.collect { cues += (android.os.SystemClock.elapsedRealtime() - t0) to it } }
        idle(0)
    }

    @After fun stop() {
        TimerEngine.exit()
        collector?.cancel()
        // Let the cancellation actually complete on the main looper, so this test's listener is
        // removed from the cue flow. A stale listener would fill the flow's buffer and make the
        // engine drop cues for every later test.
        idle(0)
    }

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun run(s: TimerSettings, totalMs: Long) {
        t0 = android.os.SystemClock.elapsedRealtime()
        TimerEngine.start(s)
        // Step in small slices like real time; the engine ticks every 50 ms.
        var t = 0L
        while (t < totalMs) { idle(50); t += 50 }
    }

    @Test fun `tempo workout - right cues, right order, right times`() {
        // Prepare 2 s, then 1 set of 2 cycles: work = 3 reps x 2-0-1-0 (3 s/rep = 9 s), rest 4 s.
        val s = TimerSettings(
            prepare = 2, rest = 4, cycles = 2, sets = 1, gap = 0, coolDown = 0,
            workMode = WorkMode.REPS, reps = 3, tempo = Tempo(2, 0, 1, 0), startWith = StartWith.LOWERING,
        )
        run(s, 2_000 + 9_000 + 4_000 + 9_000 + 1_000)

        val phaseStarts = cues.filter { it.second is Cue.PhaseStart }.map { (it.second as Cue.PhaseStart).interval.phase }
        assertEquals(listOf(Phase.PREPARE, Phase.WORK, Phase.REST, Phase.WORK), phaseStarts)
        assertTrue("finished", cues.last().second is Cue.Finished)
        assertEquals("finish time", 24_000.0, cues.last().first.toDouble(), 100.0)

        // Each work set: 3 reps x 2 parts = 6 parts, minus the first (Hajime covers it) = 5 cues.
        val repCues = cues.mapNotNull { it.second as? Cue.RepPartStart }
        assertEquals(10, repCues.size)
        assertEquals(
            listOf(RepPart.UP, RepPart.DOWN, RepPart.UP, RepPart.DOWN, RepPart.UP),
            repCues.take(5).map { it.part },
        )
        // First UP is 2 s into the set (after the 2 s lowering), i.e. at 4 s overall.
        val firstUp = cues.first { it.second is Cue.RepPartStart }.first
        assertEquals(4_000.0, firstUp.toDouble(), 100.0)

        // No 3-2-1 ticks inside tempo sets; the 4 s rest still gets them (3, 2, 1).
        val ticks = cues.filter { it.second is Cue.Countdown }.map { it.first }
        assertEquals(listOf(1, 3, 2, 1).size, ticks.size) // prepare(2s): "1"; rest(4s): 3,2,1
        assertTrue("ticks only outside work", ticks.all { it < 2_000 || it in 11_000..15_000 })
    }

    @Test fun `ticks lead straight into work - 3, 2, 1, start on the beat, no pause before work`() {
        // Work 0-5 s, pause 5-6 s (after work), rest 6-10 s, work 10-15 s.
        val s = TimerSettings(prepare = 0, work = 5, rest = 4, cycles = 2, sets = 1, gap = 1)
        run(s, 15_500)
        val workStarts = cues.filter { (it.second as? Cue.PhaseStart)?.interval?.phase == Phase.WORK }.map { it.first }
        assertEquals(2, workStarts.size)
        assertEquals(10_000.0, workStarts[1].toDouble(), 60.0)
        // The three ticks before the 2nd work: exactly 3, 2 and 1 s before it starts.
        val ticks = cues.filter { it.second is Cue.Countdown && it.first in 6_000..10_000 }.map { it.first }
        assertEquals(3, ticks.size)
        listOf(7_000L, 8_000L, 9_000L).zip(ticks).forEach { (want, got) -> assertEquals(want.toDouble(), got.toDouble(), 60.0) }
        // And the cue right before work is a tick, not a pause.
        val before = cues.last { it.first < workStarts[1] }.second
        assertTrue("last cue before work is the '1' tick, got $before", before == Cue.Countdown(1))
    }

    @Test fun `finish button ends early, shows where you stopped, plays the finish cue`() {
        // Prepare 0-2 s, work 2-7, rest 7-11, work 11-16 ... Finish 12 s in: inside cycle 2's work.
        val s = TimerSettings(prepare = 2, work = 5, rest = 4, cycles = 3, sets = 1, gap = 0)
        run(s, 12_000)
        TimerEngine.finishNow()
        val st = TimerEngine.state.value
        assertTrue(st.finished)
        assertTrue(st.finishedEarly)
        assertEquals(Phase.WORK, st.stoppedAt?.phase)
        assertEquals("1/1•2/3", st.counter)                 // where you stopped, not 3/3
        assertEquals(12_000.0, st.elapsedAtFinishMs.toDouble(), 100.0)
        idle(0) // deliver the cue to the listener (it runs on the main looper)
        val fin = cues.last().second as Cue.Finished
        assertTrue("stopped during work -> stop sound", fin.endedWork)
        // Nothing else fires afterwards
        val n = cues.size
        idle(10_000)
        assertEquals(n, cues.size)
    }

    @Test fun `finish button is ignored while locked, and a normal finish isn't 'early'`() {
        val s = TimerSettings(prepare = 0, work = 3, rest = 0, cycles = 1, sets = 1, gap = 0)
        t0 = android.os.SystemClock.elapsedRealtime()
        TimerEngine.start(s)
        idle(1_000)
        TimerEngine.toggleLock()
        TimerEngine.finishNow()
        assertTrue("locked: still running", !TimerEngine.state.value.finished)
        TimerEngine.toggleLock()
        repeat(60) { idle(50) }                               // let it end by itself
        val st = TimerEngine.state.value
        assertTrue(st.finished)
        assertTrue(!st.finishedEarly)
        assertEquals("1/1•1/1", st.counter)
    }

    @Test fun `previous after an accidental finish goes back to where you stopped`() {
        // Work 0-5, rest 5-9, work 9-14. Finish at 6 s (in the rest), then press previous.
        val s = TimerSettings(prepare = 0, work = 5, rest = 4, cycles = 2, sets = 1, gap = 0)
        run(s, 6_000)
        TimerEngine.finishNow()
        TimerEngine.previous()
        val st = TimerEngine.state.value
        assertTrue("back in the workout", !st.finished)
        assertEquals(Phase.REST, st.current?.phase)
        assertTrue("early-finish label cleared", !st.finishedEarly && st.stoppedAt == null)
        // Resume and let it end normally: a normal finish, not 'early'
        TimerEngine.resume()
        repeat(200) { idle(50) }
        assertTrue(TimerEngine.state.value.finished)
        assertTrue(!TimerEngine.state.value.finishedEarly)
    }

    @Test fun `restart after finishing early starts a clean workout`() {
        val s = TimerSettings(prepare = 0, work = 5, rest = 0, cycles = 2, sets = 1, gap = 0)
        run(s, 2_000)
        TimerEngine.finishNow()
        TimerEngine.start(s)
        val st = TimerEngine.state.value
        assertTrue(!st.finished && !st.finishedEarly && st.stoppedAt == null && st.running)
    }

    @Test fun `time mode unchanged - countdown present, no rep cues`() {
        val s = TimerSettings(prepare = 0, work = 5, rest = 0, cycles = 1, sets = 1, gap = 0)
        run(s, 6_000)
        assertEquals(0, cues.count { it.second is Cue.RepPartStart })
        assertEquals(3, cues.count { it.second is Cue.Countdown })
    }

    @Test fun `pausing mid-rep and resuming keeps the rep count right`() {
        val s = TimerSettings(prepare = 0, rest = 0, cycles = 1, sets = 1, gap = 0,
            workMode = WorkMode.REPS, reps = 2, tempo = Tempo(1, 0, 1, 0))
        t0 = android.os.SystemClock.elapsedRealtime()
        TimerEngine.start(s)
        repeat(30) { idle(50) }          // 1.5 s in: rep 1, UP
        TimerEngine.pause()
        idle(10_000)                     // long pause: nothing should fire
        val before = cues.size
        TimerEngine.resume()
        repeat(60) { idle(50) }          // finish
        assertTrue(cues.size > before)
        val parts = cues.mapNotNull { it.second as? Cue.RepPartStart }.map { it.part to it.rep }
        assertEquals(listOf(RepPart.UP to 1, RepPart.DOWN to 2, RepPart.UP to 2), parts)
        assertTrue(cues.last().second is Cue.Finished)
    }
}
