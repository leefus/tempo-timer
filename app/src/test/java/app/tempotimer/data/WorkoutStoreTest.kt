package app.tempotimer.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.tempotimer.model.Starters
import app.tempotimer.model.Tempo
import app.tempotimer.model.TimerSettings
import app.tempotimer.model.WorkMode
import app.tempotimer.model.structure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkoutStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun clear() {
        context.getSharedPreferences("workouts", Context.MODE_PRIVATE).edit().clear().commit()
    }

    private val mySettings = TimerSettings(prepare = 7, work = 6, rest = 6, cycles = 15, sets = 2,
        restBetweenSets = 9, gap = 1, exercises = listOf("Push-ups"), beepVolume = 55)

    @Test fun `first launch - My timer from current settings, then starters, My timer open`() {
        val store = WorkoutStore(context)
        val list = store.load(mySettings)
        assertEquals(1 + Starters.list().size, list.size)
        assertEquals("My timer", list[0].name)
        assertEquals(mySettings.structure(), list[0].settings)  // nothing lost
        assertEquals(list[0].id, store.openId)
        assertEquals(Starters.list().map { it.second.name }, list.drop(1).map { it.name })
    }

    @Test fun `starters are added only once - deleting them all keeps the list empty`() {
        val store = WorkoutStore(context)
        store.load(mySettings)
        store.save(emptyList())
        assertEquals(emptyList<Any>(), WorkoutStore(context).load(mySettings))
    }

    @Test fun `everything round-trips through storage`() {
        val store = WorkoutStore(context)
        val list = store.load(mySettings)
        val again = WorkoutStore(context).load(TimerSettings(work = 1)) // different current: must not matter now
        assertEquals(list, again)
        // A reps/tempo workout too
        val reps = list[0].copy(settings = TimerSettings(workMode = WorkMode.REPS, reps = 8,
            tempo = Tempo(3, 1, 1, 0, explosive = true)).structure())
        assertEquals(listOf(reps), WorkoutStore.decode(WorkoutStore.encode(listOf(reps))))
    }

    @Test fun `a damaged entry is skipped, the rest survive`() {
        val good = WorkoutStore.encode(WorkoutStore(context).load(mySettings).take(2))
        val damaged = good.replaceFirst("[", "[{\"name\":\"no id\"},")
        val decoded = WorkoutStore.decode(damaged)
        assertEquals(2, decoded.size)
        assertTrue(WorkoutStore.decode("not json").isEmpty())
    }

    @Test fun `blocks survive save and load, in both stores`() {
        val blocks = listOf(app.tempotimer.model.Block("Rounds", 180, 60, 5, 2, 90, 120), app.tempotimer.model.Block("Finisher", 30, 0, 1, 1, 60, 0))
        val w = app.tempotimer.model.SavedWorkout("id1", "Mixed", mySettings.copy(blocks = blocks).structure())
        val back = WorkoutStore.decode(WorkoutStore.encode(listOf(w)))
        assertEquals(blocks, back.single().settings.blocks)
        // Old saved data without "blocks" still loads.
        assertEquals(emptyList<app.tempotimer.model.Block>(), WorkoutStore.decode(WorkoutStore.encode(listOf(w.copy(settings = w.settings.copy(blocks = emptyList()))))).single().settings.blocks)
        val store = SettingsStore(context)
        store.save(mySettings.copy(blocks = blocks))
        assertEquals(blocks, SettingsStore(context).load().blocks)
    }
}
