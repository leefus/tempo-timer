package app.tempotimer.log

import app.tempotimer.log.model.SetNotation
import app.tempotimer.log.model.SetSpec
import app.tempotimer.log.model.SetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetNotationTest {
    private fun p(s: String) = SetNotation.parse(s)

    @Test fun `sets x reps with range and weight`() {
        val r = p("3 x 8-10 @ 35 lb")
        assertEquals(List(3) { SetSpec(repMin = 8, repMax = 10, weightLb = 35.0) }, r.sets)
        assertEquals(4, p("4x10").sets.size)
        assertEquals(List(3) { SetSpec(repMin = 8, repMax = 10) }, p("3 sets x 8-10 reps").sets)
        assertEquals(17.5, p("4 x 8 @ 17.5 lbs").sets[0].weightLb!!, 0.0)
    }

    @Test fun `pyramids`() {
        assertEquals(listOf(20, 15, 12, 10, 5, 8, 16), p("sets of 20, 15, 12, 10, 5, 8, and 16 reps".replace(" and", "")).sets.map { it.repMin })
        assertEquals(listOf(15, 12, 10, 10, 10), p("15,12,10,10,10").sets.map { it.repMin })
    }

    @Test fun `amrap, time and distance`() {
        assertEquals(List(4) { SetSpec(SetType.AMRAP) }, p("4 x AMRAP").sets)
        assertEquals(SetType.AMRAP, p("AMRAP").sets.single().type)
        val t = p("3 x 30s"); assertTrue(t.timed); assertEquals(List(3) { SetSpec(timeSec = 30) }, t.sets)
        assertEquals(1200, p("20 min").sets.single().timeSec)
        val d = p("3 x 40 yd"); assertTrue(d.distance); assertEquals(40.0, d.sets[0].distanceYd!!, 0.0)
    }

    @Test fun `extras - rest, tempo, rpe, each side`() {
        val r = p("4 x 10-12 each arm rest 90s tempo 3010 RPE 7-8")
        assertEquals(90, r.restSec); assertEquals("3010", r.tempo); assertTrue(r.perSide)
        assertEquals(7.0, r.sets[0].rpe!!, 0.0)
        assertEquals("", r.leftover)
        assertEquals(120, p("3x5 rest 2 min").restSec)
        assertEquals("3X10", p("4x8 tempo 3-X-1-0").tempo)
    }

    @Test fun `warm-ups and drop sets`() {
        val r = p("warmup 15x10, 25x8 3 x 8-10 @ 35 lb")
        assertEquals(listOf(SetType.WARMUP, SetType.WARMUP), r.sets.take(2).map { it.type })
        assertEquals(15.0, r.sets[0].weightLb!!, 0.0); assertEquals(10, r.sets[0].repMin)
        assertEquals(5, r.sets.size)
        val d = p("2 x 10 drop 10 drop 10")
        assertEquals(listOf(SetType.NORMAL, SetType.DROP, SetType.DROP, SetType.NORMAL, SetType.DROP, SetType.DROP), d.sets.map { it.type })
    }

    @Test fun `unknown words are kept as a note, not lost`() {
        val r = p("3 x 10 slow and controlled")
        assertEquals(3, r.sets.size); assertEquals("slow and controlled", r.leftover)
    }

    @Test fun `describe round-trips the common cases`() {
        for (s in listOf("3 x 8-10 @ 35 lb", "4 x 10", "20, 15, 12, 10, 5, 8, 16", "4 x AMRAP", "3 x 30s", "4 x 10 RPE 8")) {
            assertEquals(s, SetNotation.describe(p(s).sets))
        }
    }
}
