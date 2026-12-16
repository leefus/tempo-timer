package app.tempotimer.log.model

/**
 * When ticking a set starts the rest timer, and for how long.
 * - In a superset/circuit, you move straight to the next exercise; rest only after the last one.
 * - Rest = this exercise's setting in the workout, else its library default, else [default].
 * - 0 means "rest timer off" for that exercise.
 */
object RestRules {
    data class Entry(val id: Long, val position: Int, val groupId: Int?, val restSec: Int?, val libraryRestSec: Int?)

    fun restAfterTick(entry: Entry, all: List<Entry>, default: Int = 90): Int? {
        val g = entry.groupId
        if (g != null) {
            val lastInGroup = all.filter { it.groupId == g }.maxByOrNull { it.position }
            if (lastInGroup != null && lastInGroup.id != entry.id) return null
            // Group rest: the last member's setting, else any member's, else the default.
            val groupRest = entry.restSec ?: all.filter { it.groupId == g }.firstNotNullOfOrNull { it.restSec }
            return (groupRest ?: entry.libraryRestSec ?: default).takeIf { it > 0 }
        }
        return (entry.restSec ?: entry.libraryRestSec ?: default).takeIf { it > 0 }
    }
}
