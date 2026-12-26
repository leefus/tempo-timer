package app.tempotimer.data

import android.content.Context
import app.tempotimer.model.NamedTempo
import app.tempotimer.model.StartSound
import app.tempotimer.model.Tempo
import app.tempotimer.model.TimerSettings
import app.tempotimer.model.cleanExerciseName

/** Persists the editor values between launches. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("timer", Context.MODE_PRIVATE)
    private val d = TimerSettings()

    private companion object {
        const val SCHEMA_VERSION = 4
    }

    fun load(): TimerSettings = migrate(read())

    /**
     * One-time upgrades of saved settings.
     * v2: the beep volume default went from 80 to 100; anyone still on the old default gets
     *     the new one, deliberate choices are kept.
     * v3: the recorded "Go" becomes the Work-start sound (the owner asked for it), whatever
     *     was selected before; it can be changed back on the Sound screen.
     * v4: the owner asked for a beep (new, distinct tone) instead of the recorded "Go";
     *     Go and Hajime stay available in Settings.
     */
    private fun migrate(s: TimerSettings): TimerSettings {
        val version = prefs.getInt("schemaVersion", 1)
        if (version >= SCHEMA_VERSION) return s
        var upgraded = s
        if (version < 2 && upgraded.beepVolume == 80) upgraded = upgraded.copy(beepVolume = 100)
        if (version < 3) upgraded = upgraded.copy(startSound = StartSound.GO)
        if (version < 4) upgraded = upgraded.copy(startSound = StartSound.BEEP)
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
        startSound = enumOr(prefs.getString("startSound", null), d.startSound),
        vibrate = prefs.getBoolean("vibrate", d.vibrate),
        // Names are single-line (see cleanExerciseName), so newline is a safe separator.
        exercises = prefs.getString("exercises", "").orEmpty().split('\n'),
        workMode = enumOr(prefs.getString("workMode", null), d.workMode),
        reps = prefs.getInt("reps", d.reps),
        tempo = prefs.getString("tempo", null)?.let(Tempo::parse) ?: d.tempo,
        startWith = enumOr(prefs.getString("startWith", null), d.startWith),
        // One "name<TAB>3-1-X-0" per line. Names are single-line and tab-free (cleanExerciseName).
        customTempos = prefs.getString("customTempos", "").orEmpty().lines().mapNotNull { line ->
            val (name, notation) = line.split('\t').takeIf { it.size == 2 } ?: return@mapNotNull null
            Tempo.parse(notation)?.let { NamedTempo(name, it) }
        },
        blocks = BlocksJson.parse(prefs.getString("blocks", null)),
        theme = enumOr(prefs.getString("theme", null), d.theme),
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
            .putString("startSound", s.startSound.name)
            .putBoolean("vibrate", s.vibrate)
            .putString("exercises", s.exercises.joinToString("\n"))
            .putString("workMode", s.workMode.name)
            .putInt("reps", s.reps)
            .putString("tempo", s.tempo.notation)
            .putString("startWith", s.startWith.name)
            .putString("customTempos", s.customTempos.joinToString("\n") { "${cleanExerciseName(it.name)}\t${it.tempo.notation}" })
            .putString("blocks", BlocksJson.toJson(s.blocks).toString())
            .putString("theme", s.theme.name)
            .putInt("schemaVersion", SCHEMA_VERSION)
            .apply()
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        enumValues<E>().firstOrNull { it.name == name } ?: default
}
