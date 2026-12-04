package com.example.grindstone.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.grindstone.ui.exercise.EditorResult
import com.example.grindstone.ui.exercise.ExerciseEditorRoute
import com.example.grindstone.ui.exercise.ExerciseEditorViewModel
import com.example.grindstone.ui.routine.RoutineEditorRoute
import com.example.grindstone.ui.routine.RoutineEditorViewModel
import com.example.grindstone.ui.workout.WorkoutEvent
import com.example.grindstone.ui.workout.WorkoutRoute
import com.example.grindstone.ui.workout.WorkoutViewModel
import kotlinx.serialization.Serializable

@Serializable
data object WorkoutDestination

@Serializable
data class ExerciseEditorDestination(val exerciseId: String? = null) {
    companion object {
        /** Must equal the property name, it is the key in the SavedStateHandle */
        const val KEY_EXERCISE_ID = "exerciseId"
    }
}

/** [routineId] null = a new routine, [editsActiveWorkout] edits the running workout's own plan instead */
@Serializable
data class RoutineEditorDestination(val routineId: String? = null, val editsActiveWorkout: Boolean = false) {
    companion object {
        /** Must equal the property name, it is the key in the SavedStateHandle */
        const val KEY_ROUTINE_ID = "routineId"

        /** Must equal the property name, it is the key in the SavedStateHandle */
        const val KEY_EDITS_ACTIVE_WORKOUT = "editsActiveWorkout"
    }
}

/** Result key on the log's back stack entry, the entry's handle is not the ViewModel's */
private const val KEY_SAVED_EXERCISE = "savedExerciseId"

/** The only place that touches the NavController, screens get callbacks */
@Composable
fun GrindstoneNavHost(
    navController: NavHostController = rememberNavController(),
    workoutViewModel: @Composable () -> WorkoutViewModel = { hiltViewModel() },
    editorViewModel: @Composable () -> ExerciseEditorViewModel = { hiltViewModel() },
    routineEditorViewModel: @Composable () -> RoutineEditorViewModel = { hiltViewModel() },
) {
    NavHost(navController = navController, startDestination = WorkoutDestination) {
        composable<WorkoutDestination> { entry ->
            val viewModel = workoutViewModel()
            val savedExerciseId by entry.savedStateHandle
                .getStateFlow<String?>(KEY_SAVED_EXERCISE, null)
                .collectAsStateWithLifecycle()
            LaunchedEffect(savedExerciseId) {
                savedExerciseId?.let { id ->
                    viewModel.onEvent(WorkoutEvent.SelectExercise(id))
                    entry.savedStateHandle.remove<String>(KEY_SAVED_EXERCISE)
                }
            }
            WorkoutRoute(
                viewModel = viewModel,
                onCreateExercise = { navController.navigate(ExerciseEditorDestination()) },
                onEditExercise = { id -> navController.navigate(ExerciseEditorDestination(id)) },
                onCreateRoutine = { navController.navigate(RoutineEditorDestination()) },
                onEditRoutine = { id -> navController.navigate(RoutineEditorDestination(routineId = id)) },
                onEditActiveWorkout = { navController.navigate(RoutineEditorDestination(editsActiveWorkout = true)) },
            )
        }
        composable<ExerciseEditorDestination> {
            ExerciseEditorRoute(
                viewModel = editorViewModel(),
                onClose = { navController.popBackStack() },
                onResult = { result ->
                    when (result) {
                        is EditorResult.Saved -> {
                            navController.previousBackStackEntry?.savedStateHandle
                                ?.set(KEY_SAVED_EXERCISE, result.exerciseId)
                            navController.popBackStack()
                        }
                        EditorResult.Deleted, EditorResult.NotFound -> navController.popBackStack()
                    }
                },
            )
        }
        composable<RoutineEditorDestination> {
            RoutineEditorRoute(
                viewModel = routineEditorViewModel(),
                onClose = { navController.popBackStack() },
            )
        }
    }
}
