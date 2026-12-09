package io.github.workouttracker

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class MigrationTest {

    private val library: List<Exercise> by lazy { parseLibrary(File("src/main/assets/exercises.json").readText()) }
    private val byId by lazy { library.associateBy { it.id } }

    /** The 45 built-in exercises of v0.1.0, generated exactly as that version did. */
    private val v010Exercises: List<Pair<String, String>> = listOf(
        "Chest" to listOf("Bench Press", "Incline Bench Press", "Dumbbell Bench Press", "Incline Dumbbell Press", "Chest Fly", "Cable Crossover", "Push-up", "Dip"),
        "Back" to listOf("Deadlift", "Pull-up", "Chin-up", "Lat Pulldown", "Barbell Row", "Dumbbell Row", "Seated Cable Row", "T-Bar Row", "Face Pull"),
        "Legs" to listOf("Squat", "Front Squat", "Leg Press", "Romanian Deadlift", "Bulgarian Split Squat", "Lunge", "Leg Extension", "Leg Curl", "Hip Thrust", "Calf Raise"),
        "Shoulders" to listOf("Overhead Press", "Dumbbell Shoulder Press", "Lateral Raise", "Rear Delt Fly", "Shrug"),
        "Arms" to listOf("Barbell Curl", "Dumbbell Curl", "Hammer Curl", "Preacher Curl", "Tricep Pushdown", "Skull Crusher", "Overhead Tricep Extension", "Close-Grip Bench Press"),
        "Core" to listOf("Plank", "Hanging Leg Raise", "Cable Crunch", "Ab Wheel Rollout", "Russian Twist"),
    ).flatMap { (muscle, names) -> names.map { it.lowercase().replace(Regex("[^a-z0-9]+"), "_") to muscle } }

    /** A data file as v0.1.0 wrote it: no types, equipment or time/distance fields. */
    private fun v010File(format: String = "workout-tracker"): JSONObject {
        val exercises = v010Exercises.joinToString(",") { (id, muscle) ->
            """{"id":"$id","name":"old name $id","muscle":"$muscle","custom":false}"""
        } + """,{"id":"custom_abc","name":"Sandbag Shoulder","muscle":"Shoulders","custom":true}"""
        return JSONObject(
            """
            {"format":"$format","version":1,
             "exercises":[$exercises],
             "workouts":[
               {"id":"w1","name":"Push","start":1000,"end":5000,"exercises":[
                 {"exerciseId":"bench_press","sets":[{"weightKg":100.0,"reps":5},{"weightKg":102.5,"reps":3}]},
                 {"exerciseId":"plank","sets":[{"weightKg":0.0,"reps":60}]},
                 {"exerciseId":"pull_up","sets":[{"weightKg":10.0,"reps":8}]},
                 {"exerciseId":"custom_abc","sets":[{"weightKg":40.0,"reps":10}]}]},
               {"id":"w2","name":"Legs","start":9000,"end":12000,"exercises":[
                 {"exerciseId":"squat","sets":[{"weightKg":140.0,"reps":5}]}]}],
             "routines":[{"id":"r1","name":"Push day","exerciseIds":["bench_press","dip","custom_abc"]}],
             "settings":{"useLb":true,"restSeconds":120},
             "draft":{"name":"In progress","start":20000,"useLb":true,"restEndsAt":0,"restTotalMs":0,"exercises":[
               {"exerciseId":"overhead_press","sets":[{"weight":"95","reps":"5","done":true},{"weight":"","reps":"","done":false}]}]}}
            """.trimIndent(),
        )
    }

    @Test
    fun libraryIsValid() {
        assertTrue("expected several hundred exercises, got ${library.size}", library.size >= 400)
        assertEquals("duplicate ids", library.size, byId.size)
        assertEquals("duplicate names", library.size, library.map { it.name.lowercase() }.toSet().size)
        // Every type in the file is one the app knows (an unknown key would silently become weight × reps).
        val raw = JSONObject(File("src/main/assets/exercises.json").readText()).getJSONArray("exercises")
        val keys = ExerciseType.entries.map { it.key }.toSet()
        for (i in 0 until raw.length()) assertTrue(raw.getJSONObject(i).getString("type") in keys)
        // All seven types are used.
        assertEquals(ExerciseType.entries.toSet(), library.map { it.type }.toSet())
        assertTrue(library.none { it.custom })
    }

    @Test
    fun everyOldIdStillExists() {
        assertEquals(45, v010Exercises.size)
        for ((id, _) in v010Exercises) assertNotNull("v0.1.0 id $id missing from library", byId[id])
        assertEquals("Bench Press (Barbell)", byId.getValue("bench_press").name)
        assertEquals("Squat (Barbell)", byId.getValue("squat").name)
        assertEquals(ExerciseType.DURATION, byId.getValue("plank").type)
        assertEquals(ExerciseType.REPS_ONLY, byId.getValue("pull_up").type)
        // Old names still find the exercise.
        assertTrue(matchesQuery(byId.getValue("barbell_row"), "Barbell Row"))
        assertTrue(matchesQuery(byId.getValue("skull_crusher"), "skull crusher"))
    }

    @Test
    fun oldDataFileLoadsWithNothingOrphaned() {
        val data = parseAppData(v010File(), library)
        val ids = data.exercises.associateBy { it.id }

        // Library plus the one custom exercise; built-ins take the library's definition.
        assertEquals(library.size + 1, data.exercises.size)
        assertEquals("Bench Press (Barbell)", ids.getValue("bench_press").name)

        // Custom exercise kept, missing fields defaulted.
        val custom = ids.getValue("custom_abc")
        assertEquals("Sandbag Shoulder", custom.name)
        assertTrue(custom.custom)
        assertEquals(ExerciseType.WEIGHT_REPS, custom.type)
        assertEquals("Other", custom.equipment)

        // Every exercise referenced anywhere resolves.
        val referenced = data.workouts.flatMap { w -> w.exercises.map { it.exerciseId } } +
            data.routines.flatMap { it.exerciseIds } + data.draft!!.exercises.map { it.exerciseId }
        for (id in referenced) assertNotNull("orphaned $id", ids[id])

        // History intact, newest first.
        assertEquals(listOf("w2", "w1"), data.workouts.map { it.id })
        val bench = data.workouts[1].exercises.first { it.exerciseId == "bench_press" }
        assertEquals(listOf(LoggedSet(100.0, 5), LoggedSet(102.5, 3)), bench.sets)
        assertEquals(listOf("bench_press", "dip", "custom_abc"), data.routines.single().exerciseIds)
        assertEquals(Settings(useLb = true, restSeconds = 120), data.settings)

        // Workout in progress intact.
        val d = data.draft!!
        assertEquals("In progress", d.name)
        assertEquals(DraftSet("95", "5", true), d.exercises.single().sets[0])
        assertEquals(DraftSet(), d.exercises.single().sets[1])
    }

    @Test
    fun earliestFormatNameAndMissingSectionsLoad() {
        val o = v010File(format = "ironlog")
        o.remove("settings")
        o.remove("draft")
        val data = parseAppData(o, library)
        assertEquals(Settings(), data.settings)
        assertNull(data.draft)
        assertEquals(2, data.workouts.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOtherJson() {
        parseAppData(JSONObject("""{"format":"something-else","exercises":[]}"""), library)
    }

    @Test
    fun oldValuesAreNeverHidden() {
        val data = parseAppData(v010File(), library)
        val w1 = data.workouts.first { it.id == "w1" }
        // A plank logged as 60 "reps" before exercise types existed still shows them.
        val plank = w1.exercises.first { it.exerciseId == "plank" }.sets.single()
        assertEquals("60 reps", fmtSet(plank, ExerciseType.DURATION, useLb = false))
        // A pull-up logged with weight shows it as added weight.
        val pull = w1.exercises.first { it.exerciseId == "pull_up" }.sets.single()
        assertEquals("+10 kg × 8", fmtSet(pull, ExerciseType.REPS_ONLY, useLb = false))
    }

    @Test
    fun savedDataRoundTrips() {
        val data = parseAppData(v010File(), library)
        val withNewSets = data.copy(
            workouts = listOf(
                Workout("w3", "Cardio", 30000, 40000, listOf(
                    LoggedExercise("running", listOf(LoggedSet(0.0, 0, seconds = 1800, meters = 5000.0))),
                    LoggedExercise("plank", listOf(LoggedSet(0.0, 0, seconds = 90))),
                    LoggedExercise("farmers_walk", listOf(LoggedSet(32.0, 0, meters = 40.0))),
                    LoggedExercise("pull_up_assisted", listOf(LoggedSet(20.0, 8))),
                )),
            ) + data.workouts,
            draft = data.draft!!.copy(exercises = data.draft.exercises + DraftExercise("running", listOf(DraftSet(time = "30:00", distance = "5", done = true)))),
        )
        val again = parseAppData(JSONObject(withNewSets.toJson().toString()), library)
        assertEquals(withNewSets.workouts, again.workouts)
        assertEquals(withNewSets.routines, again.routines)
        assertEquals(withNewSets.draft, again.draft)
        assertEquals(withNewSets.exercises, again.exercises)
        assertEquals(withNewSets.settings, again.settings)
    }

    @Test
    fun unknownStoredExercisesAndTypesAreKept() {
        val o = v010File()
        o.getJSONArray("exercises").put(JSONObject("""{"id":"retired_builtin","name":"Old Thing","muscle":"Back","custom":false,"type":"from_the_future"}"""))
        val data = parseAppData(o, library)
        val ex = data.exercises.single { it.id == "retired_builtin" }
        assertEquals(ExerciseType.WEIGHT_REPS, ex.type)
        assertFalse(ex.custom)
    }

    @Test
    fun mergeAddsMissingBuiltinsAndKeepsCustom() {
        val custom = Exercise("custom_x", "Mine", "Chest", custom = true)
        val stale = byId.getValue("bench_press").copy(name = "Bench Press")
        val merged = mergeExercises(listOf(stale, custom), library)
        assertEquals(library.size + 1, merged.size)
        assertEquals("Bench Press (Barbell)", merged.single { it.id == "bench_press" }.name)
        assertTrue(custom in merged)
    }

    @Test
    fun volumeCountsOnlyLiftedWeight() {
        val w = Workout("w", "x", 0, 1, listOf(
            LoggedExercise("bench_press", listOf(LoggedSet(100.0, 5))),
            LoggedExercise("pull_up_assisted", listOf(LoggedSet(20.0, 8))),
            LoggedExercise("pull_up_weighted", listOf(LoggedSet(10.0, 5))),
            LoggedExercise("farmers_walk", listOf(LoggedSet(30.0, 0, meters = 40.0))),
        ))
        assertEquals(550.0, w.volumeKg { byId[it]?.type ?: ExerciseType.WEIGHT_REPS }, 1e-9)
    }
}
