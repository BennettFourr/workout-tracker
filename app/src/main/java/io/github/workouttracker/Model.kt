package io.github.workouttracker

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString()

const val KG_TO_LB = 2.20462262185
const val KM_TO_MI = 0.621371192
const val M_TO_YD = 1.0936133

/** What gets logged for each set of an exercise. */
enum class ExerciseType(val key: String, val label: String) {
    WEIGHT_REPS("weight_reps", "Weight × reps"),
    REPS_ONLY("reps_only", "Bodyweight reps"),
    WEIGHTED_BODYWEIGHT("weighted_bodyweight", "Weighted bodyweight"),
    ASSISTED_BODYWEIGHT("assisted_bodyweight", "Assisted bodyweight"),
    DURATION("duration", "Duration"),
    DISTANCE_DURATION("distance_duration", "Distance & duration"),
    WEIGHT_DISTANCE("weight_distance", "Weight & distance");

    val usesWeight get() = this == WEIGHT_REPS || this == WEIGHTED_BODYWEIGHT || this == ASSISTED_BODYWEIGHT || this == WEIGHT_DISTANCE
    val usesReps get() = this == WEIGHT_REPS || this == REPS_ONLY || this == WEIGHTED_BODYWEIGHT || this == ASSISTED_BODYWEIGHT
    val usesTime get() = this == DURATION || this == DISTANCE_DURATION
    val usesDistance get() = this == DISTANCE_DURATION || this == WEIGHT_DISTANCE

    companion object {
        /** Unknown or missing types (data from older versions) are weight × reps. */
        fun of(key: String?): ExerciseType = entries.firstOrNull { it.key == key } ?: WEIGHT_REPS
    }
}

data class Exercise(
    val id: String,
    val name: String,
    /** Primary muscle group. */
    val muscle: String,
    val custom: Boolean = false,
    val secondary: List<String> = emptyList(),
    val equipment: String = "Other",
    val type: ExerciseType = ExerciseType.WEIGHT_REPS,
    val aliases: List<String> = emptyList(),
) {
    /** Lower-case text that search matches against. */
    val searchText: String by lazy {
        (listOf(name, muscle, equipmentLabel(equipment)) + aliases + secondary).joinToString(" ").lowercase()
    }
}

/**
 * A finished set. Weight is always stored in kilograms, distance in metres, time in seconds.
 * For assisted bodyweight exercises, [weightKg] is the assistance (a positive number).
 * For weighted bodyweight exercises, it is the added weight.
 */
data class LoggedSet(val weightKg: Double, val reps: Int, val seconds: Int = 0, val meters: Double = 0.0)

data class LoggedExercise(val exerciseId: String, val sets: List<LoggedSet>)

data class Workout(
    val id: String,
    val name: String,
    val start: Long,
    val end: Long,
    val exercises: List<LoggedExercise>,
) {
    /** Lifted volume: weight × reps for weight × reps exercises and the added weight of weighted bodyweight ones. */
    fun volumeKg(typeOf: (String) -> ExerciseType): Double = exercises.sumOf { e ->
        val t = typeOf(e.exerciseId)
        if (t == ExerciseType.WEIGHT_REPS || t == ExerciseType.WEIGHTED_BODYWEIGHT) e.sets.sumOf { it.weightKg * it.reps } else 0.0
    }
    val setCount: Int get() = exercises.sumOf { it.sets.size }
}

data class Routine(val id: String, val name: String, val exerciseIds: List<String>)

/** A set in the workout in progress. Text exactly as typed, in the draft's units. */
data class DraftSet(
    val weight: String = "",
    val reps: String = "",
    val done: Boolean = false,
    val time: String = "",
    val distance: String = "",
)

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
    val exercises: List<Exercise> = emptyList(),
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

/** Long distances (runs, rides) are shown in km or miles, short ones (carries) in metres or yards. */
fun distUnit(type: ExerciseType, imperial: Boolean) =
    if (type == ExerciseType.WEIGHT_DISTANCE) (if (imperial) "yd" else "m") else (if (imperial) "mi" else "km")

fun metersToDisplay(m: Double, type: ExerciseType, imperial: Boolean): Double =
    if (type == ExerciseType.WEIGHT_DISTANCE) (if (imperial) m * M_TO_YD else m)
    else (if (imperial) m / 1000 * KM_TO_MI else m / 1000)

