package app.tempotimer.engine

import android.os.SystemClock
import app.tempotimer.model.Interval
import app.tempotimer.model.Phase
import app.tempotimer.model.RepClock
import app.tempotimer.model.RepPart
import app.tempotimer.model.RepPosition
import app.tempotimer.model.SequenceBuilder
import app.tempotimer.model.TimerSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Snapshot of a running (or finished) workout. The UI and the service both render from this. */
data class RunState(
    val active: Boolean = false,
    val intervals: List<Interval> = emptyList(),
    /** Index of the current interval; == intervals.size once finished. */
    val index: Int = 0,
    val remainingMs: Long = 0,
    val running: Boolean = false,
    val locked: Boolean = false,
    val totalSets: Int = 1,
    val totalCycles: Int = 1,
    val settings: TimerSettings = TimerSettings(),
    /** The workout was ended with the Finish button before its last interval was done. */
    val finishedEarly: Boolean = false,
    /** The interval that was playing when it was finished early (for the set/cycle counter). */
    val stoppedAt: Interval? = null,
    /** Time actually trained when finished early. */
    val elapsedAtFinishMs: Long = 0,
    /** Index that was playing when finished early, so ⏮ can take you back there. */
    val stoppedIndex: Int = -1,
) {
    val finished: Boolean get() = active && index >= intervals.size
    val current: Interval? get() = intervals.getOrNull(index)
    val inPause: Boolean get() = current?.phase == Phase.PAUSE

    /** What the screen shows: during a pause, the interval that's about to start. */
    val shown: Interval? get() = if (inPause) intervals.getOrNull(index + 1) else current
    val phase: Phase get() = shown?.phase ?: Phase.FINISH

    /**
     * Whole seconds shown on screen (rounded up, so a 6s interval starts on "6").
     * During a pause the upcoming interval's full length is held still.
     */
    val displaySeconds: Int
        get() = when {
            inPause -> shown?.seconds ?: 0
            else -> repPosition?.partSecondsLeft ?: ((remainingMs + 999) / 1000).toInt()
        }

    /** Inside a tempo (reps) Work interval: which rep and part we're in. Null otherwise. */
    val repPosition: RepPosition?
        get() {
            val c = current ?: return null
            if (c.phase != Phase.WORK || !settings.usesTempo || c.block != 1) return null
            return RepClock.at(c.seconds * 1000L - remainingMs, settings.tempo, settings.startWith, settings.reps)
        }

    /** 1-based number of interval [i] as the user sees it (pauses aren't counted). */
    fun numberOf(i: Int): Int = intervals.take(i + 1).count { it.phase != Phase.PAUSE }

    /** Indices of the real intervals from the shown one onwards (for the list). */
    val upcomingIndices: List<Int>
        get() = (index until intervals.size).filter { intervals[it].phase != Phase.PAUSE }

    /** Upcoming exercise shown during rests ("Next: Squats"). */
    val nextExercise: String?
        get() = if (finished || phase == Phase.WORK) null else SequenceBuilder.nextExercise(intervals, index)

    val totalMs: Long get() = intervals.sumOf { it.seconds * 1000L }

    val elapsedMs: Long
        get() = if (finished) totalMs
        else intervals.take(index).sumOf { it.seconds * 1000L } +
            ((current?.seconds ?: 0) * 1000L - remainingMs)

    /** Seconds actually trained, Prepare not counted (recorded into a timed set from the logger). */
    val trainedSeconds: Int
        get() {
            val total = when {
                finished && finishedEarly -> elapsedAtFinishMs
                finished -> totalMs
                else -> elapsedMs
            }
            val prepare = intervals.filter { it.phase == Phase.PREPARE }.sumOf { it.seconds * 1000L }
            return ((total - prepare).coerceAtLeast(0) / 1000).toInt()
        }

    val progress: Float get() = if (totalMs == 0L) 0f else (elapsedMs.toFloat() / totalMs).coerceIn(0f, 1f)

    /** The interval the counter describes: the stopped one, the last one when done, else the current one. */
    private val counted: Interval?
        get() = when {
            finished && finishedEarly && stoppedAt != null -> stoppedAt
            finished -> intervals.lastOrNull()
            else -> current
        }

    /**
     * "1/2•3/15": current set / sets • current cycle / cycles, of the block being played
     * (each block of a multi-segment timer has its own sets and cycles).
     */
    val counter: String
        get() {
            val i = counted ?: return "1/$totalSets•1/$totalCycles"
            val done = finished && !finishedEarly
            val set = if (done) i.totalSets else i.set
            val cycle = if (done) i.totalCycles else i.cycle
            return "$set/${i.totalSets}•$cycle/${i.totalCycles}"
        }

    /** Plain-words counter: "Round 3 of 8 · Set 1 of 2" (the set part only when there are several sets). */
    val counterText: String
        get() {
            val i = counted
            val done = finished && !finishedEarly
            val sets = i?.totalSets ?: totalSets
            val cycles = i?.totalCycles ?: totalCycles
            val set = if (done) sets else i?.set ?: 1
            val cycle = if (done) cycles else i?.cycle ?: 1
            return "Round $cycle of $cycles" + if (sets > 1) " · Set $set of $sets" else ""
        }

    /** Seconds left in the whole workout (rounded up). */
    val remainingTotalSeconds: Int get() = (((totalMs - elapsedMs).coerceAtLeast(0) + 999) / 1000).toInt()

    /** Number of blocks (1 for an ordinary timer). */
    val blockCount: Int get() = intervals.maxOfOrNull { it.block } ?: 1

    /** "Block 2/3: Sprints" for multi-segment timers, else null. */
    val blockLabel: String?
        get() {
            if (blockCount < 2) return null
            val b = counted?.block ?: 1
            val name = if (b == 1) null else settings.blocks.getOrNull(b - 2)?.name?.ifBlank { null }
            return "Block $b/$blockCount" + (name?.let { ": $it" } ?: "")
        }
}

