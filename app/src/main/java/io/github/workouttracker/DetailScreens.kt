@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.workouttracker

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
private fun BackBar(title: String, nav: Nav, actions: @Composable () -> Unit = {}) {
    TopAppBar(
        title = { Text(title, maxLines = 1) },
        navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
        actions = { actions() },
    )
}

private fun PaddingValues.withSides(): PaddingValues =
    PaddingValues(start = 16.dp, end = 16.dp, top = calculateTopPadding(), bottom = calculateBottomPadding() + 24.dp)

// ---------- Routine editor ----------

@Composable
fun RoutineEditorScreen(nav: Nav, id: String?) {
    val existing = Store.data.routines.firstOrNull { it.id == id }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    val ids = remember { mutableStateListOf<String>().apply { existing?.let { addAll(it.exerciseIds) } } }
    var picking by remember { mutableStateOf(false) }

    Scaffold(topBar = {
        BackBar(if (existing == null) "New routine" else "Edit routine", nav) {
            TextButton(enabled = name.isNotBlank() && ids.isNotEmpty(), onClick = {
                val r = Routine(existing?.id ?: newId(), name.trim(), ids.toList())
                Store.update { d ->
                    d.copy(routines = if (existing == null) d.routines + r else d.routines.map { if (it.id == r.id) r else it })
                }
                nav.back()
            }) { Text("Save") }
        }
    }) { pad ->
        LazyColumn(contentPadding = pad.withSides(), modifier = Modifier.imePadding()) {
            item {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Routine name") },
                    placeholder = { Text("e.g. Push day") }, modifier = Modifier.fillMaxWidth(),
                )
                SectionLabel("Exercises")
            }
            itemsIndexed(ids, key = { i, e -> "$i-$e" }) { i, exId ->
                ListItem(
                    headlineContent = { Text(Store.exercise(exId).name) },
                    supportingContent = { Text(exerciseSubtitle(Store.exercise(exId))) },
                    trailingContent = {
                        Row {
                            IconButton(enabled = i > 0, onClick = { ids.add(i - 1, ids.removeAt(i)) }) { Icon(Icons.Default.KeyboardArrowUp, "Move up") }
                            IconButton(enabled = i < ids.size - 1, onClick = { ids.add(i + 1, ids.removeAt(i)) }) { Icon(Icons.Default.KeyboardArrowDown, "Move down") }
                            IconButton(onClick = { ids.removeAt(i) }) { Icon(Icons.Default.Close, "Remove") }
                        }
                    },
                )
            }
            item {
                FilledTonalButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Icon(Icons.Default.Add, null); Text("  Add exercises")
                }
            }
        }
    }
    if (picking) ExercisePicker(onDismiss = { picking = false }) { picked -> picking = false; ids.addAll(picked) }
}

// ---------- Workout detail ----------

