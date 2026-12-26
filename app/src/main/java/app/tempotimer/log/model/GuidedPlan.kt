package app.tempotimer.log.model

/**
 * The order the big timer walks through a logged workout ("Run on timer").
 *
 * - An exercise on its own: all its sets, then the next exercise.
 * - A superset / circuit (same group): round by round, alternating members
 *   (A1 set 1, A2 set 1, A1 set 2, A2 set 2, ...). A member with fewer sets drops out of
 *   later rounds. The group is placed where its first member is.
 *
 * The current step is always the first set in this order that isn't ticked, so nothing extra
 * is stored: the logger and the big timer can't disagree, and switching between them is safe.
 */
object GuidedPlan {
    data class Item(val entryId: Long, val position: Int, val groupId: Int?, val setIds: List<Long>)
    data class Step(val entryId: Long, val setId: Long)

    fun order(items: List<Item>): List<Step> {
        val sorted = items.sortedBy { it.position }
        val out = mutableListOf<Step>()
        val doneGroups = mutableSetOf<Int>()
        for (item in sorted) {
            val g = item.groupId
            if (g == null) {
                item.setIds.forEach { out += Step(item.entryId, it) }
                continue
            }
            if (!doneGroups.add(g)) continue
            val members = sorted.filter { it.groupId == g }
            val rounds = members.maxOf { it.setIds.size }
            for (r in 0 until rounds) for (m in members) m.setIds.getOrNull(r)?.let { out += Step(m.entryId, it) }
        }
        return out
    }

    /** The first unticked step, and the unticked steps after it (for "Next" / "Up next"). */
    fun remaining(order: List<Step>, isDone: (Long) -> Boolean): List<Step> = order.filterNot { isDone(it.setId) }
}
