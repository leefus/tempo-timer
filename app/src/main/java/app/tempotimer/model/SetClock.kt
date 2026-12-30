package app.tempotimer.model

/**
 * The little timer inside a logger set row. Pure logic (no Android), so it is unit-tested.
 *
 * Every set timer starts with a [LEAD_IN_SEC]-second "get ready" (3, 2, 1 ticks), then:
 *  - [Kind.COUNTDOWN] (timed sets: plank, holds, warm-up): counts the set's time down, ticks
 *    3, 2, 1 at the end, then the stop sound; the logger ticks the set off.
 *  - [Kind.COUNT_UP] (rep sets): counts up until you tick the set. If the exercise has a
 *    tempo, each part of each rep gets its cue, and the stop sound marks the end of the
 *    planned reps (the clock keeps counting so you can finish a rep or two more).
 */
object SetClock {
    const val LEAD_IN_SEC = 3

    enum class Kind { COUNTDOWN, COUNT_UP }

    data class Spec(
        val kind: Kind,
        /** Countdown length; ignored when counting up. */
        val seconds: Int = 0,
        /** Count-up only: tempo cues per rep part. */
        val tempo: Tempo? = null,
        val startWith: StartWith = StartWith.LOWERING,
        /** Planned reps; 0 = unknown (tempo cues keep going). */
        val reps: Int = 0,
        /** Get-ready seconds. 0 right after a rest: the rest timer already counted 3-2-1. */
        val leadInSec: Int = LEAD_IN_SEC,
        /** Play the start sound when the set begins (off when the rest timer's "go" just played). */
        val announceStart: Boolean = true,
    )

    data class Snapshot(
        /** 3, 2, 1 during the lead-in; null after it. */
        val leadIn: Int?,
        /** The number to show: seconds left (countdown) or seconds so far (count-up). */
        val display: Int,
        /** Count-up with tempo, while planned reps last. */
        val rep: RepPosition?,
        /** Countdown reached zero. */
        val finished: Boolean,
        /** Count-up with tempo and planned reps: all reps are done. */
        val repsDone: Boolean,
    )

    sealed interface Cue {
        data object Tick : Cue
        data object Start : Cue
        data class Part(val part: RepPart) : Cue
        data object Stop : Cue
    }

    private fun repMs(spec: Spec) = (spec.tempo?.total ?: 0) * 1000L
    private fun plannedMs(spec: Spec) = if (spec.reps > 0) spec.reps * repMs(spec) else Long.MAX_VALUE

    fun at(elapsedMs: Long, spec: Spec): Snapshot {
        // The screen's clock can be read a moment before the timer's start time: never show "4".
        @Suppress("NAME_SHADOWING") val elapsedMs = elapsedMs.coerceAtLeast(0)
        val lead = spec.leadInSec * 1000L
        if (elapsedMs < lead) {
            val left = ((lead - elapsedMs + 999) / 1000).toInt()
            val shown = if (spec.kind == Kind.COUNTDOWN) spec.seconds else 0
            return Snapshot(leadIn = left, display = shown, rep = null, finished = false, repsDone = false)
        }
        val t = elapsedMs - lead
        return when (spec.kind) {
            Kind.COUNTDOWN -> {
                val total = spec.seconds * 1000L
                val left = ((total - t + 999) / 1000).toInt().coerceAtLeast(0)
                Snapshot(null, left, null, finished = t >= total, repsDone = false)
            }
            Kind.COUNT_UP -> {
                val tempo = spec.tempo
                val inReps = tempo != null && t < plannedMs(spec)
                val rep = if (inReps) RepClock.at(t, tempo!!, spec.startWith, if (spec.reps > 0) spec.reps else 9999) else null
                Snapshot(null, (t / 1000).toInt(), rep, finished = false, repsDone = tempo != null && spec.reps > 0 && !inReps)
            }
        }
    }

    /** Cues to play when moving from [before] (null = just pressed) to [now]. */
    fun cues(before: Snapshot?, now: Snapshot, spec: Spec): List<Cue> {
        val out = mutableListOf<Cue>()
        // Lead-in ticks: 3, 2, 1
        if (now.leadIn != null && now.leadIn != before?.leadIn) out += Cue.Tick
        val started = now.leadIn == null && (before == null || before.leadIn != null)
        if (started && spec.announceStart) out += Cue.Start
        if (now.leadIn == null) when (spec.kind) {
            Kind.COUNTDOWN -> {
                if (now.finished) { if (before?.finished != true) out += Cue.Stop }
                else if (now.display in 1..3 && now.display != before?.display && !started) out += Cue.Tick
            }
            Kind.COUNT_UP -> {
                val r = now.rep
                val b = before?.rep
                // The first part of rep 1 is announced by the start sound itself.
                if (r != null && !started && (b == null || b.rep != r.rep || b.partIndex != r.partIndex)) out += Cue.Part(r.part)
                if (now.repsDone && before?.repsDone != true) out += Cue.Stop
            }
        }
        return out
    }

    /**
     * Tempo as written in programs: "3010", "31X0" or "3-1-0-1". Null if it isn't a tempo.
     */
    fun parseTempo(text: String?): Tempo? {
        val t = text?.trim()?.uppercase() ?: return null
        if (t.contains('-')) return Tempo.parse(t)
        if (t.length != 4 || !t.all { it.isDigit() || it == 'X' }) return null
        return Tempo.parse(t.toCharArray().joinToString("-"))
    }
}
