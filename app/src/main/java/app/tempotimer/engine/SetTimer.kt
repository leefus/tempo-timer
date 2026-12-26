package app.tempotimer.engine

import android.os.SystemClock
import app.tempotimer.model.SetClock
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runs the one set timer inside the logger (see [SetClock]). Only one timer runs at a time:
 * starting this stops the rest timer, and starting the rest timer stops this.
 */
object SetTimer {
    data class State(val setId: Long = 0, val startAt: Long = 0, val spec: SetClock.Spec? = null) {
        val running: Boolean get() = spec != null
        fun snapshot(now: Long = SystemClock.elapsedRealtime()): SetClock.Snapshot? =
            spec?.let { SetClock.at(now - startAt, it) }
    }

    private val scope = MainScope()
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** A countdown that reached zero; the logger ticks this set off, then clears it. */
    private val _finishedSet = MutableStateFlow<Long?>(null)
    val finishedSet: StateFlow<Long?> = _finishedSet.asStateFlow()
    fun consumeFinished() { _finishedSet.value = null }

    var onCue: ((SetClock.Cue) -> Unit)? = null
    private var job: Job? = null

    fun start(setId: Long, spec: SetClock.Spec) {
        RestTimer.stop()
        job?.cancel()
        _state.value = State(setId, SystemClock.elapsedRealtime(), spec)
        job = scope.launch {
            var before: SetClock.Snapshot? = null
            while (isActive) {
                val s = _state.value
                val now = s.snapshot() ?: return@launch
                SetClock.cues(before, now, spec).forEach { onCue?.invoke(it) }
                before = now
                if (now.finished) {
                    _state.value = State()
                    _finishedSet.value = setId
                    return@launch
                }
                delay(50)
            }
        }
    }

    /** Stops the timer (only if it's running for [setId], when given). */
    fun stop(setId: Long? = null) {
        if (setId != null && _state.value.setId != setId) return
        job?.cancel()
        _state.value = State()
    }
}
