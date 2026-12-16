package app.tempotimer.log.data

import androidx.room.withTransaction
import app.tempotimer.log.db.DayKind
import app.tempotimer.log.db.ExerciseEntity
import app.tempotimer.log.db.PlannedExerciseEntity
import app.tempotimer.log.db.PlannedSetEntity
import app.tempotimer.log.db.ProgramDayEntity
import app.tempotimer.log.db.ProgramEntity
import app.tempotimer.log.db.SetEntity
import app.tempotimer.log.db.WorkoutEntity
import app.tempotimer.log.db.WorkoutExerciseEntity
import app.tempotimer.log.model.DaySpec
import app.tempotimer.log.model.ExerciseSpec
import app.tempotimer.log.model.Measure
import app.tempotimer.log.model.MeasureInference
import app.tempotimer.log.model.ProgramSpec
import app.tempotimer.log.model.SetNotation
import app.tempotimer.log.model.SetSpec
import app.tempotimer.log.model.SetType
import app.tempotimer.log.model.Units
import app.tempotimer.log.model.WorkoutStatus
import org.json.JSONArray
import org.json.JSONObject

/** The program file format ("tempo-timer-program", see docs/program-format.md). */
object ProgramFile {
    const val FORMAT = "tempo-timer-program"

    fun parse(json: String): ProgramSpec {
        val o = JSONObject(json)
        require(o.optString("format") == FORMAT) { "Not a Tempo Timer program file." }
        val days = o.getJSONArray("days").objects().map { d ->
            DaySpec(
                weeks = weeksOf(d),
                label = d.optString("label"),
                name = d.getString("name"),
                kind = DayKind.entries.firstOrNull { it.name == d.optString("kind").uppercase() } ?: DayKind.STRENGTH,
                note = d.optString("note"),
                durationMin = d.optIntOrNull("durationMin"),
                hrMin = d.optJSONArray("hr")?.optInt(0),
                hrMax = d.optJSONArray("hr")?.optInt(1),
                exercises = d.optJSONArray("exercises")?.objects()?.map(::exerciseOf).orEmpty(),
            )
        }
        val weeks = o.optIntOrNull("weeks") ?: days.flatMap { it.weeks }.maxOrNull() ?: 1
        return ProgramSpec(o.getString("name"), o.optString("description"), o.optString("source"), weeks, days)
    }

    private fun exerciseOf(e: JSONObject): ExerciseSpec {
        val setsValue = e.opt("sets")
        var restSec = e.optIntOrNull("rest")
        var tempo = e.optString("tempo").ifBlank { null }
        var perSide = false
        var timed = false
        var leftover = ""
        val sets: List<SetSpec> = when (setsValue) {
            is String -> SetNotation.parse(setsValue).also {
                restSec = restSec ?: it.restSec; tempo = tempo ?: it.tempo
                perSide = it.perSide; timed = it.timed; leftover = it.leftover
            }.sets
            is JSONArray -> setsValue.objects().map { s ->
                val reps = s.opt("reps")
                val (a, b) = when (reps) {
                    is Int -> reps to reps
                    is String -> reps.split("-").map { it.trim().toIntOrNull() }.let { it.getOrNull(0) to (it.getOrNull(1) ?: it.getOrNull(0)) }
                    else -> null to null
                }
                SetSpec(
                    type = SetType.entries.firstOrNull { it.name == s.optString("type").uppercase() }
                        ?: if (reps is String && reps.equals("AMRAP", true)) SetType.AMRAP else SetType.NORMAL,
                    repMin = a, repMax = b,
                    weightLb = s.optDoubleOrNull("lb"), timeSec = s.optIntOrNull("time"),
                    distanceYd = s.optDoubleOrNull("yd"), rpe = s.optDoubleOrNull("rpe"),
                )
            }
            else -> emptyList()
        }
        val measure = Measure.entries.firstOrNull { it.name == e.optString("measure").uppercase() }
            ?: if (perSide) Measure.PER_SIDE else if (timed) Measure.TIME else null
        return ExerciseSpec(
            name = e.getString("name").trim(),
            sourceId = e.optString("library").ifBlank { null },
            measure = measure,
            section = e.optString("section").ifBlank { null },
            group = e.optIntOrNull("group"),
            tempo = tempo,
            restSec = restSec,
            note = listOf(e.optString("note"), leftover).filter { it.isNotBlank() }.joinToString(" · "),
            sets = sets,
        )
    }

    /** "week": 3 · "weeks": [1, 2] · "weeks": "1-6" · "weeks": "1,3,5". */
    private fun weeksOf(d: JSONObject): List<Int> {
        d.optIntOrNull("week")?.let { return listOf(it) }
        return when (val w = d.opt("weeks")) {
            is JSONArray -> (0 until w.length()).map { w.getInt(it) }
            is String -> w.split(",").flatMap { part ->
                val r = part.trim().split("-").mapNotNull { it.trim().toIntOrNull() }
                if (r.size == 2) (r[0]..r[1]).toList() else r
            }
            is Int -> listOf(w)
            else -> listOf(1)
        }
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.optIntOrNull(k: String): Int? = if (has(k) && !isNull(k)) optInt(k) else null
    private fun JSONObject.optDoubleOrNull(k: String): Double? = if (has(k) && !isNull(k)) optDouble(k) else null
}

/** Saving programs, matching their exercises to the library, and starting program days. */
class Programs(private val repo: LogRepository) {
    private val db = repo.db
    private val ex = db.exercises()
    private val pd = db.programs()
    private val wo = db.workouts()

