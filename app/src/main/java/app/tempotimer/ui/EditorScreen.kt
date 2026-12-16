package app.tempotimer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AirlineSeatReclineNormal
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Arrangement
import app.tempotimer.model.MAX_EXERCISE_NAME
import app.tempotimer.model.cleanExerciseName
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import app.tempotimer.model.WorkMode
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tempotimer.model.Field
import app.tempotimer.model.Block
import app.tempotimer.model.BlockField
import app.tempotimer.model.MAX_BLOCKS
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.KeyboardArrowDown
import app.tempotimer.model.SequenceBuilder
import app.tempotimer.model.TimerSettings
import app.tempotimer.model.formatClock
import app.tempotimer.model.formatDuration
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun Field.icon(): ImageVector = when (this) {
    Field.PREPARE -> Icons.AutoMirrored.Filled.DirectionsRun
    Field.WORK -> Icons.Filled.FitnessCenter
    Field.REST -> Icons.Filled.SelfImprovement
    Field.CYCLES -> Icons.Filled.Repeat
    Field.SETS -> Icons.Filled.Update
    Field.REST_BETWEEN_SETS -> Icons.Filled.Chair
    Field.REPS -> Icons.Filled.Tag
    Field.COOL_DOWN -> Icons.Filled.AirlineSeatReclineNormal
    Field.GAP -> Icons.Filled.HourglassEmpty
}

@Composable
fun EditorScreen(
    settings: TimerSettings,
    onChange: (TimerSettings) -> Unit,
    onStart: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExercises: () -> Unit,
    onOpenTempo: () -> Unit,
    /** Name of the saved workout open in the editor, or null for unsaved settings. */
    workoutName: String? = null,
    /** The editor differs from the open workout (or nothing is open). */
    unsaved: Boolean = false,
    onOpenWorkouts: () -> Unit = {},
    /** Null when there's nothing to update (no open workout, or no changes). */
    onSaveChanges: (() -> Unit)? = null,
    onSaveAsNew: (name: String) -> Unit = {},
) {
    // Read through rememberUpdatedState so press-and-hold repeats always see the latest value.
    val current by rememberUpdatedState(settings)
    var editing by remember { mutableStateOf<Field?>(null) }
    /** Block being edited: index into settings.blocks, or -1 for a new one. Null = none. */
    var editingBlock by remember { mutableStateOf<Int?>(null) }
    var saveMenu by remember { mutableStateOf(false) }
    var namingNew by remember { mutableStateOf(false) }

    val intervals = remember(settings) { SequenceBuilder.build(settings) }
    val summary = "${formatClock(SequenceBuilder.totalSeconds(intervals))} • " +
        "${SequenceBuilder.intervalCount(intervals)} intervals • " +
        if (settings.blocks.isEmpty()) "${settings.sets} ${if (settings.sets == 1) "set" else "sets"}" else "${settings.blocks.size + 1} blocks"

    Column(Modifier.fillMaxSize().background(Color.White)) {
        // Header
        Column(
            Modifier.fillMaxWidth().background(Indigo).statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        workoutName ?: "Tempo Timer", color = Color.White, fontSize = 24.sp,
                        fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (unsaved && workoutName != null) {
                        Text("● Unsaved changes", color = Color(0xFFFFD54F), fontSize = 13.sp)
                    } else if (workoutName == null) {
                        Text("Not saved as a workout", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Filled.Settings, "Sound settings", tint = Color.White, modifier = Modifier.size(30.dp))
                }
            }
            Text(
                summary, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            for (field in Field.entries) {
                if (field == Field.COOL_DOWN) {
                    BlocksSection(
                        blocks = settings.blocks,
                        onEdit = { editingBlock = it },
                        onAdd = { editingBlock = -1 },
                        onMove = { i, by ->
                            val j = i + by
                            val l = current.blocks.toMutableList()
                            if (j in l.indices) { val t = l[i]; l[i] = l[j]; l[j] = t; onChange(current.copy(blocks = l)) }
                        },
                    )
                }
                // Time mode shows Work seconds; Reps mode shows Reps + Tempo instead.
                if (field == Field.WORK) WorkModeRow(settings.workMode) { onChange(current.copy(workMode = it)) }
                if (field == Field.WORK && settings.usesTempo) continue
                if (field == Field.REPS && !settings.usesTempo) continue
                SettingRow(
                    field = field,
                    value = settings[field],
                    onStep = { delta -> onChange(current.with(field, current[field] + delta)) },
                    onEdit = { editing = field },
                )
                if (field == Field.REPS) TempoRow(settings, onOpenTempo)
                if (field == Field.REPS || (field == Field.WORK && !settings.usesTempo)) {
                    ExercisesRow(settings.exercises, onOpenExercises)
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        // Bottom bar: [workouts] [START] [save]
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(64.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SquareButton(Icons.AutoMirrored.Filled.List, "Workouts", onOpenWorkouts)
            Button(onClick = onStart, shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f).fillMaxHeight()) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(36.dp))
                Spacer(Modifier.width(8.dp))
                Text("START", fontSize = 24.sp, letterSpacing = 4.sp)
            }
            Box {
                SquareButton(Icons.Filled.Add, "Save workout") { saveMenu = true }
                DropdownMenu(expanded = saveMenu, onDismissRequest = { saveMenu = false }) {
                    if (onSaveChanges != null && workoutName != null) {
                        DropdownMenuItem(
                            text = { Text("Save changes to \"$workoutName\"") },
                            onClick = { saveMenu = false; onSaveChanges() },
                        )
                    }
                    DropdownMenuItem(text = { Text("Save as new workout…") }, onClick = { saveMenu = false; namingNew = true })
                }
            }
        }
    }

    if (namingNew) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { namingNew = false },
            title = { Text("Save as new workout") },
            text = {
                OutlinedTextField(
                    name, { name = it.take(MAX_EXERCISE_NAME) }, singleLine = true,
                    placeholder = { Text("e.g. Monday kumite") },
                )
            },
            confirmButton = {
                TextButton(enabled = cleanExerciseName(name).isNotEmpty(), onClick = {
                    onSaveAsNew(cleanExerciseName(name)); namingNew = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { namingNew = false }) { Text("Cancel") } },
        )
    }

    editingBlock?.let { index ->
        val existing = current.blocks.getOrNull(index)
        BlockDialog(
            initial = existing ?: Block(name = "Block ${current.blocks.size + 2}"),
            isNew = existing == null,
            onDismiss = { editingBlock = null },
            onSave = { b ->
                val l = current.blocks.toMutableList()
                if (existing == null) l.add(b) else l[index] = b
                onChange(current.copy(blocks = l)); editingBlock = null
            },
            onDelete = {
                onChange(current.copy(blocks = current.blocks.filterIndexed { i, _ -> i != index })); editingBlock = null
            },
        )
    }

    editing?.let { field ->
        ValueDialog(
            field = field,
            initial = settings[field],
            onDismiss = { editing = null },
            onConfirm = { onChange(current.with(field, it)); editing = null },
        )
    }
}

