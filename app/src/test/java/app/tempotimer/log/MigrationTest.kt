package app.tempotimer.log

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import app.tempotimer.log.db.LogDatabase
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Your history must survive app updates: build a real v1 database with data, then upgrade it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {
    private val name = "migration-test.db"

    @get:Rule val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), LogDatabase::class.java)

    @Test fun `v1 to v2 keeps exercises, workouts and sets`() {
        helper.createDatabase(name, 1).apply {
            execSQL("INSERT INTO exercise (id, sourceId, name, category, equipment, primaryMuscles, secondaryMuscles, force, mechanic, level, instructions, measure, custom, archived, restSec, note) VALUES (1, NULL, 'Pendlay Row', '', 'barbell', 'middle back', '', '', '', '', '', 'WEIGHT_REPS', 1, 0, 90, 'my note')")
            execSQL("INSERT INTO workout (id, name, startedAt, endedAt, status, note) VALUES (7, 'Upper', 1000, 2000, 'FINISHED', '')")
            execSQL("INSERT INTO workout_exercise (id, workoutId, exerciseId, position, groupId, note, restSec) VALUES (3, 7, 1, 0, NULL, '', NULL)")
            execSQL("INSERT INTO set_entry (id, workoutExerciseId, position, type, weightKg, reps, timeSec, distanceM, rpe, completed, completedAt) VALUES (9, 3, 0, 'NORMAL', 61.2, 8, NULL, NULL, 8.0, 1, 1500)")
            close()
        }
        val db = helper.runMigrationsAndValidate(name, 2, true)   // validates against schemas/2.json
        db.query("SELECT name, restSec, note FROM exercise WHERE id = 1").use { c ->
            c.moveToFirst(); assertEquals("Pendlay Row", c.getString(0)); assertEquals(90, c.getInt(1)); assertEquals("my note", c.getString(2))
        }
        db.query("SELECT weightKg, reps, rpe, targetRepMin FROM set_entry WHERE id = 9").use { c ->
            c.moveToFirst(); assertEquals(61.2, c.getDouble(0), 0.0); assertEquals(8, c.getInt(1)); assertEquals(8.0, c.getDouble(2), 0.0)
            assertEquals(true, c.isNull(3))                         // new column: empty, not garbage
        }
        db.query("SELECT programDayId FROM workout WHERE id = 7").use { c -> c.moveToFirst(); assertEquals(true, c.isNull(0)) }
        db.query("SELECT COUNT(*) FROM program").use { c -> c.moveToFirst(); assertEquals(0, c.getInt(0)) }
        db.close()
    }
}
