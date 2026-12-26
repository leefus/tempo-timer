package app.tempotimer.engine

import android.os.SystemClock
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * The logger's rest timer (separate from the interval timer). Drift-free like [TimerEngine]:
 * it counts down to an absolute end time. [onCue] plays sounds: 3, 2, 1 ticks and "done".
 */
object RestTimer {
    data class State(val endAt: Long = 0, val totalSec: Int = 0) {
        val running: Boolean get() = endAt > 0
        fun remainingSec(now: Long = SystemClock.elapsedRealtime()): Int =
            if (!running) 0 else (((endAt - now) + 999) / 1000).toInt().coerceAtLeast(0)
    }

    enum class Cue { TICK, DONE }

    private val scope = MainScope()
    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    var onCue: ((Cue) -> Unit)? = null
    private var job: Job? = null

    fun start(seconds: Int) {
        if (seconds <= 0) return stop()
        SetTimer.stop() // one timer at a time
        _state.value = State(SystemClock.elapsedRealtime() + seconds * 1000L, seconds)
        restartLoop()
    }

    /** +/- seconds while running ("+15", "-15"). */
    fun adjust(by: Int) {
        val s = _state.value
        if (!s.running) return
        val end = s.endAt + by * 1000L
        if (end <= SystemClock.elapsedRealtime()) return stop()
        _state.value = s.copy(endAt = end, totalSec = (s.totalSec + by).coerceAtLeast(1))
    }

    fun stop() {
        job?.cancel()
        _state.value = State()
    }

    private fun restartLoop() {
        job?.cancel()
        job = scope.launch {
            var lastTick = -1
            while (isActive) {
                val left = _state.value.remainingSec()
                if (left <= 0) {
                    onCue?.invoke(Cue.DONE)
                    _state.value = State()
                    return@launch
                }
                if (left in 1..3 && left != lastTick) { lastTick = left; onCue?.invoke(Cue.TICK) }
                delay(100)
            }
        }
    }
}