/** Sound/voice events, consumed by [TimerService]. */
sealed interface Cue {
    /**
     * [next] is the upcoming exercise name (set only for rests, when exercises are named).
     * [previous] is the phase that just ended (null at the very start).
     */
    data class PhaseStart(val interval: Interval, val next: String?, val previous: Phase?) : Cue
    data class Countdown(val secondsLeft: Int) : Cue
    /** A new part of a rep begins (tempo sets only; not the set's first part, "Hajime" covers it). */
    data class RepPartStart(val part: RepPart, val rep: Int) : Cue
    data class Finished(val endedWork: Boolean) : Cue
}

/**
 * Single source of truth for the workout clock.
 *
 * All mutation happens on the main thread (MainScope), so no locking is needed.
 * Timing is drift-free: we store the absolute end time of the current interval on the
 * monotonic clock ([SystemClock.elapsedRealtime]) and chain the next interval's end
 * from the previous end, never from "now". A late tick can't make the workout longer.
 */
object TimerEngine {
    private val scope = MainScope()
    private val _state = MutableStateFlow(RunState())
    val state: StateFlow<RunState> = _state.asStateFlow()

    private val _cues = MutableSharedFlow<Cue>(extraBufferCapacity = 32)
    val cues: SharedFlow<Cue> = _cues.asSharedFlow()

    private var ticker: Job? = null
    private var endAt = 0L
    private var lastCountdown = -1
    /** Last (rep, part) announced in a tempo set, to fire each part change exactly once. */
    private var lastRepKey = -1

    private fun now() = SystemClock.elapsedRealtime()

    fun start(settings: TimerSettings) {
        stopTicker()
        val list = SequenceBuilder.build(settings)
        val s = settings.sanitized()
        _state.value = RunState(
            active = true,
            intervals = list,
            index = 0,
            remainingMs = list.first().seconds * 1000L,
            totalSets = s.sets,
            totalCycles = s.cycles,
            settings = s,
        )
        lastCountdown = -1
        lastRepKey = -1
        resume()
        _cues.tryEmit(phaseCue(list, 0, previous = null))
    }

    fun resume() {
        val s = _state.value
        if (!s.active || s.finished || s.running) return
        endAt = now() + s.remainingMs
        _state.update { it.copy(running = true) }
        ticker = scope.launch {
            while (isActive) {
                tick()
                delay(TICK_MS)
            }
        }
    }

    fun pause() {
        if (!_state.value.running) return
        stopTicker()
        _state.update { it.copy(running = false, remainingMs = (endAt - now()).coerceAtLeast(0)) }
    }

    fun togglePause() = if (_state.value.running) pause() else resume()

    fun toggleLock() = _state.update { it.copy(locked = !it.locked) }

    fun next() {
        val s = _state.value
        if (s.locked || s.finished) return
        jumpTo(s.nextReal(s.index + 1))
    }

    /** Like a music player: restart the interval if more than 2s in, otherwise go back one. */
    fun previous() {
        val s = _state.value
        if (s.locked || !s.active) return
        val elapsedInInterval = (s.current?.seconds ?: 0) * 1000L - s.remainingMs
        if (s.finished && s.finishedEarly && s.stoppedIndex >= 0) jumpTo(s.previousReal(s.stoppedIndex))
        else if (s.finished) jumpTo(s.intervals.lastIndex)
        else if (!s.inPause && (elapsedInInterval > 2000 || s.index == 0)) jumpTo(s.index)
        else jumpTo(s.previousReal(s.index - 1))
    }