fun displayToMeters(v: Double, type: ExerciseType, imperial: Boolean): Double =
    if (type == ExerciseType.WEIGHT_DISTANCE) (if (imperial) v / M_TO_YD else v)
    else (if (imperial) v / KM_TO_MI * 1000 else v * 1000)

fun fmtDistance(m: Double, type: ExerciseType, imperial: Boolean): String =
    fmtNum(metersToDisplay(m, type, imperial)) + " " + distUnit(type, imperial)

/** Seconds as m:ss or h:mm:ss. */
fun fmtSecs(total: Int): String {
    val s = total.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, sec) else String.format(Locale.US, "%d:%02d", m, sec)
}

/**
 * Parses "1:30", "1:02:03" or a whole number. '.' and ',' also separate minutes and seconds
 * ("1.30" is 1:30), since phone number pads have no ':' key. A whole number is seconds for a
 * [ExerciseType.DURATION] exercise (a 60 second plank) and minutes otherwise (a 30 minute run).
 */
fun parseDuration(s: String, type: ExerciseType): Int? {
    val t = s.trim().replace('.', ':').replace(',', ':')
    if (t.isEmpty()) return null
    if (':' !in t) {
        val v = t.toIntOrNull() ?: return null
        return if (type == ExerciseType.DURATION) v else v * 60
    }
    val parts = t.split(':').map { it.ifEmpty { "0" }.toIntOrNull() ?: return null }
    if (parts.size > 3) return null
    return parts.fold(0) { acc, p -> acc * 60 + p }
}

/** Epley estimated one-rep max. */
fun e1rm(set: LoggedSet): Double =
    if (set.reps <= 1) set.weightKg else set.weightKg * (1 + set.reps / 30.0)

/**
 * One set as text, for history. Values the exercise type doesn't use are still shown if
 * they were logged (for example a plank logged as reps before exercise types existed),
 * so nothing logged is ever hidden.
 */
fun fmtSet(s: LoggedSet, type: ExerciseType, useLb: Boolean, withUnit: Boolean = true): String {
    val u = if (withUnit) " " + unit(useLb) else ""
    val w = fmtWeight(s.weightKg, useLb) + u
    val parts = mutableListOf<String>()
    when (type) {
        ExerciseType.WEIGHT_REPS -> parts += "$w × ${s.reps}"
        ExerciseType.REPS_ONLY -> parts += if (s.weightKg > 0) "+$w × ${s.reps}" else "${s.reps} reps"
        ExerciseType.WEIGHTED_BODYWEIGHT -> parts += "+$w × ${s.reps}"
        ExerciseType.ASSISTED_BODYWEIGHT -> parts += "−$w × ${s.reps}"
        ExerciseType.DURATION -> {
            if (s.weightKg > 0) parts += "+$w"
            if (s.seconds > 0 || s.reps == 0) parts += fmtSecs(s.seconds)
        }
        ExerciseType.DISTANCE_DURATION -> {
            if (s.meters > 0) parts += fmtDistance(s.meters, type, useLb)
            if (s.seconds > 0) parts += fmtSecs(s.seconds)
            if (s.meters <= 0 && s.seconds <= 0 && s.reps == 0) parts += "–"
        }
        ExerciseType.WEIGHT_DISTANCE -> {
            parts += w
            if (s.meters > 0) parts += fmtDistance(s.meters, type, useLb)
        }
    }
    if (!type.usesReps && s.reps > 0) parts += "${s.reps} reps"
    if (!type.usesTime && s.seconds > 0) parts += fmtSecs(s.seconds)
    if (!type.usesDistance && s.meters > 0) parts += fmtDistance(s.meters, ExerciseType.DISTANCE_DURATION, useLb)
    return parts.joinToString(" · ")
}

/** Ranks sets of one exercise, to mark the best set of a workout. Higher is better. */
fun setScore(s: LoggedSet, type: ExerciseType): Double = when (type) {
    ExerciseType.WEIGHT_REPS, ExerciseType.WEIGHTED_BODYWEIGHT -> e1rm(s)
    ExerciseType.REPS_ONLY -> s.reps.toDouble()
    ExerciseType.ASSISTED_BODYWEIGHT -> s.reps * 1000.0 - s.weightKg
    ExerciseType.DURATION -> s.seconds.toDouble()
    ExerciseType.DISTANCE_DURATION -> s.meters
    ExerciseType.WEIGHT_DISTANCE -> s.weightKg * s.meters
}