    /** How one exercise name in a program will be handled: an existing library exercise, or new. */
    data class Match(val name: String, val existing: ExerciseEntity?)

    /** Preview, without saving: which names match the library and which become custom exercises. */
    suspend fun resolve(spec: ProgramSpec): List<Match> {
        val all = ex.all()
        return spec.days.flatMap { it.exercises }.distinctBy { key(it) }.map { Match(it.name, find(it, all)) }
    }

    /** Saves the program (creating custom exercises for unknown names). Returns its id. */
    suspend fun save(spec: ProgramSpec, now: Long = System.currentTimeMillis()): Long = db.withTransaction {
        val all = ex.all().toMutableList()
        val ids = mutableMapOf<String, Long>()
        suspend fun idFor(e: ExerciseSpec): Long = ids.getOrPut(key(e)) {
            find(e, all)?.id ?: ExerciseEntity(
                name = e.name, equipment = guessEquipment(e.name), custom = true,
                measure = e.measure ?: MeasureInference.infer(e.name, null, guessEquipment(e.name)),
            ).let { c -> ex.insert(c).also { all += c.copy(id = it) } }
        }
        val programId = pd.insertProgram(ProgramEntity(name = spec.name, description = spec.description, weeks = spec.weeks, source = spec.source, createdAt = now))
        // Expand days per week; position = order of appearance within that week.
        val positions = mutableMapOf<Int, Int>()
        for (week in 1..spec.weeks) {
            for (d in spec.days.filter { week in it.weeks }) {
                val pos = (positions[week] ?: 0) + 1
                positions[week] = pos
                val dayId = pd.insertDay(ProgramDayEntity(
                    programId = programId, week = week, position = pos, label = d.label, name = d.name, kind = d.kind,
                    note = d.note, durationMin = d.durationMin, hrMin = d.hrMin, hrMax = d.hrMax,
                ))
                d.exercises.forEachIndexed { i, e ->
                    val peId = pd.insertPlanned(PlannedExerciseEntity(
                        dayId = dayId, exerciseId = idFor(e), position = i, groupId = e.group,
                        section = e.section, tempo = e.tempo, restSec = e.restSec, note = e.note,
                    ))
                    pd.insertPlannedSets(e.sets.mapIndexed { j, s ->
                        PlannedSetEntity(
                            plannedExerciseId = peId, position = j, type = s.type, repMin = s.repMin, repMax = s.repMax,
                            weightKg = s.weightLb?.let(Units::lbToKg), timeSec = s.timeSec,
                            distanceM = s.distanceYd?.let { it * 0.9144 }, rpe = s.rpe,
                        )
                    })
                }
            }
        }
        programId
    }

    /** Makes this the active program (the one "Resume" follows). */
    suspend fun activate(programId: Long, now: Long = System.currentTimeMillis()) = db.withTransaction {
        val p = pd.program(programId) ?: return@withTransaction
        if (p.activeSince == null) pd.updateProgram(p.copy(activeSince = now))
        pd.clearOtherActive(programId)
    }

    /** The next day to do: first non-rest day, in order, without a finished workout. */
    suspend fun nextDayId(programId: Long): Long? =
        pd.days(programId).firstOrNull { d ->
            d.day.kind != DayKind.REST && wo.allFinished().none { it.workout.programDayId == d.day.id }
        }?.day?.id

    /**
     * Starts a program day as a workout, pre-filled from the plan: planned weight (else last
     * time's), reps set to the top of the target range, targets kept as hints.
     * Returns null if another workout is already in progress.
     */
    suspend fun startDay(dayId: Long, now: Long = System.currentTimeMillis()): Long? = db.withTransaction {
        if (wo.active() != null) return@withTransaction null
        val day = pd.day(dayId) ?: return@withTransaction null
        val program = pd.program(day.day.programId)
        val title = listOf(day.day.label, day.day.name).filter { it.isNotBlank() }.joinToString(" · ")
        val wid = wo.insertWorkout(WorkoutEntity(
            name = "${program?.name ?: "Program"} W${day.day.week}: $title".take(80), startedAt = now, programDayId = dayId,
            note = day.day.note,
        ))
        day.ordered.forEachIndexed { i, pe ->
            val entryId = wo.insertEntry(WorkoutExerciseEntity(
                workoutId = wid, exerciseId = pe.exercise.id, position = i, groupId = pe.planned.groupId,
                restSec = pe.planned.restSec, section = pe.planned.section, tempo = pe.planned.tempo,
                planNote = pe.planned.note.ifBlank { null },
            ))
            val prev = wo.previousSets(pe.exercise.id, wid)
            val planned = pe.sets.ifEmpty { listOf(PlannedSetEntity(plannedExerciseId = 0, position = 0)) }
            wo.insertSets(planned.mapIndexed { j, s ->
                SetEntity(
                    workoutExerciseId = entryId, position = j, type = s.type,
                    weightKg = s.weightKg ?: (prev.getOrNull(j) ?: prev.lastOrNull())?.weightKg,
                    reps = s.repMax ?: s.repMin, timeSec = s.timeSec, distanceM = s.distanceM,
                    targetRepMin = s.repMin, targetRepMax = s.repMax, targetRpe = s.rpe,
                )
            })
        }
        program?.let { activate(it.id, now) }
        wid
    }

