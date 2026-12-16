package app.tempotimer.log.model

import app.tempotimer.log.db.DayKind

/**
 * Turns a program written as plain text into a [ProgramSpec]. Lenient on purpose: anything it
 * can't read becomes a note, never an error, and the user reviews the result before saving.
 *
 *   Week 1-2                          ← weeks the following days apply to
 *   Monday: Chest and Back            ← day header (weekday, "Day 3", or "## …")
 *   Warm-up:                          ← section label
 *   - Jumping jacks 2 min
 *   Circuit 1 (4 rounds, rest 60s)    ← superset / circuit / giant set / triset
 *   Bench Press: 20, 15, 12, 10
 *   Lat Pull-Down: 12-15 reps
 *   1. Dumbbell Bench Press: warmup 15x10, 25x8 3 x 8-10 @ 35 lb tempo 3010 rest 150s
 *   Wednesday: Zone 2 (60 min, HR 130-150)   ← a day without exercises = cardio/activity/rest
 */
object ProgramText {
    private val weekRe = Regex("""^\s*#*\s*weeks?\s*(\d+)(?:\s*(?:-|–|to|through)\s*(\d+))?\b(.*)$""", RegexOption.IGNORE_CASE)
    private val weekdays = "monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun"
    private val dayRe = Regex("""^\s*(?:#+\s*)?((?:$weekdays)\b|day\s*\d+)\s*(?:[:\-–—.]\s*)?(.*)$""", RegexOption.IGNORE_CASE)
    private val markdownDayRe = Regex("""^\s*##+\s*(.+)$""")
    private val groupRe = Regex("""^\s*(superset|super-set|circuit|giant\s*set|tri-?set|couplet|triplet)\b(.*)$""", RegexOption.IGNORE_CASE)
    // Only explicit phrases: "4 rounds", "do this 4 times", "repeat 4", or a line that is just "x4".
    // ("3 x 5" is sets x reps, not rounds.)
    private val roundsRe = Regex("""(?:\b(?:do\s+this|repeat)\s*(\d+)\s*(?:times|rounds)?|\b(\d+)\s*(?:rounds|times)\b|^\s*[x×]\s*(\d+)\s*$)""", RegexOption.IGNORE_CASE)
    private fun rounds(m: MatchResult) = (1..3).firstNotNullOfOrNull { m.groupValues[it].toIntOrNull() }
    private val restLineRe = Regex("""^\s*rest\s+(\d+)\s*(s|sec|secs|seconds|m|min|mins|minutes|minute)?\b.*$""", RegexOption.IGNORE_CASE)
    private val bulletRe = Regex("""^\s*(?:[-•*▪■◦]+|\d+[.)]|[A-Za-z]\d[.)]?)\s+""")
    private val notationStart = Regex(
        """\b(?:\d+\s*(?:sets?)?\s*[x×]|\d+\s*,\s*\d+\s*,|warm-?up\b|amrap\b|\d+\s*(?:-\s*\d+)?\s*(?:reps?|steps?)\b|\d+(?:\.\d+)?\s*(?:s|sec|secs|seconds|min|mins|minutes)\b|sets?\s+of\b)""",
        RegexOption.IGNORE_CASE,
    )
    private val minutesRe = Regex("""(\d+)\s*(?:-\s*(\d+))?\s*(?:min|mins|minutes)\b""", RegexOption.IGNORE_CASE)
    private val hrRe = Regex("""\b(?:hr|heart rate)\s*:?\s*(\d{2,3})\s*(?:-|–|to)\s*(\d{2,3})""", RegexOption.IGNORE_CASE)
    private val cardioWords = Regex("""\b(cardio|zone\s*2|zone\s*5|run|running|jog|bike|cycling|row(?:ing)?\s+machine|elliptical|walk|swim|treadmill|intervals?)\b""", RegexOption.IGNORE_CASE)
    private val activityWords = Regex("""\b(karate|class|dojo|yoga|practice|sparring|kumite|kata|mobility|stretch(?:ing)?)\b""", RegexOption.IGNORE_CASE)
    private val restDayWords = Regex("""^\s*(rest|off|rest day|day off|recovery)\s*[.!]?\s*$""", RegexOption.IGNORE_CASE)

    private class DayBuild(val weeks: List<Int>, val label: String, val header: String) {
        val exercises = mutableListOf<ExerciseSpec>()
        val notes = mutableListOf<String>()
    }

    fun parse(text: String, name: String, weeksHint: Int? = null): ProgramSpec {
        val days = mutableListOf<DayBuild>()
        var weeks = listOf(1)
        var day: DayBuild? = null
        var section: String? = null
        var group: Int? = null
        var groupStart = 0
        var groupRounds: Int? = null
        var groupRest: Int? = null
        var nextGroup = 1

        fun closeGroup() {
            val d = day ?: return
            if (group != null) {
                val members = d.exercises.indices.filter { it >= groupStart && d.exercises[it].group == group }
                members.forEach { i ->
                    var e = d.exercises[i]
                    val rounds = groupRounds
                    if (rounds != null && rounds > 1 && e.sets.size == 1) e = e.copy(sets = List(rounds) { e.sets[0] })
                    if (rounds != null && rounds > 1 && e.sets.isEmpty()) e = e.copy(sets = List(rounds) { SetSpec() })
                    if (groupRest != null && e.restSec == null) e = e.copy(restSec = groupRest)
                    d.exercises[i] = e
                }
                // A "group" of one isn't a group.
                if (members.size == 1) d.exercises[members[0]] = d.exercises[members[0]].copy(group = null)
            }
            group = null; groupRounds = null; groupRest = null
        }

        fun startDay(label: String, header: String) {
            closeGroup()
            day = DayBuild(weeks, label, header).also { days += it }
            section = null
        }

        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) { closeGroup(); continue }

