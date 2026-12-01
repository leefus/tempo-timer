package app.tempotimer

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tempotimer.data.SettingsStore
import app.tempotimer.engine.TimerEngine
import app.tempotimer.engine.TimerService
import androidx.compose.runtime.saveable.rememberSaveable
import app.tempotimer.engine.SoundPlayer
import app.tempotimer.engine.Haptics
import app.tempotimer.model.TimerSettings
import app.tempotimer.ui.EditorScreen
import app.tempotimer.ui.ExercisesScreen
import app.tempotimer.ui.SettingsScreen
import app.tempotimer.ui.TempoScreen
import app.tempotimer.ui.RunScreen
import app.tempotimer.ui.TempoTheme

private enum class Screen { EDITOR, SETTINGS, EXERCISES, TEMPO }

class MainActivity : ComponentActivity() {
    /** Used for volume previews on the settings screen (the service has its own during workouts). */
    private var previewSound: SoundPlayer? = null
    private var previewHaptics: Haptics? = null

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* works either way */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = SettingsStore(this)
        previewSound = SoundPlayer(this)
        previewHaptics = Haptics(this)

        setContent {
            TempoTheme {
                var settings by remember { mutableStateOf(store.load()) }
                var screen by rememberSaveable { mutableStateOf(Screen.EDITOR) }
                val update: (TimerSettings) -> Unit = { settings = it; store.save(it) }
                val run by TimerEngine.state.collectAsStateWithLifecycle()

                fun startWorkout() {
                    TimerEngine.start(settings)
                    TimerService.start(this)
                }

                if (run.active) {
                    RunScreen(
                        state = run,
                        onTogglePause = TimerEngine::togglePause,
                        onToggleLock = TimerEngine::toggleLock,
                        onNext = TimerEngine::next,
                        onPrevious = TimerEngine::previous,
                        onRestart = ::startWorkout,
                        onExit = TimerEngine::exit,
                    )
                } else when (screen) {
                    Screen.EDITOR -> EditorScreen(
                        settings = settings,
                        onChange = update,
                        onStart = {
                            askForNotificationsOnce()
                            startWorkout()
                        },
                        onOpenSettings = { screen = Screen.SETTINGS },
                        onOpenExercises = { screen = Screen.EXERCISES },
                        onOpenTempo = { screen = Screen.TEMPO },
                    )
                    Screen.SETTINGS -> SettingsScreen(
                        settings = settings,
                        onChange = update,
                        onPreviewStart = { previewSound?.playClip(SoundPlayer.Clip.START, it) },
                        onPreviewStop = { previewSound?.playClip(SoundPlayer.Clip.STOP, it) },
                        onPreviewVoice = { previewSound?.speak("Push-ups", it) },
                        onPreviewVibration = { previewHaptics?.play(it) },
                        onBack = { screen = Screen.EDITOR },
                    )
                    Screen.TEMPO -> TempoScreen(
                        settings = settings,
                        onChange = update,
                        onBack = { screen = Screen.EDITOR },
                    )
                    Screen.EXERCISES -> ExercisesScreen(
                        settings = settings,
                        onChange = update,
                        onBack = { screen = Screen.EDITOR },
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        previewSound?.release()
        previewSound = null
        super.onDestroy()
    }

    /** Android 13+: the ongoing timer notification needs permission. The timer works without it. */
    private fun askForNotificationsOnce() {
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
