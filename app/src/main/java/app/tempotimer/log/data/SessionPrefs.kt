package app.tempotimer.log.data

import android.content.Context

/**
 * "My session": what a new (non-program) workout starts and ends with, e.g. a 10 min warm-up
 * and a Max Trainer finisher, plus which saved timer each timed exercise runs with.
 */
class SessionPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("session", Context.MODE_PRIVATE)

    data class Session(
        val enabled: Boolean = true,
        val warmupName: String = "Warm-up",
        val warmupMin: Int = 10,
        val finisherName: String = "Max Trainer",
        val finisherMin: Int = 35,
    ) {
        val summary: String
            get() = if (!enabled) "Off" else listOfNotNull(
                if (warmupMin > 0) "$warmupName $warmupMin min" else null,
                "your exercises",
                if (finisherMin > 0) "$finisherName $finisherMin min" else null,
            ).joinToString(" → ")
    }

    var session: Session
        get() {
            val d = Session()
            return Session(
                enabled = prefs.getBoolean("enabled", d.enabled),
                warmupName = prefs.getString("warmupName", null) ?: d.warmupName,
                warmupMin = prefs.getInt("warmupMin", d.warmupMin),
                finisherName = prefs.getString("finisherName", null) ?: d.finisherName,
                finisherMin = prefs.getInt("finisherMin", d.finisherMin),
            )
        }
        set(s) {
            prefs.edit().putBoolean("enabled", s.enabled)
                .putString("warmupName", s.warmupName.trim().ifEmpty { "Warm-up" }.take(60))
                .putInt("warmupMin", s.warmupMin.coerceIn(0, 120))
                .putString("finisherName", s.finisherName.trim().ifEmpty { "Cardio" }.take(60))
                .putInt("finisherMin", s.finisherMin.coerceIn(0, 180))
                .apply()
        }

    /** Saved timer (its id in the Saved timers list) that a timed exercise runs with; null = simple countdown. */
    fun timerFor(exerciseId: Long): String? = prefs.getString("timer.$exerciseId", null)

    fun setTimer(exerciseId: Long, savedTimerId: String?) {
        prefs.edit().apply { if (savedTimerId == null) remove("timer.$exerciseId") else putString("timer.$exerciseId", savedTimerId) }.apply()
    }
}
