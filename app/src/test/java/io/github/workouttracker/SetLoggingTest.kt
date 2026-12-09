package io.github.workouttracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetLoggingTest {

    @Test
    fun parsesDurations() {
        assertEquals(90, parseDuration("1:30", ExerciseType.DURATION))
        assertEquals(90, parseDuration("1.30", ExerciseType.DURATION))
        assertEquals(3723, parseDuration("1:02:03", ExerciseType.DISTANCE_DURATION))
        // Whole numbers: seconds for holds, minutes for cardio.
        assertEquals(60, parseDuration("60", ExerciseType.DURATION))
        assertEquals(1800, parseDuration("30", ExerciseType.DISTANCE_DURATION))
        assertNull(parseDuration("", ExerciseType.DURATION))
        assertNull(parseDuration("a:b", ExerciseType.DURATION))
    }

    @Test
    fun draftSetsBecomeLoggedSets() {
        val run = draftToLogged(DraftSet(distance = "5", time = "25:00"), ExerciseType.DISTANCE_DURATION, useLb = false)!!
        assertEquals(5000.0, run.meters, 1e-9)
        assertEquals(1500, run.seconds)
        val plank = draftToLogged(DraftSet(time = "45"), ExerciseType.DURATION, useLb = false)!!
        assertEquals(45, plank.seconds)
        val carry = draftToLogged(DraftSet(weight = "70", distance = "50"), ExerciseType.WEIGHT_DISTANCE, useLb = true)!!
        assertEquals(70 / KG_TO_LB, carry.weightKg, 1e-9)
        assertEquals(50 / M_TO_YD, carry.meters, 1e-9)
        assertNull(draftToLogged(DraftSet(weight = "50"), ExerciseType.WEIGHT_REPS, useLb = false))
        // A set from before exercise types existed (reps typed on a plank) is still saved.
        assertEquals(60, draftToLogged(DraftSet(reps = "60"), ExerciseType.DURATION, useLb = false)!!.reps)
    }

    @Test
    fun completionNeedsTheRightFields() {
        assertTrue(canComplete(DraftSet(reps = "8"), ExerciseType.REPS_ONLY))
        assertFalse(canComplete(DraftSet(weight = "20"), ExerciseType.ASSISTED_BODYWEIGHT))
        assertTrue(canComplete(DraftSet(time = "1:00"), ExerciseType.DURATION))
        assertFalse(canComplete(DraftSet(reps = "60"), ExerciseType.DURATION))
        assertTrue(canComplete(DraftSet(distance = "2.5"), ExerciseType.DISTANCE_DURATION))
        assertFalse(canComplete(DraftSet(weight = "40"), ExerciseType.WEIGHT_DISTANCE))
    }

    @Test
    fun formatsSets() {
        assertEquals("100 kg × 5", fmtSet(LoggedSet(100.0, 5), ExerciseType.WEIGHT_REPS, false))
        assertEquals("12 reps", fmtSet(LoggedSet(0.0, 12), ExerciseType.REPS_ONLY, false))
        assertEquals("+20 kg × 6", fmtSet(LoggedSet(20.0, 6), ExerciseType.WEIGHTED_BODYWEIGHT, false))
        assertEquals("−25 kg × 8", fmtSet(LoggedSet(25.0, 8), ExerciseType.ASSISTED_BODYWEIGHT, false))
        assertEquals("1:30", fmtSet(LoggedSet(0.0, 0, seconds = 90), ExerciseType.DURATION, false))
        assertEquals("5 km · 25:00", fmtSet(LoggedSet(0.0, 0, 1500, 5000.0), ExerciseType.DISTANCE_DURATION, false))
        assertEquals("40 kg · 30 m", fmtSet(LoggedSet(40.0, 0, meters = 30.0), ExerciseType.WEIGHT_DISTANCE, false))
    }

    @Test
    fun recordsPerType() {
        val runs = listOf(LoggedSet(0.0, 0, 1500, 5000.0), LoggedSet(0.0, 0, 3000, 8000.0))
        val r = records(runs, 2, ExerciseType.DISTANCE_DURATION, false).toMap()
        assertEquals("8 km", r["Longest distance"])
        assertEquals("5:00 /km", r["Fastest pace"])
        assertEquals("13 km", r["Total distance"])

        val holds = records(listOf(LoggedSet(0.0, 0, 45), LoggedSet(0.0, 0, 75)), 2, ExerciseType.DURATION, false).toMap()
        assertEquals("1:15", holds["Longest"])

        val assisted = records(listOf(LoggedSet(30.0, 8), LoggedSet(20.0, 6)), 1, ExerciseType.ASSISTED_BODYWEIGHT, false).toMap()
        assertEquals("−20 kg", assisted["Least assistance"])

        val lifts = records(listOf(LoggedSet(100.0, 5)), 1, ExerciseType.WEIGHT_REPS, false).toMap()
        assertEquals("100 kg", lifts["Heaviest"])
        assertEquals("1", lifts["Workouts"])
        // Old plank sets with no time don't crash the records.
        assertEquals("1", records(listOf(LoggedSet(0.0, 60)), 1, ExerciseType.DURATION, false).toMap()["Workouts"])
    }

    @Test
    fun searchMatchesNamesAndAliases() {
        val rdl = Exercise("romanian_deadlift", "Romanian Deadlift (Barbell)", "Hamstrings", equipment = "Barbell", aliases = listOf("RDL"))
        assertTrue(matchesQuery(rdl, "rdl"))
        assertTrue(matchesQuery(rdl, "romanian barbell"))
        assertTrue(matchesQuery(rdl, "hamstrings"))
        assertFalse(matchesQuery(rdl, "dumbbell"))
    }
}
