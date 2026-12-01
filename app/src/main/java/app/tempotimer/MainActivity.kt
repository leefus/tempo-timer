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
import app.tempotimer.ui.EditorScreen
import app.tempotimer.ui.RunScreen
import app.tempotimer.ui.TempoTheme

class MainActivity : ComponentActivity() {
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* works either way */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = SettingsStore(this)

        setContent {
            TempoTheme {
                var settings by remember { mutableStateOf(store.load()) }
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
                } else {
                    EditorScreen(
                        settings = settings,
                        onChange = { settings = it; store.save(it) },
                        onStart = {
                            askForNotificationsOnce()
                            startWorkout()
                        },
                    )
                }
            }
        }
    }

    /** Android 13+: the ongoing timer notification needs permission. The timer works without it. */
    private fun askForNotificationsOnce() {
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
