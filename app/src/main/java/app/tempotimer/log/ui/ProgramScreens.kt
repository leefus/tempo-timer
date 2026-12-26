package app.tempotimer.log.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tempotimer.log.data.LogRepository
import app.tempotimer.log.data.Programs
import app.tempotimer.log.db.DayKind
import app.tempotimer.log.db.DayProgressRow
import app.tempotimer.log.db.ProgramDayFull
import app.tempotimer.log.db.WorkoutEntity
import app.tempotimer.log.model.ProgramSpec
import app.tempotimer.log.model.ProgramText
import app.tempotimer.log.model.SetNotation
import app.tempotimer.log.model.SetSpec
import app.tempotimer.log.model.Units
import app.tempotimer.ui.Dojo
import app.tempotimer.ui.BarlowCondensed
import app.tempotimer.log.model.WeekStats
import app.tempotimer.ui.Digits
import app.tempotimer.ui.GroupColors
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date


// ----------------------------------------------------------------------------------------------
// Workouts tab home
// ----------------------------------------------------------------------------------------------

@Composable
fun WorkoutsHome(
    repo: LogRepository,
    programs: Programs,
    active: WorkoutEntity?,
    onResumeWorkout: () -> Unit,
    onStartEmpty: () -> Unit,
    onOpenProgram: (Long) -> Unit,
    onStartDay: (Long) -> Unit,
    onImportFile: () -> Unit,
    onPaste: () -> Unit,
    /** "Warm-up 10 min → your exercises → Max Trainer 35 min", or "Off". */
    sessionSummary: String = "",
    onEditSession: (() -> Unit)? = null,
) {
    val list by remember { repo.db.programs().programs() }.collectAsState(initial = emptyList())
    val week by remember { repo.weekStats() }.collectAsState(initial = WeekStats())
    var menu by remember { mutableStateOf(false) }
    val nextDays = remember { mutableStateOf<Map<Long, Pair<Long, String>?>>(emptyMap()) }
    LaunchedEffect(list) {
        nextDays.value = list.associate { p ->
            p.id to programs.nextDayId(p.id)?.let { id -> repo.db.programs().day(id)?.day?.let { d -> id to "W${d.week} ${d.label.ifBlank { "Day ${d.position}" }} · ${d.name}" } }
        }
    }
    Column(Modifier.fillMaxSize().background(Dojo.bg)) {
        LogHeader("Workouts", onBack = null) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = Dojo.ink) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("New program (type or paste)…") }, onClick = { menu = false; onPaste() })
                    DropdownMenuItem(text = { Text("Import program file…") }, onClick = { menu = false; onImportFile() })
                }
            }
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { WeekStrip(week) }
            item {
                if (active != null) {
                    Card {
                        Text("Workout in progress", fontSize = 13.sp, color = Dojo.muted)
                        Text(active.name, fontSize = 20.sp, color = Dojo.ink, fontWeight = FontWeight.Medium)
                        Button(onClick = onResumeWorkout, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("Resume") }
                    }
                } else {
                    Button(onClick = onStartEmpty, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().height(60.dp)) {
                        Text(
                            if (sessionSummary.isNotEmpty() && sessionSummary != "Off") "Start my session" else "Start an empty workout",
                            fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold, fontSize = 26.sp,
                        )
                    }
                    if (onEditSession != null) {
                        Text(
                            "My session: $sessionSummary  ✎", fontSize = 14.sp, color = Dojo.muted,
                            modifier = Modifier.fillMaxWidth().clickable(onClick = onEditSession).padding(vertical = 8.dp, horizontal = 4.dp),
                        )
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Programs", style = MaterialTheme.typography.titleLarge, color = Dojo.ink, modifier = Modifier.weight(1f))
                    TextButton(onClick = onPaste) { Text("+ New") }
                    TextButton(onClick = onImportFile) { Text("Import") }
                }
                if (list.isEmpty()) {
                    Text(
                        "No programs yet. Tap + New to type or paste one (for example \"Monday: Chest\" then " +
                            "\"Bench Press: 3 x 8-10 @ 135 lb\"), or Import a program file.",
                        fontSize = 14.sp, color = Dojo.muted,
                    )
                }
            }
            items(list, key = { it.id }) { p ->
                Card(Modifier.clickable { onOpenProgram(p.id) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.name, fontSize = 19.sp, color = Dojo.ink, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (p.activeSince != null) Text("Active", fontSize = 12.sp, color = Dojo.done, fontWeight = FontWeight.Bold)
                    }
                    Text("${p.weeks} weeks · ${p.doneDays}/${p.days} days done", fontSize = 14.sp, color = Dojo.muted)
                    LinearProgressIndicator(
                        progress = { if (p.days == 0) 0f else p.doneDays.toFloat() / p.days },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(8.dp),
                        drawStopIndicator = {},
                    )
                    val next = nextDays.value[p.id]
                    if (next != null) {
                        Button(
                            onClick = { onStartDay(next.first) }, enabled = active == null, modifier = Modifier.fillMaxWidth(),
                            // Neutral, so the one red button on this screen is the main start button.
                            colors = ButtonDefaults.buttonColors(containerColor = Dojo.raised, contentColor = Dojo.ink),
                        ) {
                            Text("Next: ${next.second}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else if (p.days > 0) Text("Program complete 🎉", color = Dojo.done)
                }
            }
        }
    }
}

/** "This week": workouts, time and volume, Monday onwards. */
@Composable
private fun WeekStrip(w: WeekStats) {
    Column {
        Text("This week", color = Dojo.muted, fontSize = 15.sp, modifier = Modifier.padding(start = 2.dp, bottom = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val time = if (w.minutes >= 60) "${w.minutes / 60}h ${w.minutes % 60}m" else "${w.minutes}m"
            WeekStat(w.workouts.toString(), if (w.workouts == 1) "workout" else "workouts", Modifier.weight(1f))
            WeekStat(time, "trained", Modifier.weight(1f))
            WeekStat(formatLbShort(Units.kgToLb(w.volumeKg)), "lb lifted", Modifier.weight(1f))
        }
    }
}

@Composable
private fun WeekStat(value: String, label: String, modifier: Modifier) {
    Column(modifier.background(Dojo.card, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Text(value, style = Digits, fontSize = 34.sp, color = Dojo.ink, maxLines = 1)
        Text(label, fontSize = 14.sp, color = Dojo.muted, maxLines = 1)
    }
}

/** 950 → "950", 12 400 → "12.4k". */
private fun formatLbShort(lb: Double): String {
    val n = Math.round(lb)
    return when {
        n >= 100_000 -> "${n / 1000}k"
        n >= 10_000 -> "%.1fk".format(n / 1000.0)
        else -> n.toString()
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().background(Dojo.card, RoundedCornerShape(14.dp))
            .border(1.dp, Dojo.line, RoundedCornerShape(14.dp)).padding(14.dp),
    ) { content() }
}

// ----------------------------------------------------------------------------------------------
// Program detail: weeks, days, preview, start
// ----------------------------------------------------------------------------------------------

@Composable
fun ProgramDetailScreen(
    repo: LogRepository,
    programs: Programs,
    programId: Long,
    hasActiveWorkout: Boolean,
    onBack: () -> Unit,
    onStartDay: (Long) -> Unit,
    onExport: () -> Unit,
    onDeleted: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val program by remember(programId) { repo.db.programs().observeProgram(programId) }.collectAsState(initial = null)
    val days by remember(programId) { repo.db.programs().dayProgress(programId) }.collectAsState(initial = emptyList())
    var preview by remember { mutableStateOf<ProgramDayFull?>(null) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val p = program
    Column(Modifier.fillMaxSize().background(Dojo.bg)) {
        LogHeader(p?.name ?: "", onBack) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = Dojo.ink) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Export program file…") }, onClick = { menu = false; onExport() })
                    DropdownMenuItem(text = { Text("Delete program", color = Dojo.danger) }, onClick = { menu = false; confirmDelete = true })
                }
            }
        }
        if (p == null) return@Column
        val done = days.count { it.doneCount > 0 && it.kind != DayKind.REST }
        val total = days.count { it.kind != DayKind.REST }
        val nextId = days.firstOrNull { it.kind != DayKind.REST && it.doneCount == 0 }?.id
        LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Card {
                    if (p.description.isNotBlank()) Text(p.description, fontSize = 14.sp, color = Dojo.ink)
                    Text("${p.weeks} weeks · $done/$total days done", fontSize = 14.sp, color = Dojo.muted, modifier = Modifier.padding(top = 4.dp))
                    LinearProgressIndicator(progress = { if (total == 0) 0f else done.toFloat() / total }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(8.dp), drawStopIndicator = {})
                }
            }
            days.groupBy { it.week }.forEach { (week, list) ->
                item(key = "w$week") {
                    Card {
                        Text("Week $week", fontSize = 18.sp, color = Dojo.ink, fontWeight = FontWeight.Medium)
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            list.forEach { d -> DayChip(d, isNext = d.id == nextId) { scope.launch { preview = repo.db.programs().day(d.id) } } }
                        }
                    }
                }
            }
        }
    }
    preview?.let { d ->
        DayPreviewDialog(
            day = d, hasActiveWorkout = hasActiveWorkout,
            onDismiss = { preview = null },
            onStart = { preview = null; onStartDay(d.day.id) },
            onMarkDone = { preview = null; scope.launch { programs.markDayDone(d.day.id) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete program?") },
            text = { Text("The program is removed. Workouts you logged from it stay in History.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        // Keep logged workouts: unlink them first (the day rows are deleted with the program).
                        repo.db.openHelper.writableDatabase.execSQL(
                            "UPDATE workout SET programDayId = NULL WHERE programDayId IN (SELECT id FROM program_day WHERE programId = $programId)",
                        )
                        repo.db.programs().deleteProgram(programId)
                        onDeleted()
                    }
                }) { Text("Delete", color = Dojo.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DayChip(d: DayProgressRow, isNext: Boolean, onClick: () -> Unit) {
    val done = d.doneCount > 0
    val bg = when {
        done -> Dojo.done
        isNext -> Dojo.accent
        d.kind == DayKind.REST -> Dojo.raised
        else -> Dojo.card
    }
    val fg = if (done || isNext) Dojo.ink else Dojo.ink
    Column(
        Modifier.width(112.dp).background(bg, RoundedCornerShape(12.dp)).border(1.dp, Dojo.line, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(10.dp),
    ) {
        Text(d.label.ifBlank { "Day ${d.position}" }, color = fg, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text((if (done) "✓ " else "") + d.name, color = fg, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DayPreviewDialog(day: ProgramDayFull, hasActiveWorkout: Boolean, onDismiss: () -> Unit, onStart: () -> Unit, onMarkDone: () -> Unit) {
    val d = day.day
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("W${d.week} ${d.label.ifBlank { "Day ${d.position}" }}: ${d.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val extras = listOfNotNull(
                    d.durationMin?.let { "$it min" }, if (d.hrMin != null) "HR ${d.hrMin}-${d.hrMax}" else null,
                ).joinToString(" · ")
                if (extras.isNotBlank()) Text(extras, color = Dojo.muted)
                if (d.note.isNotBlank()) Text(d.note, fontSize = 14.sp)
                var lastSection: String? = null
                day.ordered.forEach { e ->
                    val section = e.planned.section
                    if (section != null && section != lastSection) Text(section, fontWeight = FontWeight.Bold, color = Dojo.ink, modifier = Modifier.padding(top = 6.dp))
                    lastSection = section
                    val sets = e.sets.map { SetSpec(it.type, it.repMin, it.repMax, it.weightKg?.let { w -> Units.formatLb(w).toDouble() }, it.timeSec, it.distanceM?.let { m -> m / 0.9144 }, it.rpe) }
                    Text(
                        "• ${e.exercise.name}: ${SetNotation.describe(sets)}" +
                            listOfNotNull(e.planned.tempo?.let { " · tempo $it" }, e.planned.restSec?.let { " · rest ${clock(it.toLong())}" }).joinToString(""),
                        fontSize = 15.sp,
                    )
                }
                if (hasActiveWorkout && d.kind == DayKind.STRENGTH) Text("Finish the workout in progress first.", color = Dojo.danger, fontSize = 13.sp)
            }
        },
        confirmButton = {
            when (d.kind) {
                DayKind.STRENGTH -> TextButton(onClick = onStart, enabled = !hasActiveWorkout) { Text("Start") }
                DayKind.REST -> TextButton(onClick = onDismiss) { Text("OK") }
                else -> TextButton(onClick = onMarkDone) { Text("Mark done") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

// ----------------------------------------------------------------------------------------------
// Create by typing/pasting, and review before saving
// ----------------------------------------------------------------------------------------------

@Composable
fun PasteProgramScreen(onBack: () -> Unit, onParsed: (ProgramSpec) -> Unit) {
    BackHandler(onBack = onBack)
    var name by rememberSaveable { mutableStateOf("") }
    var weeks by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Dojo.bg).imePadding()) {
        LogHeader("New program", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(name, { name = it.take(60) }, label = { Text("Program name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                weeks, { weeks = it.filter(Char::isDigit).take(2) }, label = { Text("Weeks (optional)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.width(160.dp),
            )
            OutlinedTextField(
                text, { text = it }, label = { Text("Type or paste the program") },
                placeholder = { Text(EXAMPLE, fontSize = 13.sp) },
                modifier = Modifier.fillMaxWidth().height(360.dp),
            )
            Text(
                "Leave a blank line after a superset or circuit to end it. " +
                    "Understands: Week 1-3 · Monday: Chest · Day 2 - Legs · Circuit 1 (4 rounds, rest 60s) · " +
                    "Bench Press: 3 x 8-10 @ 135 lb · 20, 15, 12, 10 · 4 x AMRAP · 3 x 30s · warmup 45x10, 95x5 · " +
                    "tempo 3010 · rest 90s · RPE 8 · each side · Wednesday: Zone 2 (45 min). You review it before saving.",
                fontSize = 13.sp, color = Dojo.muted,
            )
        }
        Button(
            onClick = { onParsed(ProgramText.parse(text, name.ifBlank { "My program" }, weeks.toIntOrNull())) },
            enabled = text.isNotBlank(), modifier = Modifier.fillMaxWidth().padding(12.dp).height(52.dp),
        ) { Text("Review") }
    }
}

private val EXAMPLE = """Week 1-4
Monday: Upper
Bench Press: 3 x 8-10 @ 135 lb rest 90s
Superset (3 rounds)
Pull-Ups: AMRAP
Dips: 10 reps
Wednesday: Zone 2 (45 min)"""

@Composable
fun ProgramReviewScreen(programs: Programs, spec: ProgramSpec, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    BackHandler(onBack = onBack)
    var matches by remember(spec) { mutableStateOf<List<Programs.Match>?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(spec) { matches = programs.resolve(spec) }
    Column(Modifier.fillMaxSize().background(Dojo.bg)) {
        LogHeader("Review: ${spec.name}", onBack)
        val m = matches
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                val sessions = spec.days.sumOf { it.weeks.size }
                Text("${spec.weeks} weeks · $sessions sessions · ${spec.days.size} different days", fontSize = 15.sp, color = Dojo.muted)
                if (spec.days.isEmpty()) Text("Nothing recognised. Go back and check the text.", color = Dojo.danger)
            }
            if (m != null && m.isNotEmpty()) {
                item {
                    val new = m.count { it.existing == null }
                    Text("Exercises (${m.size}: ${m.size - new} from your library, $new new)", fontSize = 18.sp, color = Dojo.ink, modifier = Modifier.padding(top = 8.dp))
                }
                items(m) { x ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (x.existing != null) "✓" else "＋", color = if (x.existing != null) Dojo.done else Dojo.warmup, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                        Column {
                            Text(x.name, fontSize = 15.sp)
                            Text(
                                if (x.existing == null) "new custom exercise" else if (x.existing.name != x.name) "→ ${x.existing.name}" else "in library",
                                fontSize = 12.sp, color = Dojo.muted,
                            )
                        }
                    }
                }
            }
            item { Text("Days", fontSize = 18.sp, color = Dojo.ink, modifier = Modifier.padding(top = 8.dp)) }
            items(spec.days) { d ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(
                        "Weeks ${weeksText(d.weeks)} · ${d.label.ifBlank { "Day" }}: ${d.name}  [${d.kind.name.lowercase()}]",
                        fontWeight = FontWeight.Medium, fontSize = 15.sp,
                    )
                    d.exercises.forEach { e ->
                        Text(
                            "   ${e.group?.let { g -> val size = d.exercises.count { it.group == g }; (if (size > 2) "Circuit " else "Superset ") + ('A' + (g - 1) % 26) + " · " } ?: ""}${e.name}: ${SetNotation.describe(e.sets).ifBlank { "no sets" }}" +
                                listOfNotNull(e.tempo?.let { " tempo $it" }, e.restSec?.let { " rest ${it}s" }).joinToString(""),
                            fontSize = 13.sp, color = Dojo.ink,
                        )
                    }
                    if (d.note.isNotBlank()) Text("   note: ${d.note}", fontSize = 12.sp, color = Dojo.muted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    HorizontalDivider(Modifier.padding(top = 4.dp), color = Dojo.raised)
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f).height(52.dp)) { Text("Back") }
            Button(
                onClick = { saving = true; scope.launch { onSaved(programs.save(spec)) } },
                enabled = !saving && spec.days.isNotEmpty() && m != null, modifier = Modifier.weight(1f).height(52.dp),
            ) { Text(if (saving) "Saving…" else "Save program") }
        }
    }
}

private fun weeksText(w: List<Int>): String =
    if (w.size > 2 && w == (w.first()..w.last()).toList()) "${w.first()}-${w.last()}" else w.joinToString(",")

// ----------------------------------------------------------------------------------------------
// History detail
// ----------------------------------------------------------------------------------------------

@Composable
fun HistoryDetailScreen(repo: LogRepository, workoutId: Long, onBack: () -> Unit, onRepeat: () -> Unit, onDelete: () -> Unit) {
    BackHandler(onBack = onBack)
    val full by remember(workoutId) { repo.db.workouts().observeFull(workoutId) }.collectAsState(initial = null)
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    Column(Modifier.fillMaxSize().background(Dojo.bg)) {
        val w = full
        LogHeader(w?.workout?.name ?: "", onBack)
        if (w == null) return@Column
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                val mins = w.workout.endedAt?.let { (it - w.workout.startedAt) / 60_000 }
                Text("${fmt.format(Date(w.workout.startedAt))} · ${mins ?: "?"} min", color = Dojo.muted)
                if (w.workout.note.isNotBlank()) Text(w.workout.note, fontSize = 14.sp)
            }
            items(w.ordered, key = { it.entry.id }) { e ->
                Card {
                    Text(e.exercise.name, fontSize = 17.sp, color = Dojo.ink, fontWeight = FontWeight.Medium)
                    if (e.entry.note.isNotBlank()) Text(e.entry.note, fontSize = 13.sp, color = Dojo.muted)
                    e.sets.forEachIndexed { i, s ->
                        Text(
                            "${s.type.short.ifEmpty { "${i + 1}" }}  " +
                                app.tempotimer.log.model.formatSet(e.exercise.measure, s.weightKg, s.reps, s.timeSec, s.distanceM) +
                                (s.rpe?.let { " @ RPE ${if (it % 1.0 == 0.0) it.toLong() else it}" } ?: ""),
                            fontSize = 15.sp,
                        )
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onDelete, modifier = Modifier.weight(1f).height(52.dp)) { Text("Delete", color = Dojo.danger) }
            Button(onClick = onRepeat, modifier = Modifier.weight(1f).height(52.dp)) { Text("Repeat workout") }
        }
    }
}

@Composable
fun Spacer8() = Spacer(Modifier.height(8.dp))
