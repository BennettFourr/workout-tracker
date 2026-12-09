package io.github.workouttracker

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/** All app state, kept in one JSON file in the app's private storage. */
object Store {
    var data by mutableStateOf(AppData())
        private set

    /** The bundled exercise library (assets/exercises.json). */
    var library: List<Exercise> = emptyList()
        private set

    private var file: File? = null
    private val pending = Channel<AppData>(Channel.CONFLATED)

    fun init(context: Context) {
        if (file != null) return
        library = context.assets.open("exercises.json").use { parseLibrary(it.readBytes().decodeToString()) }
        data = AppData(exercises = library)
        val f = File(context.filesDir, "workouts.json")
        // Earliest builds used a different file name.
        val legacy = File(context.filesDir, "ironlog.json")
        if (!f.exists() && legacy.exists()) legacy.renameTo(f)
        file = f
        if (f.exists()) {
            try {
                data = parseAppData(JSONObject(f.readText()), library)
            } catch (e: Exception) {
                Log.e("WorkoutTracker", "Could not read data file; keeping a copy", e)
                f.copyTo(File(context.filesDir, "workouts-corrupt-${System.currentTimeMillis()}.json"))
            }
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            for (snapshot in pending) {
                val tmp = File(f.parentFile, "workouts.json.tmp")
                tmp.writeText(snapshot.toJson().toString())
                tmp.renameTo(f)
            }
        }
    }

    fun update(change: (AppData) -> AppData) {
        data = change(data)
        pending.trySend(data)
    }

    fun replaceAll(newData: AppData) = update { newData }

    private var indexedList: List<Exercise>? = null
    private var index: Map<String, Exercise> = emptyMap()

    fun exercise(id: String): Exercise {
        val list = data.exercises
        if (list !== indexedList) {
            index = list.associateBy { it.id }
            indexedList = list
        }
        return index[id] ?: Exercise(id, "Unknown exercise", "Other")
    }

    fun typeOf(id: String): ExerciseType = exercise(id).type

    fun volumeKg(w: Workout): Double = w.volumeKg(::typeOf)

    /** Sets from the most recent finished workout containing this exercise. */
    fun lastSets(exerciseId: String): List<LoggedSet>? =
        data.workouts.firstNotNullOfOrNull { w -> w.exercises.firstOrNull { it.exerciseId == exerciseId }?.sets }

    fun addExercise(name: String, muscle: String, equipment: String, type: ExerciseType): Exercise {
        val ex = Exercise("custom_" + newId(), name.trim(), muscle, custom = true, equipment = equipment, type = type)
        update { it.copy(exercises = it.exercises + ex) }
        return ex
    }

    fun isExerciseUsed(id: String) =
        data.workouts.any { w -> w.exercises.any { it.exerciseId == id } } ||
            data.routines.any { id in it.exerciseIds } ||
            data.draft?.exercises?.any { it.exerciseId == id } == true

    // ---------- Workout in progress ----------

    fun blankSets(exerciseId: String): List<DraftSet> =
        List((lastSets(exerciseId)?.size ?: 3).coerceIn(1, 10)) { DraftSet() }

    fun startWorkout(name: String, exercises: List<DraftExercise>) = update {
        it.copy(draft = Draft(name, System.currentTimeMillis(), exercises, it.settings.useLb))
    }

    fun startFromRoutine(r: Routine) =
        startWorkout(r.name, r.exerciseIds.map { DraftExercise(it, blankSets(it)) })

    fun startFromWorkout(w: Workout) {
        val lb = data.settings.useLb
        startWorkout(w.name, w.exercises.map { e ->
            val t = typeOf(e.exerciseId)
            DraftExercise(e.exerciseId, e.sets.map { loggedToDraft(it, t, lb) })
        })
    }

    fun editDraft(change: (Draft) -> Draft) = update { d -> d.copy(draft = d.draft?.let(change)) }

    fun discardDraft() = update { it.copy(draft = null) }

    /** Saves completed sets as a workout. Returns false if no set was completed. */
    fun finishDraft(): Boolean {
        val d = data.draft ?: return false
        val exercises = d.exercises.mapNotNull { de ->
            val type = typeOf(de.exerciseId)
            val sets = de.sets.filter { it.done }.mapNotNull { s -> draftToLogged(s, type, d.useLb) }
            if (sets.isEmpty()) null else LoggedExercise(de.exerciseId, sets)
        }
        if (exercises.isEmpty()) return false
        val w = Workout(newId(), d.name.ifBlank { "Workout" }, d.start, System.currentTimeMillis(), exercises)
        update { it.copy(workouts = (listOf(w) + it.workouts).sortedByDescending { x -> x.start }, draft = null) }
        return true
    }
}
