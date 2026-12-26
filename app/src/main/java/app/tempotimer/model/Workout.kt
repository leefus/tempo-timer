package app.tempotimer.model

/** The kinds of interval a workout is made of. */
enum class Phase(val label: String) {
    PREPARE("Prepare"),
    WORK("Work"),
    REST("Rest"),
    REST_BETWEEN_SETS("Rest between sets"),
    COOL_DOWN("Cool down"),
    /** Silent gap between two intervals; the screen shows the upcoming interval meanwhile. */
    PAUSE("Pause"),
    FINISH("Finish"),
}

/** Work-start sound choice. */
enum class StartSound(val label: String) {
    BEEP("Beep"),
    GO("Go"),
    /** The recorded "Hajime" (name kept as VOICE so saved settings still load). */
    VOICE("Hajime"),
}

/** App colour theme. Dark is the default "dojo" look. */
enum class ThemeMode(val label: String) { DARK("Dark"), LIGHT("Light"), SYSTEM("Follow phone") }

/** Everything the editor screen lets you change. Durations are in seconds. */
data class TimerSettings(
    val prepare: Int = 10,
    val work: Int = 20,
    val rest: Int = 10,
    val cycles: Int = 8,
    val sets: Int = 1,
    val restBetweenSets: Int = 60,
    val coolDown: Int = 0,
    /** Silent pause after each Work interval, before what follows (0 = none). Never before Work. */
    val gap: Int = 1,
    val voice: Boolean = true,
    val beeps: Boolean = true,
    /** 0..100, relative to the phone's media volume. */
    val beepVolume: Int = 100,
    /** 0..100, relative to the phone's media volume. */
    val voiceVolume: Int = 100,
    /** What plays when Work starts: a sharp beep, or a recorded voice ("Go" / "Hajime"). */
    val startSound: StartSound = StartSound.BEEP,
    /** Briefly lower other apps' audio (music) while a cue plays. */
    val duckMusic: Boolean = true,
    /** Vibrate on work start/end, countdown and finish. */
    val vibrate: Boolean = true,
    /** During rests, say/show which exercise is coming next. */
    val announceNext: Boolean = true,
    /** Names assigned to Work intervals in rotation. Empty = plain "Work". */
    val exercises: List<String> = emptyList(),
    /** TIME: Work lasts [work] seconds. REPS: Work lasts [reps] × [tempo] seconds. */
    val workMode: WorkMode = WorkMode.TIME,
    val reps: Int = 10,
    val tempo: Tempo = Tempo.DEFAULT,
    val startWith: StartWith = StartWith.LOWERING,
    /** Tempos the user saved, shown under the presets. */
    val customTempos: List<NamedTempo> = emptyList(),
    /** Extra blocks played after the main one, before Cool down (multi-segment timer). */
    val blocks: List<Block> = emptyList(),
    /** App-wide preference (not part of a saved workout's structure). */
    val theme: ThemeMode = ThemeMode.DARK,
) {
    /** Length of one Work interval in seconds, whichever mode is active. */
    val workSeconds: Int
        get() = if (workMode == WorkMode.REPS) reps * tempo.sanitized().total else work

    val usesTempo: Boolean get() = workMode == WorkMode.REPS

    operator fun get(field: Field): Int = when (field) {
        Field.PREPARE -> prepare
        Field.WORK -> work
        Field.REPS -> reps
        Field.REST -> rest
        Field.CYCLES -> cycles
        Field.SETS -> sets
        Field.REST_BETWEEN_SETS -> restBetweenSets
        Field.COOL_DOWN -> coolDown
        Field.GAP -> gap
    }

    /** Returns a copy with [field] set to [value], clamped to the field's legal range. */
    fun with(field: Field, value: Int): TimerSettings {
        val v = value.coerceIn(field.min, field.max)
        return when (field) {
            Field.PREPARE -> copy(prepare = v)
            Field.WORK -> copy(work = v)
            Field.REPS -> copy(reps = v)
            Field.REST -> copy(rest = v)
            Field.CYCLES -> copy(cycles = v)
            Field.SETS -> copy(sets = v)
            Field.REST_BETWEEN_SETS -> copy(restBetweenSets = v)
            Field.COOL_DOWN -> copy(coolDown = v)
            Field.GAP -> copy(gap = v)
        }
    }

    /** Clamp every field into range (protects against bad saved data). */
    fun sanitized(): TimerSettings = Field.entries.fold(this) { s, f -> s.with(f, s[f]) }.copy(
        beepVolume = beepVolume.coerceIn(0, 100),
        voiceVolume = voiceVolume.coerceIn(0, 100),
        exercises = exercises.map(::cleanExerciseName).filter { it.isNotEmpty() }.take(MAX_EXERCISES),
        tempo = tempo.sanitized(),
        customTempos = customTempos
            .map { NamedTempo(cleanExerciseName(it.name), it.tempo.sanitized()) }
            .filter { it.name.isNotEmpty() }
            .take(MAX_CUSTOM_TEMPOS),
        blocks = blocks.take(MAX_BLOCKS).map { it.sanitized() },
    )
}

