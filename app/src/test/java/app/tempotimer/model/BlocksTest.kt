package app.tempotimer.model

import app.tempotimer.engine.RunState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Multi-segment timer: extra blocks after the main one. */
class BlocksTest {
    /** 10 min warm-up, 8 × 20/10, 2 min rest, 5 × 3:00/1:00, 5 min cool-down. */
    private val session = TimerSettings(
        prepare = 600, work = 20, rest = 10, cycles = 8, sets = 1, coolDown = 300, gap = 0,
        blocks = listOf(Block("Rounds", work = 180, rest = 60, cycles = 5, sets = 1, restBefore = 120)),
    )

    @Test fun `the example session has the right length and order`() {
        val list = SequenceBuilder.build(session)
        // 600 + (8×20 + 7×10) + 120 + (5×180 + 4×60) + 300
        assertEquals(600 + 230 + 120 + 1140 + 300, SequenceBuilder.totalSeconds(list))
        assertEquals(1 + 15 + 1 + 9 + 1, list.size)
        val rest = list[16]
        assertEquals(Phase.REST_BETWEEN_SETS, rest.phase); assertEquals(120, rest.seconds); assertEquals("Rest", rest.title)
        assertEquals(2, rest.block)
        val firstRound = list[17]
        assertEquals("Rounds", firstRound.title); assertEquals(2, firstRound.block); assertEquals(5, firstRound.totalCycles)
        assertEquals(Phase.COOL_DOWN, list.last().phase)
        // Main-block intervals keep their own totals.
        assertEquals(8, list[1].totalCycles); assertEquals(1, list[1].block)
    }

    @Test fun `no blocks - exactly the old sequence`() {
        val plain = session.copy(blocks = emptyList())
        assertEquals(1 + 15 + 1, SequenceBuilder.build(plain).size)
        assertTrue(SequenceBuilder.build(plain).all { it.block == 1 })
    }

    @Test fun `pauses follow Work only, also across blocks`() {
        val list = SequenceBuilder.build(session.copy(gap = 1))
        list.forEachIndexed { i, it ->
            if (it.phase == Phase.PAUSE) assertEquals(Phase.WORK, list[i - 1].phase)
            if (it.phase == Phase.WORK && i > 0) assertTrue(list[i - 1].phase != Phase.PAUSE)
        }
        // Pause before the pre-block rest carries the next block's info for the counter.
        val pauseBeforeBlock = list.indexOfFirst { it.phase == Phase.REST_BETWEEN_SETS && it.block == 2 } - 1
        assertEquals(Phase.PAUSE, list[pauseBeforeBlock].phase); assertEquals(2, list[pauseBeforeBlock].block)
    }

    @Test fun `next exercise during the pre-block rest is the block name`() {
        val list = SequenceBuilder.build(session)
        assertEquals("Rounds", SequenceBuilder.nextExercise(list, 16))
    }

    @Test fun `counter and label follow the current block`() {
        val list = SequenceBuilder.build(session)
        fun at(i: Int) = RunState(active = true, intervals = list, index = i, remainingMs = 1000, totalSets = 1, totalCycles = 8, settings = session)
        assertEquals("1/1•3/8", at(5).counter)          // main block, cycle 3
        assertEquals("Block 1/2", at(5).blockLabel)
        assertEquals("1/1•2/5", at(19).counter)         // block 2, round 2
        assertEquals("Block 2/2: Rounds", at(19).blockLabel)
        assertEquals("1/1•5/5", at(list.size).counter)  // finished
        assertNull(RunState(active = true, intervals = SequenceBuilder.build(session.copy(blocks = emptyList())), settings = session).blockLabel)
    }

    @Test fun `tempo applies to the main block only`() {
        val reps = session.copy(workMode = WorkMode.REPS, reps = 5)
        val list = SequenceBuilder.build(reps)
        val blockWork = list.indexOfFirst { it.block == 2 && it.phase == Phase.WORK }
        assertEquals(180, list[blockWork].seconds)
        val state = RunState(active = true, intervals = list, index = blockWork, remainingMs = 90_000, settings = reps.sanitized())
        assertNull(state.repPosition)
        val mainWork = list.indexOfFirst { it.phase == Phase.WORK }
        val main = RunState(active = true, intervals = list, index = mainWork, remainingMs = 10_000, settings = reps.sanitized())
        assertTrue(main.repPosition != null)
    }

    @Test fun `block values are clamped and names cleaned`() {
        val b = Block(name = "  Hill\n sprints  ", work = 0, cycles = 0, restBefore = -5).sanitized()
        assertEquals("Hill sprints", b.name); assertEquals(1, b.work); assertEquals(1, b.cycles); assertEquals(0, b.restBefore)
        assertEquals(MAX_BLOCKS, TimerSettings(blocks = List(30) { Block() }).sanitized().blocks.size)
        assertEquals("2 sets × 5 × 3:00 / 1:00", Block(work = 180, rest = 60, cycles = 5, sets = 2).summary)
    }

    @Test fun `saved structure includes blocks`() {
        assertEquals(session.blocks, TimerSettings().withStructureOf(session).blocks)
        assertTrue(session.differsFrom(SavedWorkout("x", "x", session.copy(blocks = emptyList()).structure())))
    }
}
