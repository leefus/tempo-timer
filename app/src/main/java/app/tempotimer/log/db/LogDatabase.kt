package app.tempotimer.log.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import app.tempotimer.log.model.Measure
import app.tempotimer.log.model.SetType
import app.tempotimer.log.model.WorkoutStatus
import kotlinx.coroutines.flow.Flow

// ---------------------------------------------------------------------------------------------
// Tables
// ---------------------------------------------------------------------------------------------

/** A library exercise: from the bundled public-domain dataset ([sourceId] set) or custom. */
@Entity(tableName = "exercise", indices = [Index("name"), Index(value = ["sourceId"], unique = true)])
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: String? = null,
    val name: String,
    val category: String = "",
    val equipment: String = "",
    val primaryMuscles: String = "",     // comma-separated
    val secondaryMuscles: String = "",
    val force: String = "",
    val mechanic: String = "",
    val level: String = "",
    val instructions: String = "",       // one step per line
    val measure: Measure = Measure.WEIGHT_REPS,
    val custom: Boolean = false,
    val archived: Boolean = false,
    val restSec: Int? = null,            // default auto-rest for this exercise
    val note: String = "",
)

@Entity(tableName = "workout", indices = [Index("status"), Index("endedAt")])
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val status: WorkoutStatus = WorkoutStatus.IN_PROGRESS,
    val note: String = "",
    /** Set when the workout was started from a program day (v2). */
    val programDayId: Long? = null,
)

