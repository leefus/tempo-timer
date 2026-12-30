package app.tempotimer.engine

import app.tempotimer.model.SetClock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
class SetTimerTest {
    private fun advance(ms: Long) = ShadowSystemClock.advanceBy(Duration.ofMillis(ms))

    @After fun tearDown() { SetTimer.stop(); RestTimer.stop() }

    @Test fun `pause freezes the set, resume carries on where it was`() {
        SetTimer.start(7, SetClock.Spec(SetClock.Kind.COUNTDOWN, seconds = 60))
        advance(3_000 + 30_000)                     // get-ready + 30 s of a 60 s plank
        assertEquals(30, SetTimer.state.value.snapshot()!!.display)
        SetTimer.pause()
        advance(120_000)                            // two minutes paused
        assertTrue(SetTimer.state.value.paused)
        assertEquals(30, SetTimer.state.value.snapshot()!!.display)   // frozen
        SetTimer.resume()
        assertFalse(SetTimer.state.value.paused)
        assertEquals(30, SetTimer.state.value.snapshot()!!.display)   // not restarted, not skipped
        advance(10_000)
        assertEquals(20, SetTimer.state.value.snapshot()!!.display)
        assertEquals(7L, SetTimer.state.value.setId)
    }

    @Test fun `only one timer at a time`() {
        RestTimer.start(90)
        SetTimer.start(1, SetClock.Spec(SetClock.Kind.COUNT_UP))
        assertFalse(RestTimer.state.value.running)  // set timer stopped the rest
        RestTimer.start(90)
        assertFalse(SetTimer.state.value.running)   // rest stopped the set timer
    }

    @Test fun `stop for another set leaves this one running`() {
        SetTimer.start(1, SetClock.Spec(SetClock.Kind.COUNT_UP))
        SetTimer.stop(setId = 2)
        assertTrue(SetTimer.state.value.running)
        SetTimer.stop(setId = 1)
        assertFalse(SetTimer.state.value.running)
    }
}
