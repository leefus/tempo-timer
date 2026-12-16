package app.tempotimer.ui

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tempotimer.engine.RunState
import app.tempotimer.model.Phase
import app.tempotimer.model.RepPart
import androidx.compose.ui.graphics.lerp
import app.tempotimer.model.formatDuration
import app.tempotimer.model.formatClock
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

@Composable
fun RunScreen(
    state: RunState,
    onTogglePause: () -> Unit,
    onToggleLock: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onRestart: () -> Unit,
    onExit: () -> Unit,
    onFinishNow: () -> Unit = {},
) {
    KeepScreenOn()
    // Back leaves the workout, unless the screen is locked (pocket protection).
    BackHandler { if (!state.locked) onExit() }

    // In a tempo set, each part of the rep gets its own shade of the Work colour.
    val repPos = state.repPosition
    val target = state.phase.color().let { base ->
        when (repPos?.part) {
            RepPart.UP -> lerp(base, Color.White, 0.12f)
            RepPart.DOWN -> base.darker(0.22f)
            RepPart.BOTTOM_HOLD, RepPart.TOP_HOLD -> base.darker(0.08f)
            null -> base
        }
    }
    val background by animateColorAsState(target, label = "phase")
    val enabled = !state.locked
    var confirmFinish by remember { mutableStateOf(false) }
    // Locking while the question is open closes it (so the pocket can't confirm it).
    LaunchedEffect(state.locked, state.finished) { if (state.locked || state.finished) confirmFinish = false }
    if (confirmFinish && !state.locked && !state.finished) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            title = { Text("Finish workout now?") },
            text = { Text("You'll go to the Finish screen. The timer keeps running until you choose.") },
            confirmButton = {
                TextButton(onClick = { confirmFinish = false; onFinishNow() }) { Text("Finish") }
            },
            dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("Keep going") } },
        )
    }

    Column(Modifier.fillMaxSize().background(background).systemBarsPadding()) {
        LinearProgressIndicator(
            progress = { state.progress },
            color = Color.White.copy(alpha = 0.7f),
            trackColor = Color.Transparent,
            drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(4.dp),
        )

        // Top bar: lock • phase name • play/pause
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state.finished) Box(Modifier.size(56.dp)) else RoundIcon(
                if (state.locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                if (state.locked) "Unlock" else "Lock", enabled = true, onClick = onToggleLock,
            )
            val title = state.shown?.title ?: state.phase.label
            Text(
                title,
                color = Color.White,
                // Three buttons share the bar now, so long titles step down sooner.
                fontSize = when {
                    title.length > 16 -> 26.sp
                    title.length > 10 -> 30.sp
                    title.length > 5 -> 44.sp
                    else -> 60.sp
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            if (state.finished) Box(Modifier.size(56.dp)) else RoundIcon(
                if (state.running) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                if (state.running) "Pause" else "Resume", enabled, onTogglePause,
            )
            if (!state.finished) RoundIcon(Icons.Filled.Stop, "Finish workout", enabled) { confirmFinish = true }
        }

        // Big countdown
        val big = formatDuration(state.displaySeconds)
        Text(
            big,
            color = Color.White,
            fontSize = when (big.length) { 1 -> 240.sp; 2 -> 200.sp; else -> 120.sp },
            fontWeight = FontWeight.Light,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth()
                .height(if (state.nextExercise != null || repPos != null) 260.dp else 300.dp)
                .padding(top = 8.dp),
        )
        repPos?.let { p ->
            Text(
                "Rep ${p.rep}/${state.settings.reps}  ·  ${p.part.arrow} ${p.part.label.uppercase()}",
                color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 16.dp),
            )
        }
        state.nextExercise?.let { next ->
            Text(
                "Next: $next", color = Color.White, fontSize = 28.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().height(40.dp).padding(horizontal = 16.dp),
            )
        }

        // Upcoming intervals, current one highlighted at the top
        LazyColumn(Modifier.weight(1f).padding(horizontal = 8.dp)) {
            if (state.finished) {
                if (state.finishedEarly) {
                    item { ListRow("Finished early", highlighted = true, color = background) }
                    item {
                        ListRow(
                            "${formatClock((state.elapsedAtFinishMs / 1000).toInt())} of ${formatClock((state.totalMs / 1000).toInt())}",
                            highlighted = false, color = background,
                        )
                    }
                    state.stoppedAt?.let { stop ->
                        item { ListRow("Stopped at: ${stop.title}", highlighted = false, color = background) }
                    }
                } else {
                    item { ListRow("Finish", highlighted = true, color = background) }
                }
            } else {
                // Pauses are hidden; during one, the upcoming interval is highlighted.
                val upcoming = state.upcomingIndices
                itemsIndexed(upcoming, key = { _, idx -> idx }) { i, idx ->
                    val interval = state.intervals[idx]
                    ListRow(
                        "${state.numberOf(idx)}. ${interval.title}: " +
                            if (interval.phase == Phase.WORK && state.settings.usesTempo) {
                                "${state.settings.reps} × ${state.settings.tempo.notation}"
                            } else {
                                formatDuration(interval.seconds)
                            },
                        highlighted = i == 0,
                        color = background,
                    )
                }
            }
        }

        if (state.finished) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FinishButton("Restart", onRestart, Modifier.weight(1f))
                FinishButton("Done", onExit, Modifier.weight(1f))
            }
        }

        state.blockLabel?.let {
            Text(
                it, color = Color.White.copy(alpha = 0.85f), fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
        // Bottom bar: previous • set/cycle counter • next
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.Filled.SkipPrevious, "Previous interval", enabled, onPrevious)
            Text(
                state.counter, color = Color.White, fontSize = 52.sp, maxLines = 1,
                textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            if (state.finished) Box(Modifier.size(56.dp))
            else RoundIcon(Icons.Filled.SkipNext, "Next interval", enabled, onNext)
        }
    }
}

@Composable
private fun ListRow(text: String, highlighted: Boolean, color: Color) {
    Column {
        Text(
            text,
            color = Color.White,
            fontSize = 30.sp,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (highlighted) color.darker() else Color.Transparent)
                .padding(vertical = 10.dp),
        )
        HorizontalDivider(color = Color.White.copy(alpha = 0.4f))
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(56.dp)) {
        Icon(
            icon, description, modifier = Modifier.size(44.dp),
            tint = if (enabled) Color.White else Color.White.copy(alpha = 0.35f),
        )
    }
}

@Composable
private fun FinishButton(text: String, onClick: () -> Unit, modifier: Modifier) {
    OutlinedButton(
        onClick = onClick, modifier = modifier.height(56.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
    ) { Text(text, fontSize = 20.sp) }
}

/** Keeps the display on while the run screen is visible. */
@Composable
private fun KeepScreenOn() {
    val activity = LocalContext.current as? Activity
    DisposableEffect(activity) {
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}