    /** Leave the run screen and drop the workout. */
    /**
     * The Finish button: ends the workout now and shows the Finish screen (unlike [exit], which
     * drops it). Ignored while locked, or when there's nothing running.
     */
    fun finishNow() {
        val s = _state.value
        if (!s.active || s.finished || s.locked) return
        val elapsed = s.elapsedMs.coerceAtLeast(0)
        _state.update {
            it.copy(finishedEarly = true, stoppedAt = s.shown ?: s.current, elapsedAtFinishMs = elapsed, stoppedIndex = s.index)
        }
        finish(ended = s.current)
    }

    fun exit() {
        stopTicker()
        _state.value = RunState()
    }

    private fun jumpTo(target: Int) {
        val s = _state.value
        if (target >= s.intervals.size) return finish(ended = s.current)
        val i = target.coerceAtLeast(0)
        val remaining = s.intervals[i].seconds * 1000L
        endAt = now() + remaining
        lastCountdown = -1
        lastRepKey = -1
        // Jumping back into the workout undoes an early finish.
        _state.update {
            it.copy(index = i, remainingMs = remaining, finishedEarly = false, stoppedAt = null, stoppedIndex = -1)
        }
        if (s.running) _cues.tryEmit(phaseCue(s.intervals, i, previous = s.current))
    }

    /** [ended] is the interval that was playing, so the right "stop" sound can be chosen. */
    private fun finish(ended: Interval?) {
        stopTicker()
        _state.update { it.copy(index = it.intervals.size, remainingMs = 0, running = false) }
        _cues.tryEmit(Cue.Finished(endedWork = ended?.phase == Phase.WORK))
    }

    private fun tick() {
        var s = _state.value
        var remaining = endAt - now()
        // Advance through as many intervals as have elapsed (handles a long stall too).
        while (remaining <= 0) {
            val nextIndex = s.index + 1
            if (nextIndex >= s.intervals.size) return finish(ended = s.current)
            endAt += s.intervals[nextIndex].seconds * 1000L
            remaining = endAt - now()
            val previous = s.current
            s = s.copy(index = nextIndex)
            lastCountdown = -1
            lastRepKey = -1
            _cues.tryEmit(phaseCue(s.intervals, nextIndex, previous))
        }
        val snapshot = s.copy(remainingMs = remaining)
        val repPos = snapshot.repPosition
        if (repPos != null) {
            // Tempo set: cue each part change; no 3-2-1 (it would clash with the rep cues).
            val key = repPos.rep * 8 + repPos.partIndex
            if (key != lastRepKey) {
                val firstOfSet = repPos.rep == 1 && repPos.partIndex == 0
                if (lastRepKey != -1 || !firstOfSet) _cues.tryEmit(Cue.RepPartStart(repPos.part, repPos.rep))
                lastRepKey = key
            }
            _state.value = snapshot
            return
        }
        val secs = ((remaining + 999) / 1000).toInt()
        val length = s.current?.seconds ?: 0
        // Beep on 3, 2, 1, but not on the interval's very first second (the phase cue covers that).
        if (secs in 1..3 && secs < length && secs != lastCountdown) {
            lastCountdown = secs
            _cues.tryEmit(Cue.Countdown(secs))
        }
        _state.value = s.copy(remainingMs = remaining)
    }

    /** First non-pause index at or after [i] (or intervals.size = finish). */
    private fun RunState.nextReal(i: Int): Int {
        var t = i
        while (t < intervals.size && intervals[t].phase == Phase.PAUSE) t++
        return t
    }

    /** Last non-pause index at or before [i] (never below 0). */
    private fun RunState.previousReal(i: Int): Int {
        var t = i.coerceAtLeast(0)
        while (t > 0 && intervals[t].phase == Phase.PAUSE) t--
        return t
    }

    private fun phaseCue(list: List<Interval>, i: Int, previous: Interval?): Cue.PhaseStart {
        val interval = list[i]
        val next = if (interval.phase == Phase.WORK || interval.phase == Phase.PAUSE) null
        else SequenceBuilder.nextExercise(list, i)
        return Cue.PhaseStart(interval, next, previous?.phase)
    }

    private fun stopTicker() {
        ticker?.cancel()
        ticker = null
    }

    private const val TICK_MS = 50L
}
