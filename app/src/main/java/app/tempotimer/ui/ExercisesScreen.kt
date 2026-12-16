package app.tempotimer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tempotimer.model.MAX_EXERCISES
import app.tempotimer.model.MAX_EXERCISE_NAME
import app.tempotimer.model.TimerSettings
import app.tempotimer.model.cleanExerciseName

@Composable
fun ExercisesScreen(
    settings: TimerSettings,
    onChange: (TimerSettings) -> Unit,
    onBack: () -> Unit,
    onAddFromLibrary: (() -> Unit)? = null,
) {
    BackHandler(onBack = onBack)
    val current by rememberUpdatedState(settings)
    val list = settings.exercises
    var draft by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<Int?>(null) }

    fun update(newList: List<String>) = onChange(current.copy(exercises = newList))
    fun add() {
        val name = cleanExerciseName(draft)
        if (name.isNotEmpty() && current.exercises.size < MAX_EXERCISES) {
            update(current.exercises + name)
            draft = ""
        }
    }

    Column(Modifier.fillMaxSize().background(Color.White).imePadding()) {
        ScreenHeader("Exercises", onBack)

        Text(
            if (list.isEmpty()) "Add exercises to name your Work intervals. Without a list they just say \"Work\"."
            else "Work interval 1 = exercise 1, 2 = exercise 2, … The list wraps round if there are " +
                "more cycles than exercises, and starts again each set.",
            fontSize = 14.sp, color = Color.Gray, modifier = Modifier.padding(16.dp),
        )

        LazyColumn(Modifier.weight(1f)) {
            itemsIndexed(list) { i, name ->
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${i + 1}.", fontSize = 18.sp, color = Indigo, modifier = Modifier.width(36.dp))
                    Text(
                        name, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).clickable { renaming = i }.padding(vertical = 14.dp),
                    )
                    IconButton(onClick = { update(list.swap(i, i - 1)) }, enabled = i > 0) {
                        Icon(Icons.Filled.KeyboardArrowUp, "Move up")
                    }
                    IconButton(onClick = { update(list.swap(i, i + 1)) }, enabled = i < list.lastIndex) {
                        Icon(Icons.Filled.KeyboardArrowDown, "Move down")
                    }
                    IconButton(onClick = { update(list.filterIndexed { j, _ -> j != i }) }) {
                        Icon(Icons.Filled.Delete, "Delete $name", tint = Color(0xFFC62828))
                    }
                }
                HorizontalDivider(color = Indigo.copy(alpha = 0.2f))
            }
        }

        Column(Modifier.navigationBarsPadding().padding(16.dp)) {
            if (onAddFromLibrary != null) {
                Button(onClick = onAddFromLibrary, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Search, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add from exercise library")
                }
                Spacer(Modifier.height(8.dp))
            }
            if (list.isNotEmpty() && list.size != settings.cycles) {
                OutlinedButton(
                    onClick = { onChange(current.copy(cycles = current.exercises.size)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Match cycles to list (${settings.cycles} → ${list.size})") }
                Spacer(Modifier.height(8.dp))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it.take(MAX_EXERCISE_NAME) },
                    placeholder = { Text("New exercise, e.g. Push-ups") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = ::add, enabled = cleanExerciseName(draft).isNotEmpty()) {
                    Icon(Icons.Filled.Add, "Add exercise", tint = Indigo)
                }
            }
        }
    }

    renaming?.let { i ->
        var text by remember(i) { mutableStateOf(list.getOrElse(i) { "" }) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename exercise") },
            text = {
                OutlinedTextField(text, { text = it.take(MAX_EXERCISE_NAME) }, singleLine = true)
            },
            confirmButton = {
                TextButton(onClick = {
                    val name = cleanExerciseName(text)
                    if (name.isNotEmpty() && i in current.exercises.indices) {
                        update(current.exercises.toMutableList().also { it[i] = name })
                    }
                    renaming = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
}

private fun List<String>.swap(a: Int, b: Int): List<String> =
    if (b !in indices) this else toMutableList().also { val t = it[a]; it[a] = it[b]; it[b] = t }

/** Indigo title bar with a back arrow, shared by the secondary screens. */
@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Indigo).statusBarsPadding().padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White)
        }
        Text(title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium)
    }
}
