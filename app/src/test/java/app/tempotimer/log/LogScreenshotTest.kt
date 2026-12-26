package app.tempotimer.log

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import app.tempotimer.log.data.LogRepository
import app.tempotimer.log.db.LogDatabase
import app.tempotimer.log.ui.AppShell
import app.tempotimer.log.ui.AppTab
import app.tempotimer.log.ui.ExerciseDetailScreen
import app.tempotimer.log.ui.HistoryScreen
import app.tempotimer.log.ui.LibraryScreen
import app.tempotimer.log.ui.LoggerScreen
import app.tempotimer.log.ui.ProgramDetailScreen
import app.tempotimer.log.ui.ProgramReviewScreen
import app.tempotimer.log.ui.WorkoutsHome
import app.tempotimer.ui.TempoTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LogScreenshotTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var repo: LogRepository

    @Before fun setUp() = runBlocking {
        repo = LogRepository(LogDatabase.inMemory(ApplicationProvider.getApplicationContext()))
        repo.importLibraryIfNeeded { File("src/main/assets/exercises.json").readText() }
        Unit
    }

    private fun shoot(name: String, waitFor: String? = null, content: @Composable () -> Unit) {
        compose.setContent { TempoTheme { content() } }
        if (waitFor != null) compose.waitUntil(30_000) { compose.onAllNodesWithText(waitFor, substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Test fun library() = shoot("20_library", waitFor = "Barbell Bench Press") {
        AppShell(AppTab.EXERCISES, {}, showBar = true) { LibraryScreen(repo, onOpen = {}, initialMuscle = "chest") }
    }

    @Test fun detail() {
        val id = runBlocking { repo.db.exercises().bySource("Barbell_Bench_Press_-_Medium_Grip")!!.id }
        shoot("21_exercise_detail", waitFor = "How to") { ExerciseDetailScreen(repo, id, onBack = {}) }
    }

    private val programText = """
        Week 1-2
        Monday: Chest and Back
        Circuit 1 (4 rounds, rest 60s)
        Barbell Bench Press - Medium Grip: 12 reps @ 135 lb
        Wide-Grip Lat Pulldown: 12 reps @ 100 lb

        Pendlay Row: warmup 45x10 3 x 8-10 @ 135 lb tempo 3010 rest 90s
        Bar Dip: 3 x AMRAP
        Wednesday: Zone 2 (45 min, HR 120-130)
        Friday: Legs
        Barbell Squat: 5 x 5 @ 185 lb rest 3 min
    """.trimIndent()

    private fun program(): Pair<app.tempotimer.log.data.Programs, Long> = runBlocking {
        val p = app.tempotimer.log.data.Programs(repo)
        p to p.save(app.tempotimer.log.model.ProgramText.parse(programText, "Test Program"))
    }

    @Test fun logger() {
        val (p, id) = program()
        val w = runBlocking {
            val day = repo.db.programs().days(id).first().day.id
            val w = p.startDay(day)!!
            val first = repo.db.workouts().entries(w).first()
            repo.toggleComplete(repo.db.workouts().sets(first.id).first())
            w
        }
        shoot("23_logger", waitFor = "Barbell Bench Press") { LoggerScreen(repo, w, {}, {}, { _, _ -> }, {}) }
    }

    @Test fun loggerSetTimer() {
        val (p, id) = program()
        val (w, setId) = runBlocking {
            val day = repo.db.programs().days(id).first().day.id
            val w = p.startDay(day)!!
            val row = repo.db.workouts().full(w)!!.ordered.first { it.exercise.name.startsWith("Pendlay") }
            w to row.sets.first { it.type == app.tempotimer.log.model.SetType.NORMAL }.id
        }
        // Rep set with tempo 3010: start its in-card timer, then jump 3 s get-ready + 5.5 s.
        val ctrl = app.tempotimer.engine.SetTimer
        ctrl.start(setId, app.tempotimer.model.SetClock.Spec(
            app.tempotimer.model.SetClock.Kind.COUNT_UP, tempo = app.tempotimer.model.SetClock.parseTempo("3010"), reps = 10))
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(8_500))
        compose.setContent { TempoTheme { LoggerScreen(repo, w, {}, {}, { _, _ -> }, {}) } }
        compose.waitUntil(30_000) { compose.onAllNodesWithText("Barbell Bench Press", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(androidx.compose.ui.test.hasScrollAction())
            .performScrollToNode(androidx.compose.ui.test.hasText("Rep 2 of 10", substring = true))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/29_logger_set_timer.png")
        ctrl.stop()
    }

    @Test fun guidedSet() {
        val (p, id) = program()
        val w = runBlocking {
            val day = repo.db.programs().days(id).first().day.id
            val w = p.startDay(day)!!
            // Superset A (bench + pulldown, 4 rounds) done; now Pendlay Row's warm-up is ticked too.
            val full = repo.db.workouts().full(w)!!.ordered
            full.filter { it.entry.groupId != null }.flatMap { it.sets }.forEach { repo.toggleComplete(it) }
            repo.toggleComplete(full.first { it.exercise.name.startsWith("Pendlay") }.sets.first())
            w
        }
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1))
        compose.setContent { TempoTheme { app.tempotimer.log.ui.GuidedScreen(repo, w, onBack = {}) } }
        compose.waitUntil(30_000) { compose.onAllNodesWithText("Pendlay Row", substring = true).fetchSemanticsNodes().isNotEmpty() }
        // Let the set timer get past get-ready into rep 2 (3 s + 5.5 s).
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(8_500))
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/30_guided_set.png")
        app.tempotimer.engine.SetTimer.stop()
    }

    @Test fun guidedRest() {
        val (p, id) = program()
        val w = runBlocking {
            val day = repo.db.programs().days(id).first().day.id
            p.startDay(day)!!
        }
        app.tempotimer.engine.RestTimer.start(75)
        compose.setContent { TempoTheme { app.tempotimer.log.ui.GuidedScreen(repo, w, onBack = {}) } }
        compose.waitUntil(30_000) { compose.onAllNodesWithText("Next:", substring = true).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/31_guided_rest.png")
        app.tempotimer.engine.RestTimer.stop()
    }

    @Test fun sessionLogger() {
        val w = runBlocking {
            val w = repo.startSession("Warm-up", 600, "Max Trainer", 2100)!!
            val bench = repo.db.exercises().all().first { it.name == "Barbell Bench Press - Medium Grip" }.id
            repo.addExercise(w, bench, sets = 2)
            val warm = repo.db.workouts().full(w)!!.ordered.first().sets.single()
            repo.recordTimed(warm.id, 600)
            w
        }
        shoot("27_session_logger", waitFor = "Max Trainer") {
            LoggerScreen(repo, w, {}, {}, { _, _ -> }, {}, onRunTimed = { _, _ -> },
                timerNameFor = { id -> if (runBlocking { repo.db.exercises().get(id) }?.name == "Max Trainer") "Max Trainer mix" else null })
        }
    }

    @Test fun workoutsHome() {
        program()
        shoot("24_workouts_home", waitFor = "Next:") {
            AppShell(AppTab.WORKOUTS, {}, showBar = true) {
                WorkoutsHome(repo, app.tempotimer.log.data.Programs(repo), null, {}, {}, {}, {}, {}, {},
                    sessionSummary = "Warm-up 10 min → your exercises → Max Trainer 35 min", onEditSession = {})
            }
        }
    }

    @Test fun programDetail() {
        val (p, id) = program()
        runBlocking { p.markDayDone(repo.db.programs().days(id)[1].day.id) }
        shoot("25_program_detail", waitFor = "Week 2") {
            ProgramDetailScreen(repo, p, id, false, {}, {}, {}, {})
        }
    }

    @Test fun review() {
        val spec = app.tempotimer.log.model.ProgramText.parse(programText, "Test Program")
        shoot("26_review", waitFor = "new custom") {
            ProgramReviewScreen(app.tempotimer.log.data.Programs(repo), spec, {}, {})
        }
    }

    @Test fun historyEmpty() = shoot("22_history_empty") {
        AppShell(AppTab.HISTORY, {}, showBar = true) { HistoryScreen(repo, {}, {}, {}) }
    }
}
