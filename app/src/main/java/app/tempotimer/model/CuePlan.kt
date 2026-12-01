package app.tempotimer.model

/** Which sound to play for a moment in the workout. */
enum class Sound { START, STOP, PHASE, DONE }

/**
 * What the speaker should do at a phase change.
 * [afterStart] = wait for the start sound to finish first, so voice and "Go" don't overlap.
 */
data class CuePlan(val sound: Sound?, val speech: String?, val afterStart: Boolean = false)

object CuePlanner {
    /**
     * Rules:
     * - Work begins → START sound ("Go"). The voice only adds the exercise name, after the
     *   start sound, because "Go" already means "Work". With beeps off, the voice says the
     *   title as usual so you still get a cue.
     * - Work ends (any other phase begins right after Work) → STOP sound.
     * - Any other phase change → the normal PHASE beep.
     */
    fun phaseStart(
        interval: Interval,
        endedWork: Boolean,
        next: String?,
        s: TimerSettings,
    ): CuePlan {
        val isWork = interval.phase == Phase.WORK
        val sound = when {
            !s.beeps -> null
            isWork -> Sound.START
            endedWork -> Sound.STOP
            else -> Sound.PHASE
        }
        val speech = when {
            !s.voice -> null
            isWork && sound == Sound.START -> interval.name // null → "Go" says it all
            next != null && s.announceNext -> "${interval.title}. Next: $next"
            else -> interval.title
        }
        return CuePlan(sound, speech, afterStart = sound == Sound.START && speech != null)
    }

    fun finished(endedWork: Boolean, s: TimerSettings): CuePlan = CuePlan(
        sound = when {
            !s.beeps -> null
            endedWork -> Sound.STOP
            else -> Sound.DONE
        },
        speech = if (s.voice) "Workout complete" else null,
    )
}
