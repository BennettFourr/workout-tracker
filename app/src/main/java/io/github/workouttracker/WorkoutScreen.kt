@file:OptIn(ExperimentalMaterial3Api::class)

package io.github.workouttracker

import android.app.Activity
import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private fun vibrate(ctx: Context) {
    val vm = ctx.getSystemService(VibratorManager::class.java) ?: return
    vm.defaultVibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250, 120, 400), -1))
}

@Composable
fun ActiveWorkoutScreen(nav: Nav) {
    val draft = Store.data.draft
    if (draft == null) {
        LaunchedEffect(Unit) { nav.back() }
        return
    }
    val ctx = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var picking by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var nothingDone by remember { mutableStateOf(false) }

    // Tick the clock and buzz when a rest period ends.
    LaunchedEffect(Unit) {
        var last = System.currentTimeMillis()
        while (true) {
            delay(250)
            val t = System.currentTimeMillis()
            val end = Store.data.draft?.restEndsAt ?: 0L
            if (end in (last + 1)..t) vibrate(ctx)
            last = t
            now = t
        }
    }
    // Keep the screen on during a workout so the rest timer stays visible and can buzz.
    DisposableEffect(Unit) {
        val window = (ctx as? Activity)?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    val lb = draft.useLb
    val doneSets = draft.exercises.sumOf { e -> e.sets.count { it.done } }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { IconButton(onClick = { nav.back() }) { Icon(Icons.Default.Close, "Minimize") } },
                title = {
                    Column {
                        Text(fmtDuration(now - draft.start), style = MaterialTheme.typography.titleLarge)
                        Text("$doneSets sets done", style = MaterialTheme.typography.bodySmall)
                    }
                },
                actions = {
                    Button(onClick = { confirmFinish = true }, modifier = Modifier.padding(end = 8.dp)) { Text("Finish") }
                },
            )
        },
        bottomBar = {
            if (draft.restEndsAt > now) RestBar(draft, now)
        },
    ) { pad ->
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = pad.calculateTopPadding() + 4.dp, bottom = pad.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = { v -> Store.editDraft { it.copy(name = v) } },
                    label = { Text("Workout name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            itemsIndexed(draft.exercises) { ei, de ->
                DraftExerciseCard(ei, de, draft.exercises.size, lb, onDone = {
                    Store.editDraft { it.copy(restEndsAt = if (Store.data.settings.restSeconds > 0) System.currentTimeMillis() + Store.data.settings.restSeconds * 1000L else 0, restTotalMs = Store.data.settings.restSeconds * 1000L) }
                })
            }
            item {
                FilledTonalButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Add exercises")
                }
            }
            item {
                TextButton(onClick = { confirmDiscard = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Discard workout", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }

    if (picking) ExercisePicker(onDismiss = { picking = false }) { ids ->
        picking = false
        Store.editDraft { d -> d.copy(exercises = d.exercises + ids.map { DraftExercise(it, Store.blankSets(it)) }) }
    }
    if (confirmFinish) AlertDialog(
        onDismissRequest = { confirmFinish = false },
        title = { Text("Finish workout?") },
        text = { Text("Only sets you ticked off are saved.") },
        confirmButton = {
            TextButton(onClick = {
                confirmFinish = false
                if (Store.finishDraft()) nav.back() else nothingDone = true
            }) { Text("Finish") }
        },
        dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("Keep going") } },
    )
    if (nothingDone) AlertDialog(
        onDismissRequest = { nothingDone = false },
        title = { Text("No sets completed") },
        text = { Text("Tick the check mark next to each set you did. A set needs a number of reps.") },
        confirmButton = { TextButton(onClick = { nothingDone = false }) { Text("OK") } },
    )
    if (confirmDiscard) AlertDialog(
        onDismissRequest = { confirmDiscard = false },
        title = { Text("Discard workout?") },
        text = { Text("Everything logged in this workout will be lost.") },
        confirmButton = {
            TextButton(onClick = { confirmDiscard = false; Store.discardDraft(); nav.back() }) {
                Text("Discard", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Cancel") } },
    )
}

@Composable
private fun RestBar(draft: Draft, now: Long) {
    val left = draft.restEndsAt - now
    Surface(tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            LinearProgressIndicator(
                progress = { if (draft.restTotalMs > 0) (left.toFloat() / draft.restTotalMs).coerceIn(0f, 1f) else 0f },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                Text("Rest ${fmtDuration(left + 999)}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { Store.editDraft { it.copy(restEndsAt = it.restEndsAt - 15_000) } }) { Text("−15") }
                TextButton(onClick = { Store.editDraft { it.copy(restEndsAt = it.restEndsAt + 15_000, restTotalMs = it.restTotalMs + 15_000) } }) { Text("+15") }
                TextButton(onClick = { Store.editDraft { it.copy(restEndsAt = 0) } }) { Text("Skip") }
            }
        }
    }
}

private enum class FieldKind { DECIMAL, INT, TIME }

/** One input column of a set row. */
private class SetField(
    val header: String,
    val width: Dp,
    val kind: FieldKind,
    val get: (DraftSet) -> String,
    val put: (DraftSet, String) -> DraftSet,
)

private fun fieldsFor(type: ExerciseType, lb: Boolean): List<SetField> {
    val u = unit(lb).uppercase()
    fun weight(h: String) = SetField(h, 76.dp, FieldKind.DECIMAL, { it.weight }, { s, v -> s.copy(weight = v) })
    val reps = SetField("REPS", 60.dp, FieldKind.INT, { it.reps }, { s, v -> s.copy(reps = v) })
    val time = SetField("TIME", 76.dp, FieldKind.TIME, { it.time }, { s, v -> s.copy(time = v) })
    val dist = SetField(distUnit(type, lb).uppercase(), 70.dp, FieldKind.DECIMAL, { it.distance }, { s, v -> s.copy(distance = v) })
    return when (type) {
        ExerciseType.WEIGHT_REPS -> listOf(weight(u), reps)
        ExerciseType.REPS_ONLY -> listOf(reps)
        ExerciseType.WEIGHTED_BODYWEIGHT -> listOf(weight("+$u"), reps)
        ExerciseType.ASSISTED_BODYWEIGHT -> listOf(weight("−$u"), reps)
        ExerciseType.DURATION -> listOf(time)
        ExerciseType.DISTANCE_DURATION -> listOf(dist, time)
        ExerciseType.WEIGHT_DISTANCE -> listOf(weight(u), dist)
    }
}

@Composable
private fun DraftExerciseCard(index: Int, de: DraftExercise, count: Int, lb: Boolean, onDone: () -> Unit) {
    val ex = Store.exercise(de.exerciseId)
    val type = ex.type
    val fields = remember(type, lb) { fieldsFor(type, lb) }
    val prev = remember(de.exerciseId, Store.data.workouts) { Store.lastSets(de.exerciseId) }
    var menu by remember { mutableStateOf(false) }

    fun editThis(change: (DraftExercise) -> DraftExercise) = Store.editDraft { d ->
        d.copy(exercises = d.exercises.mapIndexed { i, e -> if (i == index) change(e) else e })
    }
    fun move(by: Int) = Store.editDraft { d ->
        val list = d.exercises.toMutableList()
        val item = list.removeAt(index)
        list.add((index + by).coerceIn(0, list.size), item)
        d.copy(exercises = list)
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ex.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Exercise options") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (index > 0) DropdownMenuItem(text = { Text("Move up") }, onClick = { menu = false; move(-1) })
                        if (index < count - 1) DropdownMenuItem(text = { Text("Move down") }, onClick = { menu = false; move(1) })
                        DropdownMenuItem(text = { Text("Remove exercise") }, onClick = {
                            menu = false
                            Store.editDraft { d -> d.copy(exercises = d.exercises.filterIndexed { i, _ -> i != index }) }
                        })
                    }
                }
            }
            Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val st = MaterialTheme.typography.labelMedium
                Text("SET", style = st, modifier = Modifier.width(36.dp), textAlign = TextAlign.Center)
                Text("PREVIOUS", style = st, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                fields.forEachIndexed { i, f ->
                    if (i > 0) Spacer(Modifier.width(8.dp))
                    Text(f.header, style = st, modifier = Modifier.width(f.width), textAlign = TextAlign.Center)
                }
                Spacer(Modifier.width(48.dp))
            }
            de.sets.forEachIndexed { si, set ->
                val p = prev?.getOrNull(si)
                SetRow(
                    number = si + 1,
                    set = set,
                    type = type,
                    fields = fields,
                    prevText = p?.let { fmtSet(it, type, lb, withUnit = false) },
                    prevDraft = p?.let { loggedToDraft(it, type, lb) },
                    onChange = { ns -> editThis { e -> e.copy(sets = e.sets.mapIndexed { i, s -> if (i == si) ns else s }) } },
                    onDelete = { editThis { e -> e.copy(sets = e.sets.filterIndexed { i, _ -> i != si }) } },
                    onDone = onDone,
                )
            }
            TextButton(
                onClick = {
                    editThis { e ->
                        val last = e.sets.lastOrNull()
                        e.copy(sets = e.sets + (last?.copy(done = false) ?: DraftSet()))
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(4.dp)); Text("Add set") }
        }
    }
}

@Composable
private fun SetRow(
    number: Int,
    set: DraftSet,
    type: ExerciseType,
    fields: List<SetField>,
    prevText: String?,
    prevDraft: DraftSet?,
    onChange: (DraftSet) -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val doneBg = if (set.done) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0f)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().background(doneBg, RoundedCornerShape(8.dp)).padding(vertical = 3.dp),
    ) {
        Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) {
            Text(
                "$number",
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.clickable { menu = true }.padding(8.dp),
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Delete set") }, onClick = { menu = false; onDelete() })
            }
        }
        Text(
            prevText ?: "–",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        fields.forEachIndexed { i, f ->
            if (i > 0) Spacer(Modifier.width(8.dp))
            val hint = prevDraft?.let(f.get)?.takeIf { it.isNotEmpty() } ?: if (f.kind == FieldKind.TIME) "m:ss" else ""
            NumField(
                f.get(set), hint, decimal = f.kind == FieldKind.DECIMAL, time = f.kind == FieldKind.TIME,
                modifier = Modifier.width(f.width),
            ) { onChange(f.put(set, it)) }
        }
        IconButton(
            onClick = {
                if (set.done) {
                    onChange(set.copy(done = false))
                } else {
                    // Empty fields take last time's values, like tapping the "previous" hint.
                    var filled = set
                    if (prevDraft != null) for (f in fields) if (f.get(filled).isBlank()) filled = f.put(filled, f.get(prevDraft))
                    if (canComplete(filled, type)) {
                        onChange(filled.copy(done = true))
                        onDone()
                    }
                }
            },
            colors = if (set.done) IconButtonDefaults.filledIconButtonColors() else IconButtonDefaults.iconButtonColors(),
            modifier = Modifier.size(48.dp),
        ) { Icon(Icons.Default.Check, if (set.done) "Mark not done" else "Mark done") }
    }
}

@Composable
fun NumField(value: String, placeholder: String, decimal: Boolean, modifier: Modifier = Modifier, time: Boolean = false, onChange: (String) -> Unit) {
    val style = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
    BasicTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) || (time && (it == ':' || it == '.')) }.take(8)) },
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        // Number pads have no ':' key, so time fields accept '.' too ("1.30" is read as 1:30).
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal || time) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier.height(40.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)),
        decorationBox = { inner ->
            Box(Modifier.fillMaxSize().padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                if (value.isEmpty()) Text(placeholder, style = style.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)))
                inner()
            }
        },
    )
}

fun fmtDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

@Composable
fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
}

@Composable
fun EmptyHint(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
fun WideOutlinedButton(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(text) }
}