    /** Cardio/activity days: tick them off without logging sets. */
    suspend fun markDayDone(dayId: Long, now: Long = System.currentTimeMillis()) {
        val day = pd.day(dayId)?.day ?: return
        val minutes = day.durationMin ?: 0
        wo.insertWorkout(WorkoutEntity(
            name = listOf(day.label, day.name).filter { it.isNotBlank() }.joinToString(" · "),
            startedAt = now - minutes * 60_000L, endedAt = now, status = WorkoutStatus.FINISHED,
            programDayId = dayId, note = day.note,
        ))
        pd.program(day.programId)?.let { activate(it.id, now) }
    }

    /** Program as a file (to share or back up). */
    suspend fun export(programId: Long): String {
        val p = pd.program(programId) ?: error("No program")
        val days = pd.days(programId)
        return JSONObject().put("format", ProgramFile.FORMAT).put("version", 1).put("name", p.name)
            .put("description", p.description).put("source", p.source).put("weeks", p.weeks)
            .put("days", JSONArray().apply {
                days.forEach { d ->
                    put(JSONObject().put("week", d.day.week).put("label", d.day.label).put("name", d.day.name)
                        .put("kind", d.day.kind.name).put("note", d.day.note).putOpt("durationMin", d.day.durationMin)
                        .apply { if (d.day.hrMin != null) put("hr", JSONArray().put(d.day.hrMin).put(d.day.hrMax)) }
                        .put("exercises", JSONArray().apply {
                            d.ordered.forEach { e ->
                                put(JSONObject().put("name", e.exercise.name).putOpt("library", e.exercise.sourceId)
                                    .put("measure", e.exercise.measure.name).putOpt("section", e.planned.section)
                                    .putOpt("group", e.planned.groupId).putOpt("tempo", e.planned.tempo)
                                    .putOpt("rest", e.planned.restSec).put("note", e.planned.note)
                                    .put("sets", JSONArray().apply {
                                        e.sets.forEach { s ->
                                            put(JSONObject().put("type", s.type.name)
                                                .putOpt("reps", s.repMin?.let { a -> if (s.repMax != null && s.repMax != a) "$a-${s.repMax}" else "$a" })
                                                .putOpt("lb", s.weightKg?.let { Units.formatLb(it).toDouble() })
                                                .putOpt("time", s.timeSec).putOpt("yd", s.distanceM?.let { it / 0.9144 }).putOpt("rpe", s.rpe))
                                        }
                                    }))
                            }
                        }))
                }
            }).toString(1)
    }

    // --- matching -------------------------------------------------------------------------------

    private fun key(e: ExerciseSpec) = e.sourceId ?: norm(e.name)

    private fun find(e: ExerciseSpec, all: List<ExerciseEntity>): ExerciseEntity? {
        e.sourceId?.let { id -> all.firstOrNull { it.sourceId == id }?.let { return it } }
        all.firstOrNull { it.name.equals(e.name, ignoreCase = true) && !it.archived }?.let { return it }
        val n = norm(e.name)
        return all.filter { !it.archived && norm(it.name) == n }.minByOrNull { if (it.custom) 0 else 1 }
    }

    companion object {
        /** Loose name key: lowercase, no punctuation or spaces, plural "s" dropped per word. */
        fun norm(name: String): String = name.lowercase()
            .replace(Regex("[^a-z0-9 ]"), " ")
            .split(Regex("\\s+")).filter { it.isNotBlank() }
            .joinToString("") { if (it.length > 3 && it.endsWith("s") && !it.endsWith("ss")) it.dropLast(1) else it }

        fun guessEquipment(name: String): String {
            val n = name.lowercase()
            return when {
                "barbell" in n || "ez-bar" in n || "ez bar" in n -> "barbell"
                "dumbbell" in n || "db " in "$n " -> "dumbbell"
                "kettlebell" in n -> "kettlebells"
                "cable" in n || "pull-down" in n || "pulldown" in n || "rope" in n -> "cable"
                "band" in n -> "bands"
                "machine" in n || "pec deck" in n || "leg press" in n || "leg curl" in n || "leg extension" in n -> "machine"
                listOf("push-up", "pushup", "pull-up", "pullup", "chin-up", "burpee", "body-weight", "bodyweight", "plank", "dip", "jump", "crunch", "bicycle", "mountain climber").any { it in n } -> "body only"
                else -> "other"
            }
        }
    }
}
