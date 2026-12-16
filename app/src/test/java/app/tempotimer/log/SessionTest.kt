package app.tempotimer.log

import androidx.test.core.app.ApplicationProvider
import app.tempotimer.engine.RunState
import app.tempotimer.log.data.LogRepository
import app.tempotimer.log.data.SessionPrefs
import app.tempotimer.log.db.ExerciseEntity
import app.tempotimer.log.db.LogDatabase
import app.tempotimer.log.model.Measure
import app.tempotimer.model.Block
import app.tempotimer.model.SequenceBuilder
import app.tempotimer.model.SessionTimer
import app.tempotimer.model.TimerSettings
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** "My session": warm-up first, your exercises, finisher (Max Trainer) last, timed sets run by the timer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SessionTest {
    private lateinit var db: LogDatabase
    private lateinit var repo: LogRepository
    private var clock = 1_000_000L

    @Before fun setUp() {
        db = LogDatabase.inMemory(ApplicationProvider.getApplicationContext())
        repo = LogRepository(db) { clock }
    }

    @After fun tearDown() = db.close()

    private suspend fun names(w: Long) = db.workouts().full(w)!!.ordered.map { it.exercise.name }

    @Test fun `session - warm-up first, finisher stays last while exercises are added`() = runBlocking {
        val w = repo.startSession("Warm-up", 600, "Max Trainer", 2100)!!
        assertEquals(listOf("Warm-up", "Max Trainer"), names(w))
        val bench = repo.addCustomExercise(ExerciseEntity(name = "Bench"))
        val row = repo.addCustomExercise(ExerciseEntity(name = "Row"))
        repo.addExercise(w, bench); repo.addExercise(w, row)
        assertEquals(listOf("Warm-up", "Bench", "Row", "Max Trainer"), names(w))
        val full = db.workouts().full(w)!!.ordered
        assertEquals(600, full.first().sets.single().timeSec)
        assertEquals(2100, full.last().sets.single().timeSec)
        assertEquals(Measure.TIME, full.last().exercise.measure)
        // A second session can't start while this one is open.
        assertNull(repo.startSession("Warm-up", 600, "Max Trainer", 2100))
    }

    @Test fun `timer result is recorded, and next session reuses the exercise and last time's duration`() = runBlocking {
        val w = repo.startSession("Warm-up", 600, "Max Trainer", 2100)!!
        val maxSet = db.workouts().full(w)!!.ordered.last().sets.single()
        repo.recordTimed(maxSet.id, 2280)  // did 38 min
        val after = db.workouts().set(maxSet.id)!!
        assertEquals(2280, after.timeSec); assertTrue(after.completed)
        clock += 3_600_000
        repo.finish(w)
        clock += 86_400_000
        val w2 = repo.startSession("Warm-up", 600, "max trainer", 2100)!!
        val last = db.workouts().full(w2)!!.ordered.last()
        assertEquals("Max Trainer", last.exercise.name)       // same exercise, so history and Previous line up
        assertEquals(2280, last.sets.single().timeSec)        // starts from what you actually did
        assertEquals(1, db.exercises().all().count { it.name.equals("Max Trainer", true) })
    }

    @Test fun `0 minutes leaves a part out`() = runBlocking {
        val w = repo.startSession("Warm-up", 600, "Max Trainer", 0)!!
        assertEquals(listOf("Warm-up"), names(w))
        val bench = repo.addCustomExercise(ExerciseEntity(name = "Bench"))
        repo.addExercise(w, bench)
        assertEquals(listOf("Warm-up", "Bench"), names(w))  // nothing is held at the bottom
    }

    @Test fun `trained time excludes Prepare, and counts only what was done when finished early`() {
        val countdown = SessionTimer.countdown("Max Trainer", 2100)
        val list = SequenceBuilder.build(countdown)
        assertEquals(5 + 2100, SequenceBuilder.totalSeconds(list))
        val done = RunState(active = true, intervals = list, index = list.size, settings = countdown)
        assertEquals(2100, done.trainedSeconds)
        val early = done.copy(finishedEarly = true, elapsedAtFinishMs = (5 + 1200) * 1000L)
        assertEquals(1200, early.trainedSeconds)
        // A linked multi-block "mix" timer: Prepare 10 s + 15:00 steady + 10 × 0:30/0:30 intervals.
        val mix = TimerSettings(prepare = 10, work = 900, rest = 0, cycles = 1, sets = 1, coolDown = 0, gap = 0,
            blocks = listOf(Block("Intervals", work = 30, rest = 30, cycles = 10, restBefore = 0)))
        val mixList = SequenceBuilder.build(mix)
        assertEquals(900 + 10 * 30 + 9 * 30, RunState(active = true, intervals = mixList, index = mixList.size, settings = mix).trainedSeconds)
    }

    @Test fun `session settings are saved, clamped, and summarised`() {
        val prefs = SessionPrefs(ApplicationProvider.getApplicationContext())
        assertEquals("Warm-up 10 min → your exercises → Max Trainer 35 min", prefs.session.summary)
        prefs.session = SessionPrefs.Session(true, " Jump rope ", 500, "Max Trainer", 40)
        assertEquals("Jump rope", prefs.session.warmupName); assertEquals(120, prefs.session.warmupMin)
        prefs.setTimer(7, "abc"); assertEquals("abc", prefs.timerFor(7))
        prefs.setTimer(7, null); assertNull(prefs.timerFor(7))
        prefs.session = prefs.session.copy(enabled = false)
        assertEquals("Off", prefs.session.summary)
    }
}
