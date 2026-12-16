package app.tempotimer.log.data

import android.content.Context
import androidx.room.withTransaction
import app.tempotimer.log.db.ExerciseEntity
import app.tempotimer.log.db.LogDatabase
import app.tempotimer.log.db.SetEntity
import app.tempotimer.log.db.WorkoutEntity
import app.tempotimer.log.db.WorkoutExerciseEntity
import app.tempotimer.log.model.MeasureInference
import app.tempotimer.log.model.SetType
import app.tempotimer.log.model.WorkoutStatus
import org.json.JSONArray
import java.util.Calendar

/** Every logger action goes through here, so the UI stays thin and the rules are testable. */
class LogRepository(val db: LogDatabase, private val now: () -> Long = System::currentTimeMillis) {
    private val ex = db.exercises()
    private val wo = db.workouts()

    // --- Library ------------------------------------------------------------------------------

    /** Loads the bundled dataset once. Safe to call on every start. Returns how many were added. */
    suspend fun importLibraryIfNeeded(json: () -> String): Int {
        if (ex.datasetCount() > 0) return 0
        val items = parseDataset(json())
        db.withTransaction { ex.insertAll(items) }
        return items.size
    }

    suspend fun addCustomExercise(e: ExerciseEntity): Long = ex.insert(e.copy(id = 0, custom = true, sourceId = null))
    suspend fun updateExercise(e: ExerciseEntity) = ex.update(e)

    // --- Workout lifecycle --------------------------------------------------------------------

    /** Returns the workout in progress, starting a new one if there is none. */
    suspend fun startOrResume(name: String? = null): Long =
        wo.active()?.id ?: wo.insertWorkout(WorkoutEntity(name = name ?: defaultName(now()), startedAt = now()))

    suspend fun rename(workoutId: Long, name: String, note: String? = null) {
        val w = wo.full(workoutId)?.workout ?: return
        wo.updateWorkout(w.copy(name = name.ifBlank { w.name }, note = note ?: w.note))
    }

    /**
     * Finishes: drops sets that weren't ticked and exercises left with no ticked sets.
     * Returns the number of completed sets kept (0 = nothing logged; the UI should offer Cancel).
     */
    suspend fun finish(workoutId: Long): Int = db.withTransaction {
        val full = wo.full(workoutId) ?: return@withTransaction 0
        var kept = 0
        for (e in full.ordered) {
            e.sets.filter { !it.completed }.forEach { wo.deleteSet(it.id) }
            val done = e.sets.count { it.completed }
            if (done == 0) wo.deleteEntry(e.entry.id) else kept += done
        }
        renumberEntries(workoutId)
        wo.updateWorkout(full.workout.copy(status = WorkoutStatus.FINISHED, endedAt = now()))
        kept
    }

    /** Discards the workout in progress. */
    suspend fun cancel(workoutId: Long) = wo.deleteWorkout(workoutId)

    /** History delete with undo: hide now (CANCELLED), restore with [restoreFinished]. */
    suspend fun softDelete(workoutId: Long) {
        val w = wo.full(workoutId)?.workout ?: return
        wo.updateWorkout(w.copy(status = WorkoutStatus.CANCELLED))
    }

    suspend fun restoreFinished(workoutId: Long) {
        val w = wo.full(workoutId)?.workout ?: return
        wo.updateWorkout(w.copy(status = WorkoutStatus.FINISHED))
    }

    /** Clears soft-deleted workouts for good (called at start-up). */
    suspend fun purgeDeleted() = db.openHelper.writableDatabase.execSQL("DELETE FROM workout WHERE status = 'CANCELLED'")

    /** Starts a new workout with the same exercises, groups and number of sets (values from Previous). */
    suspend fun repeat(workoutId: Long): Long {
        val src = wo.full(workoutId) ?: return startOrResume()
        val active = wo.active()
        if (active != null) return active.id
        val newId = wo.insertWorkout(WorkoutEntity(name = src.workout.name, startedAt = now()))
        for (e in src.ordered) addExercise(newId, e.exercise.id, sets = e.sets.size.coerceAtLeast(1), groupId = e.entry.groupId)
        return newId
    }

    // --- Exercises in a workout ---------------------------------------------------------------

    /**
     * Adds an exercise with [sets] rows (default: as many as last time, else 3), pre-filled from
     * Previous. Pre-filled values are hints until the set is ticked.
     */
    suspend fun addExercise(workoutId: Long, exerciseId: Long, sets: Int? = null, groupId: Int? = null): Long =
        db.withTransaction {
            val position = wo.entries(workoutId).size
            val entryId = wo.insertEntry(
                WorkoutExerciseEntity(workoutId = workoutId, exerciseId = exerciseId, position = position, groupId = groupId),
            )
            val prev = wo.previousSets(exerciseId, workoutId)
            val count = sets ?: prev.size.takeIf { it > 0 } ?: 3
            wo.insertSets(
                (0 until count).map { i ->
                    val p = prev.getOrNull(i) ?: prev.lastOrNull()
                    SetEntity(
                        workoutExerciseId = entryId, position = i,
                        type = p?.type?.takeIf { it == SetType.WARMUP } ?: SetType.NORMAL,
                        weightKg = p?.weightKg, reps = p?.reps, timeSec = p?.timeSec, distanceM = p?.distanceM,
                    )
                },
            )
            entryId
        }

    suspend fun removeExercise(entryId: Long, workoutId: Long) {
        wo.deleteEntry(entryId)
        renumberEntries(workoutId)
    }