@Composable
fun WorkoutDetailScreen(nav: Nav, id: String) {
    val w = Store.data.workouts.firstOrNull { it.id == id }
    if (w == null) {
        LaunchedEffect(Unit) { nav.back() }
        return
    }
    val lb = Store.data.settings.useLb
    var confirmDelete by remember { mutableStateOf(false) }
    var savedRoutine by remember { mutableStateOf(false) }

    Scaffold(topBar = {
        BackBar(w.name, nav) {
            IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete workout") }
        }
    }) { pad ->
        LazyColumn(contentPadding = pad.withSides(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(fmtDate(w.start), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Stat("Time", fmtDuration(w.end - w.start))
                    Stat("Volume", "${Math.round(kgToDisplay(Store.volumeKg(w), lb))} ${unit(lb)}")
                    Stat("Sets", w.setCount.toString())
                }
            }
            items(w.exercises) { e ->
                val type = Store.typeOf(e.exerciseId)
                val best = e.sets.maxByOrNull { setScore(it, type) }
                Card(Modifier.fillMaxWidth().clickable { nav.go(Screen.ExerciseDetail(e.exerciseId)) }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(Store.exercise(e.exerciseId).name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        e.sets.forEachIndexed { i, s ->
                            Row {
                                Text("${i + 1}", modifier = Modifier.padding(end = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(fmtSet(s, type, lb), modifier = Modifier.weight(1f))
                                if (e.sets.size > 1 && s === best && setScore(s, type) > 0) Text("best", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                            }
                        }
                    }
                }
            }
            item {
                val canStart = Store.data.draft == null
                Button(
                    enabled = canStart,
                    onClick = { Store.startFromWorkout(w); nav.back(); nav.go(Screen.ActiveWorkout) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (canStart) "Repeat this workout" else "Finish the current workout first") }
                WideOutlinedButton(if (savedRoutine) "Saved as routine" else "Save as routine") {
                    if (!savedRoutine) {
                        Store.update { d -> d.copy(routines = d.routines + Routine(newId(), w.name, w.exercises.map { it.exerciseId })) }
                        savedRoutine = true
                    }
                }
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete this workout?") },
        text = { Text("This can't be undone.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                Store.update { d -> d.copy(workouts = d.workouts.filter { it.id != id }) }
                nav.back()
            }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

// ---------- Exercise detail ----------

@Composable
fun ExerciseDetailScreen(nav: Nav, id: String) {
    val ex = Store.exercise(id)
    val lb = Store.data.settings.useLb
    // Oldest first, for the chart.
    val sessions = Store.data.workouts.mapNotNull { w ->
        w.exercises.firstOrNull { it.exerciseId == id }?.let { w to it.sets }
    }.reversed()
    val allSets = sessions.flatMap { it.second }
    var confirmDelete by remember { mutableStateOf(false) }
    val canDelete = ex.custom && !Store.isExerciseUsed(id)

    Scaffold(topBar = {
        BackBar(ex.name, nav) {
            if (canDelete) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Default.Delete, "Delete exercise") }
        }
    }) { pad ->
        LazyColumn(contentPadding = pad.withSides(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Text(exerciseSubtitle(ex), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (ex.secondary.isNotEmpty()) Text("Also works: " + ex.secondary.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(ex.type.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (sessions.isEmpty()) {
                item { EmptyHint("No sets logged for this exercise yet.") }
            } else {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Personal records", style = MaterialTheme.typography.titleMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                records(allSets, sessions.size, ex.type, lb).forEach { (label, value) -> Stat(label, value) }
                            }
                        }
                    }
                }
                val (chartTitle, metric) = chartMetric(ex.type, lb)
                val pts = sessions.map { (_, sets) -> metric(sets) }
                if (pts.size >= 2 && pts.any { it > 0 }) item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp)) {
                            Text("$chartTitle over time", style = MaterialTheme.typography.titleSmall)
                            Row(Modifier.padding(top = 8.dp)) {
                                Column(Modifier.height(160.dp), verticalArrangement = Arrangement.SpaceBetween) {
                                    Text(fmtNum(Math.round(pts.max() * 10) / 10.0), style = MaterialTheme.typography.labelSmall)
                                    Text(fmtNum(Math.round(pts.min() * 10) / 10.0), style = MaterialTheme.typography.labelSmall)
                                }
                                LineChart(pts, Modifier.fillMaxWidth().height(160.dp).padding(start = 8.dp))
                            }
                            Row {
                                Text(fmtDate(sessions.first().first.start), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                                Text(fmtDate(sessions.last().first.start), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                item { SectionLabel("History") }
                items(sessions.reversed()) { (w, sets) ->
                    Card(Modifier.fillMaxWidth().clickable { nav.go(Screen.WorkoutDetail(w.id)) }) {
                        Column(Modifier.padding(12.dp)) {
                            Text("${w.name} · ${fmtDate(w.start)}", style = MaterialTheme.typography.labelLarge)
                            Text(sets.joinToString("   ") { fmtSet(it, ex.type, lb) }, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete “${ex.name}”?") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                Store.update { d -> d.copy(exercises = d.exercises.filter { it.id != id }) }
                nav.back()
            }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
private fun LineChart(points: List<Double>, modifier: Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier) {
        val min = points.min()
        val range = (points.max() - min).takeIf { it > 0 } ?: 1.0
        drawLine(grid, Offset(0f, 0f), Offset(size.width, 0f))
        drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height))
        val path = Path()
        val r = 4.dp.toPx()
        points.forEachIndexed { i, v ->
            val x = r + (size.width - 2 * r) * i / (points.size - 1)
            val y = r + ((1 - (v - min) / range) * (size.height - 2 * r)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            drawCircle(color, r, Offset(x, y))
        }
        drawPath(path, color, style = Stroke(2.dp.toPx()))
    }
}

// ---------- Exercise picker ----------

@Composable
fun ExercisePicker(onDismiss: () -> Unit, onPick: (List<String>) -> Unit) {
    val filters = rememberExerciseFilters()
    val query = filters.query
    val picked = remember { mutableStateListOf<String>() }
    var creating by remember { mutableStateOf(false) }
    val list = filteredExercises(filters, sortByMuscle = false)

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.systemBarsPadding().imePadding()) {
                TopAppBar(
                    title = { Text("Add exercises") },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, "Cancel") } },
                    actions = {
                        TextButton(enabled = picked.isNotEmpty(), onClick = { onPick(picked.toList()) }) {
                            Text(if (picked.isEmpty()) "Add" else "Add (${picked.size})")
                        }
                    },
                )
                ExerciseFilterBar(filters, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = "Search")
                LazyColumn(Modifier.weight(1f)) {
                    if (query.isNotBlank() && Store.data.exercises.none { it.name.equals(query.trim(), ignoreCase = true) }) item(key = "create") {
                        ListItem(
                            headlineContent = { Text("Create “${query.trim()}”") },
                            leadingContent = { Icon(Icons.Default.Add, null) },
                            modifier = Modifier.clickable { creating = true },
                        )
                    }
                    items(list, key = { it.id }) { ex ->
                        val on = ex.id in picked
                        ListItem(
                            headlineContent = { Text(ex.name) },
                            supportingContent = { Text(exerciseSubtitle(ex)) },
                            trailingContent = { Checkbox(checked = on, onCheckedChange = null) },
                            modifier = Modifier.clickable { if (on) picked.remove(ex.id) else picked.add(ex.id) },
                        )
                    }
                }
            }
        }
    }
    if (creating) NewExerciseDialog(query.trim(), onDismiss = { creating = false }) { ex ->
        creating = false
        filters.query = ""
        picked.add(ex.id)
    }
}

