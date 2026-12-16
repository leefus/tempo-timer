package app.tempotimer.log.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tempotimer.log.data.LogRepository
import app.tempotimer.ui.Indigo
import java.text.DateFormat
import java.util.Date

enum class AppTab(val label: String, val icon: ImageVector) {
    TIMER("Timer", Icons.Filled.Timer),
    WORKOUTS("Workouts", Icons.Filled.FitnessCenter),
    EXERCISES("Exercises", Icons.AutoMirrored.Filled.List),
    HISTORY("History", Icons.Filled.History),
}

/** Bottom navigation around the four areas. [showBar] = false on sub-screens. */
@Composable
fun AppShell(tab: AppTab, onTab: (AppTab) -> Unit, showBar: Boolean, content: @Composable () -> Unit) {
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showBar) {
                NavigationBar(containerColor = Color.White) {
                    AppTab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = t == tab, onClick = { onTab(t) },
                            icon = { Icon(t.icon, null) }, label = { Text(t.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) { content() }
    }
}

/** Placeholder until the logger lands (Phase 1). */
@Composable
fun WorkoutsTabComingSoon() {
    Column(Modifier.fillMaxSize().background(Color.White)) {
        LogHeader("Workouts", onBack = null)
        Text(
            "Logging workouts arrives in the next update: start a workout, log sets with your " +
                "previous numbers, supersets and rest timer.\n\nThe exercise library and backup are ready now.",
            fontSize = 16.sp, color = Color.Gray, modifier = Modifier.padding(20.dp),
        )
    }
}

/** History list, with backup in the ⋮ menu. */
@Composable
fun HistoryScreen(repo: LogRepository, onOpen: (Long) -> Unit, onExport: () -> Unit, onImport: () -> Unit) {
    val rows by remember { repo.db.workouts().history() }.collectAsState(initial = emptyList())
    var menu by remember { mutableStateOf(false) }
    val fmt = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    Column(Modifier.fillMaxSize().background(Color.White)) {
        LogHeader("History", onBack = null) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More", tint = Color.White) }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Export backup…") }, onClick = { menu = false; onExport() })
                    DropdownMenuItem(text = { Text("Import backup…") }, onClick = { menu = false; onImport() })
                }
            }
        }
        if (rows.isEmpty()) {
            Text(
                "No finished workouts yet.\n\nTip: ⋮ → Export backup now and then. Uninstalling the app " +
                    "deletes its data; a backup file brings it back.",
                fontSize = 16.sp, color = Color.Gray, modifier = Modifier.padding(20.dp),
            )
        }
        LazyColumn {
            items(rows, key = { it.id }) { r ->
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Text(r.name, fontSize = 18.sp, color = MaterialTheme.colorScheme.onSurface)
                    val mins = r.endedAt?.let { ((it - r.startedAt) / 60_000).toInt() }
                    Text(
                        "${fmt.format(Date(r.startedAt))} · ${mins ?: "?"} min · ${r.exerciseCount} exercises",
                        fontSize = 13.sp, color = Color.Gray,
                    )
                }
                HorizontalDivider(color = Indigo.copy(alpha = 0.12f))
            }
        }
    }
}
