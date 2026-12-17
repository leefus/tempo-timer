package app.tempotimer.log

import androidx.test.core.app.ApplicationProvider
import app.tempotimer.log.data.LogRepository
import app.tempotimer.log.db.ExerciseEntity
import app.tempotimer.log.db.LogDatabase
import app.tempotimer.log.model.Measure
import app.tempotimer.log.model.SetType
import app.tempotimer.log.model.Units
import app.tempotimer.log.model.WorkoutStatus
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogRepositoryTest {
    private lateinit var db: LogDatabase
    private lateinit var repo: LogRepository
    private var clock = 1_000_000L
    private var bench = 0L
    private var row = 0L

    @Before fun setUp() = runBlocking {
        db = LogDatabase.inMemory(ApplicationProvider.getApplicationContext())
        repo = LogRepository(db) { clock }
        bench = repo.addCustomExercise(ExerciseEntity(name = "Bench", equipment = "barbell", primaryMuscles = "chest"))
        row = repo.addCustomExercise(ExerciseEntity(name = "Row", equipment = "barbell", primaryMuscles = "middle back"))
    }

    @After fun tearDown() = db.close()

    private val wo get() = db.workouts()

    /** Logs a finished workout of [exercise] with the given (lb, reps) sets. */
    private suspend fun logWorkout(exercise: Long, vararg sets: Pair<Double, Int>): Long {
        val w = repo.startOrResume()
        val e = repo.addExercise(w, exercise, sets = sets.size)
        wo.sets(e).zip(sets).forEach { (s, v) ->
            repo.updateSet(s.copy(weightKg = Units.lbToKg(v.first), reps = v.second))
        }
        wo.sets(e).forEach { repo.toggleComplete(it) }
        clock += 3_600_000
        repo.finish(w)
        return w
    }

    @Test fun `bundled library imports once, with measures inferred`() = runBlocking {
        val json = File("src/main/assets/exercises.json").readText()
        assertEquals(887, repo.importLibraryIfNeeded { json })
        assertEquals(0, repo.importLibraryIfNeeded { json })     // second start: nothing added
        val plank = db.exercises().bySource("Plank")
        assertEquals(Measure.TIME, plank?.measure)
        val all = db.exercises().all().filter { it.sourceId != null }
        // Sanity: every measure type occurs, and weight × reps is the most common
        val byMeasure = all.groupingBy { it.measure }.eachCount()
        assertEquals(Measure.entries.toSet(), byMeasure.keys)
        assertEquals(Measure.WEIGHT_REPS, byMeasure.maxBy { it.value }.key)
    }

    @Test fun `add-on exercises sync once and never duplicate your own`() = runBlocking {
        repo.importLibraryIfNeeded { File("src/main/assets/exercises.json").readText() }
        // You already made "Dragon Flag" yourself (e.g. from a program import)
        val mine = repo.addCustomExercise(ExerciseEntity(name = "dragon flag", measure = Measure.BODYWEIGHT))
        val extra = File("src/main/assets/exercises-extra.json").readText()
        assertEquals(7, repo.syncLibrary { extra })           // 8 in the file, yours is kept
        assertEquals(0, repo.syncLibrary { extra })           // next start: nothing added
        val all = db.exercises().all()
        assertEquals(1, all.count { it.name.equals("Dragon Flag", ignoreCase = true) })
        assertEquals(mine, all.first { it.name.equals("Dragon Flag", ignoreCase = true) }.id)
        assertEquals(Measure.PER_SIDE, db.exercises().bySource("tt_Incline_One-Arm_Push-Up")?.measure)
        assertEquals(Measure.BODYWEIGHT, db.exercises().bySource("tt_Planche_Push-Up")?.measure)
        assertEquals(887 + 7, all.count { it.sourceId != null })
    }

    @Test fun `only one workout in progress - start resumes it`() = runBlocking {
        val a = repo.startOrResume()
        assertEquals(a, repo.startOrResume())
    }

    @Test fun `new exercise gets 3 empty sets the first time`() = runBlocking {
        val w = repo.startOrResume()
        val e = repo.addExercise(w, bench)
        val sets = wo.sets(e)
        assertEquals(3, sets.size)
        assertTrue(sets.all { it.weightKg == null && !it.completed })
    }

    @Test fun `previous comes from the latest finished workout and pre-fills the next one`() = runBlocking {
        logWorkout(bench, 30.0 to 8, 30.0 to 8)
        logWorkout(bench, 35.0 to 8, 35.0 to 7, 35.0 to 6)          // latest
        val w = repo.startOrResume()
        val prev = repo.previous(bench, w)
        assertEquals(listOf(8, 7, 6), prev.map { it.reps })
        val e = repo.addExercise(w, bench)
        val sets = wo.sets(e)
        assertEquals(3, sets.size)                                    // same count as last time
        assertEquals("35", Units.formatLb(sets[0].weightKg))
        assertTrue("pre-filled values aren't completed", sets.none { it.completed })
        assertEquals(listOf(8, 7, 6), repo.previous(bench, w).map { it.reps }) // own workout excluded
    }

    @Test fun `finish keeps ticked sets only and drops empty exercises`() = runBlocking {
        val w = repo.startOrResume()
        val b = repo.addExercise(w, bench)
        repo.addExercise(w, row)                                      // never ticked
        repo.toggleComplete(wo.sets(b)[0])
        assertEquals(1, repo.finish(w))
        val full = wo.full(w)!!
        assertEquals(WorkoutStatus.FINISHED, full.workout.status)
        assertNotNull(full.workout.endedAt)
        assertEquals(listOf(bench), full.ordered.map { it.exercise.id })
        assertEquals(1, full.ordered[0].sets.size)
        assertNull(wo.active())
    }

    @Test fun `cancel discards the workout`() = runBlocking {
        val w = repo.startOrResume()
        repo.addExercise(w, bench)
        repo.cancel(w)
        assertNull(wo.full(w))
    }

    @Test fun `add set copies the last row, delete renumbers`() = runBlocking {
        val w = repo.startOrResume()
        val e = repo.addExercise(w, bench, sets = 1)
        repo.updateSet(wo.sets(e)[0].copy(weightKg = Units.lbToKg(40.0), reps = 10, type = SetType.WARMUP))
        repo.addSet(e)
        val sets = wo.sets(e)
        assertEquals("40", Units.formatLb(sets[1].weightKg))
        assertEquals(SetType.NORMAL, sets[1].type)                   // a warm-up isn't copied as a warm-up
        repo.deleteSet(sets[0])
        assertEquals(listOf(0), wo.sets(e).map { it.position })
    }

    @Test fun `supersets - group, merge, ungroup`() = runBlocking {
        val w = repo.startOrResume()
        val a = repo.addExercise(w, bench)
        val b = repo.addExercise(w, row)
        val c = repo.addExercise(w, bench)
        repo.groupWithNext(w, a)                                      // a+b
        repo.groupWithNext(w, b)                                      // a+b+c (circuit)
        val g = wo.entries(w).map { it.groupId }
        assertTrue(g.all { it != null && it == g[0] })
        repo.ungroup(w, c)
        repo.ungroup(w, b)                                            // leaves a alone -> no group
        assertTrue(wo.entries(w).all { it.groupId == null })
    }

    @Test fun `move and replace`() = runBlocking {
        val w = repo.startOrResume()
        val a = repo.addExercise(w, bench)
        val b = repo.addExercise(w, row)
        repo.moveExercise(w, b, -1)
        assertEquals(listOf(b, a), wo.entries(w).map { it.id })
        repo.updateSet(wo.sets(a)[0].copy(weightKg = 50.0, reps = 5, completed = true))
        repo.replaceExercise(a, w, row)
        val s = wo.sets(a)[0]
        assertEquals(row, wo.entries(w).first { it.id == a }.exerciseId)
        assertEquals(5, s.reps); assertNull(s.weightKg); assertTrue(!s.completed)
    }

    @Test fun `repeat copies exercises, groups and set counts`() = runBlocking {
        val src = repo.startOrResume()
        val a = repo.addExercise(src, bench, sets = 2)
        repo.addExercise(src, row, sets = 4)
        repo.groupWithNext(src, a)
        wo.entries(src).forEach { e -> wo.sets(e.id).forEach { repo.toggleComplete(it) } }
        repo.finish(src)
        val copy = repo.repeat(src)
        val entries = wo.full(copy)!!.ordered
        assertEquals(listOf(bench, row), entries.map { it.exercise.id })
        assertEquals(listOf(2, 4), entries.map { it.sets.size })
        assertTrue(entries[0].entry.groupId != null && entries[0].entry.groupId == entries[1].entry.groupId)
    }

    @Test fun `history delete is undoable, then purged`() = runBlocking {
        val w = logWorkout(bench, 30.0 to 8)
        repo.softDelete(w)
        assertEquals(WorkoutStatus.CANCELLED, wo.full(w)!!.workout.status)
        repo.restoreFinished(w)
        assertEquals(WorkoutStatus.FINISHED, wo.full(w)!!.workout.status)
        repo.softDelete(w)
        repo.purgeDeleted()
        assertNull(wo.full(w))
    }
}
