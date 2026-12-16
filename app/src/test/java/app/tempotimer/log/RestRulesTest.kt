package app.tempotimer.log

import app.tempotimer.log.model.RestRules
import app.tempotimer.log.model.RestRules.Entry
import org.junit.Assert.assertEquals
import org.junit.Test

class RestRulesTest {
    @Test fun `plain exercise - its own rest, else library, else default, 0 = off`() {
        assertEquals(120, RestRules.restAfterTick(Entry(1, 0, null, 120, 60), emptyList()))
        assertEquals(60, RestRules.restAfterTick(Entry(1, 0, null, null, 60), emptyList()))
        assertEquals(90, RestRules.restAfterTick(Entry(1, 0, null, null, null), emptyList()))
        assertEquals(null, RestRules.restAfterTick(Entry(1, 0, null, 0, 60), emptyList()))
    }

    @Test fun `circuit - no rest until the last exercise of the round`() {
        val a = Entry(1, 0, 7, 60, null); val b = Entry(2, 1, 7, null, null); val c = Entry(3, 2, 7, null, null)
        val all = listOf(a, b, c)
        assertEquals(null, RestRules.restAfterTick(a, all))
        assertEquals(null, RestRules.restAfterTick(b, all))
        assertEquals(60, RestRules.restAfterTick(c, all))      // the group's rest
    }
}
