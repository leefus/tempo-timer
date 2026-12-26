package app.tempotimer.log

import app.tempotimer.log.model.GuidedPlan
import app.tempotimer.log.model.GuidedPlan.Item
import org.junit.Assert.assertEquals
import org.junit.Test

class GuidedPlanTest {
    private fun ids(steps: List<GuidedPlan.Step>) = steps.map { it.setId }

    @Test fun `single exercises go set by set, exercise by exercise`() {
        val order = GuidedPlan.order(listOf(Item(2, 1, null, listOf(21, 22)), Item(1, 0, null, listOf(11, 12, 13))))
        assertEquals(listOf(11L, 12, 13, 21, 22), ids(order))
    }

    @Test fun `supersets alternate round by round, uneven sets drop out`() {
        val order = GuidedPlan.order(listOf(
            Item(1, 0, null, listOf(11)),                // warm-up on its own
            Item(2, 1, 7, listOf(21, 22, 23)),           // A1
            Item(3, 2, 7, listOf(31, 32)),               // A2 (one set fewer)
            Item(4, 3, null, listOf(41)),                // finisher
        ))
        assertEquals(listOf(11L, 21, 31, 22, 32, 23, 41), ids(order))
    }

    @Test fun `the current step is the first unticked set, wherever you ticked`() {
        val order = GuidedPlan.order(listOf(Item(2, 0, 1, listOf(21, 22)), Item(3, 1, 1, listOf(31, 32))))
        val done = setOf(21L, 31L, 32L)   // 32 ticked out of order in the logger
        assertEquals(listOf(22L), ids(GuidedPlan.remaining(order) { it in done }))
    }
}