    suspend fun moveExercise(workoutId: Long, entryId: Long, by: Int) = db.withTransaction {
        val list = wo.entries(workoutId).toMutableList()
        val i = list.indexOfFirst { it.id == entryId }
        val j = i + by
        if (i < 0 || j !in list.indices) return@withTransaction
        list.add(j, list.removeAt(i))
        wo.updateEntries(list.mapIndexed { k, e -> e.copy(position = k) })
    }

    /** Swaps the exercise but keeps the set rows (reps kept, weights cleared, unticked). */
    suspend fun replaceExercise(entryId: Long, workoutId: Long, newExerciseId: Long) = db.withTransaction {
        val e = wo.entries(workoutId).firstOrNull { it.id == entryId } ?: return@withTransaction
        wo.updateEntry(e.copy(exerciseId = newExerciseId))
        wo.updateSets(wo.sets(entryId).map { it.copy(weightKg = null, completed = false, completedAt = null) })
    }

    /** Puts this exercise in a superset/circuit with the next one (joins its group if it has one). */
    suspend fun groupWithNext(workoutId: Long, entryId: Long) = db.withTransaction {
        val list = wo.entries(workoutId)
        val i = list.indexOfFirst { it.id == entryId }
        val next = list.getOrNull(i + 1) ?: return@withTransaction
        val cur = list[i]
        val gid = cur.groupId ?: next.groupId ?: ((list.mapNotNull { it.groupId }.maxOrNull() ?: 0) + 1)
        val oldNext = next.groupId
        wo.updateEntries(
            list.map {
                when {
                    it.id == cur.id || it.id == next.id -> it.copy(groupId = gid)
                    oldNext != null && it.groupId == oldNext -> it.copy(groupId = gid) // merge groups
                    else -> it
                }
            },
        )
    }

    suspend fun ungroup(workoutId: Long, entryId: Long) = db.withTransaction {
        val list = wo.entries(workoutId)
        val e = list.firstOrNull { it.id == entryId } ?: return@withTransaction
        val gid = e.groupId ?: return@withTransaction
        wo.updateEntry(e.copy(groupId = null))
        // A group of one is no group.
        val rest = list.filter { it.groupId == gid && it.id != entryId }
        if (rest.size == 1) wo.updateEntry(rest[0].copy(groupId = null))
    }

    suspend fun setEntryNote(entry: WorkoutExerciseEntity, note: String) = wo.updateEntry(entry.copy(note = note))
    suspend fun setEntryRest(entry: WorkoutExerciseEntity, restSec: Int?) = wo.updateEntry(entry.copy(restSec = restSec))

    // --- Sets -------------------------------------------------------------------------------

    /** Adds a row copying the last row's values (the usual "same again"). */
    suspend fun addSet(entryId: Long): Long {
        val sets = wo.sets(entryId)
        val last = sets.lastOrNull()
        return wo.insertSet(
            SetEntity(
                workoutExerciseId = entryId, position = sets.size,
                type = if (last?.type == SetType.WARMUP) SetType.NORMAL else last?.type ?: SetType.NORMAL,
                weightKg = last?.weightKg, reps = last?.reps, timeSec = last?.timeSec, distanceM = last?.distanceM,
            ),
        )
    }

    suspend fun updateSet(set: SetEntity) = wo.updateSet(set)

    /** Ticks/unticks a set. Returns true if it is now completed (the UI starts the rest timer). */
    suspend fun toggleComplete(set: SetEntity): Boolean {
        val done = !set.completed
        wo.updateSet(set.copy(completed = done, completedAt = if (done) now() else null))
        return done
    }

    suspend fun deleteSet(set: SetEntity) = db.withTransaction {
        wo.deleteSet(set.id)
        wo.updateSets(wo.sets(set.workoutExerciseId).mapIndexed { i, s -> s.copy(position = i) })
    }

    suspend fun previous(exerciseId: Long, workoutId: Long): List<SetEntity> = wo.previousSets(exerciseId, workoutId)

    // --- helpers --------------------------------------------------------------------------------

    private suspend fun renumberEntries(workoutId: Long) =
        wo.updateEntries(wo.entries(workoutId).mapIndexed { i, e -> e.copy(position = i) })

    companion object {
        @Volatile private var instance: LogRepository? = null

        fun get(context: Context): LogRepository = instance ?: synchronized(this) {
            instance ?: LogRepository(LogDatabase.get(context)).also { instance = it }
        }

        fun defaultName(time: Long): String {
            val h = Calendar.getInstance().apply { timeInMillis = time }.get(Calendar.HOUR_OF_DAY)
            return when (h) {
                in 4..11 -> "Morning workout"
                in 12..16 -> "Afternoon workout"
                else -> "Evening workout"
            }
        }

        /** Parses the bundled dataset into library rows, inferring how each is measured. */
        fun parseDataset(json: String): List<ExerciseEntity> {
            val arr = JSONArray(json)
            fun JSONArray?.strings(): List<String> = this?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                fun s(k: String) = if (o.isNull(k)) "" else o.optString(k)
                ExerciseEntity(
                    sourceId = s("id"),
                    name = s("name"),
                    category = s("category"),
                    equipment = s("equipment"),
                    primaryMuscles = o.optJSONArray("primaryMuscles").strings().joinToString(","),
                    secondaryMuscles = o.optJSONArray("secondaryMuscles").strings().joinToString(","),
                    force = s("force"),
                    mechanic = s("mechanic"),
                    level = s("level"),
                    instructions = o.optJSONArray("instructions").strings().joinToString("\n"),
                    measure = MeasureInference.infer(s("name"), s("category"), s("equipment")),
                )
            }
        }
    }
}
