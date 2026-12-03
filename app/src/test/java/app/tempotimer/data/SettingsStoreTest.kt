package app.tempotimer.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val prefs get() = context.getSharedPreferences("timer", Context.MODE_PRIVATE)

    @Before fun clear() = prefs.edit().clear().commit().let { }

    /** Simulates settings saved by v1.0–1.3 (no schemaVersion key). */
    private fun oldInstall(beepVolume: Int) =
        prefs.edit().putInt("work", 30).putInt("beepVolume", beepVolume).commit()

    @Test fun `old default 80 is upgraded to 100, other settings kept`() {
        oldInstall(80)
        val s = SettingsStore(context).load()
        assertEquals(100, s.beepVolume)
        assertEquals(30, s.work)
        assertEquals(3, prefs.getInt("schemaVersion", 0)) // latest version saved, so upgrades only happen once
    }

    @Test fun `a deliberately chosen volume is kept`() {
        oldInstall(55)
        assertEquals(55, SettingsStore(context).load().beepVolume)
    }

    @Test fun `after upgrading, choosing 80 again is respected`() {
        oldInstall(80)
        val store = SettingsStore(context)
        store.save(store.load().copy(beepVolume = 80))
        assertEquals(80, SettingsStore(context).load().beepVolume)
    }

    @Test fun `fresh install gets 100`() {
        assertEquals(100, SettingsStore(context).load().beepVolume)
    }

    @Test fun `vibrate and ducking default on, also for upgrades, and persist when turned off`() {
        oldInstall(80)
        val store = SettingsStore(context)
        val loaded = store.load()
        assertEquals(true, loaded.vibrate)
        assertEquals(true, loaded.duckMusic)
        store.save(loaded.copy(vibrate = false, duckMusic = false))
        val again = SettingsStore(context).load()
        assertEquals(false, again.vibrate)
        assertEquals(false, again.duckMusic)
    }

    @Test fun `tempo settings and custom tempos survive a restart`() {
        val store = SettingsStore(context)
        val s = store.load().copy(
            workMode = app.tempotimer.model.WorkMode.REPS, reps = 8,
            tempo = app.tempotimer.model.Tempo(3, 1, 1, 0, explosive = true),
            startWith = app.tempotimer.model.StartWith.LIFTING,
            customTempos = listOf(
                app.tempotimer.model.NamedTempo("Squat day", app.tempotimer.model.Tempo(4, 1, 1, 0)),
                app.tempotimer.model.NamedTempo("Curls\tslow", app.tempotimer.model.Tempo(2, 0, 3, 1)), // tab gets cleaned
            ),
        )
        store.save(s)
        val back = SettingsStore(context).load()
        assertEquals(app.tempotimer.model.WorkMode.REPS, back.workMode)
        assertEquals(8, back.reps)
        assertEquals("3-1-X-0", back.tempo.notation)
        assertEquals(app.tempotimer.model.StartWith.LIFTING, back.startWith)
        assertEquals(listOf("Squat day" to "4-1-1-0", "Curls slow" to "2-0-3-1"),
            back.customTempos.map { it.name to it.tempo.notation })
    }

    @Test fun `older installs default to time mode and the 1-1-1-1 tempo`() {
        oldInstall(80)
        val s = SettingsStore(context).load()
        assertEquals(app.tempotimer.model.WorkMode.TIME, s.workMode)
        assertEquals("1-1-1-1", s.tempo.notation)
        assertEquals(30, s.workSeconds)
    }

    @Test fun `upgrade to v3 selects the recorded Go, once`() {
        // A 1.9 install (schema 2) that had Beep selected
        prefs.edit().putInt("schemaVersion", 2).putString("startSound", "BEEP").putInt("work", 30).commit()
        val store = SettingsStore(context)
        assertEquals(app.tempotimer.model.StartSound.GO, store.load().startSound)
        assertEquals(30, SettingsStore(context).load().work)          // nothing else touched
        // Choosing Beep again afterwards sticks (the upgrade doesn't run twice)
        store.save(store.load().copy(startSound = app.tempotimer.model.StartSound.BEEP))
        assertEquals(app.tempotimer.model.StartSound.BEEP, SettingsStore(context).load().startSound)
    }

    @Test fun `fresh install starts with Go, and each choice maps to its own clip`() {
        assertEquals(app.tempotimer.model.StartSound.GO, SettingsStore(context).load().startSound)
        val clips = app.tempotimer.model.StartSound.entries.map { app.tempotimer.engine.SoundPlayer.startClipFor(it) }
        assertEquals(clips.size, clips.toSet().size)
        assertEquals(app.tempotimer.engine.SoundPlayer.Clip.START_GO,
            app.tempotimer.engine.SoundPlayer.startClipFor(app.tempotimer.model.StartSound.GO))
    }
}
