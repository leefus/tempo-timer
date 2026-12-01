package app.tempotimer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tempotimer.model.MAX_CUSTOM_TEMPOS
import app.tempotimer.model.MAX_EXERCISE_NAME
import app.tempotimer.model.NamedTempo
import app.tempotimer.model.PRESET_TEMPOS
import app.tempotimer.model.RepPart
import app.tempotimer.model.StartWith
import app.tempotimer.model.Tempo
import app.tempotimer.model.TimerSettings
import app.tempotimer.model.cleanExerciseName

@Composable
fun TempoScreen(
    settings: TimerSettings,
    onChange: (TimerSettings) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val current by rememberUpdatedState(settings)
    val tempo = settings.tempo
    var saving by remember { mutableStateOf(false) }

    fun setTempo(t: Tempo) = onChange(current.copy(tempo = t.sanitized()))

    Column(Modifier.fillMaxSize().background(Color.White).imePadding()) {
        ScreenHeader("Tempo", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            // Big readout
            Text(
                tempo.notation, fontSize = 48.sp, fontWeight = FontWeight.Light, color = Indigo,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "${tempo.total} s per rep · ${settings.reps} reps = ${settings.reps * tempo.total} s per set",
                fontSize = 15.sp, color = Color.Gray, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))

            // The four parts, in standard notation order (eccentric first)
            PartRow(RepPart.DOWN, "Lowering (eccentric)", tempo.down) { setTempo(tempo.copy(down = it)) }
            PartRow(RepPart.BOTTOM_HOLD, "Pause at bottom", tempo.bottom) { setTempo(tempo.copy(bottom = it)) }
            PartRow(
                RepPart.UP, "Lifting (concentric)", tempo.up, explosive = tempo.explosive,
                onExplosive = { setTempo(tempo.copy(explosive = it)) },
            ) { setTempo(tempo.copy(up = it)) }
            PartRow(RepPart.TOP_HOLD, "Pause at top", tempo.top) { setTempo(tempo.copy(top = it)) }

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Each rep starts with", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(12.dp))
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    StartWith.entries.forEachIndexed { i, sw ->
                        SegmentedButton(
                            selected = settings.startWith == sw,
                            onClick = { onChange(current.copy(startWith = sw)) },
                            shape = SegmentedButtonDefaults.itemShape(i, StartWith.entries.size),
                        ) { Text(sw.label) }
                    }
                }
            }
            Text(
                "Lowering first: squat, bench press, push-up. Lifting first: curl, pull-up, deadlift.",
                fontSize = 13.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp),
            )

            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = Indigo.copy(alpha = 0.3f))
            Text("Common tempos", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(
                "Examples often seen in training programs, written lowering-first. Not prescriptions.",
                fontSize = 13.sp, color = Color.Gray,
            )
            PRESET_TEMPOS.forEach { TempoChoice(it, selected = it.tempo == tempo, onPick = { setTempo(it.tempo) }) }

            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = Indigo.copy(alpha = 0.3f))
            Text("My tempos", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface)
            if (settings.customTempos.isEmpty()) {
                Text("Set the numbers above, then save them here.", fontSize = 13.sp, color = Color.Gray)
            }
            settings.customTempos.forEachIndexed { i, named ->
                TempoChoice(
                    named, selected = named.tempo == tempo, onPick = { setTempo(named.tempo) },
                    onDelete = { onChange(current.copy(customTempos = current.customTempos.filterIndexed { j, _ -> j != i })) },
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { saving = true },
                enabled = settings.customTempos.size < MAX_CUSTOM_TEMPOS,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save ${tempo.notation} as my tempo") }
            Spacer(Modifier.navigationBarsPadding().height(16.dp))
        }
    }

    if (saving) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { saving = false },
            title = { Text("Name this tempo") },
            text = {
                OutlinedTextField(
                    name, { name = it.take(MAX_EXERCISE_NAME) }, singleLine = true,
                    placeholder = { Text("e.g. Squat day ${tempo.notation}") },
                )
            },
            confirmButton = {
                TextButton(
                    enabled = cleanExerciseName(name).isNotEmpty(),
                    onClick = {
                        onChange(current.copy(customTempos = current.customTempos + NamedTempo(cleanExerciseName(name), tempo)))
                        saving = false
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { saving = false }) { Text("Cancel") } },
        )
    }
}

/** One part of the rep with −/+ (0..10 s). The lifting part can also be set to X (explosive). */
@Composable
private fun PartRow(
    part: RepPart,
    description: String,
    value: Int,
    explosive: Boolean = false,
    onExplosive: ((Boolean) -> Unit)? = null,
    onValue: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(part.arrow, fontSize = 28.sp, color = Indigo, modifier = Modifier.width(40.dp), textAlign = TextAlign.Center)
        Column(Modifier.weight(1f)) {
            Text(description, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
            if (onExplosive != null) {
                FilterChip(
                    selected = explosive, onClick = { onExplosive(!explosive) },
                    label = { Text("X = explosive") },
                )
            }
        }
        val disabled = explosive
        StepButton(Icons.Filled.Remove, "Less", enabled = !disabled && value > 0) { onValue(value - 1) }
        Text(
            if (explosive) "X" else "$value s", fontSize = 22.sp, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.width(64.dp),
        )
        StepButton(Icons.Filled.Add, "More", enabled = !disabled && value < Tempo.MAX_PART) { onValue(value + 1) }
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick, enabled = enabled, shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = Indigo),
        modifier = Modifier.size(44.dp),
    ) { Icon(icon, label, tint = Color.White) }
}

@Composable
private fun TempoChoice(named: NamedTempo, selected: Boolean, onPick: () -> Unit, onDelete: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onPick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            named.tempo.notation, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = Indigo,
            modifier = Modifier.width(88.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(named.name, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
            Text("${named.tempo.total} s per rep", fontSize = 13.sp, color = Color.Gray)
        }
        if (selected) Icon(Icons.Filled.Check, "Selected", tint = Indigo)
        if (onDelete != null) {
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete ${named.name}", tint = Color(0xFFC62828)) }
        }
    }
}