/** Turns a draft set into a logged set, or null if it doesn't hold anything to save. */
fun draftToLogged(s: DraftSet, type: ExerciseType, useLb: Boolean): LoggedSet? {
    val reps = s.reps.trim().toIntOrNull()
    val secs = parseDuration(s.time, type) ?: 0
    val meters = parseNum(s.distance)?.let { displayToMeters(it, type, useLb) } ?: 0.0
    if (reps == null && secs <= 0 && meters <= 0) return null
    return LoggedSet(displayToKg(parseNum(s.weight) ?: 0.0, useLb), reps ?: 0, secs, meters)
}

/** Text for a draft set from a logged one, used to repeat a workout or prefill from last time. */
fun loggedToDraft(s: LoggedSet, type: ExerciseType, useLb: Boolean) = DraftSet(
    weight = if (s.weightKg > 0 || type == ExerciseType.WEIGHT_REPS) fmtWeight(s.weightKg, useLb) else "",
    reps = if (s.reps > 0 || type.usesReps) s.reps.toString() else "",
    time = if (s.seconds > 0) fmtSecs(s.seconds) else "",
    distance = if (s.meters > 0) fmtNum(metersToDisplay(s.meters, type, useLb)) else "",
)

/** Whether a set has what its type needs before it can be ticked off. */
fun canComplete(s: DraftSet, type: ExerciseType): Boolean = when (type) {
    ExerciseType.DURATION -> (parseDuration(s.time, type) ?: 0) > 0
    ExerciseType.DISTANCE_DURATION -> (parseNum(s.distance) ?: 0.0) > 0 || (parseDuration(s.time, type) ?: 0) > 0
    ExerciseType.WEIGHT_DISTANCE -> (parseNum(s.distance) ?: 0.0) > 0
    else -> s.reps.trim().toIntOrNull() != null
}

// ---------- Records ----------

/** Seconds per km (or per mile) for a set with both distance and time, else null. */
fun paceSecs(s: LoggedSet, imperial: Boolean): Double? {
    if (s.meters <= 0 || s.seconds <= 0) return null
    val perUnit = if (imperial) 1609.344 else 1000.0
    return s.seconds / (s.meters / perUnit)
}

/**
 * Personal records for one exercise, as label to value, from all its logged sets.
 * [sessions] is the number of workouts the sets come from.
 */