/** An exercise inside a workout. Entries sharing a [groupId] form a superset/circuit. */
@Entity(
    tableName = "workout_exercise",
    foreignKeys = [
        ForeignKey(WorkoutEntity::class, ["id"], ["workoutId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseEntity::class, ["id"], ["exerciseId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("workoutId"), Index("exerciseId")],
)
data class WorkoutExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val exerciseId: Long,
    val position: Int,
    val groupId: Int? = null,
    val note: String = "",
    val restSec: Int? = null,
    /** From the program (v2): section label, tempo like "3010", planned-exercise note. */
    val section: String? = null,
    val tempo: String? = null,
    val planNote: String? = null,
)

@Entity(
    tableName = "set_entry",
    foreignKeys = [ForeignKey(WorkoutExerciseEntity::class, ["id"], ["workoutExerciseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("workoutExerciseId")],
)
data class SetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutExerciseId: Long,
    val position: Int,
    val type: SetType = SetType.NORMAL,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val timeSec: Int? = null,
    val distanceM: Double? = null,
    val rpe: Double? = null,
    val completed: Boolean = false,
    val completedAt: Long? = null,
    /** Targets from the program (v2), shown as hints. */
    val targetRepMin: Int? = null,
    val targetRepMax: Int? = null,
    val targetRpe: Double? = null,
)

// --- Programs (v2) ----------------------------------------------------------------------------

enum class DayKind { STRENGTH, CARDIO, ACTIVITY, REST }

@Entity(tableName = "program")
data class ProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val weeks: Int,
    val source: String = "",
    val createdAt: Long,
    val activeSince: Long? = null,
)

/** One session of a program. Several sessions can share a week and day label (two-a-days). */
@Entity(
    tableName = "program_day",
    foreignKeys = [ForeignKey(ProgramEntity::class, ["id"], ["programId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("programId")],
)
data class ProgramDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programId: Long,
    val week: Int,
    /** Order within the week (1, 2, 3 …). */
    val position: Int,
    /** e.g. "Monday", "Day 1". */
    val label: String = "",
    val name: String,
    val kind: DayKind = DayKind.STRENGTH,
    val note: String = "",
    val durationMin: Int? = null,
    val hrMin: Int? = null,
    val hrMax: Int? = null,
)

@Entity(
    tableName = "planned_exercise",
    foreignKeys = [
        ForeignKey(ProgramDayEntity::class, ["id"], ["dayId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(ExerciseEntity::class, ["id"], ["exerciseId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("dayId"), Index("exerciseId")],
)
data class PlannedExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayId: Long,
    val exerciseId: Long,
    val position: Int,
    val groupId: Int? = null,
    val section: String? = null,
    val tempo: String? = null,
    val restSec: Int? = null,
    val note: String = "",
)

@Entity(
    tableName = "planned_set",
    foreignKeys = [ForeignKey(PlannedExerciseEntity::class, ["id"], ["plannedExerciseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("plannedExerciseId")],
)
data class PlannedSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val plannedExerciseId: Long,
    val position: Int,
    val type: SetType = SetType.NORMAL,
    val repMin: Int? = null,
    val repMax: Int? = null,
    val weightKg: Double? = null,
    val timeSec: Int? = null,
    val distanceM: Double? = null,
    val rpe: Double? = null,
)

data class PlannedExerciseWithSets(
    @Embedded val planned: PlannedExerciseEntity,
    @Relation(parentColumn = "exerciseId", entityColumn = "id") val exercise: ExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "plannedExerciseId") val sets: List<PlannedSetEntity>,
)

data class ProgramDayFull(
    @Embedded val day: ProgramDayEntity,
    @Relation(entity = PlannedExerciseEntity::class, parentColumn = "id", entityColumn = "dayId")
    val exercises: List<PlannedExerciseWithSets>,
) {
    val ordered get() = exercises.sortedBy { it.planned.position }.map { it.copy(sets = it.sets.sortedBy { s -> s.position }) }
}

/** A day plus whether it's been done (a finished workout points at it). */
data class DayProgressRow(
    val id: Long, val week: Int, val position: Int, val label: String, val name: String, val kind: DayKind,
    val doneCount: Int,
)

data class ProgramSummaryRow(
    val id: Long, val name: String, val weeks: Int, val activeSince: Long?,
    val days: Int, val doneDays: Int,
)

// ---------------------------------------------------------------------------------------------
// Read models
// ---------------------------------------------------------------------------------------------

data class WorkoutExerciseWithSets(
    @Embedded val entry: WorkoutExerciseEntity,
    @Relation(parentColumn = "exerciseId", entityColumn = "id") val exercise: ExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "workoutExerciseId") val sets: List<SetEntity>,
)

data class WorkoutWithExercises(
    @Embedded val workout: WorkoutEntity,
    @Relation(entity = WorkoutExerciseEntity::class, parentColumn = "id", entityColumn = "workoutId")
    val exercises: List<WorkoutExerciseWithSets>,
) {
    val ordered: List<WorkoutExerciseWithSets>
        get() = exercises.sortedBy { it.entry.position }.map { it.copy(sets = it.sets.sortedBy { s -> s.position }) }
}

data class WorkoutSummaryRow(
    val id: Long,
    val name: String,
    val startedAt: Long,
    val endedAt: Long?,
    @ColumnInfo(name = "exerciseCount") val exerciseCount: Int,
)

// ---------------------------------------------------------------------------------------------
// Queries
// ---------------------------------------------------------------------------------------------

@Dao
interface ExerciseDao {
    @Query("SELECT COUNT(*) FROM exercise WHERE sourceId IS NOT NULL")
    suspend fun datasetCount(): Int

    @Query("SELECT sourceId FROM exercise WHERE sourceId IS NOT NULL") suspend fun sourceIds(): List<String>
    @Query("SELECT name FROM exercise") suspend fun allNames(): List<String>

    @Insert suspend fun insertAll(items: List<ExerciseEntity>)
    @Insert suspend fun insert(item: ExerciseEntity): Long
    @Update suspend fun update(item: ExerciseEntity)

    @Query("SELECT * FROM exercise WHERE id = :id") suspend fun get(id: Long): ExerciseEntity?
    @Query("SELECT * FROM exercise WHERE id = :id") fun observe(id: Long): Flow<ExerciseEntity?>

    /** Library search: name contains the text; optional muscle and equipment filters. */
    @Query(
        """SELECT * FROM exercise WHERE archived = 0
           AND name LIKE '%' || :text || '%'
           AND (:muscle = '' OR primaryMuscles LIKE '%' || :muscle || '%')
           AND (:equipment = '' OR equipment = :equipment)
           ORDER BY custom DESC, name COLLATE NOCASE""",
    )
    fun search(text: String, muscle: String, equipment: String): Flow<List<ExerciseEntity>>

    /** Alternatives for Replace: same primary muscle, recently used first. */
    @Query(
        """SELECT e.* FROM exercise e WHERE e.archived = 0 AND e.id != :excludeId
           AND e.primaryMuscles LIKE '%' || :muscle || '%'
           ORDER BY (SELECT MAX(w.startedAt) FROM workout_exercise we JOIN workout w ON w.id = we.workoutId
                     WHERE we.exerciseId = e.id) DESC, e.name COLLATE NOCASE LIMIT 60""",
    )
    fun alternatives(muscle: String, excludeId: Long): Flow<List<ExerciseEntity>>

    @Query("SELECT DISTINCT equipment FROM exercise WHERE equipment != '' ORDER BY equipment")
    fun equipmentList(): Flow<List<String>>

    @Query("SELECT * FROM exercise WHERE custom = 1") suspend fun customs(): List<ExerciseEntity>
    @Query("SELECT * FROM exercise") suspend fun all(): List<ExerciseEntity>
    @Query("SELECT * FROM exercise WHERE sourceId = :sourceId") suspend fun bySource(sourceId: String): ExerciseEntity?
}

@Dao
interface WorkoutDao {
    @Insert suspend fun insertWorkout(w: WorkoutEntity): Long
    @Update suspend fun updateWorkout(w: WorkoutEntity)
    @Query("DELETE FROM workout WHERE id = :id") suspend fun deleteWorkout(id: Long)

    @Insert suspend fun insertEntry(e: WorkoutExerciseEntity): Long
    @Update suspend fun updateEntry(e: WorkoutExerciseEntity)
    @Update suspend fun updateEntries(e: List<WorkoutExerciseEntity>)
    @Query("DELETE FROM workout_exercise WHERE id = :id") suspend fun deleteEntry(id: Long)

    @Insert suspend fun insertSet(s: SetEntity): Long
    @Insert suspend fun insertSets(s: List<SetEntity>)
    @Update suspend fun updateSet(s: SetEntity)
    @Update suspend fun updateSets(s: List<SetEntity>)
    @Query("DELETE FROM set_entry WHERE id = :id") suspend fun deleteSet(id: Long)

    @Query("SELECT * FROM workout WHERE status = 'IN_PROGRESS' ORDER BY startedAt DESC LIMIT 1")
    fun observeActive(): Flow<WorkoutEntity?>

    @Query("SELECT * FROM workout WHERE status = 'IN_PROGRESS' ORDER BY startedAt DESC LIMIT 1")
    suspend fun active(): WorkoutEntity?

    @Transaction @Query("SELECT * FROM workout WHERE id = :id")
    fun observeFull(id: Long): Flow<WorkoutWithExercises?>

    @Transaction @Query("SELECT * FROM workout WHERE id = :id")
    suspend fun full(id: Long): WorkoutWithExercises?

    /** Finished workouts started at or after [since] (for the weekly summary). */
    @Transaction @Query("SELECT * FROM workout WHERE status = 'FINISHED' AND startedAt >= :since")
    fun observeFinishedSince(since: Long): Flow<List<WorkoutWithExercises>>

    @Query("SELECT * FROM workout_exercise WHERE workoutId = :workoutId ORDER BY position")
    suspend fun entries(workoutId: Long): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM set_entry WHERE workoutExerciseId = :entryId ORDER BY position")
    suspend fun sets(entryId: Long): List<SetEntity>

    @Query("SELECT * FROM set_entry WHERE id = :id") suspend fun set(id: Long): SetEntity?

    /**
     * "Previous": the completed sets of this exercise from the most recently finished workout
     * that contains it (excluding [excludeWorkoutId], the one being logged).
     */
    @Query(
        """SELECT s.* FROM set_entry s WHERE s.completed = 1 AND s.workoutExerciseId = (
               SELECT we.id FROM workout_exercise we JOIN workout w ON w.id = we.workoutId
               WHERE we.exerciseId = :exerciseId AND w.status = 'FINISHED' AND w.id != :excludeWorkoutId
                 AND EXISTS (SELECT 1 FROM set_entry s2 WHERE s2.workoutExerciseId = we.id AND s2.completed = 1)
               ORDER BY w.endedAt DESC, we.id DESC LIMIT 1)
           ORDER BY s.position""",
    )
    suspend fun previousSets(exerciseId: Long, excludeWorkoutId: Long): List<SetEntity>

    @Query(
        """SELECT w.id, w.name, w.startedAt, w.endedAt,
               (SELECT COUNT(*) FROM workout_exercise we WHERE we.workoutId = w.id) AS exerciseCount
           FROM workout w WHERE w.status = 'FINISHED' ORDER BY w.endedAt DESC""",
    )
    fun history(): Flow<List<WorkoutSummaryRow>>

    @Transaction @Query("SELECT * FROM workout WHERE status = 'FINISHED' ORDER BY endedAt")
    suspend fun allFinished(): List<WorkoutWithExercises>

    @Query("DELETE FROM workout") suspend fun deleteAllWorkouts()
}

@Dao
interface ProgramDao {
    @Insert suspend fun insertProgram(p: ProgramEntity): Long
    @Update suspend fun updateProgram(p: ProgramEntity)
    @Query("DELETE FROM program WHERE id = :id") suspend fun deleteProgram(id: Long)
    @Insert suspend fun insertDay(d: ProgramDayEntity): Long
    @Update suspend fun updateDay(d: ProgramDayEntity)
    @Query("DELETE FROM program_day WHERE id = :id") suspend fun deleteDay(id: Long)
    @Insert suspend fun insertPlanned(e: PlannedExerciseEntity): Long
    @Insert suspend fun insertPlannedSets(s: List<PlannedSetEntity>)
    @Query("DELETE FROM planned_exercise WHERE dayId = :dayId") suspend fun clearDay(dayId: Long)

    @Query("SELECT * FROM program WHERE id = :id") suspend fun program(id: Long): ProgramEntity?
    @Query("SELECT * FROM program WHERE id = :id") fun observeProgram(id: Long): Flow<ProgramEntity?>

    @Query(
        """SELECT p.id, p.name, p.weeks, p.activeSince,
               (SELECT COUNT(*) FROM program_day d WHERE d.programId = p.id AND d.kind != 'REST') AS days,
               (SELECT COUNT(*) FROM program_day d WHERE d.programId = p.id AND d.kind != 'REST' AND EXISTS
                   (SELECT 1 FROM workout w WHERE w.programDayId = d.id AND w.status = 'FINISHED')) AS doneDays
           FROM program p ORDER BY (p.activeSince IS NULL), p.activeSince DESC, p.createdAt DESC""",
    )
    fun programs(): Flow<List<ProgramSummaryRow>>

    @Query(
        """SELECT d.id, d.week, d.position, d.label, d.name, d.kind,
               (SELECT COUNT(*) FROM workout w WHERE w.programDayId = d.id AND w.status = 'FINISHED') AS doneCount
           FROM program_day d WHERE d.programId = :programId ORDER BY d.week, d.position""",
    )
    fun dayProgress(programId: Long): Flow<List<DayProgressRow>>

    @Transaction @Query("SELECT * FROM program_day WHERE id = :dayId")
    suspend fun day(dayId: Long): ProgramDayFull?

    @Transaction @Query("SELECT * FROM program_day WHERE id = :dayId")
    fun observeDay(dayId: Long): Flow<ProgramDayFull?>

    @Transaction @Query("SELECT * FROM program_day WHERE programId = :programId ORDER BY week, position")
    suspend fun days(programId: Long): List<ProgramDayFull>

    @Query("UPDATE program SET activeSince = NULL WHERE id != :keepId")
    suspend fun clearOtherActive(keepId: Long)
}

@Database(
    entities = [
        ExerciseEntity::class, WorkoutEntity::class, WorkoutExerciseEntity::class, SetEntity::class,
        ProgramEntity::class, ProgramDayEntity::class, PlannedExerciseEntity::class, PlannedSetEntity::class,
    ],
    version = 2,
    exportSchema = true,
    // v1 -> v2 only adds tables and nullable columns, so Room can migrate automatically.
    // MigrationTest checks it against the real v1 schema with data in it.
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class LogDatabase : RoomDatabase() {
    abstract fun exercises(): ExerciseDao
    abstract fun workouts(): WorkoutDao
    abstract fun programs(): ProgramDao

    companion object {
        @Volatile private var instance: LogDatabase? = null

        fun get(context: Context): LogDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, LogDatabase::class.java, "log.db")
                .build().also { instance = it }
        }

        /** For tests. */
        fun inMemory(context: Context): LogDatabase =
            Room.inMemoryDatabaseBuilder(context, LogDatabase::class.java).allowMainThreadQueries()
                // Run queries on the calling thread so UI tests are deterministic (no background pool).
                .setQueryExecutor { it.run() }.setTransactionExecutor { it.run() }
                .build()
    }
}
