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
import app.tempotimer.model.formatMinSec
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
            color = Color.White.copy(alpha = 0.8f),
            trackColor = Color.White.copy(alpha = 0.15f),
            drawStopIndicator = {},
            gapSize = 0.dp,
            modifier = Modifier.fillMaxWidth().height(4.dp),
        )

        // Top bar: lock · phase · pause · finish
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (state.finished) Box(Modifier.size(56.dp)) else RoundIcon(
                if (state.locked) Icons.Filled.Lock else Icons.Filled.LockOpen,
                if (state.locked) "Unlock" else "Lock", enabled = true, onClick = onToggleLock,
            )
            Text(
                // Phase label only when the big title below is an exercise name (else it would repeat).
                if (!state.finished && state.shown?.name != null) state.phase.label else "",
                color = Color.White.copy(alpha = 0.85f), fontFamily = BarlowCondensed, fontWeight = FontWeight.SemiBold,
                fontSize = 24.sp, maxLines = 1, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            if (state.finished) Box(Modifier.size(56.dp)) else RoundIcon(
                if (state.running) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                if (state.running) "Pause" else "Resume", enabled, onTogglePause,
            )
            if (!state.finished) RoundIcon(Icons.Filled.Stop, "Finish workout", enabled) { confirmFinish = true }
        }

        // What you're doing: the exercise name (or the phase when there is no name)
        val title = if (state.finished) "Finished" else state.shown?.title ?: state.phase.label
        Text(
            title,
            color = Color.White, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold,
            fontSize = when {
                title.length > 22 -> 30.sp
                title.length > 14 -> 38.sp
                else -> 52.sp
            },
            lineHeight = 54.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
        )

        // Big countdown
        // When finished, the big number is the time trained instead of a meaningless 0.
        val big = if (state.finished) formatClock(((if (state.finishedEarly) state.elapsedAtFinishMs else state.totalMs) / 1000).toInt())
            else formatDuration(state.displaySeconds)
        Box(Modifier.fillMaxWidth().weight(1.3f), contentAlignment = Alignment.Center) {
            Text(
                big,
                color = Color.White, style = Digits,
                fontSize = when (big.length) { 1, 2 -> 260.sp; 4 -> 180.sp; 5 -> 150.sp; else -> 110.sp },
                lineHeight = 260.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
            )
        }
        repPos?.let { p ->
            Text(
                "Rep ${p.rep} of ${state.settings.reps}  ·  ${p.part.arrow} ${p.part.label}",
                color = Color.White, fontSize = 28.sp, fontFamily = BarlowCondensed, fontWeight = FontWeight.SemiBold,
                maxLines = 1, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
        state.nextExercise?.let { next ->
            Text(
                "Next: $next", color = Color.White, fontSize = 26.sp, fontFamily = BarlowCondensed, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }

        // Up next (the current interval is already shown big above), or the finish summary
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.18f))
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            if (state.finished) {
                if (state.finishedEarly) {
                    ListRow("Finished early", strong = true)
                    ListRow("${formatClock((state.elapsedAtFinishMs / 1000).toInt())} of ${formatClock((state.totalMs / 1000).toInt())}")
                    state.stoppedAt?.let { ListRow("Stopped at: ${it.title}") }
                } else {
                    ListRow("Workout complete", strong = true)
                    ListRow("${state.intervals.count { it.phase == Phase.WORK }} work intervals")
                }
            } else {
                Text("Up next", color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp)
                LazyColumn(Modifier.fillMaxWidth()) {
                    // Pauses are hidden; during one, the upcoming interval is shown big, so skip it here too.
                    val upcoming = state.upcomingIndices.drop(1)
                    if (upcoming.isEmpty()) item { ListRow("Finish") }
                    itemsIndexed(upcoming, key = { _, idx -> idx }) { _, idx ->
                        val interval = state.intervals[idx]
                        ListRow(
                            interval.title,
                            trailing = if (interval.phase == Phase.WORK && state.settings.usesTempo) {
                                "${state.settings.reps} × ${state.settings.tempo.notation}"
                            } else {
                                formatMinSec(interval.seconds)
                            },
                        )
                    }
                }
            }
        }

        if (state.finished) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                FinishButton("Restart", onRestart, Modifier.weight(1f))
                FinishButton("Done", onExit, Modifier.weight(1f))
            }
        }

        // Bottom bar: previous · round/set counter and time left · next
        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Icons.Filled.SkipPrevious, "Previous interval", enabled, onPrevious)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val counter = state.counterText
                Text(
                    counter, color = Color.White, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold,
                    fontSize = when { counter.length > 26 -> 22.sp; counter.length > 20 -> 26.sp; else -> 30.sp },
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
                val sub = listOfNotNull(
                    state.blockLabel,
                    if (state.finished) null else "${formatClock(state.remainingTotalSeconds)} left",
                ).joinToString("  ·  ")
                if (sub.isNotEmpty()) Text(
                    sub, color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                )
            }
            if (state.finished) Box(Modifier.size(56.dp))
            else RoundIcon(Icons.Filled.SkipNext, "Next interval", enabled, onNext)
        }
    }
}

@Composable
private fun ListRow(text: String, trailing: String? = null, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text, color = Color.White, fontSize = if (strong) 26.sp else 21.sp,
            fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        trailing?.let { Text(it, color = Color.White.copy(alpha = 0.85f), style = Digits, fontSize = 22.sp, maxLines = 1) }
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
        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color.White.copy(alpha = 0.7f)),
    ) { Text(text, fontSize = 22.sp, fontFamily = BarlowCondensed, fontWeight = FontWeight.Bold) }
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
