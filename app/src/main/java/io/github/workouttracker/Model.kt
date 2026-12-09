package io.github.workouttracker

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

const val KG_TO_LB = 2.20462262185

data class Exercise(val id: String, val name: String, val muscle: String, val custom: Boolean = false)

/** A finished set. Weight is always stored in kilograms. */
data class LoggedSet(val weightKg: Double, val reps: Int)

data class LoggedExercise(val exerciseId: String, val sets: List<LoggedSet>)

data class Workout(
    val id: String,
    val name: String,
    val start: Long,
    val end: Long,
    val exercises: List<LoggedExercise>,
) {
    val volumeKg: Double get() = exercises.sumOf { e -> e.sets.sumOf { it.weightKg * it.reps } }
    val setCount: Int get() = exercises.sumOf { it.sets.size }
}

data class Routine(val id: String, val name: String, val exerciseIds: List<String>)

/** A set in the workout in progress. Text exactly as typed, in the draft's unit. */
data class DraftSet(val weight: String = "", val reps: String = "", val done: Boolean = false)

data class DraftExercise(val exerciseId: String, val sets: List<DraftSet>)

data class Draft(
    val name: String,
    val start: Long,
    val exercises: List<DraftExercise>,
    val useLb: Boolean,
    val restEndsAt: Long = 0,
    val restTotalMs: Long = 0,
)

data class Settings(val useLb: Boolean = false, val restSeconds: Int = 90)

data class AppData(
    val exercises: List<Exercise> = defaultExercises(),
    val workouts: List<Workout> = emptyList(),
    val routines: List<Routine> = emptyList(),
    val settings: Settings = Settings(),
    val draft: Draft? = null,
)

// ---------- Numbers ----------

fun fmtNum(v: Double): String {
    val s = String.format(Locale.US, "%.2f", v)
    return s.trimEnd('0').trimEnd('.')
}

fun kgToDisplay(kg: Double, useLb: Boolean) = if (useLb) kg * KG_TO_LB else kg
fun displayToKg(v: Double, useLb: Boolean) = if (useLb) v / KG_TO_LB else v
fun unit(useLb: Boolean) = if (useLb) "lb" else "kg"
fun fmtWeight(kg: Double, useLb: Boolean) = fmtNum(kgToDisplay(kg, useLb))
fun parseNum(s: String): Double? = s.replace(',', '.').toDoubleOrNull()

/** Epley estimated one-rep max. */
fun e1rm(set: LoggedSet): Double =
    if (set.reps <= 1) set.weightKg else set.weightKg * (1 + set.reps / 30.0)

// ---------- JSON ----------

private fun JSONArray.objs(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }

fun AppData.toJson(): JSONObject = JSONObject().apply {
    put("format", "workout-tracker")
    put("version", 1)
    put("exercises", JSONArray(exercises.map {
        JSONObject().put("id", it.id).put("name", it.name).put("muscle", it.muscle).put("custom", it.custom)
    }))
    put("workouts", JSONArray(workouts.map { w ->
        JSONObject().put("id", w.id).put("name", w.name).put("start", w.start).put("end", w.end)
            .put("exercises", JSONArray(w.exercises.map { e ->
                JSONObject().put("exerciseId", e.exerciseId).put("sets", JSONArray(e.sets.map { s ->
                    JSONObject().put("weightKg", s.weightKg).put("reps", s.reps)
                }))
            }))
    }))
    put("routines", JSONArray(routines.map { r ->
        JSONObject().put("id", r.id).put("name", r.name).put("exerciseIds", JSONArray(r.exerciseIds))
    }))
    put("settings", JSONObject().put("useLb", settings.useLb).put("restSeconds", settings.restSeconds))
    draft?.let { d ->
        put("draft", JSONObject().put("name", d.name).put("start", d.start).put("useLb", d.useLb)
            .put("restEndsAt", d.restEndsAt).put("restTotalMs", d.restTotalMs)
            .put("exercises", JSONArray(d.exercises.map { e ->
                JSONObject().put("exerciseId", e.exerciseId).put("sets", JSONArray(e.sets.map { s ->
                    JSONObject().put("weight", s.weight).put("reps", s.reps).put("done", s.done)
                }))
            })))
    }
}

/** Throws if the JSON is not a Workout Tracker backup. */
fun parseAppData(o: JSONObject): AppData {
    // "ironlog" is the format name used by the earliest builds.
    require(o.optString("format") in setOf("workout-tracker", "ironlog")) { "Not a Workout Tracker backup file" }
    val exercises = o.getJSONArray("exercises").objs().map {
        Exercise(it.getString("id"), it.getString("name"), it.optString("muscle", "Other"), it.optBoolean("custom"))
    }
    val workouts = o.getJSONArray("workouts").objs().map { w ->
        Workout(
            w.getString("id"), w.getString("name"), w.getLong("start"), w.getLong("end"),
            w.getJSONArray("exercises").objs().map { e ->
                LoggedExercise(e.getString("exerciseId"), e.getJSONArray("sets").objs().map { s ->
                    LoggedSet(s.getDouble("weightKg"), s.getInt("reps"))
                })
            },
        )
    }.sortedByDescending { it.start }
    val routines = o.getJSONArray("routines").objs().map { r ->
        Routine(r.getString("id"), r.getString("name"), r.getJSONArray("exerciseIds").strings())
    }
    val s = o.optJSONObject("settings")
    val settings = Settings(s?.optBoolean("useLb") ?: false, s?.optInt("restSeconds", 90) ?: 90)
    val draft = o.optJSONObject("draft")?.let { d ->
        Draft(
            d.getString("name"), d.getLong("start"),
            d.getJSONArray("exercises").objs().map { e ->
                DraftExercise(e.getString("exerciseId"), e.getJSONArray("sets").objs().map { st ->
                    DraftSet(st.optString("weight"), st.optString("reps"), st.optBoolean("done"))
                })
            },
            d.optBoolean("useLb"), d.optLong("restEndsAt"), d.optLong("restTotalMs"),
        )
    }
    return AppData(exercises, workouts, routines, settings, draft)
}

// ---------- Built-in exercises ----------

fun defaultExercises(): List<Exercise> = listOf(
    "Chest" to listOf("Bench Press", "Incline Bench Press", "Dumbbell Bench Press", "Incline Dumbbell Press", "Chest Fly", "Cable Crossover", "Push-up", "Dip"),
    "Back" to listOf("Deadlift", "Pull-up", "Chin-up", "Lat Pulldown", "Barbell Row", "Dumbbell Row", "Seated Cable Row", "T-Bar Row", "Face Pull"),
    "Legs" to listOf("Squat", "Front Squat", "Leg Press", "Romanian Deadlift", "Bulgarian Split Squat", "Lunge", "Leg Extension", "Leg Curl", "Hip Thrust", "Calf Raise"),
    "Shoulders" to listOf("Overhead Press", "Dumbbell Shoulder Press", "Lateral Raise", "Rear Delt Fly", "Shrug"),
    "Arms" to listOf("Barbell Curl", "Dumbbell Curl", "Hammer Curl", "Preacher Curl", "Tricep Pushdown", "Skull Crusher", "Overhead Tricep Extension", "Close-Grip Bench Press"),
    "Core" to listOf("Plank", "Hanging Leg Raise", "Cable Crunch", "Ab Wheel Rollout", "Russian Twist"),
).flatMap { (muscle, names) ->
    names.map { Exercise(it.lowercase().replace(Regex("[^a-z0-9]+"), "_"), it, muscle) }
}
