package app.tempotimer.model

/** Which sound to play for a moment in the workout. */
enum class Sound { START, STOP, PHASE, DONE, REP_UP, REP_DOWN, REP_HOLD }

/**
 * Vibration patterns, distinguishable without looking. [timings] alternate off/on in ms
 * (Android waveform format, starting with a delay).
 */
enum class Haptic(val timings: LongArray) {
    START(longArrayOf(0, 500)),                          // one long buzz: go
    STOP(longArrayOf(0, 150, 120, 150)),                 // two short: stop
    TICK(longArrayOf(0, 40)),                            // tiny tick: 3, 2, 1
    DONE(longArrayOf(0, 250, 150, 250, 150, 250)),       // three: finished
    REP_UP(longArrayOf(0, 90)),                          // tempo: start lifting
    REP_DOWN(longArrayOf(0, 40, 60, 40)),                // tempo: start lowering (double tap)
    REP_HOLD(longArrayOf(0, 20)),                        // tempo: hold (faint)
}

/**
 * What the speaker should do at a phase change.
 * [afterStart] = wait for the start sound to finish first, so voice and "Go" don't overlap.
 */
data class CuePlan(
    val sound: Sound?,
    val speech: String?,
    val afterStart: Boolean = false,
    val haptic: Haptic? = null,
)

object CuePlanner {
    /**
     * Rules ([previous] = phase of the interval that just ended, null at the very start):
     * - Work begins → START sound ("Hajime"). The voice only adds the exercise name, after the
     *   start sound, because the start sound already means "Work". With beeps off, the voice
     *   says the title as usual so you still get a cue.
     * - Work ends → STOP sound, immediately (even if a silent pause follows).
     * - A pause is otherwise silent, and the interval after it gets no extra beep
     *   (the stop sound or the pause itself already marked the change). Its voice cue still plays.
     * - Any other phase change → the normal PHASE beep.
     */
    fun phaseStart(
        interval: Interval,
        previous: Phase?,
        next: String?,
        s: TimerSettings,
    ): CuePlan {
        val endedWork = previous == Phase.WORK
        // Vibration is independent of the beeps switch: work start = START, work end = STOP,
        // nothing for other changes (keeps the buzzes meaningful).
        val haptic = when {
            !s.vibrate -> null
            interval.phase == Phase.WORK -> Haptic.START
            endedWork -> Haptic.STOP
            else -> null
        }
        if (interval.phase == Phase.PAUSE) {
            return CuePlan(if (s.beeps && endedWork) Sound.STOP else null, null, haptic = haptic)
        }
        val isWork = interval.phase == Phase.WORK
        val sound = when {
            !s.beeps -> null
            isWork -> Sound.START
            endedWork -> Sound.STOP
            previous == Phase.PAUSE -> null
            else -> Sound.PHASE
        }
        val speech = when {
            !s.voice -> null
            isWork && sound == Sound.START -> interval.name // null → the start sound says it all
            next != null && s.announceNext -> "${interval.title}. Next: $next"
            else -> interval.title
        }
        return CuePlan(sound, speech, afterStart = sound == Sound.START && speech != null, haptic = haptic)
    }

    /**
     * A new part of a rep begins inside a tempo set. High tone = lift, low tone = lower,
     * soft click = hold; vibration mirrors it. Follows the Beeps and Vibrate switches.
     */
    fun repPart(part: RepPart, s: TimerSettings): CuePlan = CuePlan(
        sound = if (!s.beeps) null else when (part) {
            RepPart.UP -> Sound.REP_UP
            RepPart.DOWN -> Sound.REP_DOWN
            RepPart.BOTTOM_HOLD, RepPart.TOP_HOLD -> Sound.REP_HOLD
        },
        speech = null,
        haptic = if (!s.vibrate) null else when (part) {
            RepPart.UP -> Haptic.REP_UP
            RepPart.DOWN -> Haptic.REP_DOWN
            RepPart.BOTTOM_HOLD, RepPart.TOP_HOLD -> Haptic.REP_HOLD
        },
    )

    /** The 3-2-1 ticks. */
    fun countdown(s: TimerSettings): CuePlan = CuePlan(
        sound = null, // the tick beep is played directly by the service
        speech = null,
        haptic = if (s.vibrate) Haptic.TICK else null,
    )

    fun finished(endedWork: Boolean, s: TimerSettings): CuePlan = CuePlan(
        sound = when {
            !s.beeps -> null
            endedWork -> Sound.STOP
            else -> Sound.DONE
        },
        speech = if (s.voice) "Workout complete" else null,
        haptic = if (s.vibrate) Haptic.DONE else null,
    )
}
