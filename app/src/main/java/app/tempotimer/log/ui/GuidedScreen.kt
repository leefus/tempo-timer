package app.tempotimer.log.ui

import android.app.Activity
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tempotimer.engine.RestTimer
import app.tempotimer.engine.SetTimer
import app.tempotimer.log.data.LogRepository
import app.tempotimer.log.db.ExerciseEntity
import app.tempotimer.log.db.SetEntity
import app.tempotimer.log.db.WorkoutExerciseWithSets
import app.tempotimer.log.model.GuidedPlan
import app.tempotimer.log.model.Measure
import app.tempotimer.log.model.RestRules
import app.tempotimer.log.model.SetType
import app.tempotimer.log.model.Units
import app.tempotimer.model.Phase
import app.tempotimer.model.SetClock
import app.tempotimer.model.StartWith
import app.tempotimer.ui.BarlowCondensed
import app.tempotimer.ui.Digits
import app.tempotimer.ui.color
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Ticks [s] off (filling planned reps if none were typed) and starts the rest the logger would.
 * Shared by the logger's check box and the big timer's Done button.
 */
internal suspend fun completeSet(repo: LogRepository, entries: List<WorkoutExerciseWithSets>, e: WorkoutExerciseWithSets, s: SetEntity, fillPlanned: Boolean = false) {
    SetTimer.stop(s.id)
    if (fillPlanned && !s.completed && s.reps == null && e.exercise.measure != Measure.TIME) {
        (s.targetRepMax ?: s.targetRepMin)?.let { repo.updateSet(s.copy(reps = it)) }
    }
    val fresh = if (fillPlanned) repo.db.workouts().sets(e.entry.id).firstOrNull { it.id == s.id } ?: s else s
    if (!repo.toggleComplete(fresh)) return
    val all = entries.map { RestRules.Entry(it.entry.id, it.entry.position, it.entry.groupId, it.entry.restSec, it.exercise.restSec) }
    val me = all.first { it.id == e.entry.id }
    RestRules.restAfterTick(me, all)?.let(RestTimer::start)
}

/** "Set 2 of 4", or "Warm-up 1 of 2" for warm-ups. */
private fun setLabel(e: WorkoutExerciseWithSets, s: SetEntity): String {
    val same = e.sets.filter { (it.type == SetType.WARMUP) == (s.type == SetType.WARMUP) }
    val n = same.indexOfFirst { it.id == s.id } + 1
    return (if (s.type == SetType.WARMUP) "Warm-up" else "Set") + " $n of ${same.size}"
}

/** What to do: "135 lb × 10", "135 lb × 8-10", "1:00", "BW × max". */
private fun target(e: WorkoutExerciseWithSets, s: SetEntity): String {
    val m = e.exercise.measure
    if (m == Measure.TIME) return clock((s.timeSec ?: 60).toLong())
    val reps = when {
        s.reps != null -> "${s.reps}"
        s.type == SetType.AMRAP -> "max"
        s.targetRepMin != null && s.targetRepMax != null && s.targetRepMin != s.targetRepMax -> "${s.targetRepMin}-${s.targetRepMax}"
        else -> (s.targetRepMax ?: s.targetRepMin)?.toString() ?: "?"
    }
    val w = s.weightKg?.let { Units.formatLb(it) + " lb" }
    val each = if (m == Measure.PER_SIDE) " each side" else ""
    return when {
        m == Measure.BODYWEIGHT && w != null -> "BW +$w × $reps"
        m == Measure.BODYWEIGHT -> "$reps reps"
        w != null -> "$w × $reps$each"
        else -> "$reps reps$each"
    }
}

/**
 * The big timer running through a logged workout: which exercise you're on, what to do, the
 * set timer (count-up with tempo cues, or a countdown for timed sets), rest, and what's next.
 * Every finished set is ticked in the logger.
 */
