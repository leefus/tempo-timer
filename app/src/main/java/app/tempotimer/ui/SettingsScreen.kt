package app.tempotimer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Vibration
import app.tempotimer.model.Haptic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.Slider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import app.tempotimer.model.StartSound
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tempotimer.model.TimerSettings
import app.tempotimer.model.ThemeMode
import androidx.compose.material.icons.filled.Palette

@Composable
fun SettingsScreen(
    settings: TimerSettings,
    onChange: (TimerSettings) -> Unit,
    onPreviewStart: (volume: Int) -> Unit,
    onPreviewStop: (volume: Int) -> Unit,
    onPreviewVoice: (volume: Int) -> Unit,
    onPreviewVibration: (Haptic) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val current by rememberUpdatedState(settings)

    Column(Modifier.fillMaxSize().background(Dojo.bg)) {
        ScreenHeader("Settings", onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            SectionTitle(Icons.Filled.Palette, "Look")
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                Text("Theme", fontSize = 16.sp, color = Dojo.ink)
                Spacer(Modifier.width(12.dp))
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    ThemeMode.entries.forEachIndexed { i, m ->
                        SegmentedButton(
                            selected = settings.theme == m,
                            onClick = { onChange(current.copy(theme = m)) },
                            shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                        ) { Text(m.label, fontSize = 14.sp, maxLines = 1) }
                    }
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = Dojo.line)

            SectionTitle(Icons.Filled.NotificationsActive, "Timer beeps")
            SwitchRow("Countdown and phase beeps", settings.beeps) { onChange(current.copy(beeps = it)) }
            VolumeRow(
                value = settings.beepVolume,
                enabled = settings.beeps,
                onChange = { onChange(current.copy(beepVolume = it)) },
                onRelease = { onPreviewStart(current.beepVolume) },
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                Text("Work start", fontSize = 16.sp, color = Dojo.ink)
                Spacer(Modifier.width(12.dp))
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    StartSound.entries.forEachIndexed { i, ss ->
                        SegmentedButton(
                            selected = settings.startSound == ss,
                            onClick = { onChange(current.copy(startSound = ss)) },
                            shape = SegmentedButtonDefaults.itemShape(i, StartSound.entries.size),
                            enabled = settings.beeps,
                        ) { Text(ss.label, fontSize = 14.sp) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(start = 32.dp)) {
                OutlinedButton(onClick = { onPreviewStart(current.beepVolume) }, enabled = settings.beeps) {
                    Text("▶  Work start")
                }
                OutlinedButton(onClick = { onPreviewStop(current.beepVolume) }, enabled = settings.beeps) {
                    Text("▶  Work end")
                }
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = Dojo.line)

            SectionTitle(Icons.Filled.RecordVoiceOver, "Voice")
            SwitchRow("Announce each interval", settings.voice) { onChange(current.copy(voice = it)) }
            VolumeRow(
                value = settings.voiceVolume,
                enabled = settings.voice,
                onChange = { onChange(current.copy(voiceVolume = it)) },
                onRelease = { onPreviewVoice(current.voiceVolume) },
            )
            SwitchRow("Announce next exercise during rest", settings.announceNext, enabled = settings.voice) {
                onChange(current.copy(announceNext = it))
            }

            HorizontalDivider(Modifier.padding(vertical = 16.dp), color = Dojo.line)

            SectionTitle(Icons.Filled.Vibration, "Music & vibration")
            SwitchRow("Lower music during cues", settings.duckMusic) { onChange(current.copy(duckMusic = it)) }
            SwitchRow("Vibrate", settings.vibrate) {
                onChange(current.copy(vibrate = it))
                if (it) onPreviewVibration(Haptic.START)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(start = 32.dp)) {
                OutlinedButton(onClick = { onPreviewVibration(Haptic.START) }, enabled = settings.vibrate) {
                    Text("▶  Work start")
                }
                OutlinedButton(onClick = { onPreviewVibration(Haptic.STOP) }, enabled = settings.vibrate) {
                    Text("▶  Work end")
                }
            }
            Text(
                "Start: one long buzz · End: two short · 3-2-1: tiny ticks · Finished: three buzzes",
                fontSize = 14.sp, color = Dojo.muted, modifier = Modifier.padding(top = 4.dp),
            )

            Spacer(Modifier.height(16.dp))
            Text(
                "Work start and work end have their own sounds, so you can tell them apart without looking. " +
                    "Volumes are relative to your phone's media volume. Release a slider to hear a preview.",
                fontSize = 14.sp, color = Dojo.muted,
            )
        }
    }
}

@Composable
private fun SectionTitle(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 4.dp)) {
        Icon(icon, null, tint = Dojo.accent, modifier = Modifier.size(28.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.titleLarge, color = Dojo.ink)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, enabled: Boolean = true, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, fontSize = 17.sp, modifier = Modifier.weight(1f),
            color = if (enabled) Dojo.ink else Dojo.muted,
        )
        Switch(checked = checked, onCheckedChange = onChecked, enabled = enabled)
    }
}

@Composable
private fun VolumeRow(value: Int, enabled: Boolean, onChange: (Int) -> Unit, onRelease: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.AutoMirrored.Filled.VolumeUp, "Volume", tint = if (enabled) Dojo.accent else Dojo.muted)
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            onValueChangeFinished = onRelease,
            valueRange = 0f..100f,
            enabled = enabled,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        Text("$value%", fontSize = 16.sp, modifier = Modifier.width(48.dp), color = Dojo.ink)
    }
}
