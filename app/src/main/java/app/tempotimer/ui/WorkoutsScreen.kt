package app.tempotimer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tempotimer.model.MAX_EXERCISE_NAME
import app.tempotimer.model.SavedWorkout
import app.tempotimer.model.cleanExerciseName
import app.tempotimer.model.summary
import kotlinx.coroutines.launch

/** Actions the Workouts screen can ask for; MainActivity carries them out. */
interface WorkoutActions {
    fun start(w: SavedWorkout)
    fun edit(w: SavedWorkout)
    fun rename(w: SavedWorkout, name: String)
    fun duplicate(w: SavedWorkout)
    fun move(w: SavedWorkout, by: Int)
    /** Removes [w]; returns an undo function. */
    fun delete(w: SavedWorkout): () -> Unit
}

@Composable
fun WorkoutsScreen(
    workouts: List<SavedWorkout>,
    openId: String?,
    actions: WorkoutActions,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var renaming by remember { mutableStateOf<SavedWorkout?>(null) }

    Box(Modifier.fillMaxSize().background(Color.White)) {
        Column(Modifier.fillMaxSize()) {
            ScreenHeader("Saved timers: ${workouts.size}", onBack)
            if (workouts.isEmpty()) {
                Text(
                    "No saved workouts. Set up a timer and tap + on the main screen to save it.",
                    fontSize = 16.sp, color = Color.Gray, modifier = Modifier.padding(24.dp),
                )
            }
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 88.dp),
            ) {
                items(workouts, key = { it.id }) { w ->
                    val i = workouts.indexOf(w)
                    WorkoutCard(
                        w = w,
                        isOpen = w.id == openId,
                        canMoveUp = i > 0,
                        canMoveDown = i < workouts.lastIndex,
                        actions = actions,
                        onRename = { renaming = w },
                        onDelete = {
                            val undo = actions.delete(w)
                            scope.launch {
                                val r = snackbar.showSnackbar("Deleted \"${w.name}\"", actionLabel = "Undo", withDismissAction = true)
                                if (r == SnackbarResult.ActionPerformed) undo()
                            }
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                }
            }
            Text(
                "▶ to start  ·  ⋮ to edit, rename, copy, move or delete",
                fontSize = 13.sp, color = Indigo, fontWeight = FontWeight.Medium,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 40.dp))
    }

    renaming?.let { w ->
        var name by remember(w.id) { mutableStateOf(w.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename workout") },
            text = { OutlinedTextField(name, { name = it.take(MAX_EXERCISE_NAME) }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = cleanExerciseName(name).isNotEmpty(), onClick = {
                    actions.rename(w, cleanExerciseName(name)); renaming = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun WorkoutCard(
    w: SavedWorkout,
    isOpen: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    actions: WorkoutActions,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = Indigo, contentColor = Color.White),
        border = if (isOpen) BorderStroke(3.dp, Color(0xFFFFB300)) else null,
        modifier = Modifier.fillMaxWidth().clickable { actions.edit(w) },
    ) {
        Column(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 14.dp, end = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    w.name, fontSize = 22.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { actions.start(w) }) {
                    Icon(Icons.Filled.PlayArrow, "Start ${w.name}", modifier = Modifier.size(36.dp))
                }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More for ${w.name}") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; actions.edit(w) })
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                        DropdownMenuItem(text = { Text("Duplicate") }, onClick = { menu = false; actions.duplicate(w) })
                        DropdownMenuItem(text = { Text("Move up") }, enabled = canMoveUp, onClick = { menu = false; actions.move(w, -1) })
                        DropdownMenuItem(text = { Text("Move down") }, enabled = canMoveDown, onClick = { menu = false; actions.move(w, +1) })
                        DropdownMenuItem(text = { Text("Delete", color = Color(0xFFC62828)) }, onClick = { menu = false; onDelete() })
                    }
                }
            }
            Text(w.settings.summary(), fontSize = 16.sp)
            if (w.settings.exercises.isNotEmpty()) {
                Text(
                    w.settings.exercises.joinToString(", "), fontSize = 14.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, color = Color.White.copy(alpha = 0.85f),
                )
            }
            if (w.note.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    w.note, fontSize = 13.sp, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    color = Color.White.copy(alpha = 0.75f), modifier = Modifier.padding(end = 12.dp),
                )
            }
            if (isOpen) {
                Text("Open in editor", fontSize = 13.sp, color = Color(0xFFFFD54F), fontWeight = FontWeight.Medium)
            }
        }
    }
}
