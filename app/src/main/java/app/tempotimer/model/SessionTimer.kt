package app.tempotimer.model

/** Timer structures used when the logger runs a timed set. */
object SessionTimer {
    /** A plain countdown of [seconds] named [name], with 5 s to get ready. */
    fun countdown(name: String, seconds: Int): TimerSettings = TimerSettings(
        prepare = 5, work = seconds.coerceIn(1, MAX_SECONDS), rest = 0, cycles = 1, sets = 1,
        restBetweenSets = 0, coolDown = 0, gap = 0, exercises = listOf(cleanExerciseName(name)),
        workMode = WorkMode.TIME, blocks = emptyList(),
    ).structure()
}
