package app.tempotimer.model

/** How a Work interval's length is decided. */
enum class WorkMode { TIME, REPS }

/** Which half of the rep comes first (squat/bench: lowering; curl/pull-up: lifting). */
enum class StartWith(val label: String) { LOWERING("Lowering"), LIFTING("Lifting") }

/** The four parts of a rep. */
enum class RepPart(val label: String, val arrow: String) {
    DOWN("Down", "↓"),
    BOTTOM_HOLD("Hold", "‖"),
    UP("Up", "↑"),
    TOP_HOLD("Hold", "‖"),
}

/**
 * A lifting tempo in the standard 4-digit notation, **eccentric first**:
 * `down - pause at bottom - up - pause at top`, e.g. 3-1-1-0.
 * [explosive] = the up part is "X" (as fast as possible), timed as 1 second.
 */
data class Tempo(
    val down: Int = 1,
    val bottom: Int = 1,
    val up: Int = 1,
    val top: Int = 1,
    val explosive: Boolean = false,
) {
    val upSeconds: Int get() = if (explosive) 1 else up

    /** Seconds per rep. */
    val total: Int get() = down + bottom + upSeconds + top

    /** "3-1-X-0" */
    val notation: String get() = "$down-$bottom-${if (explosive) "X" else up.toString()}-$top"

    operator fun get(part: RepPart): Int = when (part) {
        RepPart.DOWN -> down
        RepPart.BOTTOM_HOLD -> bottom
        RepPart.UP -> upSeconds
        RepPart.TOP_HOLD -> top
    }

    /** Parts in the order they're performed, zero-length parts left out. */
    fun sequence(start: StartWith): List<Pair<RepPart, Int>> {
        val order = when (start) {
            StartWith.LOWERING -> listOf(RepPart.DOWN, RepPart.BOTTOM_HOLD, RepPart.UP, RepPart.TOP_HOLD)
            StartWith.LIFTING -> listOf(RepPart.UP, RepPart.TOP_HOLD, RepPart.DOWN, RepPart.BOTTOM_HOLD)
        }
        return order.map { it to this[it] }.filter { it.second > 0 }
    }

    /** Each part 0..MAX_PART; a rep can't be 0 seconds long. */
    fun sanitized(): Tempo {
        val t = copy(
            down = down.coerceIn(0, MAX_PART), bottom = bottom.coerceIn(0, MAX_PART),
            up = if (explosive) 1 else up.coerceIn(0, MAX_PART), top = top.coerceIn(0, MAX_PART),
        )
        return if (t.total == 0) t.copy(up = 1) else t
    }

    companion object {
        const val MAX_PART = 10
        val DEFAULT = Tempo(1, 1, 1, 1)

        /** Parses "3-1-X-0" (also "3110" style is not accepted, to avoid ambiguity). */
        fun parse(text: String): Tempo? {
            val p = text.trim().split("-")
            if (p.size != 4) return null
            val explosive = p[2].equals("X", ignoreCase = true)
            val n = p.mapIndexed { i, v -> if (i == 2 && explosive) 1 else v.toIntOrNull() ?: return null }
            return Tempo(n[0], n[1], n[2], n[3], explosive).takeIf { it == it.sanitized() }
        }
    }
}

data class NamedTempo(val name: String, val tempo: Tempo)

/** Common examples (not prescriptions), standard notation, eccentric first. */
val PRESET_TEMPOS = listOf(
    NamedTempo("Even (default)", Tempo(1, 1, 1, 1)),
    NamedTempo("Controlled", Tempo(2, 0, 2, 0)),
    NamedTempo("Slow lowering", Tempo(3, 0, 1, 0)),
    NamedTempo("Paused at bottom", Tempo(3, 1, 1, 0)),
    NamedTempo("Extra-slow lowering", Tempo(4, 0, 1, 0)),
    NamedTempo("Explosive up", Tempo(3, 1, 1, 0, explosive = true)),
    NamedTempo("Super slow", Tempo(5, 0, 5, 0)),
)

/** Where you are inside a tempo set. */
data class RepPosition(
    /** 1-based rep number. */
    val rep: Int,
    val part: RepPart,
    /** Index of [part] within the rep's sequence (0 = first part of the rep). */
    val partIndex: Int,
    /** Whole seconds left in this part, rounded up (a 3s part shows 3, 2, 1). */
    val partSecondsLeft: Int,
)

object RepClock {
    /**
     * Position after [elapsedMs] into a set of [reps] reps. Clamped to the last part of the
     * last rep, so rounding at the very end never reports a rep that doesn't exist.
     */
    fun at(elapsedMs: Long, tempo: Tempo, start: StartWith, reps: Int): RepPosition {
        val seq = tempo.sequence(start)
        val repMs = tempo.total * 1000L
        val clamped = elapsedMs.coerceIn(0, reps * repMs - 1)
        val repIndex = (clamped / repMs).toInt()
        var t = clamped - repIndex * repMs
        seq.forEachIndexed { i, (part, secs) ->
            val ms = secs * 1000L
            if (t < ms) return RepPosition(repIndex + 1, part, i, ((ms - t + 999) / 1000).toInt())
            t -= ms
        }
        val (part, _) = seq.last()
        return RepPosition(repIndex + 1, part, seq.lastIndex, 1)
    }
}
