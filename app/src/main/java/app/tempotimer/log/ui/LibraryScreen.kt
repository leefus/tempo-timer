package app.tempotimer.log.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tempotimer.log.data.LogRepository
import app.tempotimer.log.db.ExerciseEntity
import app.tempotimer.log.model.Measure
import app.tempotimer.ui.Indigo
import kotlinx.coroutines.launch

/** The 17 muscle names used by the dataset, in a sensible order. */
val MUSCLES = listOf(
    "chest", "shoulders", "triceps", "biceps", "forearms", "lats", "middle back", "lower back", "traps",
    "abdominals", "quadriceps", "hamstrings", "glutes", "calves", "adductors", "abductors", "neck",
)

fun String.cap() = replaceFirstChar { it.uppercase() }

/** Indigo title bar used by the logger screens. */
@Composable
fun LogHeader(title: String, onBack: (() -> Unit)?, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(Indigo).statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
        } else {
            Spacer(Modifier.width(16.dp))
        }
        Text(
            title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Medium,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        actions()
    }
}

/**
 * Exercise library. In picker mode ([onPick] set) tapping selects exercises and a bar at the
 * bottom adds them; otherwise tapping opens the detail screen.
 */
@Composable
fun LibraryScreen(
    repo: LogRepository,
    onOpen: (Long) -> Unit,
    onBack: (() -> Unit)? = null,
    onPick: ((List<Long>) -> Unit)? = null,
    title: String = "Exercises",
    initialMuscle: String = "",
) {
    if (onBack != null) BackHandler(onBack = onBack)
    var text by rememberSaveable { mutableStateOf("") }
    var muscle by rememberSaveable { mutableStateOf(initialMuscle) }
    var equipment by rememberSaveable { mutableStateOf("") }
    var creating by remember { mutableStateOf(false) }
    val picked = remember { mutableStateListOf<Long>() }
    val scope = rememberCoroutineScope()

    val dao = repo.db.exercises()
    val results by remember(text, muscle, equipment) { dao.search(text.trim(), muscle, equipment) }
        .collectAsState(initial = emptyList())
    val equipmentList by remember { dao.equipmentList() }.collectAsState(initial = emptyList())

    Box(Modifier.fillMaxSize().background(Color.White)) {
        Column(Modifier.fillMaxSize()) {
            LogHeader(if (onPick != null && picked.isNotEmpty()) "$title (${picked.size})" else title, onBack)
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                leadingIcon = { Icon(Icons.Filled.Search, null) },
                trailingIcon = { if (text.isNotEmpty()) IconButton(onClick = { text = "" }) { Icon(Icons.Filled.Close, "Clear") } },
                placeholder = { Text("Search exercises") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            )
            ChipRow(listOf("") + MUSCLES, muscle, label = { if (it.isEmpty()) "All muscles" else it.cap() }) { muscle = it }
            ChipRow(listOf("") + equipmentList, equipment, label = { if (it.isEmpty()) "Any equipment" else it.cap() }) { equipment = it }
            Text(
                "${results.size} exercises", fontSize = 13.sp, color = Color.Gray,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 96.dp)) {
                items(results, key = { it.id }) { e ->
                    val selected = e.id in picked
                    ExerciseRow(e, selected) {
                        if (onPick != null) { if (selected) picked.remove(e.id) else picked.add(e.id) } else onOpen(e.id)
                    }
                    HorizontalDivider(color = Indigo.copy(alpha = 0.12f))
                }
            }
        }
        if (onPick != null && picked.isNotEmpty()) {
            Button(
                onClick = { onPick(picked.toList()) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().height(56.dp),
            ) { Text("Add ${picked.size} exercise${if (picked.size == 1) "" else "s"}", fontSize = 18.sp) }
        } else {
            FloatingActionButton(
                onClick = { creating = true }, containerColor = Indigo, contentColor = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            ) { Icon(Icons.Filled.Add, "New custom exercise") }
        }
    }

    if (creating) {
        CustomExerciseDialog(
            initialName = text, onDismiss = { creating = false },
            onCreate = { e ->
                creating = false
                scope.launch {
                    val id = repo.addCustomExercise(e)
                    if (onPick != null) picked.add(id) else onOpen(id)
                }
            },
        )
    }
}

