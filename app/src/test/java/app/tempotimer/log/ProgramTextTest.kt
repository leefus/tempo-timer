package app.tempotimer.log

import app.tempotimer.log.db.DayKind
import app.tempotimer.log.model.Measure
import app.tempotimer.log.model.ProgramText
import app.tempotimer.log.model.SetType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramTextTest {
    @Test fun `strength guide style - warmups, tempo, rest, sections`() {
        val spec = ProgramText.parse("""
            Week 1
            Monday - Heavy Push + Explosive
            Warm-up:
            - Arm Circles 30 sec
            Main lifts:
            1. Dumbbell Bench Press: warmup 15x10, 25x8 3 x 8-10 @ 35 lb tempo 3010 rest 150s
            2. Standing Dumbbell OHP: 3 x 8-10 @ 25 lb, tempo 2010
            Pallof Press: 3 x 10-12 each side
            Wednesday: Zone 2 (60 min, HR 130-150)
            Tuesday: Karate class (60-90 min)
            Sunday: Rest
        """.trimIndent(), name = "Guide")
        assertEquals(4, spec.days.size)
        val mon = spec.days[0]
        assertEquals("Monday", mon.label); assertEquals("Heavy Push + Explosive", mon.name)
        assertEquals(listOf("Arm Circles", "Dumbbell Bench Press", "Standing Dumbbell OHP", "Pallof Press"), mon.exercises.map { it.name })
        assertEquals("Warm-up", mon.exercises[0].section); assertEquals(Measure.TIME, mon.exercises[0].measure)
        val bench = mon.exercises[1]
        assertEquals("Main lifts", bench.section)
        assertEquals(listOf(SetType.WARMUP, SetType.WARMUP, SetType.NORMAL, SetType.NORMAL, SetType.NORMAL), bench.sets.map { it.type })
        assertEquals("3010", bench.tempo); assertEquals(150, bench.restSec); assertEquals(35.0, bench.sets[2].weightLb!!, 0.0)
        assertEquals(Measure.PER_SIDE, mon.exercises[3].measure)
        val wed = spec.days[1]
        assertEquals(DayKind.CARDIO, wed.kind); assertEquals(60, wed.durationMin); assertEquals(130, wed.hrMin); assertEquals("Zone 2", wed.name)
        assertEquals(DayKind.ACTIVITY, spec.days[2].kind); assertEquals(90, spec.days[2].durationMin)
        assertEquals(DayKind.REST, spec.days[3].kind)
    }

    @Test fun `circuit book style - groups, rounds, rest, pyramids`() {
        val spec = ProgramText.parse("""
            Weeks 1-2
            Monday: Chest and Back
            Circuit 1:
            Barbell Bench Press: sets of 20, 15, 12, 10, 5, 8, 16 reps
            Lat Pull-Down with Wide Pronated Grip: sets of 20, 15, 12, 10, 5, 8, 16 reps
            Rest 1 minute and then repeat circuit.

            Circuit 2 (4 rounds, rest 60s)
            Dumbbell Incline Press: 12-15 reps
            One-Arm Dumbbell Row with Neutral Grip: 10-12 reps each arm
            Bar Dip: AMRAP
        """.trimIndent(), name = "Book")
        assertEquals(listOf(1, 2), spec.days[0].weeks)
        val ex = spec.days[0].exercises
        assertEquals(5, ex.size)
        assertEquals(ex[0].group, ex[1].group); assertTrue(ex[0].group != null)
        assertEquals(listOf(20, 15, 12, 10, 5, 8, 16), ex[0].sets.map { it.repMin })
        assertEquals(60, ex[0].restSec)                                              // "Rest 1 minute"
        val c2 = ex.drop(2)
        assertTrue(c2.all { it.group == c2[0].group && it.group != ex[0].group })
        assertEquals(listOf(4, 4, 4), c2.map { it.sets.size })                          // 4 rounds
        assertEquals(12, c2[0].sets[0].repMin); assertEquals(15, c2[0].sets[0].repMax)
        assertEquals(Measure.PER_SIDE, c2[1].measure)
        assertEquals(SetType.AMRAP, c2[2].sets[0].type)
        assertEquals(60, c2[0].restSec)
    }

    @Test fun `simple split - day numbers, sets x reps, unknown lines become notes`() {
        val spec = ProgramText.parse("""
            Day 1 - Full Body
            Goblet Squats 3 sets x 10 reps
            Bent Over Rows 3 sets x 10 reps
            Jump rope warm up 5 minutes
            Keep form strict, rest 60-90 seconds between sets
            Day 2 - Rest
        """.trimIndent(), name = "Simple", weeksHint = 12)
        assertEquals(12, spec.weeks)
        val d1 = spec.days[0]
        assertEquals("Day 1", d1.label); assertEquals("Full Body", d1.name)
        assertEquals(listOf("Goblet Squats", "Bent Over Rows", "Jump rope warm up"), d1.exercises.map { it.name })
        assertEquals(1, d1.exercises[2].sets.size); assertEquals(300, d1.exercises[2].sets[0].timeSec)
        assertTrue(d1.note.contains("Keep form strict"))
        assertEquals(DayKind.REST, spec.days[1].kind)
    }

    @Test fun `a blank line ends a circuit, otherwise it continues`() {
        val ended = ProgramText.parse("Superset (3 rounds)\nA: 10 reps\nB: 10 reps\n\nC: 3 x 5", "x").days[0].exercises
        assertTrue(ended[0].group != null && ended[0].group == ended[1].group)
        assertNull(ended[2].group)
        val continued = ProgramText.parse("Superset (3 rounds)\nA: 10 reps\nB: 10 reps\nC: 3 x 5", "x").days[0].exercises
        assertEquals(continued[0].group, continued[2].group)
    }

    @Test fun `exercises before any day header go into Day 1`() {
        val spec = ProgramText.parse("Push-Ups: 3 x 15\nSquats: 3 x 20", name = "Quick")
        assertEquals(1, spec.days.size); assertEquals(2, spec.days[0].exercises.size)
        assertNull(spec.days[0].exercises[0].group)
    }
}
