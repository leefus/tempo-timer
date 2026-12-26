package app.tempotimer.log.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.tempotimer.ui.Dojo
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tempotimer.log.data.SessionPrefs

/** "My session": what a new workout starts and ends with. */
@Composable
fun SessionDialog(initial: SessionPrefs.Session, onDismiss: () -> Unit, onSave: (SessionPrefs.Session) -> Unit) {
    var enabled by remember { mutableStateOf(initial.enabled) }
    var warmName by remember { mutableStateOf(initial.warmupName) }
    var warmMin by remember { mutableStateOf(initial.warmupMin.toString()) }
    var finName by remember { mutableStateOf(initial.finisherName) }
    var finMin by remember { mutableStateOf(initial.finisherMin.toString()) }
    val numeric = KeyboardOptions(keyboardType = KeyboardType.Number)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("My session") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Start new workouts with these", Modifier.weight(1f))
                    Switch(enabled, { enabled = it })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(warmName, { warmName = it.take(60) }, label = { Text("First") }, singleLine = true, modifier = Modifier.weight(1f), enabled = enabled)
                    OutlinedTextField(warmMin, { warmMin = it.filter(Char::isDigit).take(3) }, label = { Text("min") }, singleLine = true,
                        keyboardOptions = numeric, modifier = Modifier.width(80.dp), enabled = enabled)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(finName, { finName = it.take(60) }, label = { Text("Last") }, singleLine = true, modifier = Modifier.weight(1f), enabled = enabled)
                    OutlinedTextField(finMin, { finMin = it.filter(Char::isDigit).take(3) }, label = { Text("min") }, singleLine = true,
                        keyboardOptions = numeric, modifier = Modifier.width(80.dp), enabled = enabled)
                }
                Text(
                    "Your exercises go in between. 0 min leaves one out. Each has a ▶ button that runs the timer; " +
                        "in its ⋮ menu you can link a saved timer (e.g. a Max Trainer mix of steady and interval blocks).",
                    fontSize = 13.sp, color = Dojo.muted,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(SessionPrefs.Session(enabled, warmName, warmMin.toIntOrNull() ?: 0, finName, finMin.toIntOrNull() ?: 0))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
