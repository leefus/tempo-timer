package app.tempotimer.ui

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/** How many visible screens want the display kept on (logger, big timer, run screen). */
private object ScreenOnRequests { var count = 0 }

/**
 * Keeps the display on while shown. Counted, so moving between screens that each want it
 * (log ↔ big timer ↔ run screen) never turns it off, whichever order Compose runs the old
 * screen's clean-up and the new screen's set-up. Uses [LocalActivity], which is reliable even
 * when the Compose context is a wrapper (casting LocalContext can silently give null).
 */
@Composable
fun KeepScreenOn() {
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        if (ScreenOnRequests.count++ == 0) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            if (--ScreenOnRequests.count == 0) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}
