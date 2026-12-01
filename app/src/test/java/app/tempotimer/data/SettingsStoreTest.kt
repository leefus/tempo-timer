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
        assertEquals(2, prefs.getInt("schemaVersion", 0)) // saved, so it only happens once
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
}