/** One editable row on the editor screen. */
enum class Field(val label: String, val isDuration: Boolean, val min: Int, val max: Int) {
    PREPARE("Prepare", true, 0, MAX_SECONDS),
    WORK("Work", true, 1, MAX_SECONDS),
    REPS("Reps", false, 1, MAX_COUNT),
    REST("Rest", true, 0, MAX_SECONDS),
    CYCLES("Cycles", false, 1, MAX_COUNT),
    SETS("Sets", false, 1, MAX_COUNT),
    REST_BETWEEN_SETS("Rest between sets", true, 0, MAX_SECONDS),
    COOL_DOWN("Cool down", true, 0, MAX_SECONDS),
    GAP("Pause after work", true, 0, 60),
}

const val MAX_SECONDS = 99 * 60 + 59
const val MAX_COUNT = 99
const val MAX_EXERCISES = 99
const val MAX_CUSTOM_TEMPOS = 30
const val MAX_EXERCISE_NAME = 60 // fits every library name (longest is 58)

/** Single line, trimmed, length-limited (also keeps the saved format simple). */
fun cleanExerciseName(raw: String): String =
    raw.replace(Regex("\\s+"), " ").trim().take(MAX_EXERCISE_NAME)

/**
 * A single timed block, tagged with which set/cycle it belongs to (for the "1/2•3/15" counter).
 * [name] is the exercise for Work intervals when an exercise list is set.
 */
data class Interval(
    val phase: Phase,
    val seconds: Int,
    val set: Int,
    val cycle: Int,
    val name: String? = null,
    /** 1 = the main block; 2.. = extra blocks. Only block 1 can use reps + tempo. */
    val block: Int = 1,
    /** Totals for the "set/sets•cycle/cycles" counter of the block this interval belongs to. */
    val totalSets: Int = 1,
    val totalCycles: Int = 1,
) {
    /** What to show and say: the exercise name, or the phase label ("Work", "Rest", ...). */
    val title: String get() = name ?: phase.label
}

object SequenceBuilder {
    /**
     * Expands settings into the flat list of intervals the timer plays.
     *
     * Rule (derived from the reference screenshots: 7/6/6 x15 cycles x2 sets, 9s between sets
     * = 06:04 and 60 intervals): within a set, Work and Rest alternate but the set ends on Work.
     * The trailing Rest is dropped, because "Rest between sets" (or the end of the workout)
     * takes its place. Zero-length intervals are skipped entirely.
     */
    /**
     * The full timeline the engine plays: [baseIntervals] with a silent PAUSE of `gap` seconds
     * after each Work interval that is followed by something other than Work. There is never a
     * pause *before* Work, so the 3-2-1 ticks lead straight into the start beep. A pause
     * carries the set/cycle of the interval it leads into, so the counter shows what's coming.
     */
    fun build(settings: TimerSettings): List<Interval> {
        val base = baseIntervals(settings)
        val gap = settings.sanitized().gap
        if (gap == 0) return base
        return buildList {
            base.forEachIndexed { i, interval ->
                if (i > 0 && interval.phase != Phase.WORK && base[i - 1].phase == Phase.WORK) {
                    add(interval.copy(phase = Phase.PAUSE, seconds = gap, name = null))
                }
                add(interval)
            }
        }
    }