@Composable
private fun SettingRow(field: Field, value: Int, onStep: (Int) -> Unit, onEdit: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(field.icon(), null, tint = Indigo, modifier = Modifier.size(48.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                field.label, fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                RepeatButton(Icons.Filled.Remove, "Decrease ${field.label}") { onStep(-1) }
                Text(
                    if (field.isDuration) formatDuration(value) else value.toString(),
                    fontSize = 22.sp, textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).clickable(onClick = onEdit).padding(vertical = 8.dp),
                )
                RepeatButton(Icons.Filled.Add, "Increase ${field.label}") { onStep(+1) }
            }
            HorizontalDivider(color = Indigo, thickness = 1.dp)
        }
    }
}

/** Round button that fires once on tap and keeps firing (accelerating) while held. */
@Composable
private fun RepeatButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    val action by rememberUpdatedState(onClick)
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Indigo).pointerInput(Unit) {
            detectTapGestures(onPress = {
                coroutineScope {
                    val repeater = launch {
                        action()
                        delay(400)
                        var gap = 150L
                        while (true) {
                            action()
                            delay(gap)
                            gap = (gap * 9 / 10).coerceAtLeast(30)
                        }
                    }
                    tryAwaitRelease()
                    repeater.cancel()
                }
            })
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = Color.White, modifier = Modifier.size(32.dp))
    }
}

/** Square icon button used in the bottom bar. */
@Composable
private fun SquareButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    Button(
        onClick = onClick, shape = RoundedCornerShape(8.dp),
        contentPadding = PaddingValues(0.dp), modifier = Modifier.size(64.dp),
    ) { Icon(icon, description, Modifier.size(36.dp)) }
}

/** "Work by: Time | Reps" toggle. */
@Composable
private fun WorkModeRow(mode: WorkMode, onSelect: (WorkMode) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 60.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Work by", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.width(12.dp))
        SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
            listOf(WorkMode.TIME to "Time", WorkMode.REPS to "Reps + tempo").forEachIndexed { i, (m, label) ->
                SegmentedButton(
                    selected = mode == m,
                    onClick = { onSelect(m) },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                ) { Text(label, fontSize = 14.sp) }
            }
        }
    }
}

/** Current tempo summary; tap to change it. */
@Composable
private fun TempoRow(settings: TimerSettings, onClick: () -> Unit) {
    val t = settings.tempo
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Speed, null, tint = Indigo, modifier = Modifier.size(48.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Tempo  ${t.notation}", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "↓${t.down} ‖${t.bottom} ↑${if (t.explosive) "X" else t.up} ‖${t.top} · ${t.total}s/rep · " +
                    "starts ${settings.startWith.label.lowercase()}",
                fontSize = 14.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = Indigo, thickness = 1.dp)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Indigo)
    }
}

