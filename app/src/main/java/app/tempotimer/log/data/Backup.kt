package app.tempotimer.log.data

import androidx.room.withTransaction
import app.tempotimer.log.db.ExerciseEntity
import app.tempotimer.log.db.SetEntity
import app.tempotimer.log.db.WorkoutEntity
import app.tempotimer.log.db.WorkoutExerciseEntity
import app.tempotimer.log.model.Measure
import app.tempotimer.log.model.SetType
import app.tempotimer.log.model.WorkoutStatus
import org.json.JSONArray
import org.json.JSONObject

/**
 * Backup file (JSON): custom exercises, your edits to library exercises, and finished workouts.
 * Import **merges**: it never deletes; workouts already present (same start time + name) are skipped.
 * Library exercises are referenced by their dataset id, custom ones by name.
 */
object Backup {
    const val FORMAT = "tempo-timer-log"
    /** v2 adds programs and links from workouts to program days. v1 files still import. */
    const val VERSION = 2

    data class ImportResult(val workouts: Int, val skipped: Int, val customExercises: Int, val programs: Int = 0)

    suspend fun export(repo: LogRepository, now: Long = System.currentTimeMillis()): String {
        val exDao = repo.db.exercises()
        val all = exDao.all().associateBy { it.id }
        val root = JSONObject()
            .put("format", FORMAT).put("version", VERSION).put("exportedAt", now)

        root.put("customExercises", JSONArray().apply {
            exDao.customs().forEach { e ->
                put(JSONObject().put("name", e.name).put("equipment", e.equipment).put("primaryMuscles", e.primaryMuscles)
                    .put("secondaryMuscles", e.secondaryMuscles).put("measure", e.measure.name)
                    .put("instructions", e.instructions).put("note", e.note).put("archived", e.archived)
                    .putOpt("restSec", e.restSec))
            }
        })
        // Library exercises you changed (measure, rest, note, archived) — compared with the dataset defaults.
        root.put("libraryEdits", JSONArray().apply {
            all.values.filter { it.sourceId != null }.forEach { e ->
                val default = app.tempotimer.log.model.MeasureInference.infer(e.name, e.category, e.equipment)
                if (e.measure != default || e.restSec != null || e.note.isNotBlank() || e.archived) {
                    put(JSONObject().put("sourceId", e.sourceId).put("measure", e.measure.name)
                        .putOpt("restSec", e.restSec).put("note", e.note).put("archived", e.archived))
                }
            }
        })
        // Programs, and where each finished workout sits in one (by program name + week + position).
        val programsApi = Programs(repo)
        val pDao = repo.db.programs()
        val programIds = repo.db.query("SELECT id FROM program", null).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }
        root.put("programs", JSONArray().apply { programIds.forEach { put(JSONObject(programsApi.export(it))) } })
        val dayRef = mutableMapOf<Long, JSONObject>()
        programIds.forEach { pid ->
            val pName = pDao.program(pid)?.name ?: return@forEach
            pDao.days(pid).forEach { d -> dayRef[d.day.id] = JSONObject().put("program", pName).put("week", d.day.week).put("position", d.day.position) }
        }
        root.put("workouts", JSONArray().apply {
            repo.db.workouts().allFinished().forEach { w ->
                put(JSONObject().put("name", w.workout.name).put("startedAt", w.workout.startedAt)
                    .putOpt("programDay", w.workout.programDayId?.let { dayRef[it] })
                    .putOpt("endedAt", w.workout.endedAt).put("note", w.workout.note)
                    .put("exercises", JSONArray().apply {
                        w.ordered.forEach { we ->
                            val ex = we.exercise
                            put(JSONObject()
                                .put("exercise", if (ex.sourceId != null) JSONObject().put("sourceId", ex.sourceId)
                                else JSONObject().put("custom", ex.name))
                                .putOpt("groupId", we.entry.groupId).put("note", we.entry.note).putOpt("restSec", we.entry.restSec)
                                .put("sets", JSONArray().apply {
                                    we.sets.forEach { s ->
                                        put(JSONObject().put("type", s.type.name).putOpt("weightKg", s.weightKg)
                                            .putOpt("reps", s.reps).putOpt("timeSec", s.timeSec).putOpt("distanceM", s.distanceM)
                                            .putOpt("rpe", s.rpe).put("completed", s.completed).putOpt("completedAt", s.completedAt))
                                    }
                                }))
                        }
                    }))
            }
        })
        return root.toString(1)
    }

    suspend fun import(repo: LogRepository, json: String): ImportResult {
        val root = JSONObject(json)
        require(root.optString("format") == FORMAT) { "Not a Tempo Timer backup file." }
        require(root.optInt("version") <= VERSION) { "This backup is from a newer version of the app." }
        val exDao = repo.db.exercises()
        val wo = repo.db.workouts()
        return repo.db.withTransaction {
            // Custom exercises: match by name (case-insensitive), else create.
            val byName = exDao.customs().associateBy { it.name.lowercase() }.toMutableMap()
            var newCustom = 0
            root.optJSONArray("customExercises")?.objects()?.forEach { o ->
                val name = o.getString("name")
                if (byName[name.lowercase()] == null) {
                    val e = ExerciseEntity(
                        name = name, equipment = o.optString("equipment"), primaryMuscles = o.optString("primaryMuscles"),
                        secondaryMuscles = o.optString("secondaryMuscles"), measure = measureOf(o.optString("measure")),
                        instructions = o.optString("instructions"), note = o.optString("note"),
                        archived = o.optBoolean("archived"), restSec = o.optIntOrNull("restSec"), custom = true,
                    )
                    byName[name.lowercase()] = e.copy(id = exDao.insert(e))
                    newCustom++
                }
            }
            root.optJSONArray("libraryEdits")?.objects()?.forEach { o ->
                val e = exDao.bySource(o.getString("sourceId")) ?: return@forEach
                exDao.update(e.copy(measure = measureOf(o.optString("measure"), e.measure), restSec = o.optIntOrNull("restSec"),
                    note = o.optString("note"), archived = o.optBoolean("archived")))
            }
            // Programs: add ones not here yet (by name).
            val pDao = repo.db.programs()
            val existingPrograms = repo.db.query("SELECT name FROM program", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
            var newPrograms = 0
            root.optJSONArray("programs")?.objects()?.forEach { pj ->
                if (pj.getString("name") !in existingPrograms) { Programs(repo).save(ProgramFile.parse(pj.toString())); newPrograms++ }
            }
            // Program day lookup: (name, week, position) -> day id
            val dayIds = mutableMapOf<Triple<String, Int, Int>, Long>()
            repo.db.query("SELECT d.id, p.name, d.week, d.position FROM program_day d JOIN program p ON p.id = d.programId", null).use { c ->
                while (c.moveToNext()) dayIds[Triple(c.getString(1), c.getInt(2), c.getInt(3))] = c.getLong(0)
            }
            // Workouts: skip ones already present.
            val existing = wo.allFinished().map { it.workout.startedAt to it.workout.name }.toSet()
            var added = 0; var skipped = 0
            root.optJSONArray("workouts")?.objects()?.forEach { w ->
                val key = w.getLong("startedAt") to w.getString("name")
                if (key in existing) { skipped++; return@forEach }
                val wid = wo.insertWorkout(WorkoutEntity(
                    name = key.second, startedAt = key.first, endedAt = w.optLongOrNull("endedAt"),
                    status = WorkoutStatus.FINISHED, note = w.optString("note"),
                    programDayId = w.optJSONObject("programDay")?.let { r ->
                        dayIds[Triple(r.getString("program"), r.getInt("week"), r.getInt("position"))]
                    },
                ))
                w.optJSONArray("exercises")?.objects()?.forEachIndexed { pos, we ->
                    val ref = we.getJSONObject("exercise")
                    val exId = if (ref.has("sourceId")) exDao.bySource(ref.getString("sourceId"))?.id
                    else byName[ref.getString("custom").lowercase()]?.id
                    exId ?: return@forEachIndexed   // unknown exercise: skip that entry, keep the rest
                    val eid = wo.insertEntry(WorkoutExerciseEntity(
                        workoutId = wid, exerciseId = exId, position = pos, groupId = we.optIntOrNull("groupId"),
                        note = we.optString("note"), restSec = we.optIntOrNull("restSec"),
                    ))
                    wo.insertSets(we.optJSONArray("sets")?.objects()?.mapIndexed { i, s ->
                        SetEntity(
                            workoutExerciseId = eid, position = i,
                            type = SetType.entries.firstOrNull { it.name == s.optString("type") } ?: SetType.NORMAL,
                            weightKg = s.optDoubleOrNull("weightKg"), reps = s.optIntOrNull("reps"),
                            timeSec = s.optIntOrNull("timeSec"), distanceM = s.optDoubleOrNull("distanceM"),
                            rpe = s.optDoubleOrNull("rpe"), completed = s.optBoolean("completed"),
                            completedAt = s.optLongOrNull("completedAt"),
                        )
                    }.orEmpty())
                }
                added++
            }
            ImportResult(added, skipped, newCustom, newPrograms)
        }
    }

    private fun measureOf(name: String, default: Measure = Measure.WEIGHT_REPS) =
        Measure.entries.firstOrNull { it.name == name } ?: default

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONObject.optIntOrNull(k: String): Int? = if (has(k) && !isNull(k)) getInt(k) else null
    private fun JSONObject.optLongOrNull(k: String): Long? = if (has(k) && !isNull(k)) getLong(k) else null
    private fun JSONObject.optDoubleOrNull(k: String): Double? = if (has(k) && !isNull(k)) getDouble(k) else null
}
