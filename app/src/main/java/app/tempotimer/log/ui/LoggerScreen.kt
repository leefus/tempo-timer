package app.tempotimer.log.ui

import app.tempotimer.log.db.ExerciseEntity
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.widthIn
import app.tempotimer.engine.RestTimer
import app.tempotimer.engine.SetTimer
import app.tempotimer.model.SetClock
import app.tempotimer.model.StartWith
import app.tempotimer.model.RepPart
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.runtime.rememberUpdatedState
import app.tempotimer.log.data.LogRepository
import app.tempotimer.log.db.SetEntity
import app.tempotimer.log.db.WorkoutExerciseWithSets
import app.tempotimer.log.model.Measure
import app.tempotimer.log.model.RestRules
import app.tempotimer.log.model.SetStats
import app.tempotimer.log.model.SetType
import app.tempotimer.log.model.Units
import app.tempotimer.log.model.Volume
import app.tempotimer.log.model.formatSet
import app.tempotimer.ui.Dojo
import app.tempotimer.ui.Digits
import app.tempotimer.ui.GroupColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch


/**
 * The live workout log. [onMinimise] keeps it running in the background (mini bar);
 * [onFinished] is called after Finish or Cancel.
 */
@Composable
fun LoggerScreen(
    repo: LogRepository,
    workoutId: Long,
    onMinimise: () -> Unit,
    onAddExercises: () -> Unit,
    onReplace: (entryId: Long, muscle: String) -> Unit,
    onFinished: (saved: Boolean) -> Unit,
    /** Run a timed set with the timer (records the time done and ticks it). Null = no ▶ buttons. */
    onRunTimed: ((set: SetEntity, exercise: ExerciseEntity) -> Unit)? = null,
    /** Saved timers to choose from for a timed exercise: id to name. */
    savedTimers: List<Pair<String, String>> = emptyList(),
    /** Name of the saved timer linked to an exercise, or null (simple countdown). */
    timerNameFor: (exerciseId: Long) -> String? = { null },
    onLinkTimer: (exerciseId: Long, savedTimerId: String?) -> Unit = { _, _ -> },
    /** Tempo order for in-card rep timers (the timer's Start-with setting). */
    startWith: StartWith = StartWith.LOWERING,
    /** Open the big timer for this workout ("Run on timer"). */
    onRunGuided: (() -> Unit)? = null,
) {
    BackHandler(onBack = onMinimise)
    KeepScreenOn()
    val full by remember(workoutId) { repo.db.workouts().observeFull(workoutId) }.collectAsState(initial = null)
    val rest by RestTimer.state.collectAsState()
    val setTimer by SetTimer.state.collectAsState()
    val finishedSet by SetTimer.finishedSet.collectAsState()
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(500) } }
    val previous = remember { mutableStateMapOf<Long, List<SetEntity>>() }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }

    val w = full ?: return
    val entries = w.ordered
    LaunchedEffect(entries.map { it.exercise.id }) {
        entries.forEach { e -> if (e.exercise.id !in previous) previous[e.exercise.id] = repo.previous(e.exercise.id, workoutId) }
    }

    fun tick(e: WorkoutExerciseWithSets, s: SetEntity) = scope.launch { completeSet(repo, entries, e, s) }

    // A set's countdown reached zero: tick it off (which starts the rest timer as usual).
    val currentEntries by rememberUpdatedState(entries)
    LaunchedEffect(finishedSet) {
        val id = finishedSet ?: return@LaunchedEffect
        SetTimer.consumeFinished()
        val e = currentEntries.firstOrNull { en -> en.sets.any { it.id == id } } ?: return@LaunchedEffect
        val s = e.sets.first { it.id == id }
        if (!s.completed) tick(e, s)
    }

    fun specFor(e: WorkoutExerciseWithSets, s: SetEntity): SetClock.Spec =
        if (e.exercise.measure == Measure.TIME) SetClock.Spec(SetClock.Kind.COUNTDOWN, seconds = s.timeSec ?: 60)
        else SetClock.Spec(
            SetClock.Kind.COUNT_UP, tempo = SetClock.parseTempo(e.entry.tempo), startWith = startWith,
            reps = s.reps ?: s.targetRepMax ?: s.targetRepMin ?: 0,
        )

    Column(Modifier.fillMaxSize().background(Dojo.bg).imePadding()) {
        // Header: minimise · name · clock · Finish
        Row(
            Modifier.fillMaxWidth().background(Dojo.bg).statusBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onMinimise) { Icon(Icons.Filled.KeyboardArrowDown, "Minimise", tint = Dojo.ink) }
            Column(Modifier.weight(1f).clickable { renaming = true }) {
                Text(w.workout.name, color = Dojo.ink, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(clock((now - w.workout.startedAt) / 1000), color = Dojo.muted, style = Digits, fontSize = 16.sp)
            }
            if (onRunGuided != null) {
                IconButton(onClick = onRunGuided) {
                    Icon(Icons.Filled.PlayArrow, "Run on timer", tint = Dojo.accent, modifier = Modifier.size(32.dp))
                }
            }
            Button(
                onClick = { confirmFinish = true },
                colors = ButtonDefaults.buttonColors(containerColor = Dojo.highlight, contentColor = Dojo.onHighlight),
                modifier = Modifier.padding(end = 8.dp),
            ) { Text("Finish", fontWeight = FontWeight.Bold) }
        }
        TotalsStrip(entries)

        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (w.workout.note.isNotBlank()) item { Text(w.workout.note, fontSize = 14.sp, color = Dojo.muted) }
            items(entries, key = { it.entry.id }) { e ->
                val groupIndex = e.entry.groupId?.let { g -> entries.mapNotNull { it.entry.groupId }.distinct().indexOf(g) }
                val groupSize = e.entry.groupId?.let { g -> entries.count { it.entry.groupId == g } } ?: 0
                ExerciseCard(
                    e = e, previous = previous[e.exercise.id].orEmpty(),
                    groupLabel = groupIndex?.let { (if (groupSize > 2) "Circuit " else "Superset ") + ('A' + it) },
                    groupColor = groupIndex?.let { GroupColors[it % GroupColors.size] },
                    isFirst = e == entries.first(), isLast = e == entries.last(),
                    onTick = { s -> tick(e, s) },
                    onUpdate = { s -> scope.launch { repo.updateSet(s) } },
                    onDeleteSet = { s -> scope.launch { repo.deleteSet(s) } },
                    onAddSet = { scope.launch { repo.addSet(e.entry.id) } },
                    onNote = { n -> scope.launch { repo.setEntryNote(e.entry, n) } },
                    onRest = { r -> scope.launch { repo.setEntryRest(e.entry, r) } },
                    onMove = { by -> scope.launch { repo.moveExercise(workoutId, e.entry.id, by) } },
                    onGroup = { scope.launch { if (e.entry.groupId == null || e != entries.last()) repo.groupWithNext(workoutId, e.entry.id) } },
                    onUngroup = { scope.launch { repo.ungroup(workoutId, e.entry.id) } },
                    onRemove = { scope.launch { repo.removeExercise(e.entry.id, workoutId) } },
                    onReplace = { onReplace(e.entry.id, e.exercise.primaryMuscles.split(",").firstOrNull().orEmpty()) },
                    onRunTimed = onRunTimed?.let { run -> { s: SetEntity -> run(s, e.exercise) } },
                    timerName = timerNameFor(e.exercise.id),
                    savedTimers = savedTimers,
                    onLinkTimer = { id -> onLinkTimer(e.exercise.id, id) },
                    setTimer = setTimer,
                    onSetTimer = { s -> if (setTimer.setId == s.id) SetTimer.stop() else SetTimer.start(s.id, specFor(e, s)) },
                )
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onAddExercises, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Add exercises", fontSize = 17.sp) }
                    OutlinedButton(onClick = { confirmCancel = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text("Cancel workout", color = Dojo.danger)
                    }
                    Spacer(Modifier.height(72.dp))
                }
            }
        }
        if (rest.running) RestBar(rest.remainingSec(), rest.totalSec)
    }

    if (renaming) {
        var name by remember { mutableStateOf(w.workout.name) }
        var note by remember { mutableStateOf(w.workout.note) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Workout") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it.take(80) }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(note, { note = it.take(500) }, label = { Text("Note") })
                }
            },
            confirmButton = { TextButton(onClick = { scope.launch { repo.rename(workoutId, name, note) }; renaming = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
    if (confirmFinish) {
        val done = entries.sumOf { e -> e.sets.count { it.completed } }
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text(if (done == 0) "Nothing logged yet" else "Finish workout?") },
            text = {
                Text(
                    if (done == 0) "No sets are ticked. Finish anyway to discard this workout, or keep going."
                    else "$done sets will be saved. Unticked sets and empty exercises are dropped.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmFinish = false
                    RestTimer.stop()
                    scope.launch {
                        if (done == 0) repo.cancel(workoutId) else repo.finish(workoutId)
                        onFinished(done > 0)
                    }
                }) { Text(if (done == 0) "Discard" else "Finish") }
            },
            dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("Keep going") } },
        )
    }
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text("Cancel workout?") },
            text = { Text("Everything logged in this workout will be discarded.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false; RestTimer.stop()
                    scope.launch { repo.cancel(workoutId); onFinished(false) }
                }) { Text("Discard workout", color = Dojo.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Keep going") } },
        )
    }
}