@Composable
fun GuidedScreen(
    repo: LogRepository,
    workoutId: Long,
    onBack: () -> Unit,
    startWith: StartWith = StartWith.LOWERING,
    timerNameFor: (exerciseId: Long) -> String? = { null },
    onRunTimed: (SetEntity, ExerciseEntity) -> Unit = { _, _ -> },
) {
    BackHandler(onBack = onBack)
    val activity = LocalContext.current as? Activity
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    val full by remember(workoutId) { repo.db.workouts().observeFull(workoutId) }.collectAsState(initial = null)
    val rest by RestTimer.state.collectAsState()
    val setTimer by SetTimer.state.collectAsState()
    val finishedSet by SetTimer.finishedSet.collectAsState()
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) { while (true) { now = SystemClock.elapsedRealtime(); delay(100) } }
    var paused by remember { mutableStateOf(false) }
    // True while coming out of a rest: the rest timer already played 3-2-1 and "go".
    var fromRest by remember { mutableStateOf(false) }
    var lastDone by remember { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(rest.running) { if (rest.running) fromRest = true }

    val w = full ?: return
    val entries = w.ordered
    val currentEntries by rememberUpdatedState(entries)
    val order = GuidedPlan.order(entries.map { GuidedPlan.Item(it.entry.id, it.entry.position, it.entry.groupId, it.sets.map { s -> s.id }) })
    val setsById = entries.flatMap { e -> e.sets.map { it.id to (e to it) } }.toMap()
    val left = GuidedPlan.remaining(order) { setsById[it]?.second?.completed == true }
    val current = left.firstOrNull()?.let { setsById[it.setId] }
    val upNext = left.drop(1).mapNotNull { setsById[it.setId] }
    val linkedTimer = current?.let { (e, _) -> if (e.exercise.measure == Measure.TIME) timerNameFor(e.exercise.id) else null }

    fun done(e: WorkoutExerciseWithSets, s: SetEntity) = scope.launch {
        lastDone = s.id
        completeSet(repo, currentEntries, e, s, fillPlanned = true)
    }

    // A timed set reached zero: tick it.
    LaunchedEffect(finishedSet) {
        val id = finishedSet ?: return@LaunchedEffect
        SetTimer.consumeFinished()
        val e = currentEntries.firstOrNull { en -> en.sets.any { it.id == id } } ?: return@LaunchedEffect
        val s = e.sets.first { it.id == id }
        if (!s.completed) done(e, s)
    }

    // Start the current set's timer when it's its turn (not during rest, pause, or a full-screen timer).
    val curId = current?.second?.id
    LaunchedEffect(curId, rest.running, paused) {
        val (e, s) = current ?: return@LaunchedEffect
        if (rest.running || paused || linkedTimer != null) return@LaunchedEffect
        if (setTimer.running && setTimer.setId == s.id) return@LaunchedEffect
        val after = fromRest
        fromRest = false
        val base = if (e.exercise.measure == Measure.TIME) SetClock.Spec(SetClock.Kind.COUNTDOWN, seconds = s.timeSec ?: 60)
        else SetClock.Spec(
            SetClock.Kind.COUNT_UP, tempo = SetClock.parseTempo(e.entry.tempo), startWith = startWith,
            reps = s.reps ?: s.targetRepMax ?: s.targetRepMin ?: 0,
        )
        SetTimer.start(s.id, if (after) base.copy(leadInSec = 0, announceStart = false) else base)
    }

    val snap = if (setTimer.running && setTimer.setId == curId) setTimer.spec?.let { SetClock.at(now - setTimer.startAt, it) } else null
    val bg = when {
        current == null -> Phase.FINISH.color()
        paused -> Phase.PAUSE.color()
        rest.running -> Phase.REST.color()
        snap?.leadIn != null -> Phase.PREPARE.color()
        else -> Phase.WORK.color()
    }
    val fg = Color.White

    Column(Modifier.fillMaxSize().background(bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back to log", tint = fg) }
            Text(
                w.workout.name, color = fg.copy(alpha = 0.85f), fontSize = 15.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
            )
            if (current != null && !rest.running && !paused) {
                IconButton(onClick = { paused = true; SetTimer.stop() }) { Icon(Icons.Filled.Pause, "Pause", tint = fg) }
            }
        }

        if (current == null) {
            Spacer(Modifier.weight(1f))
            Big("Workout complete", fg, 52)
            Text("Every set is ticked.", color = fg.copy(alpha = 0.8f), fontSize = 18.sp, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.weight(1f))
            WideButton("Back to log to finish", fg, filled = true, onClick = onBack)
            Spacer(Modifier.height(16.dp))
            return@Column
        }
        val (e, s) = current
        val headline = if (rest.running) "Rest" else e.exercise.name
        val sub = if (rest.running) "Next: ${e.exercise.name} · ${setLabel(e, s)}" else "${setLabel(e, s)} · ${target(e, s)}"

        Spacer(Modifier.height(8.dp))
        // What phase / what's up
        Text(
            when {
                paused -> "PAUSED"
                rest.running -> "REST"
                snap?.leadIn != null -> "GET READY"
                e.entry.groupId != null -> "SUPERSET"
                else -> "NOW"
            },
            color = fg.copy(alpha = 0.75f), fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 18.sp,
        )
        Big(headline, fg, if (headline.length > 22) 36 else 46)
        Text(sub, color = fg, fontSize = 20.sp, fontWeight = FontWeight.Medium, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
        e.entry.planNote?.takeIf { !rest.running }?.let {
            Text(it, color = fg.copy(alpha = 0.8f), fontSize = 15.sp, maxLines = 2, modifier = Modifier.padding(top = 2.dp))
        }

        // The big number
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val big = when {
                rest.running -> clock(rest.remainingSec(now).toLong())
                snap?.leadIn != null -> "${snap.leadIn}"
                snap != null -> clock(snap.display.toLong())
                else -> null
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (big != null) Text(
                    big, color = fg, style = Digits, textAlign = TextAlign.Center, maxLines = 1,
                    fontSize = when (big.length) { 1 -> 220.sp; 4 -> 160.sp; else -> 130.sp },
                )
                val rep = snap?.rep
                val line = when {
                    rep != null -> {
                        val of = setTimer.spec?.reps?.takeIf { it > 0 }
                        "${rep.part.arrow} ${rep.part.label} ${rep.partSecondsLeft}   ·   Rep ${rep.rep}${of?.let { " of $it" } ?: ""}"
                    }
                    snap?.repsDone == true -> "Reps done: tap Done"
                    linkedTimer != null && !rest.running -> "Runs \"$linkedTimer\" on the full timer"
                    paused -> "Tap Resume when ready"
                    else -> null
                }
                if (line != null) Text(line, color = fg, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
        }

        // Up next
        val nextList = upNext.take(3)
        if (nextList.isNotEmpty()) {
            Column(
                Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.18f), RoundedCornerShape(14.dp)).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Up next", color = fg.copy(alpha = 0.7f), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                nextList.forEachIndexed { i, (ne, ns) ->
                    Row {
                        Text(
                            "${ne.exercise.name} · ${setLabel(ne, ns).substringBefore(" of")}", color = fg, fontSize = if (i == 0) 18.sp else 15.sp,
                            fontWeight = if (i == 0) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        Text(target(ne, ns), color = fg.copy(alpha = 0.85f), fontSize = if (i == 0) 18.sp else 15.sp, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // Controls
        when {
            paused -> WideButton("Resume", fg, filled = true) { fromRest = false; paused = false }
            rest.running -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallButton("−15", fg, Modifier.weight(1f)) { if (rest.remainingSec(now) <= 15) { fromRest = false; RestTimer.stop() } else RestTimer.adjust(-15) }
                SmallButton("+15", fg, Modifier.weight(1f)) { RestTimer.adjust(15) }
                if (lastDone != null) SmallButton("Edit set", fg, Modifier.weight(1.3f)) { editing = lastDone }
                SmallButton("Skip", fg, Modifier.weight(1f), filled = true) { fromRest = false; RestTimer.stop() }
            }
            linkedTimer != null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WideButton("▶  Run $linkedTimer", fg, filled = true) { onRunTimed(s, e.exercise) }
                WideButton("Mark done", fg, filled = false) { done(e, s) }
            }
            e.exercise.measure == Measure.TIME -> WideButton("Done early", fg, filled = false) { done(e, s) }
            else -> WideButton("Done", fg, filled = true) { done(e, s) }
        }
        Spacer(Modifier.height(16.dp))
    }

    editing?.let { id ->
        val (ee, es) = setsById[id] ?: return@let
        var lb by remember(id) { mutableStateOf(es.weightKg?.let { Units.formatLb(it) }.orEmpty()) }
        var reps by remember(id) { mutableStateOf(es.reps?.toString().orEmpty()) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("${ee.exercise.name}: ${setLabel(ee, es)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ee.exercise.measure != Measure.TIME) {
                        OutlinedTextField(lb, { lb = it.take(7) }, label = { Text("Weight (lb)") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        OutlinedTextField(reps, { reps = it.filter(Char::isDigit).take(4) }, label = { Text("Reps") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    } else Text("Timed sets are recorded as planned; change the time in the log.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { repo.updateSet(es.copy(weightKg = Units.parseLbToKg(lb) ?: es.weightKg.takeIf { lb.isNotBlank() }, reps = reps.toIntOrNull())) }
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun Big(text: String, color: Color, size: Int) = Text(
    text, color = color, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = size.sp,
    lineHeight = (size * 1.05).sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
)

@Composable
private fun WideButton(text: String, fg: Color, filled: Boolean, onClick: () -> Unit) {
    if (filled) Button(
        onClick = onClick, modifier = Modifier.fillMaxWidth().height(72.dp), shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.buttonColors(containerColor = fg, contentColor = Color.Black),
    ) { Text(text, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 30.sp) }
    else OutlinedButton(
        onClick = onClick, modifier = Modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(18.dp),
        border = androidx.compose.foundation.BorderStroke(2.dp, fg.copy(alpha = 0.8f)),
    ) { Text(text, color = fg, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 24.sp) }
}

@Composable
private fun SmallButton(text: String, fg: Color, modifier: Modifier, filled: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier.height(60.dp)
            .background(if (filled) fg else Color.Transparent, RoundedCornerShape(16.dp))
            .border(2.dp, fg.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (filled) Color.Black else fg, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 22.sp, maxLines = 1) }
}