fun records(sets: List<LoggedSet>, sessions: Int, type: ExerciseType, useLb: Boolean): List<Pair<String, String>> {
    if (sets.isEmpty()) return emptyList()
    val u = unit(useLb)
    fun w(kg: Double) = "${fmtWeight(kg, useLb)} $u"
    val out = mutableListOf<Pair<String, String>>()
    val weighted = sets.filter { it.weightKg > 0 }
    when (type) {
        ExerciseType.WEIGHT_REPS -> {
            out += "Heaviest" to w(sets.maxOf { it.weightKg })
            out += "Est. 1 rep max" to "${fmtNum(Math.round(kgToDisplay(sets.maxOf { e1rm(it) }, useLb) * 2) / 2.0)} $u"
            val best = sets.maxBy { it.weightKg * it.reps }
            out += "Best set" to "${fmtWeight(best.weightKg, useLb)} × ${best.reps}"
            out += "Most reps" to "${sets.maxOf { it.reps }}"
        }
        ExerciseType.WEIGHTED_BODYWEIGHT -> {
            out += "Heaviest added" to "+" + w(sets.maxOf { it.weightKg })
            val best = sets.maxBy { e1rm(it) }
            out += "Best set" to "+${fmtWeight(best.weightKg, useLb)} × ${best.reps}"
            out += "Most reps" to "${sets.maxOf { it.reps }}"
        }
        ExerciseType.ASSISTED_BODYWEIGHT -> {
            val withReps = sets.filter { it.reps > 0 }.ifEmpty { sets }
            out += "Least assistance" to "−" + w(withReps.minOf { it.weightKg })
            val best = sets.maxBy { setScore(it, type) }
            out += "Best set" to "−${fmtWeight(best.weightKg, useLb)} × ${best.reps}"
            out += "Most reps" to "${sets.maxOf { it.reps }}"
        }
        ExerciseType.REPS_ONLY -> {
            out += "Most reps" to "${sets.maxOf { it.reps }}"
            out += "Total reps" to "${sets.sumOf { it.reps }}"
            if (weighted.isNotEmpty()) out += "Heaviest added" to "+" + w(weighted.maxOf { it.weightKg })
        }
        ExerciseType.DURATION -> {
            val timed = sets.filter { it.seconds > 0 }
            if (timed.isNotEmpty()) {
                out += "Longest" to fmtSecs(timed.maxOf { it.seconds })
                out += "Total time" to fmtSecs(timed.sumOf { it.seconds })
            }
            if (weighted.isNotEmpty()) out += "Heaviest added" to "+" + w(weighted.maxOf { it.weightKg })
        }
        ExerciseType.DISTANCE_DURATION -> {
            val dist = sets.filter { it.meters > 0 }
            val timed = sets.filter { it.seconds > 0 }
            if (dist.isNotEmpty()) out += "Longest distance" to fmtDistance(dist.maxOf { it.meters }, type, useLb)
            if (timed.isNotEmpty()) out += "Longest time" to fmtSecs(timed.maxOf { it.seconds })
            sets.mapNotNull { paceSecs(it, useLb) }.minOrNull()?.let {
                out += "Fastest pace" to "${fmtSecs(Math.round(it).toInt())} /${if (useLb) "mi" else "km"}"
            }
            if (dist.isNotEmpty()) out += "Total distance" to fmtDistance(dist.sumOf { it.meters }, type, useLb)
        }
        ExerciseType.WEIGHT_DISTANCE -> {
            out += "Heaviest" to w(sets.maxOf { it.weightKg })
            val dist = sets.filter { it.meters > 0 }
            if (dist.isNotEmpty()) {
                out += "Longest distance" to fmtDistance(dist.maxOf { it.meters }, type, useLb)
                val best = dist.maxBy { it.weightKg * it.meters }
                out += "Best set" to "${w(best.weightKg)} · ${fmtDistance(best.meters, type, useLb)}"
            }
        }
    }
    out += "Workouts" to "$sessions"
    return out
}

/** What the progress chart shows for each workout: its title and the value for one workout's sets. */
fun chartMetric(type: ExerciseType, useLb: Boolean): Pair<String, (List<LoggedSet>) -> Double> = when (type) {
    ExerciseType.WEIGHT_REPS -> "Estimated 1 rep max (${unit(useLb)})" to { s -> kgToDisplay(s.maxOf { e1rm(it) }, useLb) }
    ExerciseType.WEIGHTED_BODYWEIGHT -> "Heaviest added weight (${unit(useLb)})" to { s -> kgToDisplay(s.maxOf { it.weightKg }, useLb) }
    ExerciseType.REPS_ONLY, ExerciseType.ASSISTED_BODYWEIGHT -> "Most reps in a set" to { s -> s.maxOf { it.reps }.toDouble() }
    ExerciseType.DURATION -> "Longest hold (seconds)" to { s -> s.maxOf { it.seconds }.toDouble() }
    ExerciseType.DISTANCE_DURATION -> "Distance per workout (${distUnit(type, useLb)})" to { s -> metersToDisplay(s.sumOf { it.meters }, type, useLb) }
    ExerciseType.WEIGHT_DISTANCE -> "Heaviest (${unit(useLb)})" to { s -> kgToDisplay(s.maxOf { it.weightKg }, useLb) }
}

// ---------- Exercise library ----------

/** Display name for an equipment value. */
fun equipmentLabel(e: String) = if (e == "None") "Bodyweight" else e

/** Parses the bundled exercises.json asset. */
fun parseLibrary(text: String): List<Exercise> =
    JSONObject(text).getJSONArray("exercises").objs().map {
        Exercise(
            id = it.getString("id"),
            name = it.getString("name"),
            muscle = it.getString("primary"),
            secondary = it.optJSONArray("secondary")?.strings() ?: emptyList(),
            equipment = it.optString("equipment", "Other"),
            type = ExerciseType.of(it.optString("type")),
            aliases = it.optJSONArray("aliases")?.strings() ?: emptyList(),
        )
    }

