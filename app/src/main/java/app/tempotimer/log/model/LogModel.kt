package app.tempotimer.log.model

/** How an exercise is logged. Decides the columns of its set table. */
enum class Measure(val label: String) {
    WEIGHT_REPS("Weight × reps"),
    PER_SIDE("Weight × reps per side"),
    BODYWEIGHT("Bodyweight reps (+ added weight)"),
    TIME("Time"),
    DISTANCE("Distance"),
}

/** Kind of set. Warm-ups don't count toward volume or records. */
enum class SetType(val short: String, val label: String) {
    NORMAL("", "Normal"),
    WARMUP("W", "Warm-up"),
    FAILURE("F", "Failure"),
    DROP("D", "Drop set"),
    AMRAP("A", "AMRAP"),
}

enum class WorkoutStatus { IN_PROGRESS, FINISHED, CANCELLED }

/** Weights are stored in kg (exact SI), shown in the user's unit. */
object Units {
    const val LB_PER_KG = 2.2046226218

    fun lbToKg(lb: Double): Double = lb / LB_PER_KG
    fun kgToLb(kg: Double): Double = kg * LB_PER_KG

    /** Display weight in lb, rounded to 0.1 (17.5 stays 17.5 after a round trip). */
    fun formatLb(kg: Double?): String {
        if (kg == null) return ""
        val lb = Math.round(kgToLb(kg) * 10) / 10.0
        return if (lb % 1.0 == 0.0) lb.toLong().toString() else lb.toString()
    }

    /** Parses what the user typed ("17.5", "17,5", "") into kg, or null. */
    fun parseLbToKg(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it >= 0 && it < 5000 }?.let(::lbToKg)
}

/** The parts of a set that matter for totals. */
data class SetStats(
    val type: SetType,
    val weightKg: Double?,
    val reps: Int?,
    val completed: Boolean,
)

/** Totals for the "This week" strip: finished workouts, minutes trained, volume (kg), working sets. */
data class WeekStats(val workouts: Int = 0, val minutes: Int = 0, val volumeKg: Double = 0.0, val sets: Int = 0) {
    companion object {
        /** [workouts]: each is (start ms, end ms or null, exercises as measure + sets). */
        fun of(workouts: List<Triple<Long, Long?, List<Pair<Measure, List<SetStats>>>>>): WeekStats {
            var minutes = 0L; var vol = 0.0; var sets = 0
            for ((start, end, exercises) in workouts) {
                if (end != null && end > start) minutes += (end - start) / 60_000
                for ((m, st) in exercises) { vol += Volume.of(m, st); sets += Volume.setCount(st) }
            }
            return WeekStats(workouts.size, minutes.toInt(), vol, sets)
        }

        /** Monday 00:00 (local time) of the week containing [now]. Training weeks start on Monday. */
        fun startOfWeek(now: Long): Long = java.util.Calendar.getInstance().run {
            timeInMillis = now
            set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0)
            val back = (get(java.util.Calendar.DAY_OF_WEEK) - java.util.Calendar.MONDAY + 7) % 7
            add(java.util.Calendar.DAY_OF_MONTH, -back)
            timeInMillis
        }
    }
}

object Volume {
    /**
     * Volume of completed, non-warm-up sets, in kg:
     * weight × reps; per-side counts both sides (× 2); bodyweight counts added weight only;
     * time/distance exercises contribute no volume.
     */
    fun of(measure: Measure, sets: List<SetStats>): Double = sets
        .filter { it.completed && it.type != SetType.WARMUP }
        .sumOf { s ->
            val w = s.weightKg ?: 0.0
            val r = s.reps ?: 0
            when (measure) {
                Measure.WEIGHT_REPS, Measure.BODYWEIGHT -> w * r
                Measure.PER_SIDE -> w * r * 2
                Measure.TIME, Measure.DISTANCE -> 0.0
            }
        }

    fun reps(sets: List<SetStats>): Int =
        sets.filter { it.completed && it.type != SetType.WARMUP }.sumOf { it.reps ?: 0 }

    fun setCount(sets: List<SetStats>): Int = sets.count { it.completed && it.type != SetType.WARMUP }
}

/**
 * Guesses how a library exercise is measured (the dataset doesn't say). Editable per exercise.
 * Order matters: time holds first, then carries, then one-sided moves, then bodyweight.
 */
object MeasureInference {
    private val timeWords = Regex("""\b(plank|hold|hang|wall sit|isometric)\b""", RegexOption.IGNORE_CASE)
    /** Moves that contain a time word but are done for reps ("Hang Clean" starts from the hang). */
    private val repMoves = Regex("""\b(clean|snatch|push[- ]?ups?|press|row|curl)\b""", RegexOption.IGNORE_CASE)
    private val distanceWords = Regex("""\b(farmer|carry|yoke|sled)\b""", RegexOption.IGNORE_CASE)
    private val sideWords = Regex(
        """\b(one[- ]arm|one[- ]leg|single[- ]arm|single[- ]leg|single|alternating|alternate|unilateral)\b""",
        RegexOption.IGNORE_CASE,
    )

    fun infer(name: String, category: String?, equipment: String?): Measure {
        val cat = category.orEmpty().lowercase()
        return when {
            cat == "stretching" || cat == "cardio" -> Measure.TIME
            timeWords.containsMatchIn(name) && !repMoves.containsMatchIn(name) -> Measure.TIME
            distanceWords.containsMatchIn(name) -> Measure.DISTANCE
            sideWords.containsMatchIn(name) -> Measure.PER_SIDE
            equipment.orEmpty().lowercase() == "body only" -> Measure.BODYWEIGHT
            else -> Measure.WEIGHT_REPS
        }
    }
}

/** "17.5 lb × 8" / "× 12" / "0:45" for the Previous column. */
fun formatSet(measure: Measure, weightKg: Double?, reps: Int?, timeSec: Int?, distanceM: Double?): String =
    when (measure) {
        Measure.TIME -> timeSec?.let { "%d:%02d".format(it / 60, it % 60) } ?: "–"
        Measure.DISTANCE -> listOfNotNull(
            weightKg?.let { "${Units.formatLb(it)} lb" },
            distanceM?.let { "${Math.round(it * 1.0936133)} yd" },
        ).joinToString(" × ").ifEmpty { "–" }
        else -> when {
            weightKg != null && weightKg > 0 && reps != null -> "${Units.formatLb(weightKg)} lb × $reps"
            reps != null -> "× $reps"
            else -> "–"
        }
    }
