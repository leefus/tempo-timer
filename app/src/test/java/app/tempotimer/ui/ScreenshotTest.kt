package app.tempotimer.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import app.tempotimer.engine.RunState
import app.tempotimer.model.SequenceBuilder
import app.tempotimer.model.TimerSettings
import app.tempotimer.model.structure
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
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

    @Test fun editor() = shoot("1_editor") { EditorScreen(withExercises, {}, {}, {}, {}, {}) }
    @Test fun editorLight() = shoot("28_editor_light") {
        TempoTheme(app.tempotimer.model.ThemeMode.LIGHT) { EditorScreen(withExercises, {}, {}, {}, {}, {}) }
    }
    @Test fun settings() = shoot("6_settings") { SettingsScreen(withExercises, {}, {}, {}, {}, {}, {}) }
    @Test fun exercises() = shoot("7_exercises") { ExercisesScreen(withExercises.copy(cycles = 6), {}, {}) }
    @Test fun exerciseWork() = shoot("8_exercise_work") { Run(exState(5, 6)) }
    @Test fun exerciseRest() = shoot("9_exercise_rest") { Run(exState(6, 4)) }
    @Test fun pauseAfterWork() = shoot("10_pause") {
        val withGap = withExercises.copy(gap = 1)
        val list = SequenceBuilder.build(withGap) // Prep, Push-ups, Pause, Rest, ...
        val pause = list.indexOfFirst { it.phase == app.tempotimer.model.Phase.PAUSE }
        Run(RunState(active = true, intervals = list, index = pause, remainingMs = 600, running = true,
            totalSets = 2, totalCycles = 4, settings = withGap))
    }
    private val tempoSettings = withExercises.copy(
        gap = 0, workMode = app.tempotimer.model.WorkMode.REPS, reps = 10,
        tempo = app.tempotimer.model.Tempo(3, 1, 1, 0),
        customTempos = listOf(app.tempotimer.model.NamedTempo("Squat day", app.tempotimer.model.Tempo(4, 1, 1, 0))),
    )
    @Test fun editorReps() = shoot("11_editor_reps") { EditorScreen(tempoSettings, {}, {}, {}, {}, {}) }
    @Test fun tempoScreen() = shoot("12_tempo") { TempoScreen(tempoSettings, {}, {}) }
    @Test fun runMidRep() = shoot("13_run_rep") {
        val list = SequenceBuilder.build(tempoSettings) // Prep(7), Push-ups 10x3-1-1-0 = 50 s, ...
        // 2nd rep, 1.5 s into the 3 s lowering: elapsed 6.5 s of 50 s
        Run(RunState(active = true, intervals = list, index = 1, remainingMs = 43_500, running = true,
            totalSets = 2, totalCycles = 4, settings = tempoSettings))
    }
    @Test fun workouts() = shoot("14_workouts") {
        val list = listOf(app.tempotimer.model.SavedWorkout("mine", "My timer", settings.structure(),
            "Your settings from before workouts existed.")) +
            app.tempotimer.model.Starters.list().map { (k, t) -> app.tempotimer.model.SavedWorkout(k, t.name, t.settings.structure(), t.note) }
        WorkoutsScreen(list, "mine", object : WorkoutActions {
            override fun start(w: app.tempotimer.model.SavedWorkout) {}
            override fun edit(w: app.tempotimer.model.SavedWorkout) {}
            override fun rename(w: app.tempotimer.model.SavedWorkout, name: String) {}
            override fun duplicate(w: app.tempotimer.model.SavedWorkout) {}
            override fun move(w: app.tempotimer.model.SavedWorkout, by: Int) {}
            override fun delete(w: app.tempotimer.model.SavedWorkout): () -> Unit = {}
        }, {})
    }
    @Test fun editorUnsaved() = shoot("15_editor_unsaved") {
        EditorScreen(settings, {}, {}, {}, {}, {}, workoutName = "Kumite rounds 2:00 / 1:00 × 3", unsaved = true)
    }
    @Test fun finishedEarly() = shoot("16_finished_early") {
        Run(RunState(active = true, intervals = intervals, index = intervals.size, remainingMs = 0,
            running = false, totalSets = 2, totalCycles = 15, settings = settings,
            finishedEarly = true, stoppedAt = intervals[12], elapsedAtFinishMs = 192_000))
    }
    @Test fun prepare() = shoot("2_prepare") { Run(runState(0, 6)) }
    @Test fun work() = shoot("3_work") { Run(runState(1, 6)) }
    @Test fun restBetweenSets() = shoot("4_rest_between_sets") { Run(runState(30, 9)) }
    @Test fun finished() = shoot("5_finish") { Run(runState(intervals.size, 0)) }

    private val mixed = TimerSettings(
        prepare = 600, work = 20, rest = 10, cycles = 8, sets = 1, coolDown = 300, gap = 0,
        blocks = listOf(
            app.tempotimer.model.Block("Kumite rounds", work = 180, rest = 60, cycles = 5, restBefore = 120),
            app.tempotimer.model.Block("Finisher", work = 30, rest = 15, cycles = 4, sets = 2, restBetweenSets = 60, restBefore = 60),
        ),
    )
    @Test fun editorBlocks() = shoot("17_editor_blocks") {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier) {
            EditorScreen(mixed, {}, {}, {}, {}, {}, workoutName = "Conditioning")
        }
    }
    @Test fun editorBlocksScrolled() {
        compose.setContent { TempoTheme { EditorScreen(mixed, {}, {}, {}, {}, {}, workoutName = "Conditioning") } }
        compose.onNodeWithText("Add block").performScrollTo()
        compose.onRoot().captureRoboImage("build/screenshots/19_editor_blocks_list.png")
    }
    @Test fun runBlock() = shoot("18_run_block") {
        val list = SequenceBuilder.build(mixed)
        val i = list.indexOfFirst { it.block == 2 && it.phase == app.tempotimer.model.Phase.WORK && it.cycle == 2 }
        Run(RunState(active = true, intervals = list, index = i, remainingMs = 95_000, running = true, settings = mixed))
    }
}
