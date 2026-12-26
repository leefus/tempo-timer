package app.tempotimer

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import app.tempotimer.model.ThemeMode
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
import app.tempotimer.model.SessionTimer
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
import app.tempotimer.log.ui.HistoryDetailScreen
import app.tempotimer.log.ui.LoggerScreen
import app.tempotimer.log.ui.MiniWorkoutBar
import app.tempotimer.log.ui.PasteProgramScreen
import app.tempotimer.log.ui.ProgramDetailScreen
import app.tempotimer.log.ui.ProgramReviewScreen
import app.tempotimer.log.ui.WorkoutsHome
import app.tempotimer.log.data.ProgramFile
import app.tempotimer.log.data.Programs
import app.tempotimer.log.model.ProgramSpec
import app.tempotimer.engine.RestTimer
import app.tempotimer.engine.SetTimer
import app.tempotimer.log.ui.GuidedScreen
import app.tempotimer.model.SetClock
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
    private val programs by lazy { Programs(logRepo) }
    private val sessionPrefs by lazy { app.tempotimer.log.data.SessionPrefs(this) }

    /** A program read from a file or text, waiting on the review screen. */
    private val pendingProgram = mutableStateOf<ProgramSpec?>(null)
    private var exportProgramId: Long? = null

    private val importProgram = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            runCatching {
                val text = withContext(Dispatchers.IO) { contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() } }
                pendingProgram.value = ProgramFile.parse(text)
            }.onFailure { Toast.makeText(this@MainActivity, "Couldn't read program: ${it.message}", Toast.LENGTH_LONG).show() }
        }
    }

    private val exportProgram = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val id = exportProgramId ?: return@registerForActivityResult
        uri ?: return@registerForActivityResult
        lifecycleScope.launch {
            val msg = runCatching {
                val text = programs.export(id)
                withContext(Dispatchers.IO) { contentResolver.openOutputStream(uri)!!.use { it.write(text.toByteArray()) } }
                "Program saved"
            }.getOrElse { "Export failed: ${it.message}" }
            Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
        }
    }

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
            logRepo.syncLibrary { assets.open("exercises-extra.json").bufferedReader().use { it.readText() } }
            logRepo.purgeDeleted()
        }

        setContent {
            var settings by remember { mutableStateOf(store.load()) }
            val darkTheme = when (settings.theme) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            TempoTheme(mode = settings.theme) {
                var screen by rememberSaveable { mutableStateOf(Screen.EDITOR) }
                var tab by rememberSaveable { mutableStateOf(AppTab.TIMER) }
                val scope = rememberCoroutineScope()
                var exerciseDetail by rememberSaveable { mutableStateOf<Long?>(null) }
                // --- Logger navigation ---
                val activeWorkout by remember { logRepo.db.workouts().observeActive() }.collectAsState(initial = null)
                var loggerOpen by rememberSaveable { mutableStateOf(false) }
                /** null, "add", or "replace:<entryId>:<muscle>" */
                var picker by rememberSaveable { mutableStateOf<String?>(null) }
                var guidedOpen by rememberSaveable { mutableStateOf(false) }
                var askRunMode by remember { mutableStateOf(false) }
                var programDetail by rememberSaveable { mutableStateOf<Long?>(null) }
                var pasteOpen by rememberSaveable { mutableStateOf(false) }
                var historyDetail by rememberSaveable { mutableStateOf<Long?>(null) }
                val reviewSpec by pendingProgram

                // Rest timer sounds use the same beeps / start sound / vibration as the timer.
                LaunchedEffect(settings) {
                    // In-card set timers: same sounds and vibration as the interval timer.
                    SetTimer.onCue = { cue ->
                        val b = settings.beeps; val v = settings.vibrate; val vol = settings.beepVolume
                        when (cue) {
                            SetClock.Cue.Tick -> { if (b) previewSound?.beep(SoundPlayer.Beep.TICK, vol); if (v) previewHaptics?.play(app.tempotimer.model.Haptic.TICK) }
                            SetClock.Cue.Start -> { if (b) previewSound?.playClip(SoundPlayer.startClipFor(settings.startSound), vol); if (v) previewHaptics?.play(app.tempotimer.model.Haptic.START) }
                            SetClock.Cue.Stop -> { if (b) previewSound?.playClip(SoundPlayer.Clip.STOP, vol); if (v) previewHaptics?.play(app.tempotimer.model.Haptic.STOP) }
                            is SetClock.Cue.Part -> {
                                val plan = app.tempotimer.model.CuePlanner.repPart(cue.part, settings)
                                when (plan.sound) {
                                    app.tempotimer.model.Sound.REP_UP -> previewSound?.playClip(SoundPlayer.Clip.REP_UP, vol)
                                    app.tempotimer.model.Sound.REP_DOWN -> previewSound?.playClip(SoundPlayer.Clip.REP_DOWN, vol)
                                    app.tempotimer.model.Sound.REP_HOLD -> previewSound?.playClip(SoundPlayer.Clip.REP_HOLD, vol)
                                    else -> {}
                                }
                                plan.haptic?.let { previewHaptics?.play(it) }
                            }
                        }
                    }
                    RestTimer.onCue = { cue ->
                        when (cue) {
                            RestTimer.Cue.TICK -> if (settings.beeps) previewSound?.beep(SoundPlayer.Beep.TICK, settings.beepVolume)
                            RestTimer.Cue.DONE -> {
                                if (settings.beeps) previewSound?.playClip(SoundPlayer.startClipFor(settings.startSound), settings.beepVolume)
                                if (settings.vibrate) previewHaptics?.play(app.tempotimer.model.Haptic.START)
                            }
                        }
                    }
                }
                fun startDay(dayId: Long) = scope.launch {
                    if (programs.startDay(dayId) != null) { loggerOpen = true; askRunMode = true }
                    else Toast.makeText(this@MainActivity, "Finish the workout in progress first", Toast.LENGTH_LONG).show()
                }
                val update: (TimerSettings) -> Unit = { settings = it; store.save(it) }
                val run by TimerEngine.state.collectAsStateWithLifecycle()
                // Status/navigation bar icons: light on dark screens (and on the coloured run screen).
                val lightIcons = darkTheme || run.active || (guidedOpen && loggerOpen && activeWorkout != null)
                LaunchedEffect(lightIcons) {
                    val t = android.graphics.Color.TRANSPARENT
                    enableEdgeToEdge(
                        statusBarStyle = if (lightIcons) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
                        navigationBarStyle = if (lightIcons) SystemBarStyle.dark(t) else SystemBarStyle.light(t, t),
                    )
                }

                // --- Workout library ---------------------------------------------------
                var workouts by remember { mutableStateOf(workoutStore.load(settings)) }
                var openId by remember { mutableStateOf(workoutStore.openId) }
                val open = workouts.firstOrNull { it.id == openId }
                val unsaved = open == null || settings.differsFrom(open)
                fun saveList(list: List<SavedWorkout>) { workouts = list; workoutStore.save(list) }
                fun setOpen(id: String?) { openId = id; workoutStore.openId = id }
                /** Waiting for "discard unsaved changes?" confirmation: the workout and whether to start it. */
                var pendingLoad by remember { mutableStateOf<Pair<SavedWorkout, Boolean>?>(null) }

                /** What the last run started with (so Restart repeats a logger-launched timer too). */
                var lastRun by remember { mutableStateOf(settings) }
                /** The logger set being timed, so its actual time is recorded when the run ends. */
                var timedSetId by rememberSaveable { mutableStateOf<Long?>(null) }
                if (askRunMode && activeWorkout != null) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { askRunMode = false },
                        title = { Text("How do you want to run it?") },
                        text = { Text("Run on timer: the big timer walks you through every set and rest, shows what's next, and ticks sets in the log as you go. You can switch to the log any time.") },
                        confirmButton = { androidx.compose.material3.TextButton(onClick = { askRunMode = false; guidedOpen = true }) { Text("Run on timer") } },
                        dismissButton = { androidx.compose.material3.TextButton(onClick = { askRunMode = false }) { Text("Log it") } },
                    )
                }
                var session by remember { mutableStateOf(sessionPrefs.session) }
                var editingSession by remember { mutableStateOf(false) }
                /** Bumped when a timed exercise's linked timer changes (prefs aren't observable). */
                var timerLinks by remember { mutableStateOf(0) }

                fun startWorkout(with: TimerSettings = settings) {
                    askForNotificationsOnce()
                    lastRun = with
                    TimerEngine.start(with)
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
                        onRestart = { startWorkout(lastRun) },
                        onExit = {
                            timedSetId?.let { id ->
                                if (run.finished) {
                                    val secs = run.trainedSeconds
                                    scope.launch { logRepo.recordTimed(id, secs) }
                                }
                                timedSetId = null
                            }
                            TimerEngine.exit()
                        },
                        onFinishNow = TimerEngine::finishNow,
                    )
                } else if (picker != null && activeWorkout != null) {
                    val wid = activeWorkout!!.id
                    val mode = picker!!
                    if (mode == "add") {
                        LibraryScreen(logRepo, onOpen = {}, title = "Add exercises", onBack = { picker = null }, onPick = { ids ->
                            scope.launch { ids.forEach { logRepo.addExercise(wid, it) }; picker = null }
                        })
                    } else {
                        val (_, entryId, muscle) = mode.split(":", limit = 3)
                        LibraryScreen(logRepo, onOpen = {}, title = "Replace with", initialMuscle = muscle, onBack = { picker = null }, onPick = { ids ->
                            scope.launch { ids.firstOrNull()?.let { logRepo.replaceExercise(entryId.toLong(), wid, it) }; picker = null }
                        })
                    }
                } else if (loggerOpen && activeWorkout != null && guidedOpen) {
                    GuidedScreen(
                        logRepo, activeWorkout!!.id,
                        onBack = { guidedOpen = false },
                        startWith = settings.startWith,
                        timerNameFor = { id -> timerLinks.let { sessionPrefs.timerFor(id)?.let { t -> workouts.firstOrNull { it.id == t }?.name } } },
                        onRunTimed = { set, exercise ->
                            val linked = sessionPrefs.timerFor(exercise.id)?.let { t -> workouts.firstOrNull { it.id == t } }
                            val structure = linked?.settings ?: SessionTimer.countdown(exercise.name, set.timeSec ?: 60)
                            timedSetId = set.id
                            startWorkout(settings.withStructureOf(structure))
                        },
                    )
                } else if (loggerOpen && activeWorkout != null) {
                    LoggerScreen(
                        logRepo, activeWorkout!!.id,
                        onMinimise = { loggerOpen = false },
                        onAddExercises = { picker = "add" },
                        onReplace = { entryId, muscle -> picker = "replace:$entryId:$muscle" },
                        onFinished = { saved ->
                            loggerOpen = false
                            guidedOpen = false
                            if (saved) { tab = AppTab.HISTORY; Toast.makeText(this@MainActivity, "Workout saved", Toast.LENGTH_SHORT).show() }
                        },
                        onRunTimed = { set, exercise ->
                            val linked = sessionPrefs.timerFor(exercise.id)?.let { t -> workouts.firstOrNull { it.id == t } }
                            val structure = linked?.settings ?: SessionTimer.countdown(exercise.name, set.timeSec ?: 60)
                            timedSetId = set.id
                            startWorkout(settings.withStructureOf(structure))
                        },
                        savedTimers = workouts.map { it.id to it.name },
                        timerNameFor = { id -> timerLinks.let { sessionPrefs.timerFor(id)?.let { t -> workouts.firstOrNull { it.id == t }?.name } } },
                        onLinkTimer = { id, t -> sessionPrefs.setTimer(id, t); timerLinks++ },
                        startWith = settings.startWith,
                        onRunGuided = { guidedOpen = true },
                    )
                } else AppShell(
                    tab = tab, onTab = { tab = it },
                    showBar = when (tab) {
                        AppTab.TIMER -> screen == Screen.EDITOR
                        AppTab.EXERCISES -> exerciseDetail == null
                        AppTab.WORKOUTS -> programDetail == null && !pasteOpen && reviewSpec == null
                        AppTab.HISTORY -> historyDetail == null
                    },
                    miniBar = activeWorkout?.let { w -> { MiniWorkoutBar(w) { loggerOpen = true } } },
                ) { when (tab) {
                AppTab.WORKOUTS -> when {
                    reviewSpec != null -> ProgramReviewScreen(
                        programs, reviewSpec!!, onBack = { pendingProgram.value = null },
                        onSaved = { id -> pendingProgram.value = null; pasteOpen = false; programDetail = id },
                    )
                    pasteOpen -> PasteProgramScreen(onBack = { pasteOpen = false }, onParsed = { pendingProgram.value = it })
                    programDetail != null -> ProgramDetailScreen(
                        logRepo, programs, programDetail!!, hasActiveWorkout = activeWorkout != null,
                        onBack = { programDetail = null },
                        onStartDay = { startDay(it) },
                        onExport = {
                            exportProgramId = programDetail
                            exportProgram.launch("program-${programDetail}.json")
                        },
                        onDeleted = { programDetail = null },
                    )
                    else -> WorkoutsHome(
                        logRepo, programs, activeWorkout,
                        onResumeWorkout = { loggerOpen = true },
                        onStartEmpty = {
                            scope.launch {
                                val s = session
                                if (s.enabled) logRepo.startSession(s.warmupName, s.warmupMin * 60, s.finisherName, s.finisherMin * 60)
                                else logRepo.startOrResume()
                                loggerOpen = true
                                askRunMode = s.enabled
                            }
                        },
                        sessionSummary = session.summary,
                        onEditSession = { editingSession = true },
                        onOpenProgram = { programDetail = it },
                        onStartDay = { startDay(it) },
                        onImportFile = { importProgram.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                        onPaste = { pasteOpen = true },
                    )
                }
                AppTab.EXERCISES -> exerciseDetail.let { id ->
                    if (id == null) LibraryScreen(logRepo, onOpen = { exerciseDetail = it })
                    else ExerciseDetailScreen(logRepo, id, onBack = { exerciseDetail = null })
                }
                AppTab.HISTORY -> if (historyDetail != null) HistoryDetailScreen(
                    logRepo, historyDetail!!, onBack = { historyDetail = null },
                    onRepeat = {
                        val id = historyDetail!!
                        scope.launch { logRepo.repeat(id); historyDetail = null; loggerOpen = true }
                    },
                    onDelete = {
                        val id = historyDetail!!
                        historyDetail = null
                        scope.launch { logRepo.softDelete(id) }
                        Toast.makeText(this@MainActivity, "Workout deleted (gone for good when the app restarts)", Toast.LENGTH_LONG).show()
                    },
                ) else HistoryScreen(
                    logRepo, onOpen = { historyDetail = it },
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

                if (editingSession) {
                    app.tempotimer.log.ui.SessionDialog(session, onDismiss = { editingSession = false }) {
                        sessionPrefs.session = it; session = sessionPrefs.session; editingSession = false
                    }
                }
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
