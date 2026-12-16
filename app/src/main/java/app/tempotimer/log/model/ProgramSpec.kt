package app.tempotimer.log.model

import app.tempotimer.log.db.DayKind

/**
 * A program as plain data, before it is saved. Both importers produce this: the JSON program
 * file and the paste-text parser. Weights here are in lb (what people write), stored as kg later.
 */
data class SetSpec(
    val type: SetType = SetType.NORMAL,
    val repMin: Int? = null,
    val repMax: Int? = null,
    val weightLb: Double? = null,
    val timeSec: Int? = null,
    val distanceYd: Double? = null,
    val rpe: Double? = null,
)

data class ExerciseSpec(
    val name: String,
    val sourceId: String? = null,
    val measure: Measure? = null,
    val section: String? = null,
    val group: Int? = null,
    val tempo: String? = null,
    val restSec: Int? = null,
    val note: String = "",
    val sets: List<SetSpec> = emptyList(),
)

data class DaySpec(
    val weeks: List<Int>,
    val label: String = "",
    val name: String,
    val kind: DayKind = DayKind.STRENGTH,
    val note: String = "",
    val durationMin: Int? = null,
    val hrMin: Int? = null,
    val hrMax: Int? = null,
    val exercises: List<ExerciseSpec> = emptyList(),
)

data class ProgramSpec(
    val name: String,
    val description: String = "",
    val source: String = "",
    val weeks: Int,
    val days: List<DaySpec>,
)

/**
 * Reads the compact set notation people write in programs. One function so the JSON format
 * and the text importer agree. Examples (all case-insensitive):
 *
 *   "4x10-12"  "3 sets x 8-10 reps"  "4 x 10 @ 35 lb"  "20,15,12,10,5,8,16"
 *   "4 x AMRAP"  "3 x 30s"  "20 min"  "2 x 40 yd"  "warmup 15x10, 25x8"
 *   "4 x 10 drop 10 drop 10"  "rest 60s"  "tempo 3010"  "RPE 7-8"  "each side"
 */
object SetNotation {
    data class Parsed(
        val sets: List<SetSpec>,
        val restSec: Int? = null,
        val tempo: String? = null,
        val perSide: Boolean = false,
        val timed: Boolean = false,
        val distance: Boolean = false,
        /** Text the parser didn't use; kept as a note so nothing is lost. */
        val leftover: String = "",
    )

