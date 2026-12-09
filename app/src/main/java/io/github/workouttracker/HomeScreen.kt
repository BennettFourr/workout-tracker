@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.workouttracker

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val tabs = listOf(
    "Workout" to Icons.Default.FitnessCenter,
    "History" to Icons.Default.History,
    "Exercises" to Icons.AutoMirrored.Filled.List,
    "Settings" to Icons.Default.Settings,
)

@Composable
fun HomeScreen(nav: Nav, tab: Int, onTab: (Int) -> Unit) {
    var addExercise by remember { mutableStateOf(false) }
    Scaffold(
        topBar = { TopAppBar(title = { Text(if (tab == 0) "Workout Tracker" else tabs[tab].first) }) },
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { i, (label, icon) ->
                    NavigationBarItem(selected = tab == i, onClick = { onTab(i) }, icon = { Icon(icon, null) }, label = { Text(label) })
                }
            }
        },
        floatingActionButton = {
            if (tab == 2) FloatingActionButton(onClick = { addExercise = true }) { Icon(Icons.Default.Add, "New exercise") }
        },
    ) { pad ->
        val padding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = pad.calculateBottomPadding() + 88.dp)
        when (tab) {
            0 -> WorkoutTab(nav, padding)
            1 -> HistoryTab(nav, padding)
            2 -> ExercisesTab(nav, padding)
            else -> SettingsTab(padding)
        }
    }
    if (addExercise) NewExerciseDialog("", onDismiss = { addExercise = false }) { addExercise = false }
}

fun fmtDate(ms: Long): String = SimpleDateFormat("EEE d MMM yyyy", Locale.getDefault()).format(Date(ms))

// ---------- Workout tab ----------

@Composable
private fun WorkoutTab(nav: Nav, padding: PaddingValues) {
    val data = Store.data
    LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            if (data.draft != null) {
                Card(
                    onClick = { nav.go(Screen.ActiveWorkout) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Workout in progress", style = MaterialTheme.typography.labelLarge)
                            Text(data.draft.name.ifBlank { "Workout" }, style = MaterialTheme.typography.titleMedium)
                        }
                        Icon(Icons.Default.PlayArrow, null)
                        Text("Resume")
                    }
                }
            } else {
                Button(
                    onClick = { Store.startWorkout("Workout", emptyList()); nav.go(Screen.ActiveWorkout) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Start empty workout") }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Routines", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { nav.go(Screen.EditRoutine(null)) }) { Text("New routine") }
            }
        }
        if (data.routines.isEmpty()) item { EmptyHint("Make a routine to start the same workout again with one tap.") }
        items(data.routines, key = { it.id }) { r -> RoutineCard(nav, r, canStart = data.draft == null) }
    }
}