            val wm = weekRe.matchEntire(line)
            if (wm != null) {
                closeGroup()
                val a = wm.groupValues[1].toInt()
                val b = wm.groupValues[2].toIntOrNull() ?: a
                weeks = (minOf(a, b)..maxOf(a, b)).toList()
                day = null
                continue
            }

            val dm = dayRe.matchEntire(line)
            if (dm != null) { startDay(dm.groupValues[1].trim().cap(), dm.groupValues[2].trim()); continue }
            val md = markdownDayRe.matchEntire(line)
            if (md != null && !groupRe.containsMatchIn(md.groupValues[1])) { startDay("", md.groupValues[1].trim()); continue }

            if (day == null) startDay("", "Day ${days.size + 1}")
            val d = day!!

            val gm = groupRe.matchEntire(line)
            if (gm != null) {
                closeGroup()
                group = nextGroup++
                groupStart = d.exercises.size
                val tail = gm.groupValues[2]
                groupRounds = roundsRe.find(tail)?.let { rounds(it) }
                groupRest = SetNotation.parse(tail).restSec
                section = line.trimEnd(':').replace(Regex("""\(.*\)"""), "").trim().ifEmpty { null }
                continue
            }
            val rm = restLineRe.matchEntire(line)
            if (rm != null) {
                val v = rm.groupValues[1].toInt()
                val unit = rm.groupValues[2].lowercase()
                val sec = if (unit.startsWith("m")) v * 60 else v
                if (group != null) {
                    groupRest = sec
                } else if (d.exercises.isNotEmpty()) {
                    val last = d.exercises.last()
                    d.exercises[d.exercises.lastIndex] = last.copy(restSec = last.restSec ?: sec)
                }
                val r = roundsRe.find(line)
                if (r != null && group != null) groupRounds = rounds(r)
                continue
            }
            if (group != null) {
                val r = roundsRe.find(line)
                if (r != null && notationStart.find(line.replace(r.value, "")) == null && line.length < 40) {
                    groupRounds = rounds(r); continue
                }
            }

            val body = line.replace(bulletRe, "")
            // "Warm-up:" / "Main lifts:" — a short label with no numbers is a section, even if it
            // contains a word that can start set notation.
            if (body.endsWith(":") && body.length < 40 && !body.any { it.isDigit() }) {
                closeGroup(); section = body.trimEnd(':').trim(); continue
            }
            var ns = notationStart.find(body)
            // "…, rest 60-90 seconds between sets": numbers that belong to "rest" make a note, not an exercise.
            if (ns != null && Regex("""\brest\s*[\d\s\-–]*$""", RegexOption.IGNORE_CASE).containsMatchIn(body.substring(0, ns.range.first))) ns = null
            if (ns == null) {
                // No set notation: a section header ("Main lifts:"), or a note.
                if (restDayWords.matches(body) && d.exercises.isEmpty()) { d.notes += body; continue }
                if (d.exercises.isEmpty() || bulletRe.containsMatchIn(line)) {
                    // Exercise without numbers, or free text before any exercise.
                    if (bulletRe.containsMatchIn(line) && body.length < 60) {
                        d.exercises += ExerciseSpec(name = body.trimEnd(':', '.'), section = section, group = group)
                    } else d.notes += body
                } else d.notes += body
                continue
            }
            val exName = body.substring(0, ns.range.first).trim().trimEnd(':', '-', '–', '—', ',', '(').trim()
            val parsed = SetNotation.parse(body.substring(ns.range.first))
            if (exName.isEmpty()) { d.notes += body; continue }
            d.exercises += ExerciseSpec(
                name = exName,
                measure = if (parsed.perSide) Measure.PER_SIDE else if (parsed.timed) Measure.TIME else if (parsed.distance) Measure.DISTANCE else null,
                section = section, group = group, tempo = parsed.tempo, restSec = parsed.restSec,
                note = parsed.leftover, sets = parsed.sets,
            )
        }
        closeGroup()

        val specs = days.map { b ->
            val header = b.header
            val hr = hrRe.find(header)
            val minutes = minutesRe.find(header)?.let { it.groupValues[2].toIntOrNull() ?: it.groupValues[1].toInt() }
            val cleanName = header.replace(Regex("""\(.*?\)"""), "").replace(hrRe, "").trim().trimEnd(',', '-', ':').trim()
                .ifEmpty { b.label.ifEmpty { "Workout" } }
            val kind = when {
                b.exercises.isNotEmpty() -> DayKind.STRENGTH
                restDayWords.matches(cleanName) || b.notes.any { restDayWords.matches(it) } -> DayKind.REST
                activityWords.containsMatchIn(header) -> DayKind.ACTIVITY
                cardioWords.containsMatchIn(header) || minutes != null -> DayKind.CARDIO
                else -> DayKind.REST
            }
            DaySpec(
                weeks = b.weeks, label = b.label, name = cleanName, kind = kind,
                note = b.notes.joinToString("\n"), durationMin = minutes,
                hrMin = hr?.groupValues?.get(1)?.toInt(), hrMax = hr?.groupValues?.get(2)?.toInt(),
                exercises = b.exercises,
            )
        }
        val maxWeek = specs.flatMap { it.weeks }.maxOrNull() ?: 1
        return ProgramSpec(name = name, weeks = maxOf(weeksHint ?: 0, maxWeek), days = specs)
    }

    private fun String.cap() = lowercase().replaceFirstChar { it.uppercase() }
}