@Composable
private fun TotalsStrip(entries: List<WorkoutExerciseWithSets>) {
    var vol = 0.0; var reps = 0; var sets = 0
    entries.forEach { e ->
        val st = e.sets.map { SetStats(it.type, it.weightKg, it.reps, it.completed) }
        vol += Volume.of(e.exercise.measure, st); reps += Volume.reps(st); sets += Volume.setCount(st)
    }
    Row(
        Modifier.fillMaxWidth().background(Dojo.card).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        Stat("Volume", "${Math.round(Units.kgToLb(vol))} lb"); Stat("Reps", "$reps"); Stat("Sets", "$sets")
    }
}

@Composable
private fun Stat(label: String, value: String) {
    Text(buildString { append(label); append(": "); append(value) }, fontSize = 15.sp, color = Dojo.ink, fontWeight = FontWeight.Medium)
}

@Composable
private fun ExerciseCard(
    e: WorkoutExerciseWithSets,
    previous: List<SetEntity>,
    groupLabel: String?,
    groupColor: Color?,
    isFirst: Boolean,
    isLast: Boolean,
    onTick: (SetEntity) -> Unit,
    onUpdate: (SetEntity) -> Unit,
    onDeleteSet: (SetEntity) -> Unit,
    onAddSet: () -> Unit,
    onNote: (String) -> Unit,
    onRest: (Int?) -> Unit,
    onMove: (Int) -> Unit,
    onGroup: () -> Unit,
    onUngroup: () -> Unit,
    onRemove: () -> Unit,
    onReplace: () -> Unit,
    onRunTimed: ((SetEntity) -> Unit)? = null,
    timerName: String? = null,
    savedTimers: List<Pair<String, String>> = emptyList(),
    onLinkTimer: (String?) -> Unit = {},
    setTimer: SetTimer.State = SetTimer.State(),
    onSetTimer: (SetEntity) -> Unit = {},
) {
    var menu by remember { mutableStateOf(false) }
    var timerMenu by remember { mutableStateOf(false) }
    var restMenu by remember { mutableStateOf(false) }
    var editingNote by remember { mutableStateOf(false) }
    val m = e.exercise.measure
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(Dojo.card, RoundedCornerShape(14.dp))
            .border(1.dp, Dojo.line, RoundedCornerShape(14.dp)),
    ) {
        if (groupColor != null) Box(Modifier.width(6.dp).fillMaxHeight().background(groupColor, RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)))
        Column(Modifier.weight(1f).padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (groupLabel != null) Text(groupLabel, fontSize = 12.sp, color = groupColor ?: Dojo.accent, fontWeight = FontWeight.Bold)
                    Text(e.exercise.name, fontSize = 18.sp, color = Dojo.ink, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val info = listOfNotNull(
                        e.entry.section, e.entry.tempo?.let { "tempo $it" },
                        e.sets.firstNotNullOfOrNull { it.targetRpe }?.let { "RPE ${fmt(it)}" },
                        restLabel(e.entry.restSec ?: e.exercise.restSec),
                    ).joinToString(" · ")
                    if (info.isNotBlank()) Text(info, fontSize = 13.sp, color = Dojo.muted)
                    if (m == Measure.TIME && onRunTimed != null && timerName != null) {
                        Text("▶ runs \"$timerName\"", fontSize = 13.sp, color = Dojo.accent)
                    }
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "Exercise options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Add set") }, onClick = { menu = false; onAddSet() })
                        DropdownMenuItem(text = { Text("Note") }, onClick = { menu = false; editingNote = true })
                        DropdownMenuItem(text = { Text("Rest timer…") }, onClick = { menu = false; restMenu = true })
                        if (m == Measure.TIME && onRunTimed != null) {
                            DropdownMenuItem(text = { Text("▶ runs: ${timerName ?: "simple countdown"}…") }, onClick = { menu = false; timerMenu = true })
                        }
                        DropdownMenuItem(text = { Text("Replace exercise") }, onClick = { menu = false; onReplace() })
                        DropdownMenuItem(text = { Text("Move up") }, enabled = !isFirst, onClick = { menu = false; onMove(-1) })
                        DropdownMenuItem(text = { Text("Move down") }, enabled = !isLast, onClick = { menu = false; onMove(+1) })
                        DropdownMenuItem(text = { Text("Superset with next") }, enabled = !isLast, onClick = { menu = false; onGroup() })
                        if (e.entry.groupId != null) DropdownMenuItem(text = { Text("Remove from superset") }, onClick = { menu = false; onUngroup() })
                        DropdownMenuItem(text = { Text("Remove exercise", color = Dojo.danger) }, onClick = { menu = false; onRemove() })
                    }
                    DropdownMenu(expanded = timerMenu, onDismissRequest = { timerMenu = false }) {
                        DropdownMenuItem(text = { Text("Simple countdown (the set's time)") }, onClick = { timerMenu = false; onLinkTimer(null) })
                        savedTimers.forEach { (id, name) ->
                            DropdownMenuItem(text = { Text(name) }, onClick = { timerMenu = false; onLinkTimer(id) })
                        }
                    }
                    DropdownMenu(expanded = restMenu, onDismissRequest = { restMenu = false }) {
                        listOf(null to "Default", 0 to "Off", 30 to "0:30", 60 to "1:00", 90 to "1:30", 120 to "2:00", 150 to "2:30", 180 to "3:00", 240 to "4:00")
                            .forEach { (v, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { restMenu = false; onRest(v) }) }
                    }
                }
            }
            listOfNotNull(e.entry.planNote, e.entry.note.ifBlank { null }).forEach {
                Text(it, fontSize = 13.sp, color = Dojo.highlight, modifier = Modifier.padding(bottom = 4.dp))
            }
            SetHeader(m)
            var normalNo = 0
            e.sets.forEachIndexed { i, s ->
                if (s.type == SetType.NORMAL || s.type == SetType.FAILURE || s.type == SetType.AMRAP) normalNo++
                val label = if (s.type == SetType.WARMUP || s.type == SetType.DROP) s.type.short else "$normalNo${s.type.short}"
                SetRow(
                    s = s, measure = m, label = label, previous = previous.getOrNull(i),
                    onTick = { onTick(s) }, onUpdate = onUpdate, onDelete = { onDeleteSet(s) },
                    // Linked to a saved (multi-block) timer: full screen. Otherwise: in the card.
                    onRun = if (m == Measure.TIME && timerName != null) onRunTimed?.let { run -> { run(s) } } else null,
                    timerRunning = setTimer.running && setTimer.setId == s.id,
                    onTimer = { onSetTimer(s) },
                )
                if (setTimer.running && setTimer.setId == s.id) SetTimerStrip(setTimer, onStop = { SetTimer.stop() })
            }
            TextButton(onClick = onAddSet) { Text("+ Add set") }
        }
    }
    if (editingNote) {
        var text by remember { mutableStateOf(e.entry.note) }
        AlertDialog(
            onDismissRequest = { editingNote = false },
            title = { Text("Note: ${e.exercise.name}") },
            text = { OutlinedTextField(text, { text = it.take(300) }) },
            confirmButton = { TextButton(onClick = { onNote(text.trim()); editingNote = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editingNote = false }) { Text("Cancel") } },
        )
    }
}

