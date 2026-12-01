package app.tempotimer.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.tempotimer.engine.RunState
import app.tempotimer.model.SequenceBuilder
import app.tempotimer.model.TimerSettings
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders each screen to PNG under app/build/screenshots/ so the UI can be reviewed
 * without a device. Run: ./gradlew testDebugUnitTest --tests '*ScreenshotTest*'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val compose = createComposeRule()

    private val settings = TimerSettings(7, 6, 6, 15, 2, 9, 0, gap = 0)
    private val intervals = SequenceBuilder.build(settings)

    private fun runState(index: Int, remainingSec: Int) = RunState(
        active = true, intervals = intervals, index = index, remainingMs = remainingSec * 1000L,
        running = true, totalSets = 2, totalCycles = 15, settings = settings,
    )

    private fun shoot(name: String, content: @Composable () -> Unit) {
        compose.setContent { TempoTheme { content() } }
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Composable
    private fun Run(state: RunState) = RunScreen(state, {}, {}, {}, {}, {}, {})

    private val withExercises = settings.copy(
        cycles = 4, exercises = listOf("Push-ups", "Squats", "Mountain climbers", "Plank"),
    )
    private val exIntervals = SequenceBuilder.build(withExercises)
    private fun exState(index: Int, remainingSec: Int) = RunState(
        active = true, intervals = exIntervals, index = index, remainingMs = remainingSec * 1000L,
        running = true, totalSets = 2, totalCycles = 4, settings = withExercises,
    )

    @Test fun editor() = shoot("1_editor") { EditorScreen(withExercises, {}, {}, {}, {}) }
    @Test fun settings() = shoot("6_settings") { SettingsScreen(withExercises, {}, {}, {}, {}, {}, {}) }
    @Test fun exercises() = shoot("7_exercises") { ExercisesScreen(withExercises.copy(cycles = 6), {}, {}) }
    @Test fun exerciseWork() = shoot("8_exercise_work") { Run(exState(5, 6)) }
    @Test fun exerciseRest() = shoot("9_exercise_rest") { Run(exState(6, 4)) }
    @Test fun pauseBeforeWork() = shoot("10_pause") {
        val withGap = withExercises.copy(gap = 1)
        val list = SequenceBuilder.build(withGap) // Prep, Pause, Push-ups, ...
        Run(RunState(active = true, intervals = list, index = 1, remainingMs = 600, running = true,
            totalSets = 2, totalCycles = 4, settings = withGap))
    }
    @Test fun prepare() = shoot("2_prepare") { Run(runState(0, 6)) }
    @Test fun work() = shoot("3_work") { Run(runState(1, 6)) }
    @Test fun restBetweenSets() = shoot("4_rest_between_sets") { Run(runState(30, 9)) }
    @Test fun finished() = shoot("5_finish") { Run(runState(intervals.size, 0)) }
}
