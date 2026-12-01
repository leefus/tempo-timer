package app.tempotimer.data

import android.content.Context
import app.tempotimer.model.TimerSettings

/** Persists the editor values between launches. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("timer", Context.MODE_PRIVATE)
    private val d = TimerSettings()

    fun load(): TimerSettings = TimerSettings(
        prepare = prefs.getInt("prepare", d.prepare),
        work = prefs.getInt("work", d.work),
        rest = prefs.getInt("rest", d.rest),
        cycles = prefs.getInt("cycles", d.cycles),
        sets = prefs.getInt("sets", d.sets),
        restBetweenSets = prefs.getInt("restBetweenSets", d.restBetweenSets),
        coolDown = prefs.getInt("coolDown", d.coolDown),
        voice = prefs.getBoolean("voice", d.voice),
        beeps = prefs.getBoolean("beeps", d.beeps),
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
            .putBoolean("voice", s.voice)
            .putBoolean("beeps", s.beeps)
            .apply()
    }
}
