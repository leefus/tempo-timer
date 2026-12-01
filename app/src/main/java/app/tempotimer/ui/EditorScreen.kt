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
) {
    // Read through rememberUpdatedState so press-and-hold repeats always see the latest value.
    val current by rememberUpdatedState(settings)
    var editing by remember { mutableStateOf<Field?>(null) }

    val intervals = remember(settings) { SequenceBuilder.build(settings) }
    val summary = "${formatClock(SequenceBuilder.totalSeconds(intervals))} • " +
        "${SequenceBuilder.intervalCount(intervals)} intervals • ${settings.sets} ${if (settings.sets == 1) "set" else "sets"}"

    Column(Modifier.fillMaxSize().background(Color.White)) {
        // Header
        Column(
            Modifier.fillMaxWidth().background(Indigo).statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Tempo Timer", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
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
                SettingRow(
                    field = field,
                    value = settings[field],
                    onStep = { delta -> onChange(current.with(field, current[field] + delta)) },
                    onEdit = { editing = field },
                )
                if (field == Field.WORK) ExercisesRow(settings.exercises, onOpenExercises)
            }
            Spacer(Modifier.height(12.dp))
        }

        Button(
            onClick = onStart,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(64.dp),
        ) {
            Icon(Icons.Filled.PlayArrow, null, Modifier.size(36.dp))
            Spacer(Modifier.width(12.dp))
            Text("START", fontSize = 24.sp, letterSpacing = 4.sp)
        }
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
private fun ValueDialog(field: Field, initial: Int, onDismiss: () -> Unit, onConfirm: (Int) -> Unit) {
    var minutes by remember { mutableStateOf((initial / 60).toString()) }
    var seconds by remember { mutableStateOf((if (field.isDuration) initial % 60 else initial).toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(field.label) },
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
