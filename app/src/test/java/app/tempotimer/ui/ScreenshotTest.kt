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

    private val settings = TimerSettings(7, 6, 6, 15, 2, 9, 0)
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

    @Test fun editor() = shoot("1_editor") { EditorScreen(settings, {}, {}) }
    @Test fun prepare() = shoot("2_prepare") { Run(runState(0, 6)) }
    @Test fun work() = shoot("3_work") { Run(runState(1, 6)) }
    @Test fun restBetweenSets() = shoot("4_rest_between_sets") { Run(runState(30, 9)) }
    @Test fun finished() = shoot("5_finish") { Run(runState(intervals.size, 0)) }
}
