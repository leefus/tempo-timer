package app.tempotimer.log

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import app.tempotimer.log.data.LogRepository
import app.tempotimer.log.db.LogDatabase
import app.tempotimer.log.ui.AppShell
import app.tempotimer.log.ui.AppTab
import app.tempotimer.log.ui.ExerciseDetailScreen
import app.tempotimer.log.ui.HistoryScreen
import app.tempotimer.log.ui.LibraryScreen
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
        if (waitFor != null) compose.waitUntil(10_000) { compose.onAllNodesWithText(waitFor, substring = true).fetchSemanticsNodes().isNotEmpty() }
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

    @Test fun historyEmpty() = shoot("22_history_empty") {
        AppShell(AppTab.HISTORY, {}, showBar = true) { HistoryScreen(repo, {}, {}, {}) }
    }
}
