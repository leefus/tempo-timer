package app.tempotimer.ui

import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KeepScreenOnTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private fun on() = compose.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0

    @Test fun `switching between screens that keep it on never turns it off`() {
        var screen by mutableIntStateOf(1)   // 1 = log, 2 = big timer, 3 = run screen, 0 = home
        compose.setContent {
            when (screen) {
                1 -> KeepScreenOn()
                2 -> KeepScreenOn()
                3 -> KeepScreenOn()
                else -> {}
            }
        }
        compose.waitForIdle(); assertEquals(true, on())
        for (s in listOf(2, 1, 2, 3, 2, 1)) {
            compose.runOnIdle { screen = s }
            compose.waitForIdle(); assertEquals("screen $s", true, on())
        }
        compose.runOnIdle { screen = 0 }        // back home: the phone may sleep again
        compose.waitForIdle(); assertEquals(false, on())
    }
}
