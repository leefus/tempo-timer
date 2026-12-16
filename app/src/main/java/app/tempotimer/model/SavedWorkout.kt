package app.tempotimer.model

/**
 * A named workout in the library. [settings] holds only the workout's *structure*
 * (see [structure]); app-wide preferences such as volumes and vibration are not part of it.
 * [note] is a short description / source credit shown on the card.
 */
data class SavedWorkout(
    val id: String,
    val name: String,
    val settings: TimerSettings,
    val note: String = "",
)

/** Copy the structural fields of [w] into this settings object, keeping app-wide preferences. */
fun TimerSettings.withStructureOf(w: TimerSettings): TimerSettings = copy(
    prepare = w.prepare,
    work = w.work,
    rest = w.rest,
    cycles = w.cycles,
    sets = w.sets,
    restBetweenSets = w.restBetweenSets,
    coolDown = w.coolDown,
    gap = w.gap,
    exercises = w.exercises,
    workMode = w.workMode,
    reps = w.reps,
    tempo = w.tempo,
    startWith = w.startWith,
    blocks = w.blocks,
)

/** Only the structure (app-wide fields reset to defaults), so two workouts can be compared. */
fun TimerSettings.structure(): TimerSettings = TimerSettings().withStructureOf(this).sanitized()

/** True when the editor's settings differ from the saved workout's structure. */
fun TimerSettings.differsFrom(w: SavedWorkout): Boolean = structure() != w.settings.structure()

/** One-line summary for cards: "07:03 • 60 intervals • 2 sets • 10 × 3-1-1-0". */
fun TimerSettings.summary(): String {
    val list = SequenceBuilder.build(this)
    val total = formatClock(SequenceBuilder.totalSeconds(list))
    val count = SequenceBuilder.intervalCount(list)
    val sets = "$sets ${if (sets == 1) "set" else "sets"}"
    val mode = if (usesTempo) " • $reps × ${tempo.notation}" else ""
    val more = if (blocks.isNotEmpty()) " • ${blocks.size + 1} blocks" else ""
    return "$total • $count ${if (count == 1) "interval" else "intervals"} • $sets$mode$more"
}

/** List operations used by the Workouts screen (pure, so they're easy to test). */
object WorkoutList {
    fun move(list: List<SavedWorkout>, id: String, by: Int): List<SavedWorkout> {
        val i = list.indexOfFirst { it.id == id }
        val j = i + by
        if (i < 0 || j !in list.indices) return list
        return list.toMutableList().also { val t = it[i]; it[i] = it[j]; it[j] = t }
    }

    fun replace(list: List<SavedWorkout>, w: SavedWorkout): List<SavedWorkout> =
        list.map { if (it.id == w.id) w else it }

    fun remove(list: List<SavedWorkout>, id: String): List<SavedWorkout> = list.filterNot { it.id == id }

    /** Insert [w] right after [afterId] (or at the end). */
    fun insertAfter(list: List<SavedWorkout>, afterId: String?, w: SavedWorkout): List<SavedWorkout> {
        val i = list.indexOfFirst { it.id == afterId }
        return if (i < 0) list + w else list.toMutableList().also { it.add(i + 1, w) }
    }

    /** "Name", "Name (2)", "Name (3)"... so copies are distinguishable. */
    fun uniqueName(list: List<SavedWorkout>, base: String): String {
        val names = list.map { it.name }.toSet()
        if (base !in names) return base
        var n = 2
        while ("$base ($n)" in names) n++
        return "$base ($n)"
    }
}

/**
 * Starter workouts. Only *structures* are taken from the named sources; where a source didn't
 * give a value (e.g. rest times), the note says it's a placeholder. Edit or delete freely.
 */
object Starters {
    private val base = TimerSettings(prepare = 10, gap = 0, coolDown = 0, exercises = emptyList())

    fun list(): List<Pair<String, SavedWorkoutTemplate>> = listOf(
        "tabata" to SavedWorkoutTemplate(
            "Tabata 20/10 × 8",
            base.copy(work = 20, rest = 10, cycles = 8, sets = 1),
            "Classic Tabata protocol: 20 s all-out, 10 s rest, 8 rounds (4 min).",
        ),
        "vo2max-4x4" to SavedWorkoutTemplate(
            "VO2 max 4×4",
            base.copy(prepare = 10 * 60, work = 4 * 60, rest = 4 * 60, cycles = 4, sets = 1, coolDown = 5 * 60),
            "4 min at the hardest pace you can hold, 4 min easy, ×4, as described in Peter Attia's VO2 max " +
                "work (Outlive). 10 min warm-up, 5 min cool-down. The Norwegian research version uses 3 min recovery.",
        ),
        "zone2" to SavedWorkoutTemplate(
            "Zone 2 45 min",
            base.copy(prepare = 5 * 60, work = 45 * 60, rest = 0, cycles = 1, sets = 1),
            "Steady, conversational-pace aerobic work, the ~80% base of Attia's 80/20 cardio split (Outlive). " +
                "45 min (+5 min warm-up) is a starting point, not from the book.",
        ),
        "emom10" to SavedWorkoutTemplate(
            "EMOM 10 min",
            base.copy(work = 60, rest = 0, cycles = 10, sets = 1),
            "Every minute on the minute: do your reps when Hajime sounds, rest for the remainder of the minute.",
        ),
        "kumite" to SavedWorkoutTemplate(
            "Kumite rounds 2:00 / 1:00 × 3",
            base.copy(work = 120, rest = 60, cycles = 3, sets = 1),
            "Sparring rounds. Round and rest lengths are a starting point; set them to your dojo's rules.",
        ),
        "5x5" to SavedWorkoutTemplate(
            "5×5 strength",
            base.copy(workMode = WorkMode.REPS, reps = 5, cycles = 1, sets = 5, restBetweenSets = 180, gap = 1),
            "5 sets of 5, as in Buff Dudes' free beginner program. 3 min rest is a common choice, not from the program.",
        ),
        "4x10" to SavedWorkoutTemplate(
            "4×10 hypertrophy",
            base.copy(workMode = WorkMode.REPS, reps = 10, tempo = Tempo(3, 1, 1, 0), cycles = 1, sets = 4,
                restBetweenSets = 90, gap = 1),
            "4 sets of 10, a scheme listed in Buff Dudes 12-week plan routines. 3-1-1-0 tempo and 90 s rest are placeholders.",
        ),
        "10x10" to SavedWorkoutTemplate(
            "10×10 volume",
            base.copy(workMode = WorkMode.REPS, reps = 10, cycles = 1, sets = 10, restBetweenSets = 60, gap = 1),
            "10 sets of 10, as reviewers describe Buff Dudes' Journey program. 60 s rest is a placeholder.",
        ),
    )
}

data class SavedWorkoutTemplate(val name: String, val settings: TimerSettings, val note: String)
