package io.github.workouttracker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Muscle groups in the order they're offered. Others (from older custom exercises) go at the end. */
val muscleOrder = listOf(
    "Chest", "Shoulders", "Triceps", "Biceps", "Forearms", "Lats", "Upper Back", "Lower Back", "Traps", "Neck",
    "Abdominals", "Quadriceps", "Hamstrings", "Glutes", "Calves", "Abductors", "Adductors", "Full Body", "Cardio", "Other",
)

val equipmentOrder = listOf(
    "Barbell", "Dumbbell", "Kettlebell", "Machine", "Cable", "Smith Machine", "Plate",
    "Resistance Band", "Suspension Band", "None", "Other",
)

private fun <T> orderedBy(values: Collection<T>, order: List<T>): List<T> =
    values.distinct().sortedWith(compareBy({ order.indexOf(it).let { i -> if (i < 0) Int.MAX_VALUE else i } }, { it.toString() }))

class ExerciseFilterState(query: String = "", muscle: String? = null, equipment: String? = null) {
    var query by mutableStateOf(query)
    var muscle by mutableStateOf(muscle)
    var equipment by mutableStateOf(equipment)
}

/** Search and filters, kept across rotation and tab switches. */
@Composable
fun rememberExerciseFilters(): ExerciseFilterState = rememberSaveable(
    saver = listSaver(
        save = { listOf(it.query, it.muscle ?: "", it.equipment ?: "") },
        restore = { ExerciseFilterState(it[0], it[1].ifEmpty { null }, it[2].ifEmpty { null }) },
    ),
) { ExerciseFilterState() }

/** The exercises matching the search and filters. Recomputed only when one of them changes. */
@Composable
fun filteredExercises(state: ExerciseFilterState, sortByMuscle: Boolean): List<Exercise> {
    val all = Store.data.exercises
    val q = state.query.trim()
    return remember(all, q, state.muscle, state.equipment, sortByMuscle) {
        val list = all.filter {
            (state.muscle == null || it.muscle == state.muscle) &&
                (state.equipment == null || it.equipment == state.equipment) &&
                (q.isEmpty() || matchesQuery(it, q))
        }
        when {
            sortByMuscle -> list.sortedWith(compareBy({ muscleOrder.indexOf(it.muscle).let { i -> if (i < 0) 99 else i } }, { it.muscle }, { it.name.lowercase() }))
            // Names that start with the search come first.
            q.isNotEmpty() -> list.sortedWith(compareBy({ !it.name.startsWith(q, ignoreCase = true) }, { it.name.lowercase() }))
            else -> list.sortedBy { it.name.lowercase() }
        }
    }
}

@Composable
fun ExerciseFilterBar(state: ExerciseFilterState, modifier: Modifier = Modifier, placeholder: String = "Search exercises") {
    val all = Store.data.exercises
    val muscles = remember(all) { orderedBy(all.map { it.muscle }, muscleOrder) }
    val equipment = remember(all) { orderedBy(all.map { it.equipment }, equipmentOrder) }
    Column(modifier) {
        OutlinedTextField(
            value = state.query, onValueChange = { state.query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Default.Search, null) },
            trailingIcon = {
                if (state.query.isNotEmpty()) IconButton(onClick = { state.query = "" }) { Icon(Icons.Default.Close, "Clear search") }
            },
            placeholder = { Text(placeholder) },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
            FilterMenuChip("All muscles", state.muscle, muscles, { it }) { state.muscle = it }
            FilterMenuChip("All equipment", state.equipment, equipment, ::equipmentLabel) { state.equipment = it }
        }
    }
}

@Composable
private fun FilterMenuChip(allLabel: String, selected: String?, options: List<String>, label: (String) -> String, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected != null,
            onClick = { open = true },
            label = { Text(selected?.let(label) ?: allLabel) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, null, Modifier.size(18.dp)) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(allLabel) }, onClick = { open = false; onSelect(null) })
            options.forEach { o ->
                DropdownMenuItem(text = { Text(label(o)) }, onClick = { open = false; onSelect(o) })
            }
        }
    }
}

/** "Chest · Barbell" style subtitle. */
fun exerciseSubtitle(ex: Exercise): String =
    listOfNotNull(ex.muscle, equipmentLabel(ex.equipment).takeIf { ex.equipment != "Other" || !ex.custom }, if (ex.custom) "custom" else null)
        .joinToString(" · ")