    /** Number of real (non-pause) intervals, as shown to the user. */
    fun intervalCount(intervals: List<Interval>): Int = intervals.count { it.phase != Phase.PAUSE }

    /** The workout's intervals without pauses. */
    fun baseIntervals(settings: TimerSettings): List<Interval> = buildList {
        val s = settings.sanitized()
        if (s.prepare > 0) add(Interval(Phase.PREPARE, s.prepare, 1, 1, totalSets = s.sets, totalCycles = s.cycles))
        addBlock(1, s.sets, s.cycles, s.workSeconds, s.rest, s.restBetweenSets) { cycle -> exerciseFor(s, cycle) }
        s.blocks.forEachIndexed { k, b ->
            val n = k + 2
            // Rest before the block; its counter already shows the block that's coming.
            if (b.restBefore > 0) add(Interval(Phase.REST_BETWEEN_SETS, b.restBefore, 1, 1, name = "Rest", block = n, totalSets = b.sets, totalCycles = b.cycles))
            addBlock(n, b.sets, b.cycles, b.work, b.rest, b.restBetweenSets) { b.name.ifBlank { null } }
        }
        val last = lastOrNull()
        if (s.coolDown > 0) {
            add(Interval(Phase.COOL_DOWN, s.coolDown, last?.totalSets ?: s.sets, last?.totalCycles ?: s.cycles,
                block = last?.block ?: 1, totalSets = last?.totalSets ?: s.sets, totalCycles = last?.totalCycles ?: s.cycles))
        }
    }

    private fun MutableList<Interval>.addBlock(
        block: Int, sets: Int, cycles: Int, work: Int, rest: Int, restBetweenSets: Int, name: (Int) -> String?,
    ) {
        for (set in 1..sets) {
            for (cycle in 1..cycles) {
                add(Interval(Phase.WORK, work, set, cycle, name(cycle), block, sets, cycles))
                if (cycle < cycles && rest > 0) add(Interval(Phase.REST, rest, set, cycle, null, block, sets, cycles))
            }
            if (set < sets && restBetweenSets > 0) {
                add(Interval(Phase.REST_BETWEEN_SETS, restBetweenSets, set, cycles, null, block, sets, cycles))
            }
        }
    }

    fun totalSeconds(intervals: List<Interval>): Int = intervals.sumOf { it.seconds }

    /** Cycle 1 gets exercise 1, cycle 2 gets exercise 2, ... wrapping round; restarts every set. */
    fun exerciseFor(s: TimerSettings, cycle: Int): String? =
        if (s.exercises.isEmpty()) null else s.exercises[(cycle - 1) % s.exercises.size]

    /** The name of the next Work interval after [index], if any (for "Next: Squats"). */
    fun nextExercise(intervals: List<Interval>, index: Int): String? =
        intervals.drop(index + 1).firstOrNull { it.phase == Phase.WORK }?.name
}

/** "06:04" style clock, with hours only when needed. */
fun formatClock(totalSeconds: Int): String {
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

/** Durations under a minute show as plain seconds ("45"), longer ones as m:ss ("1:30"). */
/** Always minutes:seconds ("0:06", "1:30"), for settings where a bare "6" would be unclear. */
fun formatMinSec(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

fun formatDuration(seconds: Int): String =
    if (seconds < 60) seconds.toString() else "%d:%02d".format(seconds / 60, seconds % 60)