    private val num = """\d+(?:\.\d+)?"""
    private val restRe = Regex("""\brest\s*(?:time)?\s*:?\s*($num)\s*(s|sec|secs|seconds|m|min|mins|minutes)?\b""", RegexOption.IGNORE_CASE)
    private val tempoRe = Regex("""\btempo\s*:?\s*([0-9xX]{4}|[0-9xX](?:-[0-9xX]){3})\b""", RegexOption.IGNORE_CASE)
    private val rpeRe = Regex("""\bRPE\s*:?\s*($num)(?:\s*-\s*($num))?(?:\s*/\s*10)?""", RegexOption.IGNORE_CASE)
    private val sideRe = Regex("""\b(each|per)\s+(side|arm|leg)\b|/side\b""", RegexOption.IGNORE_CASE)
    private val weightRe = Regex("""@?\s*($num)\s*(?:lbs?|pounds?)\b""", RegexOption.IGNORE_CASE)
    // Warm-up pairs must be comma-separated, so the working sets after them aren't swallowed.
    private val warmupRe = Regex("""\bwarm-?up\s*:?\s*($num\s*(?:lbs?)?\s*[x×]\s*\d+(?:\s*,\s*$num\s*(?:lbs?)?\s*[x×]\s*\d+)*)""", RegexOption.IGNORE_CASE)
    private val warmupPair = Regex("""($num)\s*(?:lbs?)?\s*[x×]\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val dropRe = Regex("""\bdrop\s*(?:set)?\s*:?\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val setsXRe = Regex(
        """\b(\d+)\s*(?:sets?)?\s*[x×]\s*(?:(amrap|max)|(\d+)\s*(?:-\s*(\d+))?\s*(?:(s|sec|secs|seconds|min|mins|minutes|yd|yds|yards|m)\b)?\s*(?:reps?)?)""",
        RegexOption.IGNORE_CASE,
    )
    private val pyramidRe = Regex("""(?:sets?\s+of\s+)?\b(\d+(?:\s*,\s*\d+){2,})\b""", RegexOption.IGNORE_CASE)
    private val singleTimeRe = Regex("""\b($num)\s*(s|sec|secs|seconds|min|mins|minutes)\b""", RegexOption.IGNORE_CASE)
    private val amrapRe = Regex("""\b(amrap|as many reps as possible)\b""", RegexOption.IGNORE_CASE)
    private val singleRepsRe = Regex("""\b(\d+)\s*(?:-\s*(\d+))?\s*(?:reps?|steps?)\b""", RegexOption.IGNORE_CASE)

    private fun seconds(v: Double, unit: String?): Int =
        if (unit != null && unit.lowercase().startsWith("m") && !unit.equals("m", true)) (v * 60).toInt()
        else if (unit.equals("m", true)) (v * 60).toInt() else v.toInt()

    fun parse(input: String): Parsed {
        var text = input
        fun consume(r: Regex): MatchResult? = r.find(text)?.also { text = text.removeRange(it.range).trim() }

        val rest = consume(restRe)?.let { seconds(it.groupValues[1].toDouble(), it.groupValues[2].ifEmpty { "s" }) }
        val tempo = consume(tempoRe)?.groupValues?.get(1)?.replace("-", "")?.uppercase()
        val rpe = consume(rpeRe)?.groupValues?.get(1)?.toDoubleOrNull()
        val perSide = consume(sideRe) != null
        val warmups = consume(warmupRe)?.groupValues?.get(1)?.let { w ->
            warmupPair.findAll(w).map { SetSpec(SetType.WARMUP, it.groupValues[2].toInt(), it.groupValues[2].toInt(), it.groupValues[1].toDouble()) }.toList()
        }.orEmpty()
        val drops = generateSequence { consume(dropRe) }.map { it.groupValues[1].toInt() }.toList()
        val weight = consume(weightRe)?.groupValues?.get(1)?.toDouble()

        var timed = false
        var distance = false
        val working = mutableListOf<SetSpec>()
        val sx = consume(setsXRe)
        if (sx != null) {
            val n = sx.groupValues[1].toInt().coerceIn(1, 50)
            val amrap = sx.groupValues[2].isNotEmpty()
            val a = sx.groupValues[3].toIntOrNull()
            val b = sx.groupValues[4].toIntOrNull()
            val unit = sx.groupValues[5].lowercase()
            repeat(n) {
                working += when {
                    amrap -> SetSpec(SetType.AMRAP, weightLb = weight, rpe = rpe)
                    unit.startsWith("y") -> { distance = true; SetSpec(distanceYd = a?.toDouble(), weightLb = weight) }
                    unit == "m" || unit.startsWith("s") || unit.startsWith("min") -> {
                        timed = true; SetSpec(timeSec = seconds((a ?: 0).toDouble(), unit), weightLb = weight)
                    }
                    else -> SetSpec(repMin = a, repMax = b ?: a, weightLb = weight, rpe = rpe)
                }
                drops.forEach { d -> working += SetSpec(SetType.DROP, repMin = d, repMax = d) }
            }
        } else {
            val pyr = consume(pyramidRe)
            if (pyr != null) {
                pyr.groupValues[1].split(",").map { it.trim().toInt() }.forEach { r ->
                    working += SetSpec(repMin = r, repMax = r, weightLb = weight, rpe = rpe)
                    drops.forEach { d -> working += SetSpec(SetType.DROP, repMin = d, repMax = d) }
                }
            } else {
                val t = consume(singleTimeRe)
                val single = if (t == null) consume(singleRepsRe) else null
                when {
                    t != null -> { timed = true; working += SetSpec(timeSec = seconds(t.groupValues[1].toDouble(), t.groupValues[2]), weightLb = weight) }
                    single != null -> {
                        val a = single.groupValues[1].toInt()
                        working += SetSpec(repMin = a, repMax = single.groupValues[2].toIntOrNull() ?: a, weightLb = weight, rpe = rpe)
                        drops.forEach { d -> working += SetSpec(SetType.DROP, repMin = d, repMax = d) }
                    }
                    consume(amrapRe) != null -> working += SetSpec(SetType.AMRAP, weightLb = weight, rpe = rpe)
                }
            }
        }
        consume(amrapRe) // "AMRAP" written after "4 x" etc.
        val leftover = text.replace(Regex("""^[\s,;:|–-]+|[\s,;:|–-]+$"""), "").replace(Regex("""\s{2,}"""), " ")
        return Parsed(warmups + working, rest, tempo, perSide, timed, distance, leftover)
    }

    /** Back to text, for showing and editing a planned exercise ("3 x 8-10 @ 35 lb"). */
    fun describe(sets: List<SetSpec>): String {
        val warm = sets.filter { it.type == SetType.WARMUP }
        val main = sets.filter { it.type != SetType.WARMUP && it.type != SetType.DROP }
        val parts = mutableListOf<String>()
        if (warm.isNotEmpty()) parts += "warmup " + warm.joinToString(", ") { "${fmt(it.weightLb)}x${it.repMax ?: it.repMin ?: 0}" }
        if (main.isNotEmpty()) {
            val first = main.first()
            val same = main.all { it.copy() == first }
            val one = { s: SetSpec ->
                when {
                    s.type == SetType.AMRAP -> "AMRAP"
                    s.timeSec != null -> if (s.timeSec % 60 == 0 && s.timeSec >= 60) "${s.timeSec / 60} min" else "${s.timeSec}s"
                    s.distanceYd != null -> "${fmt(s.distanceYd)} yd"
                    s.repMin != null && s.repMax != null && s.repMax != s.repMin -> "${s.repMin}-${s.repMax}"
                    else -> "${s.repMin ?: s.repMax ?: ""}"
                }
            }
            parts += if (same) "${main.size} x ${one(first)}" else main.joinToString(", ") { one(it) }
            first.weightLb?.takeIf { same }?.let { parts += "@ ${fmt(it)} lb" }
            first.rpe?.let { parts += "RPE ${fmt(it)}" }
        }
        val drops = sets.dropWhile { it.type != SetType.DROP }.takeWhile { it.type == SetType.DROP }
        drops.forEach { parts += "drop ${it.repMin}" }
        return parts.joinToString(" ")
    }

    private fun fmt(v: Double?): String = v?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: ""
}
