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
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import app.tempotimer.log.data.Backup
import app.tempotimer.log.data.LogRepository
import app.tempotimer.log.ui.AppShell
import app.tempotimer.log.ui.AppTab
import app.tempotimer.log.ui.ExerciseDetailScreen
import app.tempotimer.log.ui.HistoryScreen
import app.tempotimer.log.ui.LibraryScreen
import app.tempotimer.log.ui.WorkoutsTabComingSoon
import androidx.compose.runtime.rememberCoroutineScope
import app.tempotimer.model.MAX_EXERCISES
import app.tempotimer.model.cleanExerciseName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.tempotimer.ui.WorkoutActions
import app.tempotimer.ui.WorkoutsScreen
import app.tempotimer.data.WorkoutStore
import app.tempotimer.model.SavedWorkout
import app.tempotimer.model.WorkoutList
import app.tempotimer.model.differsFrom
import app.tempotimer.model.structure
import app.tempotimer.model.withStructureOf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton

private enum class Screen { EDITOR, SETTINGS, EXERCISES, EXERCISE_PICKER, TEMPO, WORKOUTS }

class MainActivity : ComponentActivity() {
    /** Used for volume previews on the settings screen (the service has its own during workouts). */
    private var previewSound: SoundPlayer? = null
    private var previewHaptics: Haptics? = null

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* works either way */ }

    private val logRepo by lazy { LogRepository.get(this) }

    /** Backup: write the logger data to a file the user picks. */
    private val exportBackup = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            val msg = runCatching {
                val text = Backup.export(logRepo)
                withContext(Dispatchers.IO) { contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) } }
                "Backup saved"
            }.getOrElse { "Backup failed: ${it.message}" }
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
        }
    }

    /** Restore: merge a backup file into the logger data (never deletes anything). */
    private val importBackup = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            val msg = runCatching {
                val text = withContext(Dispatchers.IO) { contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }
                val r = Backup.import(logRepo, text)
                "Imported ${r.workouts} workouts (${r.skipped} already here), ${r.customExercises} custom exercises"
            }.getOrElse { "Import failed: ${it.message}" }
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = SettingsStore(this)
        val workoutStore = WorkoutStore(this)
        previewSound = SoundPlayer(this)
        previewHaptics = Haptics(this)
        // Exercise library (first start only) and clean-up of deleted history.
        lifecycleScope.launch(Dispatchers.IO) {
            logRepo.importLibraryIfNeeded { assets.open("exercises.json").bufferedReader().use { it.readText() } }
            logRepo.purgeDeleted()
        }

        setContent {
            TempoTheme {
                var settings by remember { mutableStateOf(store.load()) }
                var screen by rememberSaveable { mutableStateOf(Screen.EDITOR) }
                var tab by rememberSaveable { mutableStateOf(AppTab.TIMER) }
                val scope = rememberCoroutineScope()
                var exerciseDetail by rememberSaveable { mutableStateOf<Long?>(null) }
                val update: (TimerSettings) -> Unit = { settings = it; store.save(it) }
                val run by TimerEngine.state.collectAsStateWithLifecycle()

                // --- Workout library ---------------------------------------------------
                var workouts by remember { mutableStateOf(workoutStore.load(settings)) }
                var openId by remember { mutableStateOf(workoutStore.openId) }
                val open = workouts.firstOrNull { it.id == openId }
                val unsaved = open == null || settings.differsFrom(open)
                fun saveList(list: List<SavedWorkout>) { workouts = list; workoutStore.save(list) }
                fun setOpen(id: String?) { openId = id; workoutStore.openId = id }
                /** Waiting for "discard unsaved changes?" confirmation: the workout and whether to start it. */
                var pendingLoad by remember { mutableStateOf<Pair<SavedWorkout, Boolean>?>(null) }

                fun startWorkout() {
                    askForNotificationsOnce()
                    TimerEngine.start(settings)
                    TimerService.start(this)
                }

                fun load(w: SavedWorkout, andStart: Boolean) {
                    update(settings.withStructureOf(w.settings))
                    setOpen(w.id)
                    screen = Screen.EDITOR
                    if (andStart) startWorkout()
                }

                /** Opening another workout replaces the editor; ask first if that would lose changes. */
                fun requestLoad(w: SavedWorkout, andStart: Boolean) {
                    val wouldLoseChanges = unsaved && w.id != openId
                    if (wouldLoseChanges) pendingLoad = w to andStart else load(w, andStart)
                }

                val actions = object : WorkoutActions {
                    override fun start(w: SavedWorkout) = requestLoad(w, andStart = true)
                    override fun edit(w: SavedWorkout) = requestLoad(w, andStart = false)
                    override fun rename(w: SavedWorkout, name: String) = saveList(WorkoutList.replace(workouts, w.copy(name = name)))
                    override fun duplicate(w: SavedWorkout) = saveList(
                        WorkoutList.insertAfter(
                            workouts, w.id,
                            w.copy(id = WorkoutStore.newId(), name = WorkoutList.uniqueName(workouts, "${w.name} copy")),
                        ),
                    )
                    override fun move(w: SavedWorkout, by: Int) = saveList(WorkoutList.move(workouts, w.id, by))
                    override fun delete(w: SavedWorkout): () -> Unit {
                        val before = workouts
                        val wasOpen = openId == w.id
                        saveList(WorkoutList.remove(workouts, w.id))
                        if (wasOpen) setOpen(null) // editor keeps its settings, now "not saved"
                        return {
                            saveList(before)
                            if (wasOpen) setOpen(w.id)
                        }
                    }
                }

                if (run.active) {
                    RunScreen(
                        state = run,
                        onTogglePause = TimerEngine::togglePause,
                        onToggleLock = TimerEngine::toggleLock,
                        onNext = TimerEngine::next,
                        onPrevious = TimerEngine::previous,
                        onRestart = { startWorkout() },
                        onExit = TimerEngine::exit,
                        onFinishNow = TimerEngine::finishNow,
                    )
                } else AppShell(
                    tab = tab, onTab = { tab = it },
                    showBar = when (tab) {
                        AppTab.TIMER -> screen == Screen.EDITOR
                        AppTab.EXERCISES -> exerciseDetail == null
                        else -> true
                    },
                ) { when (tab) {
                AppTab.WORKOUTS -> WorkoutsTabComingSoon()
                AppTab.EXERCISES -> exerciseDetail.let { id ->
                    if (id == null) LibraryScreen(logRepo, onOpen = { exerciseDetail = it })
                    else ExerciseDetailScreen(logRepo, id, onBack = { exerciseDetail = null })
                }
                AppTab.HISTORY -> HistoryScreen(
                    logRepo, onOpen = {},
                    onExport = { exportBackup.launch("tempo-timer-backup-${java.time.LocalDate.now()}.json") },
                    onImport = { importBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                )
                AppTab.TIMER -> when (screen) {
                    Screen.EDITOR -> EditorScreen(
                        settings = settings,
                        onChange = update,
                        onStart = { startWorkout() },
                        workoutName = open?.name,
                        unsaved = unsaved,
                        onOpenWorkouts = { screen = Screen.WORKOUTS },
                        onSaveChanges = if (open != null && unsaved) {
                            { saveList(WorkoutList.replace(workouts, open.copy(settings = settings.structure()))) }
                        } else null,
                        onSaveAsNew = { name ->
                            val w = SavedWorkout(WorkoutStore.newId(), WorkoutList.uniqueName(workouts, name), settings.structure())
                            saveList(WorkoutList.insertAfter(workouts, openId, w))
                            setOpen(w.id)
                        },
                        onOpenSettings = { screen = Screen.SETTINGS },
                        onOpenExercises = { screen = Screen.EXERCISES },
                        onOpenTempo = { screen = Screen.TEMPO },
                    )
                    Screen.SETTINGS -> SettingsScreen(
                        settings = settings,
                        onChange = update,
                        onPreviewStart = {
                            previewSound?.playClip(SoundPlayer.startClipFor(settings.startSound), it)
                        },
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
                        onAddFromLibrary = { screen = Screen.EXERCISE_PICKER },
                    )
                    Screen.EXERCISE_PICKER -> LibraryScreen(
                        logRepo, onOpen = {}, title = "Add to timer",
                        onBack = { screen = Screen.EXERCISES },
                        onPick = { ids ->
                            scope.launch {
                                val names = ids.mapNotNull { logRepo.db.exercises().get(it)?.name }
                                update(settings.copy(exercises = (settings.exercises + names).map(::cleanExerciseName)
                                    .filter { it.isNotEmpty() }.take(MAX_EXERCISES)))
                                screen = Screen.EXERCISES
                            }
                        },
                    )
                    Screen.WORKOUTS -> WorkoutsScreen(
                        workouts = workouts,
                        openId = openId,
                        actions = actions,
                        onBack = { screen = Screen.EDITOR },
                    )
                }
                } }

                pendingLoad?.let { (w, andStart) ->
                    AlertDialog(
                        onDismissRequest = { pendingLoad = null },
                        title = { Text("Discard unsaved changes?") },
                        text = {
                            Text(
                                (open?.let { "Your changes to \"${it.name}\" aren't saved. " }
                                    ?: "The current timer isn't saved as a workout. ") +
                                    "Opening \"${w.name}\" will replace them.",
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = { pendingLoad = null; load(w, andStart) }) { Text("Discard & open") }
                        },
                        dismissButton = { TextButton(onClick = { pendingLoad = null }) { Text("Cancel") } },
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        previewSound?.release()
        previewSound = null
        previewHaptics = null
        super.onDestroy()
    }

    /** Android 13+: the ongoing timer notification needs permission. The timer works without it. */
    private fun askForNotificationsOnce() {
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
