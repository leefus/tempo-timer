package app.tempotimer.log

import androidx.test.core.app.ApplicationProvider
import app.tempotimer.log.data.Backup
import app.tempotimer.log.data.LogRepository
import app.tempotimer.log.db.ExerciseEntity
import app.tempotimer.log.db.LogDatabase
import app.tempotimer.log.model.Measure
import app.tempotimer.log.model.SetType
import app.tempotimer.log.model.Units
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupTest {
    private val json = File("src/main/assets/exercises.json").readText()
    private fun freshRepo(clock: () -> Long = { 5_000_000L }) =
        LogRepository(LogDatabase.inMemory(ApplicationProvider.getApplicationContext()), clock).also {
            runBlocking { it.importLibraryIfNeeded { json } }
        }

    @Test fun `export then import into a fresh phone restores everything, and re-import adds nothing`() = runBlocking {
        var t = 1_000_000L
        val a = freshRepo { t }
        // Data: one custom exercise, one library edit, one superset workout with a warm-up
        val custom = a.addCustomExercise(ExerciseEntity(name = "Pendlay Row", equipment = "barbell", primaryMuscles = "middle back"))
        val plank = a.db.exercises().bySource("Plank")!!
        a.updateExercise(plank.copy(restSec = 45))
        val bench = a.db.exercises().bySource("Barbell_Bench_Press_-_Medium_Grip")!!
        val w = a.startOrResume("Upper")
        val e1 = a.addExercise(w, bench.id, sets = 2)
        a.addExercise(w, custom, sets = 1)
        a.groupWithNext(w, e1)
        val s = a.db.workouts().sets(e1)
        a.updateSet(s[0].copy(type = SetType.WARMUP, weightKg = Units.lbToKg(45.0), reps = 10))
        a.updateSet(s[1].copy(weightKg = Units.lbToKg(135.0), reps = 8, rpe = 8.0))
        a.db.workouts().entries(w).forEach { en -> a.db.workouts().sets(en.id).forEach { a.toggleComplete(it) } }
        t += 3_600_000
        a.finish(w)
        val file = Backup.export(a)

        val b = freshRepo()
        val r = Backup.import(b, file)
        assertEquals(Backup.ImportResult(workouts = 1, skipped = 0, customExercises = 1, programs = 0), r)
        val restored = b.db.workouts().allFinished().single().ordered
        assertEquals(listOf(bench.name, "Pendlay Row"), restored.map { it.exercise.name })
        assertEquals(restored[0].entry.groupId, restored[1].entry.groupId)
        assertTrue(restored[0].entry.groupId != null)
        assertEquals(SetType.WARMUP, restored[0].sets[0].type)
        assertEquals("135", Units.formatLb(restored[0].sets[1].weightKg))
        assertEquals(8.0, restored[0].sets[1].rpe!!, 0.0)
        assertEquals(45, b.db.exercises().bySource("Plank")!!.restSec)

        val again = Backup.import(b, file)                         // merge, not duplicate
        assertEquals(Backup.ImportResult(workouts = 0, skipped = 1, customExercises = 0), again)
        assertEquals(1, b.db.workouts().allFinished().size)
    }

    @Test fun `a changed 'logged as' is kept, unchanged library exercises aren't exported`() = runBlocking {
        val a = freshRepo()
        val e = a.db.exercises().bySource("Barbell_Bench_Press_-_Medium_Grip")!!
        a.updateExercise(e.copy(measure = Measure.PER_SIDE))
        val file = Backup.export(a)
        assertEquals(1, org.json.JSONObject(file).getJSONArray("libraryEdits").length())
        val b = freshRepo()
        Backup.import(b, file)
        assertEquals(Measure.PER_SIDE, b.db.exercises().bySource(e.sourceId!!)!!.measure)
    }

    @Test fun `programs and progress through them survive a restore`() = runBlocking {
        val a = freshRepo()
        val p = app.tempotimer.log.data.Programs(a)
        val spec = app.tempotimer.log.data.ProgramFile.parse("""{"format":"tempo-timer-program","name":"My Plan","weeks":2,
            "days":[{"weeks":"1-2","label":"Mon","name":"Push","exercises":[{"name":"Pendlay Row","sets":"3 x 8"}]}]}""")
        val pid = p.save(spec)
        val day1 = a.db.programs().days(pid).first().day.id
        val w = p.startDay(day1)!!
        a.db.workouts().entries(w).forEach { e -> a.db.workouts().sets(e.id).forEach { a.toggleComplete(it) } }
        a.finish(w)
        val file = Backup.export(a)

        val b = freshRepo()
        val r = Backup.import(b, file)
        assertEquals(1, r.programs); assertEquals(1, r.workouts)
        val bPid = b.db.query("SELECT id FROM program", null).use { c -> c.moveToFirst(); c.getLong(0) }
        val bDays = b.db.programs().days(bPid)
        assertEquals("day 1 still done, day 2 next", bDays[1].day.id, app.tempotimer.log.data.Programs(b).nextDayId(bPid))
        assertEquals(0, Backup.import(b, file).programs)        // no duplicate program
    }

    @Test(expected = IllegalArgumentException::class)
    fun `other files are refused`() { runBlocking { Backup.import(freshRepo(), """{"hello":1}""") } }
}
