package app.tempotimer.data

import android.content.Context
import app.tempotimer.model.SavedWorkout
import app.tempotimer.model.StartWith
import app.tempotimer.model.Starters
import app.tempotimer.model.Tempo
import app.tempotimer.model.TimerSettings
import app.tempotimer.model.WorkMode
import app.tempotimer.model.cleanExerciseName
import app.tempotimer.model.structure
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** The workout library, stored as JSON in its own preferences file. */
class WorkoutStore(context: Context) {
    private val prefs = context.getSharedPreferences("workouts", Context.MODE_PRIVATE)

    /**
     * Loads the library. The very first time, creates "My timer" from [current] (the editor's
     * settings, so nothing is lost) followed by the starter workouts, and opens "My timer".
     */
    fun load(current: TimerSettings): List<SavedWorkout> {
        if (!prefs.contains(KEY_LIST)) {
            val mine = SavedWorkout(newId(), "My timer", current.structure(), "Your settings from before workouts existed.")
            val starters = Starters.list().map { (_, t) -> SavedWorkout(newId(), t.name, t.settings.structure(), t.note) }
            save(listOf(mine) + starters)
            openId = mine.id
        }
        return decode(prefs.getString(KEY_LIST, "[]").orEmpty())
    }

    fun save(list: List<SavedWorkout>) {
        prefs.edit().putString(KEY_LIST, encode(list)).apply()
    }

    /** The workout currently open in the editor (null = unsaved scratch settings). */
    var openId: String?
        get() = prefs.getString(KEY_OPEN, null)
        set(value) { prefs.edit().putString(KEY_OPEN, value).apply() }

    companion object {
        private const val KEY_LIST = "list"
        private const val KEY_OPEN = "openId"

        fun newId(): String = UUID.randomUUID().toString()

        fun encode(list: List<SavedWorkout>): String = JSONArray().apply {
            list.forEach { w ->
                val s = w.settings
                put(JSONObject().apply {
                    put("id", w.id)
                    put("name", w.name)
                    put("note", w.note)
                    put("prepare", s.prepare); put("work", s.work); put("rest", s.rest)
                    put("cycles", s.cycles); put("sets", s.sets); put("restBetweenSets", s.restBetweenSets)
                    put("coolDown", s.coolDown); put("gap", s.gap)
                    put("exercises", JSONArray(s.exercises))
                    put("workMode", s.workMode.name); put("reps", s.reps)
                    put("tempo", s.tempo.notation); put("startWith", s.startWith.name)
                    if (s.blocks.isNotEmpty()) put("blocks", BlocksJson.toJson(s.blocks))
                })
            }
        }.toString()

        /** Tolerant decoding: a bad entry is skipped rather than losing the whole library. */
        fun decode(json: String): List<SavedWorkout> {
            val arr = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
            val d = TimerSettings()
            return (0 until arr.length()).mapNotNull { i ->
                runCatching {
                    val o = arr.getJSONObject(i)
                    val ex = o.optJSONArray("exercises") ?: JSONArray()
                    val settings = d.copy(
                        prepare = o.optInt("prepare", d.prepare), work = o.optInt("work", d.work),
                        rest = o.optInt("rest", d.rest), cycles = o.optInt("cycles", d.cycles),
                        sets = o.optInt("sets", d.sets), restBetweenSets = o.optInt("restBetweenSets", d.restBetweenSets),
                        coolDown = o.optInt("coolDown", d.coolDown), gap = o.optInt("gap", d.gap),
                        exercises = (0 until ex.length()).map { ex.getString(it) },
                        workMode = WorkMode.entries.firstOrNull { it.name == o.optString("workMode") } ?: d.workMode,
                        reps = o.optInt("reps", d.reps),
                        tempo = Tempo.parse(o.optString("tempo")) ?: d.tempo,
                        startWith = StartWith.entries.firstOrNull { it.name == o.optString("startWith") } ?: d.startWith,
                        blocks = BlocksJson.fromJson(o.optJSONArray("blocks")),
                    ).structure()
                    SavedWorkout(
                        id = o.getString("id"),
                        name = cleanExerciseName(o.optString("name")).ifEmpty { "Workout" },
                        settings = settings,
                        note = o.optString("note"),
                    )
                }.getOrNull()
            }
        }
    }
}
