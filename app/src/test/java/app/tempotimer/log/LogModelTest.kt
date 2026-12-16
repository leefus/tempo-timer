package app.tempotimer.log

import app.tempotimer.log.model.Measure
import app.tempotimer.log.model.MeasureInference
import app.tempotimer.log.model.SetStats
import app.tempotimer.log.model.SetType
import app.tempotimer.log.model.Units
import app.tempotimer.log.model.Volume
import app.tempotimer.log.model.formatSet
import org.junit.Assert.assertEquals
import org.junit.Test

class LogModelTest {
    @Test fun `pounds survive the round trip through kg`() {
        for (lb in listOf(2.5, 12.5, 17.5, 22.5, 35.0, 50.0, 135.0, 225.0, 402.5)) {
            assertEquals(lb.toString().removeSuffix(".0"), Units.formatLb(Units.parseLbToKg(lb.toString())))
        }
        assertEquals("17.5", Units.formatLb(Units.parseLbToKg("17,5")))
        assertEquals(null, Units.parseLbToKg("abc"))
        assertEquals(null, Units.parseLbToKg("-5"))
    }

    @Test fun `volume rules`() {
        val kg20 = Units.lbToKg(20.0)
        val sets = listOf(
            SetStats(SetType.WARMUP, kg20, 10, true),   // warm-up: excluded
            SetStats(SetType.NORMAL, kg20, 8, true),
            SetStats(SetType.FAILURE, kg20, 6, true),
            SetStats(SetType.NORMAL, kg20, 8, false),   // not ticked: excluded
        )
        assertEquals(20.0 * 14, Units.kgToLb(Volume.of(Measure.WEIGHT_REPS, sets)), 1e-9)
        assertEquals(20.0 * 14 * 2, Units.kgToLb(Volume.of(Measure.PER_SIDE, sets)), 1e-9) // both sides
        assertEquals(0.0, Volume.of(Measure.TIME, sets), 0.0)
        assertEquals(14, Volume.reps(sets))
        assertEquals(2, Volume.setCount(sets))
    }

    @Test fun `measure inference`() {
        fun m(n: String, c: String = "strength", e: String = "barbell") = MeasureInference.infer(n, c, e)
        assertEquals(Measure.WEIGHT_REPS, m("Barbell Bench Press - Medium Grip"))
        assertEquals(Measure.PER_SIDE, m("One-Arm Dumbbell Row", e = "dumbbell"))
        assertEquals(Measure.PER_SIDE, m("Alternating Hammer Curl", e = "dumbbell"))
        assertEquals(Measure.BODYWEIGHT, m("Pushups", e = "body only"))
        assertEquals(Measure.TIME, m("Plank", e = "body only"))
        assertEquals(Measure.TIME, m("Bicycling", c = "cardio", e = "other"))
        assertEquals(Measure.TIME, m("Chest Stretch", c = "stretching", e = "body only"))
        assertEquals(Measure.DISTANCE, m("Farmer's Walk", c = "strongman", e = "other"))
        assertEquals(Measure.WEIGHT_REPS, m("Barbell Walking Lunge"))  // "walk" alone isn't a carry
        // Found by reviewing the whole library: "hang" here is a start position, not a timed hold
        assertEquals(Measure.WEIGHT_REPS, m("Hang Clean", c = "olympic weightlifting"))
        assertEquals(Measure.WEIGHT_REPS, m("Hang Snatch - Below Knees", c = "olympic weightlifting"))
        assertEquals(Measure.PER_SIDE, m("Alternating Hang Clean", c = "olympic weightlifting", e = "kettlebells"))
        assertEquals(Measure.BODYWEIGHT, m("Push Up to Side Plank", e = "body only"))
    }

    @Test fun `previous column text`() {
        assertEquals("17.5 lb × 8", formatSet(Measure.WEIGHT_REPS, Units.lbToKg(17.5), 8, null, null))
        assertEquals("× 12", formatSet(Measure.BODYWEIGHT, null, 12, null, null))
        assertEquals("1:05", formatSet(Measure.TIME, null, null, 65, null))
        assertEquals("–", formatSet(Measure.WEIGHT_REPS, null, null, null, null))
    }
}
