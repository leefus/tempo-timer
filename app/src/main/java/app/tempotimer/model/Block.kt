package app.tempotimer.model

/**
 * An extra interval block that plays after the main one (multi-segment timer), e.g.
 * "Sprints 8 × 0:20 / 0:10", then "Rounds 5 × 3:00 / 1:00". Always timed (no reps/tempo).
 * [restBefore] is the rest between the previous block and this one.
 */
data class Block(
    val name: String = "",
    val work: Int = 30,
    val rest: Int = 15,
    val cycles: Int = 5,
    val sets: Int = 1,
    val restBetweenSets: Int = 60,
    val restBefore: Int = 60,
) {
    operator fun get(f: BlockField): Int = when (f) {
        BlockField.REST_BEFORE -> restBefore
        BlockField.WORK -> work
        BlockField.REST -> rest
        BlockField.CYCLES -> cycles
        BlockField.SETS -> sets
        BlockField.REST_BETWEEN_SETS -> restBetweenSets
    }

    fun with(f: BlockField, value: Int): Block {
        val v = value.coerceIn(f.field.min, f.field.max)
        return when (f) {
            BlockField.REST_BEFORE -> copy(restBefore = v)
            BlockField.WORK -> copy(work = v)
            BlockField.REST -> copy(rest = v)
            BlockField.CYCLES -> copy(cycles = v)
            BlockField.SETS -> copy(sets = v)
            BlockField.REST_BETWEEN_SETS -> copy(restBetweenSets = v)
        }
    }

    fun sanitized(): Block = BlockField.entries.fold(copy(name = cleanExerciseName(name))) { b, f -> b.with(f, b[f]) }

    /** "8 × 0:20 / 10" or "2 sets × 5 × 3:00 / 1:00". */
    val summary: String
        get() {
            val restPart = if (rest > 0 && cycles > 1) " / ${formatDuration(rest)}" else ""
            val setsPart = if (sets > 1) "$sets sets × " else ""
            return "$setsPart$cycles × ${formatDuration(work)}$restPart"
        }
}

/** Editable values of a [Block], reusing the main editor's ranges and labels. */
enum class BlockField(val label: String, val field: Field) {
    REST_BEFORE("Rest before this block", Field.REST_BETWEEN_SETS),
    WORK("Work", Field.WORK),
    REST("Rest", Field.REST),
    CYCLES("Cycles", Field.CYCLES),
    SETS("Sets", Field.SETS),
    REST_BETWEEN_SETS("Rest between sets", Field.REST_BETWEEN_SETS),
}

const val MAX_BLOCKS = 20
