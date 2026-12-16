package app.tempotimer.log

import androidx.test.core.app.ApplicationProvider
import app.tempotimer.log.data.LogRepository
import app.tempotimer.log.data.ProgramFile
import app.tempotimer.log.data.Programs
import app.tempotimer.log.db.DayKind
import app.tempotimer.log.db.LogDatabase
import app.tempotimer.log.model.Measure
import app.tempotimer.log.model.SetType
import app.tempotimer.log.model.Units
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProgramsTest {
    private lateinit var repo: LogRepository
    private lateinit var programs: Programs

    /** A small circuit-style program: 2 weeks, week 2 = week 1 with 50 s rest, plus a cardio day. */
    private val file = """
    {"format":"tempo-timer-program","version":1,"name":"Test Split","weeks":2,
     "days":[
      {"weeks":"1-2","label":"Monday","name":"Chest and Back","exercises":[
        {"name":"Barbell Bench Press - Medium Grip","group":1,"section":"Circuit 1","rest":60,"sets":"20,15,12,10,5,8,16"},
        {"name":"Wide-Grip Lat Pulldown","group":1,"section":"Circuit 1","rest":60,"sets":"20,15,12,10,5,8,16"},
        {"name":"Bar Dip","group":2,"sets":"4 x AMRAP"},
        {"name":"Pendlay Row","sets":"warmup 45x10 3 x 8-10 @ 135 lb tempo 3010 rest 90s"}]},
      {"weeks":[1,2],"label":"Wednesday","name":"Zone 2","kind":"cardio","durationMin":45,"hr":[120,130]},
      {"week":2,"label":"Friday","name":"Plank day","exercises":[{"name":"Plank","sets":"3 x 30s"}]}
     ]}""".trimIndent()

    @Before fun setUp() = runBlocking {
        repo = LogRepository(LogDatabase.inMemory(ApplicationProvider.getApplicationContext()))
        repo.importLibraryIfNeeded { File("src/main/assets/exercises.json").readText() }
        programs = Programs(repo)
    }

    @Test fun `file parses - weeks, groups, notation, cardio`() {
        val spec = ProgramFile.parse(file)
        assertEquals(2, spec.weeks)
        assertEquals(listOf(1, 2), spec.days[0].weeks)
        val bench = spec.days[0].exercises[0]
        assertEquals(listOf(20, 15, 12, 10, 5, 8, 16), bench.sets.map { it.repMin })
        assertEquals(1, bench.group); assertEquals(60, bench.restSec)
        val row = spec.days[0].exercises[3]
        assertEquals(SetType.WARMUP, row.sets[0].type); assertEquals(4, row.sets.size)
        assertEquals("3010", row.tempo); assertEquals(90, row.restSec)
        assertEquals(DayKind.CARDIO, spec.days[1].kind); assertEquals(120, spec.days[1].hrMin)
        assertEquals(Measure.TIME, spec.days[2].exercises[0].measure)
    }

    @Test fun `matching - exact, loose, and new custom`() = runBlocking {
        val m = programs.resolve(ProgramFile.parse(file)).associate { it.name to it.existing?.name }
        assertEquals("Barbell Bench Press - Medium Grip", m["Barbell Bench Press - Medium Grip"])   // exact
        assertEquals("Wide-Grip Lat Pulldown", m["Wide-Grip Lat Pulldown"])
        assertEquals("Plank", m["Plank"])
        assertNull("not in library -> becomes custom", m["Pendlay Row"])
        assertEquals(Programs.norm("Pushups"), Programs.norm("Push-Up"))                              // loose
        assertEquals(Programs.norm("Bent Over Barbell Row"), Programs.norm("Bent-Over Barbell Row"))
    }

    @Test fun `save expands weeks, then start a day pre-filled from the plan`() = runBlocking {
        val id = programs.save(ProgramFile.parse(file))
        val days = repo.db.programs().days(id)
        assertEquals(listOf(1 to 1, 1 to 2, 2 to 1, 2 to 2, 2 to 3), days.map { it.day.week to it.day.position })
        assertTrue("Pendlay Row was created", repo.db.exercises().customs().any { it.name == "Pendlay Row" })

        val monday = days.first().day.id
        val w = programs.startDay(monday)!!
        val full = repo.db.workouts().full(w)!!.ordered
        assertEquals(4, full.size)
        assertEquals(full[0].entry.groupId, full[1].entry.groupId)                         // circuit kept
        assertEquals(listOf(20, 15, 12, 10, 5, 8, 16), full[0].sets.map { it.reps })        // reps pre-filled
        val row = full[3]
        assertEquals("3010", row.entry.tempo); assertEquals(90, row.entry.restSec)
        assertEquals("135", Units.formatLb(row.sets[1].weightKg))                          // planned weight
        assertEquals(8, row.sets[1].targetRepMin); assertEquals(10, row.sets[1].targetRepMax)
        assertEquals(SetType.AMRAP, full[2].sets[0].type)
        assertNull("only one workout at a time", programs.startDay(days[1].day.id))
    }

    @Test fun `progress, next day, and marking a cardio day done`() = runBlocking {
        val id = programs.save(ProgramFile.parse(file))
        val days = repo.db.programs().days(id)
        assertEquals(days[0].day.id, programs.nextDayId(id))
        val w = programs.startDay(days[0].day.id)!!
        repo.db.workouts().entries(w).forEach { e -> repo.db.workouts().sets(e.id).forEach { repo.toggleComplete(it) } }
        repo.finish(w)
        assertEquals(days[1].day.id, programs.nextDayId(id))
        programs.markDayDone(days[1].day.id)
        assertEquals(days[2].day.id, programs.nextDayId(id))
        val summary = repo.db.programs().programs().first().single()
        assertEquals(5, summary.days); assertEquals(2, summary.doneDays)
        assertTrue("starting made it the active program", summary.activeSince != null)
    }

    @Test fun `export then re-import gives the same structure`() = runBlocking {
        val id = programs.save(ProgramFile.parse(file))
        val again = programs.save(ProgramFile.parse(programs.export(id)))
        fun shape(pid: Long) = runBlocking {
            repo.db.programs().days(pid).map { d -> Triple(d.day.week, d.day.name, d.ordered.map { it.exercise.name to it.sets.map { s -> s.type to s.repMin } }) }
        }
        assertEquals(shape(id), shape(again))
        assertEquals(1, repo.db.exercises().customs().count { it.name == "Pendlay Row" })          // matched, not duplicated
    }
}