/** Summary of the exercise list; tap to edit it. */
@Composable
private fun ExercisesRow(exercises: List<String>, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Filled.List, null, tint = Indigo, modifier = Modifier.size(48.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Exercises", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(
                if (exercises.isEmpty()) "None. Tap to add (e.g. Push-ups, Squats…)"
                else "${exercises.size}: " + exercises.joinToString(", "),
                fontSize = 15.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = Indigo, thickness = 1.dp)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Indigo)
    }
}

/** Type a value directly instead of tapping +/- many times. */
@Composable
private fun ValueDialog(field: Field, initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit, title: String = field.label) {
    var minutes by remember { mutableStateOf((initial / 60).toString()) }
    var seconds by remember { mutableStateOf((if (field.isDuration) initial % 60 else initial).toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val numeric = KeyboardOptions(keyboardType = KeyboardType.Number)
                if (field.isDuration) {
                    OutlinedTextField(
                        minutes, { minutes = it.filter(Char::isDigit).take(2) },
                        label = { Text("min") }, keyboardOptions = numeric, singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Text(" : ", fontSize = 24.sp)
                }
                OutlinedTextField(
                    seconds, { seconds = it.filter(Char::isDigit).take(if (field.isDuration) 2 else 3) },
                    label = { Text(if (field.isDuration) "sec" else "count") },
                    keyboardOptions = numeric, singleLine = true, modifier = Modifier.weight(1f),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val s = seconds.toIntOrNull() ?: 0
                val m = minutes.toIntOrNull() ?: 0
                onConfirm(if (field.isDuration) m * 60 + s.coerceAtMost(59) else s)
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Extra blocks of a multi-segment timer: they play after the main block (the settings above),
 * before Cool down, each with its own work/rest/cycles/sets.
 */
@Composable
private fun BlocksSection(
    blocks: List<Block>,
    onEdit: (Int) -> Unit,
    onAdd: () -> Unit,
    onMove: (Int, Int) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.ViewAgenda, null, tint = Indigo, modifier = Modifier.size(48.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("More blocks", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    if (blocks.isEmpty()) "Play other intervals after these, e.g. 5 × 3:00 / 1:00"
                    else "Played in order after the main block, before Cool down",
                    fontSize = 14.sp, color = Color.Gray,
                )
            }
        }
        blocks.forEachIndexed { i, b ->
            Row(
                Modifier.fillMaxWidth().padding(start = 60.dp, top = 6.dp)
                    .background(Indigo.copy(alpha = 0.06f), RoundedCornerShape(8.dp))
                    .clickable { onEdit(i) }.padding(start = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text("${i + 2}. ${b.name.ifBlank { "Block ${i + 2}" }}", fontSize = 17.sp, fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        b.summary + if (b.restBefore > 0) " · rest ${formatDuration(b.restBefore)} before" else "",
                        fontSize = 14.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { onMove(i, -1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Move ${b.name} up") }
                IconButton(onClick = { onMove(i, +1) }, enabled = i < blocks.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "Move ${b.name} down") }
            }
        }
        if (blocks.size < MAX_BLOCKS) {
            TextButton(onClick = onAdd, modifier = Modifier.padding(start = 52.dp)) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(4.dp)); Text("Add block", fontSize = 16.sp)
            }
        }
        HorizontalDivider(color = Indigo, thickness = 1.dp, modifier = Modifier.padding(start = 60.dp))
    }
}

@Composable
private fun BlockDialog(initial: Block, isNew: Boolean, onDismiss: () -> Unit, onSave: (Block) -> Unit, onDelete: () -> Unit) {
    var block by remember { mutableStateOf(initial) }
    var typing by remember { mutableStateOf<BlockField?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Add block" else "Edit block") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    block.name, { block = block.copy(name = it.take(MAX_EXERCISE_NAME)) }, singleLine = true,
                    label = { Text("Name (shown and spoken during Work)") }, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                for (f in BlockField.entries) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(f.label, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = { block = block.with(f, block[f] - 1) }) { Icon(Icons.Filled.Remove, "Decrease ${f.label}") }
                        Text(
                            if (f.field.isDuration) formatDuration(block[f]) else block[f].toString(),
                            fontSize = 18.sp, textAlign = TextAlign.Center,
                            modifier = Modifier.width(56.dp).clickable { typing = f }.padding(vertical = 6.dp),
                        )
                        IconButton(onClick = { block = block.with(f, block[f] + 1) }) { Icon(Icons.Filled.Add, "Increase ${f.label}") }
                    }
                }
                Text(block.summary, color = Color.Gray, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
                if (!isNew) {
                    TextButton(onClick = onDelete) { Text("Delete block", color = Color(0xFFC62828)) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSave(block.sanitized()) }) { Text(if (isNew) "Add" else "Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
    typing?.let { f ->
        ValueDialog(
            field = f.field, initial = block[f], title = f.label,
            onDismiss = { typing = null },
            onConfirm = { block = block.with(f, it); typing = null },
        )
    }
}