@Composable
private fun RoutineCard(nav: Nav, r: Routine, canStart: Boolean) {
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 8.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Routine options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Edit") }, onClick = { menu = false; nav.go(Screen.EditRoutine(r.id)) })
                        DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; confirmDelete = true })
                    }
                }
            }
            Text(
                r.exerciseIds.joinToString(", ") { Store.exercise(it).name }.ifBlank { "No exercises" },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
            )
            Spacer(Modifier.padding(4.dp))
            Button(
                onClick = { Store.startFromRoutine(r); nav.go(Screen.ActiveWorkout) },
                enabled = canStart && r.exerciseIds.isNotEmpty(),
                modifier = Modifier.padding(end = 8.dp).fillMaxWidth(),
            ) { Text(if (canStart) "Start routine" else "Finish the current workout first") }
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete “${r.name}”?") },
        text = { Text("Workouts already logged from this routine stay in your history.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                Store.update { d -> d.copy(routines = d.routines.filter { it.id != r.id }) }
            }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

// ---------- History tab ----------

@Composable
private fun HistoryTab(nav: Nav, padding: PaddingValues) {
    val data = Store.data
    val lb = data.settings.useLb
    LazyColumn(contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (data.workouts.isEmpty()) item { EmptyHint("Finished workouts show up here.") }
        items(data.workouts, key = { it.id }) { w ->
            Card(onClick = { nav.go(Screen.WorkoutDetail(w.id)) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(w.name, style = MaterialTheme.typography.titleMedium)
                    Text(fmtDate(w.start), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Stat("Time", fmtDuration(w.end - w.start))
                        Stat("Volume", "${fmtNum(kgToDisplay(Store.volumeKg(w), lb).let { Math.round(it).toDouble() })} ${unit(lb)}")
                        Stat("Sets", w.setCount.toString())
                    }
                    w.exercises.forEach { e ->
                        Text("${e.sets.size} × ${Store.exercise(e.exerciseId).name}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
fun Stat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

// ---------- Exercises tab ----------

@Composable
private fun ExercisesTab(nav: Nav, padding: PaddingValues) {
    val filters = rememberExerciseFilters()
    val list = filteredExercises(filters, sortByMuscle = true)
    val workouts = Store.data.workouts
    // How many workouts each exercise appears in, counted once rather than per row.
    val counts = remember(workouts) {
        HashMap<String, Int>().apply { workouts.forEach { w -> w.exercises.map { it.exerciseId }.toSet().forEach { merge(it, 1, Int::plus) } } }
    }
    LazyColumn(contentPadding = padding) {
        item(key = "filters") {
            ExerciseFilterBar(filters, Modifier.fillMaxWidth().padding(bottom = 4.dp))
            Text(
                "${list.size} exercise${if (list.size == 1) "" else "s"}",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (list.isEmpty()) item(key = "empty") { EmptyHint("No exercises match. Tap + to create one.") }
        var lastMuscle = ""
        list.forEach { ex ->
            if (ex.muscle != lastMuscle) {
                lastMuscle = ex.muscle
                item(key = "h_" + ex.muscle, contentType = "header") { SectionLabel(ex.muscle) }
            }
            item(key = ex.id, contentType = "exercise") {
                val times = counts[ex.id] ?: 0
                val used = if (times == 0) "" else " · logged in $times workout${if (times == 1) "" else "s"}"
                ListItem(
                    headlineContent = { Text(ex.name) },
                    supportingContent = { Text(equipmentLabel(ex.equipment) + (if (ex.custom) " · custom" else "") + used) },
                    modifier = Modifier.clickable { nav.go(Screen.ExerciseDetail(ex.id)) },
                )
            }
        }
    }
}

@Composable
fun NewExerciseDialog(initialName: String, onDismiss: () -> Unit, onCreated: (Exercise) -> Unit) {
    var name by remember { mutableStateOf(initialName) }
    var muscle by remember { mutableStateOf("Other") }
    var equipment by remember { mutableStateOf("None") }
    var type by remember { mutableStateOf(ExerciseType.WEIGHT_REPS) }
    val exists = Store.data.exercises.any { it.name.equals(name.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New exercise") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Name") },
                    isError = exists, supportingText = { if (exists) Text("An exercise with this name exists") },
                )
                Text("Primary muscle", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    muscleOrder.forEach { m -> FilterChip(selected = muscle == m, onClick = { muscle = m }, label = { Text(m) }) }
                }
                Text("Equipment", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    equipmentOrder.forEach { e -> FilterChip(selected = equipment == e, onClick = { equipment = e }, label = { Text(equipmentLabel(e)) }) }
                }
                Text("What you log", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExerciseType.entries.forEach { t -> FilterChip(selected = type == t, onClick = { type = t }, label = { Text(t.label) }) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !exists, onClick = { onCreated(Store.addExercise(name, muscle, equipment, type)) }) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ---------- Settings tab ----------

@Composable
private fun SettingsTab(padding: PaddingValues) {
    val ctx = LocalContext.current
    val s = Store.data.settings
    var pendingImport by remember { mutableStateOf<AppData?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Store.data.toJson().toString(2).toByteArray()) }
            Toast.makeText(ctx, "Exported", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            pendingImport = parseAppData(JSONObject(text), Store.library)
        } catch (e: Exception) {
            Toast.makeText(ctx, "Import failed: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    LazyColumn(contentPadding = padding) {
        item {
            SectionLabel("Units")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !s.useLb, onClick = { Store.update { it.copy(settings = s.copy(useLb = false)) } }, label = { Text("Kilograms") })
                FilterChip(selected = s.useLb, onClick = { Store.update { it.copy(settings = s.copy(useLb = true)) } }, label = { Text("Pounds") })
            }
            Text(
                "Changes apply to new workouts. History is stored in kg and shown in your chosen unit.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SectionLabel("Rest timer")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 60, 90, 120, 180, 240).forEach { sec ->
                    FilterChip(
                        selected = s.restSeconds == sec,
                        onClick = { Store.update { it.copy(settings = s.copy(restSeconds = sec)) } },
                        label = { Text(if (sec == 0) "Off" else fmtDuration(sec * 1000L)) },
                    )
                }
            }
            Text(
                "Starts when you tick off a set. The phone buzzes when rest is over, and the screen stays on during a workout.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider(Modifier.padding(vertical = 16.dp))
            SectionLabel("Your data")
            Text(
                "This app has no internet permission, no accounts, no analytics and is excluded from Google backup. " +
                    "Your data lives only in this app on this phone. Export a backup file to keep a copy or move it to another phone.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.padding(6.dp))
            WideOutlinedButton("Export backup (JSON)") {
                exportLauncher.launch("workouts-${SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())}.json")
            }
            WideOutlinedButton("Import backup") { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
            Spacer(Modifier.padding(8.dp))
            val d = Store.data
            Text(
                "${d.workouts.size} workouts · ${d.routines.size} routines · ${d.exercises.count { it.custom }} custom exercises",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    pendingImport?.let { imported ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Replace all data?") },
            text = { Text("The backup has ${imported.workouts.size} workouts and ${imported.routines.size} routines. Everything currently in the app will be replaced.") },
            confirmButton = {
                TextButton(onClick = { Store.replaceAll(imported); pendingImport = null; Toast.makeText(ctx, "Imported", Toast.LENGTH_SHORT).show() }) {
                    Text("Replace", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Cancel") } },
        )
    }
}