@Composable
private fun ChipRow(options: List<String>, selected: String, label: (String) -> String, onSelect: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { o ->
            FilterChip(selected = o == selected, onClick = { onSelect(o) }, label = { Text(label(o)) })
        }
    }
}

@Composable
private fun ExerciseRow(e: ExerciseEntity, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .background(if (selected) Indigo.copy(alpha = 0.08f) else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(e.name, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOf(e.equipment.cap(), e.primaryMuscles.split(",").firstOrNull().orEmpty().cap(), e.measure.label)
                    .filter { it.isNotBlank() }.joinToString(" · "),
                fontSize = 13.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (e.custom) {
            Text(
                "Custom", fontSize = 11.sp, color = Indigo,
                modifier = Modifier.background(Indigo.copy(alpha = 0.1f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
        if (selected) Icon(Icons.Filled.Check, "Selected", tint = Indigo, modifier = Modifier.padding(start = 8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Dropdown(label: String, options: List<T>, selected: T, text: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
        OutlinedTextField(
            value = text(selected), onValueChange = {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(text(o)) }, onClick = { onSelect(o); open = false }) }
        }
    }
}

@Composable
private fun CustomExerciseDialog(initialName: String, onDismiss: () -> Unit, onCreate: (ExerciseEntity) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    var equipment by remember { mutableStateOf("dumbbell") }
    var muscle by remember { mutableStateOf("chest") }
    var measure by remember { mutableStateOf(Measure.WEIGHT_REPS) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New exercise") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text("Name") }, singleLine = true)
                Dropdown("Equipment", EQUIPMENT, equipment, { it.cap() }, { equipment = it })
                Dropdown("Main muscle", MUSCLES, muscle, { it.cap() }, { muscle = it })
                Dropdown("Logged as", Measure.entries, measure, { it.label }, { measure = it })
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                onCreate(ExerciseEntity(name = name.trim(), equipment = equipment, primaryMuscles = muscle, measure = measure))
            }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

val EQUIPMENT = listOf(
    "barbell", "dumbbell", "kettlebells", "cable", "machine", "body only", "bands", "e-z curl bar",
    "medicine ball", "exercise ball", "foam roll", "other",
)

/** Exercise detail: facts, how it's logged (editable), instructions. */
@Composable
fun ExerciseDetailScreen(repo: LogRepository, exerciseId: Long, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val flow = remember(exerciseId) { repo.db.exercises().observe(exerciseId) }
    val e by flow.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(Color.White)) {
        LogHeader(e?.name ?: "", onBack)
        val ex = e ?: return@Column
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Fact("Equipment", ex.equipment.cap())
            Fact("Main muscles", ex.primaryMuscles.split(",").joinToString(", ") { it.cap() })
            if (ex.secondaryMuscles.isNotBlank()) Fact("Also works", ex.secondaryMuscles.split(",").joinToString(", ") { it.cap() })
            if (ex.level.isNotBlank()) Fact("Level", ex.level.cap())
            Dropdown("Logged as", Measure.entries, ex.measure, { it.label }, { m -> scope.launch { repo.updateExercise(ex.copy(measure = m)) } })
            Text(
                "Change this if the set columns don't fit the exercise (e.g. a hold that should be timed).",
                fontSize = 13.sp, color = Color.Gray,
            )
            if (ex.instructions.isNotBlank()) {
                Text("How to", fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 8.dp))
                ex.instructions.lines().filter { it.isNotBlank() }.forEachIndexed { i, step ->
                    Row {
                        Text("${i + 1}.", color = Indigo, modifier = Modifier.width(28.dp))
                        Text(step, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            if (!ex.custom) {
                Text(
                    "Exercise data: free-exercise-db (public domain).", fontSize = 12.sp, color = Color.Gray,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
            Spacer(Modifier.size(32.dp))
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row {
        Text(label, fontSize = 15.sp, color = Color.Gray, modifier = Modifier.width(120.dp))
        Text(value, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}
