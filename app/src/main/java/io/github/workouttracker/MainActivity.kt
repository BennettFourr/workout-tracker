package io.github.workouttracker

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.platform.LocalContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Store.init(applicationContext)
        setContent { AppTheme { App() } }
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = if (isSystemInDarkTheme()) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    MaterialTheme(colorScheme = scheme, content = content)
}

sealed interface Screen {
    data object Home : Screen
    data object ActiveWorkout : Screen
    data class EditRoutine(val id: String?) : Screen
    data class WorkoutDetail(val id: String) : Screen
    data class ExerciseDetail(val id: String) : Screen
}

class Nav(private val stack: SnapshotStateList<Screen>) {
    fun go(s: Screen) { stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

@Composable
fun App() {
    val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
    val nav = remember { Nav(stack) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(enabled = stack.size > 1) { nav.back() }

    when (val s = stack.last()) {
        Screen.Home -> HomeScreen(nav, tab) { tab = it }
        Screen.ActiveWorkout -> ActiveWorkoutScreen(nav)
        is Screen.EditRoutine -> RoutineEditorScreen(nav, s.id)
        is Screen.WorkoutDetail -> WorkoutDetailScreen(nav, s.id)
        is Screen.ExerciseDetail -> ExerciseDetailScreen(nav, s.id)
    }
}