private fun columns(m: Measure): Pair<String?, String> = when (m) {
    Measure.WEIGHT_REPS -> "lb" to "Reps"
    Measure.PER_SIDE -> "lb/side" to "Reps/side"
    Measure.BODYWEIGHT -> "+lb" to "Reps"
    Measure.TIME -> null to "Time"
    Measure.DISTANCE -> "lb" to "yd"
}

@Composable
private fun SetHeader(m: Measure) {
    val (a, b) = columns(m)
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Set", Modifier.width(36.dp), fontSize = 13.sp, color = Dojo.muted)
        Text("Previous", Modifier.weight(1f), fontSize = 13.sp, color = Dojo.muted, textAlign = TextAlign.Center)
        Text(a ?: "", Modifier.width(72.dp), fontSize = 13.sp, color = Dojo.muted, textAlign = TextAlign.Center)
        Text(b, Modifier.width(72.dp), fontSize = 13.sp, color = Dojo.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.width(48.dp))
    }
}

@Composable
private fun SetRow(
    s: SetEntity,
    measure: Measure,
    label: String,
    previous: SetEntity?,
    onTick: () -> Unit,
    onUpdate: (SetEntity) -> Unit,
    onDelete: () -> Unit,
    /** Timed sets linked to a saved timer: run on the full timer screen. */
    onRun: (() -> Unit)? = null,
    /** In-card timer: start/stop (countdown for timed sets, count-up for rep sets). */
    timerRunning: Boolean = false,
    onTimer: (() -> Unit)? = null,
) {
    var typeMenu by remember { mutableStateOf(false) }
    // Local text so typing isn't disturbed by database round trips; keyed by set.
    var a by remember(s.id) {
        mutableStateOf(if (measure == Measure.TIME) "" else s.weightKg?.let { Units.formatLb(it) }.orEmpty())
    }
    var b by remember(s.id, s.completedAt) {
        mutableStateOf(
            when (measure) {
                Measure.TIME -> s.timeSec?.let { if (it >= 60) "%d:%02d".format(it / 60, it % 60) else "$it" }.orEmpty()
                Measure.DISTANCE -> s.distanceM?.let { Math.round(it * 1.0936133).toString() }.orEmpty()
                else -> s.reps?.toString().orEmpty()
            },
        )
    }
    val bg = if (s.completed) Dojo.doneRow else Color.Transparent
    Row(
        Modifier.fillMaxWidth().background(bg, RoundedCornerShape(8.dp)).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(36.dp)) {
            Text(
                label, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                color = when (s.type) { SetType.WARMUP -> Dojo.warmup; SetType.FAILURE -> Dojo.danger; SetType.DROP -> Dojo.drop; else -> Dojo.ink },
                modifier = Modifier.clickable { typeMenu = true }.padding(6.dp),
            )
            DropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                SetType.entries.forEach { t ->
                    DropdownMenuItem(text = { Text(t.label) }, onClick = { typeMenu = false; onUpdate(s.copy(type = t)) })
                }
                DropdownMenuItem(text = { Text("Delete set", color = Dojo.danger) }, onClick = { typeMenu = false; onDelete() })
            }
        }
        Text(
            previous?.let { formatSet(measure, it.weightKg, it.reps, it.timeSec, it.distanceM) } ?: "–",
            Modifier.weight(1f).clickable(enabled = previous != null) {
                // Tap Previous to copy it.
                val p = previous ?: return@clickable
                a = p.weightKg?.let { Units.formatLb(it) }.orEmpty()
                b = when (measure) { Measure.TIME -> p.timeSec?.toString().orEmpty(); else -> p.reps?.toString().orEmpty() }
                onUpdate(s.copy(weightKg = p.weightKg, reps = p.reps, timeSec = p.timeSec, distanceM = p.distanceM))
            },
            fontSize = 14.sp, color = Dojo.muted, textAlign = TextAlign.Center, maxLines = 1,
        )
        if (measure != Measure.TIME) {
            NumberBox(a, "", Modifier.width(72.dp)) { v -> a = v; onUpdate(s.copy(weightKg = Units.parseLbToKg(v))) }
        } else if (onRun != null || onTimer != null) {
            Box(Modifier.width(72.dp), contentAlignment = Alignment.Center) {
                FilledIconButton(onClick = onRun ?: onTimer!!, modifier = Modifier.size(44.dp)) {
                    if (timerRunning) Icon(Icons.Filled.Stop, "Stop timer") else Icon(Icons.Filled.PlayArrow, "Start timer")
                }
            }
        } else Spacer(Modifier.width(72.dp))
        val hint = when {
            s.type == SetType.AMRAP -> "max"
            s.targetRepMin != null && s.targetRepMax != null && s.targetRepMin != s.targetRepMax -> "${s.targetRepMin}-${s.targetRepMax}"
            else -> ""
        }
        NumberBox(b, hint, Modifier.width(72.dp)) { v ->
            b = v
            onUpdate(
                when (measure) {
                    Measure.TIME -> s.copy(timeSec = parseTime(v))
                    Measure.DISTANCE -> s.copy(distanceM = v.toDoubleOrNull()?.let { it * 0.9144 })
                    else -> s.copy(reps = v.toIntOrNull())
                },
            )
        }
        if (measure != Measure.TIME && onTimer != null) {
            // Rep sets: a small set timer (count-up, with tempo cues if the exercise has a tempo).
            IconButton(onClick = onTimer, modifier = Modifier.size(36.dp)) {
                Icon(
                    if (timerRunning) Icons.Filled.Stop else Icons.Filled.Timer,
                    if (timerRunning) "Stop set timer" else "Start set timer",
                    tint = if (timerRunning) Dojo.accent else Dojo.muted, modifier = Modifier.size(22.dp),
                )
            }
        }
        IconButton(onClick = onTick, modifier = Modifier.size(48.dp)) {
            Box(
                Modifier.size(34.dp).background(if (s.completed) Dojo.done else Color.Transparent, RoundedCornerShape(8.dp))
                    .border(1.5.dp, if (s.completed) Dojo.done else Dojo.muted, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Check, if (s.completed) "Done" else "Mark done", tint = if (s.completed) Dojo.onDone else Dojo.muted) }
        }
    }
}

