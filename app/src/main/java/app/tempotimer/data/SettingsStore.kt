package app.tempotimer.data

import android.content.Context
import app.tempotimer.model.TimerSettings

/** Persists the editor values between launches. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("timer", Context.MODE_PRIVATE)
    private val d = TimerSettings()

    private companion object {
        const val SCHEMA_VERSION = 2
    }

    fun load(): TimerSettings = migrate(read())

    /**
     * One-time upgrades of saved settings. v2: the beep volume default went from 80 to 100;
     * anyone still on the old default gets the new one, deliberate choices are kept.
     */
    private fun migrate(s: TimerSettings): TimerSettings {
        val version = prefs.getInt("schemaVersion", 1)
        if (version >= SCHEMA_VERSION) return s
        val upgraded = if (version < 2 && s.beepVolume == 80) s.copy(beepVolume = 100) else s
        save(upgraded)
        return upgraded
    }

    private fun read(): TimerSettings = TimerSettings(
        prepare = prefs.getInt("prepare", d.prepare),
        work = prefs.getInt("work", d.work),
        rest = prefs.getInt("rest", d.rest),
        cycles = prefs.getInt("cycles", d.cycles),
        sets = prefs.getInt("sets", d.sets),
        restBetweenSets = prefs.getInt("restBetweenSets", d.restBetweenSets),
        coolDown = prefs.getInt("coolDown", d.coolDown),
        gap = prefs.getInt("gap", d.gap),
        voice = prefs.getBoolean("voice", d.voice),
        beeps = prefs.getBoolean("beeps", d.beeps),
        beepVolume = prefs.getInt("beepVolume", d.beepVolume),
        voiceVolume = prefs.getInt("voiceVolume", d.voiceVolume),
        announceNext = prefs.getBoolean("announceNext", d.announceNext),
        duckMusic = prefs.getBoolean("duckMusic", d.duckMusic),
        vibrate = prefs.getBoolean("vibrate", d.vibrate),
        // Names are single-line (see cleanExerciseName), so newline is a safe separator.
        exercises = prefs.getString("exercises", "").orEmpty().split('\n'),
    ).sanitized()

    fun save(s: TimerSettings) {
        prefs.edit()
            .putInt("prepare", s.prepare)
            .putInt("work", s.work)
            .putInt("rest", s.rest)
            .putInt("cycles", s.cycles)
            .putInt("sets", s.sets)
            .putInt("restBetweenSets", s.restBetweenSets)
            .putInt("coolDown", s.coolDown)
            .putInt("gap", s.gap)
            .putBoolean("voice", s.voice)
            .putBoolean("beeps", s.beeps)
            .putInt("beepVolume", s.beepVolume)
            .putInt("voiceVolume", s.voiceVolume)
            .putBoolean("announceNext", s.announceNext)
            .putBoolean("duckMusic", s.duckMusic)
            .putBoolean("vibrate", s.vibrate)
            .putString("exercises", s.exercises.joinToString("\n"))
            .putInt("schemaVersion", SCHEMA_VERSION)
            .apply()
    }
}