/**
 * Combines the exercises stored in the data file with the built-in library.
 * Built-in IDs get the library's current definition (so v0.1.0's "bench_press" becomes
 * "Bench Press (Barbell)" but keeps its ID, and every logged set still points at it).
 * Custom exercises, and any stored exercise the library doesn't know, are kept as they are.
 * Built-ins missing from the file are added.
 */
fun mergeExercises(stored: List<Exercise>, builtins: List<Exercise>): List<Exercise> {
    val builtinIds = builtins.mapTo(HashSet()) { it.id }
    return builtins + stored.filter { it.id !in builtinIds }
}

/** All words of the query must appear in the exercise's name, aliases, muscles or equipment. */
fun matchesQuery(ex: Exercise, query: String): Boolean {
    val words = query.lowercase().split(' ', '-', '(', ')', ',').filter { it.isNotBlank() }
    return words.all { ex.searchText.contains(it) }
}

// ---------- JSON ----------

private fun JSONArray.objs(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }

fun AppData.toJson(): JSONObject = JSONObject().apply {
    put("format", "workout-tracker")
    put("version", 2)
    put("exercises", JSONArray(exercises.map {
        JSONObject().put("id", it.id).put("name", it.name).put("muscle", it.muscle).put("custom", it.custom)
            .put("secondary", JSONArray(it.secondary)).put("equipment", it.equipment).put("type", it.type.key)
            .put("aliases", JSONArray(it.aliases))
    }))
    put("workouts", JSONArray(workouts.map { w ->
        JSONObject().put("id", w.id).put("name", w.name).put("start", w.start).put("end", w.end)
            .put("exercises", JSONArray(w.exercises.map { e ->
                JSONObject().put("exerciseId", e.exerciseId).put("sets", JSONArray(e.sets.map { s ->
                    JSONObject().put("weightKg", s.weightKg).put("reps", s.reps).apply {
                        if (s.seconds != 0) put("seconds", s.seconds)
                        if (s.meters != 0.0) put("meters", s.meters)
                    }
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
                        .put("time", s.time).put("distance", s.distance)
                }))
            })))
    }
}

/**
 * Reads a data file or backup, from any version. Throws if the JSON is not a Workout Tracker backup.
 * Fields added after v0.1.0 are optional: exercises without a type are weight × reps.
 * The built-in library is merged in (see [mergeExercises]).
 */
fun parseAppData(o: JSONObject, builtins: List<Exercise>): AppData {
    // "ironlog" is the format name used by the earliest builds.
    require(o.optString("format") in setOf("workout-tracker", "ironlog")) { "Not a Workout Tracker backup file" }
    val stored = o.getJSONArray("exercises").objs().map {
        Exercise(
            id = it.getString("id"),
            name = it.getString("name"),
            muscle = it.optString("muscle", "Other"),
            custom = it.optBoolean("custom"),
            secondary = it.optJSONArray("secondary")?.strings() ?: emptyList(),
            equipment = it.optString("equipment", "Other"),
            type = ExerciseType.of(it.optString("type")),
            aliases = it.optJSONArray("aliases")?.strings() ?: emptyList(),
        )
    }
    val workouts = o.getJSONArray("workouts").objs().map { w ->
        Workout(
            w.getString("id"), w.getString("name"), w.getLong("start"), w.getLong("end"),
            w.getJSONArray("exercises").objs().map { e ->
                LoggedExercise(e.getString("exerciseId"), e.getJSONArray("sets").objs().map { s ->
                    LoggedSet(s.optDouble("weightKg", 0.0), s.optInt("reps", 0), s.optInt("seconds", 0), s.optDouble("meters", 0.0))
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
                    DraftSet(st.optString("weight"), st.optString("reps"), st.optBoolean("done"), st.optString("time"), st.optString("distance"))
                })
            },
            d.optBoolean("useLb"), d.optLong("restEndsAt"), d.optLong("restTotalMs"),
        )
    }
    return AppData(mergeExercises(stored, builtins), workouts, routines, settings, draft)
}