@Composable
private fun NumberBox(value: String, hint: String, modifier: Modifier, onChange: (String) -> Unit) {
    Box(
        modifier.padding(horizontal = 4.dp).height(40.dp).background(Dojo.raised, RoundedCornerShape(8.dp))
            .border(1.dp, Dojo.line, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (value.isEmpty() && hint.isNotEmpty()) Text(hint, color = Dojo.muted, fontSize = 16.sp)
        BasicTextField(
            value = value, onValueChange = { onChange(it.filter { c -> c.isDigit() || c == '.' || c == ',' || c == ':' }.take(7)) },
            singleLine = true, textStyle = TextStyle(fontSize = 17.sp, textAlign = TextAlign.Center, color = Dojo.ink),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** The running set timer, shown right under its set row. */
@Composable
private fun SetTimerStrip(state: SetTimer.State, onStop: () -> Unit) {
    val spec = state.spec ?: return
    var now by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(state.startAt) { while (true) { now = android.os.SystemClock.elapsedRealtime(); delay(100) } }
    val snap = SetClock.at(now - state.startAt, spec)
    val lead = snap.leadIn
    val rep = snap.rep
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp)
            .background(if (lead != null) Dojo.raised else Dojo.accent, RoundedCornerShape(10.dp))
            .padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val fg = if (lead != null) Dojo.ink else Dojo.onAccent
        Text(
            if (lead != null) "$lead" else clock(snap.display.toLong()),
            color = fg, style = Digits, fontSize = 40.sp, modifier = Modifier.widthIn(min = 92.dp),
        )
        Column(Modifier.weight(1f)) {
            val title = when {
                lead != null -> "Get ready"
                rep != null -> "${rep.part.arrow} ${rep.part.label} ${rep.partSecondsLeft}"
                snap.repsDone -> "Reps done"
                spec.kind == SetClock.Kind.COUNTDOWN -> "Hold it"
                else -> "Set time"
            }
            Text(title, color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            val sub = when {
                rep != null && spec.reps > 0 -> "Rep ${rep.rep} of ${spec.reps} · tempo ${spec.tempo?.notation}"
                rep != null -> "Rep ${rep.rep} · tempo ${spec.tempo?.notation}"
                lead != null && spec.kind == SetClock.Kind.COUNTDOWN -> "then ${clock(spec.seconds.toLong())}"
                spec.kind == SetClock.Kind.COUNT_UP && !snap.repsDone -> "tick the set when done"
                else -> null
            }
            if (sub != null) Text(sub, color = fg.copy(alpha = 0.8f), fontSize = 13.sp, maxLines = 1)
        }
        TextButton(onClick = onStop) { Text("Stop", color = fg, fontWeight = FontWeight.Bold, fontSize = 16.sp) }
    }
}

@Composable
private fun RestBar(remaining: Int, total: Int) {
    Row(
        Modifier.fillMaxWidth().background(Dojo.accent).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Rest  ${clock(remaining.toLong())}", color = Dojo.onAccent, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        TextButton(onClick = { RestTimer.adjust(-15) }) { Text("−15", color = Dojo.onAccent, fontSize = 17.sp) }
        TextButton(onClick = { RestTimer.adjust(15) }) { Text("+15", color = Dojo.onAccent, fontSize = 17.sp) }
        TextButton(onClick = RestTimer::stop) { Text("Skip", color = Dojo.onAccent, fontWeight = FontWeight.Bold, fontSize = 17.sp) }
    }
}

@Composable
private fun KeepScreenOn() {
    val activity = LocalContext.current as? Activity
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

fun clock(totalSec: Long): String {
    val h = totalSec / 3600; val m = (totalSec % 3600) / 60; val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private fun restLabel(sec: Int?): String? = when (sec) {
    null -> null
    0 -> "rest off"
    else -> "rest ${clock(sec.toLong())}"
}

private fun fmt(v: Double) = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()

/** "45" → 45 s, "1:30" → 90 s. */
fun parseTime(text: String): Int? {
    val t = text.trim()
    if (":" in t) {
        val (m, s) = t.split(":").let { (it.getOrNull(0)?.toIntOrNull() ?: 0) to (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        return m * 60 + s
    }
    return t.toIntOrNull()
}

