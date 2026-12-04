package com.example.grindstone.ui.routine

import com.example.grindstone.data.Exercise
import com.example.grindstone.ui.exercise.NameError
import com.example.grindstone.ui.workout.InputError

enum class EditorMode {
    /** A new routine */
    Create,

    /** A saved routine, can be renamed and deleted */
    EditRoutine,

    /** The running workout's own plan, the routine it came from is not touched */
    EditWorkout,
}

/** One exercise of the plan being edited, the text fields are as typed */
data class EditableItem(
    val exercise: Exercise,
    val sets: Int,
    val minReps: String,
    val maxReps: String,
    val duration: String,
    /** Null while valid or empty */
    val repsError: RepRangeError?,
    val durationError: InputError?,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
)

data class RoutineEditorUiState(
    /** Editing: true until the routine or workout is loaded */
    val isLoading: Boolean = false,
    val mode: EditorMode = EditorMode.Create,
    val name: String = "",
    /** Empty is never shown, and a workout has no name field */
    val nameError: NameError? = null,
    val items: List<EditableItem> = emptyList(),
    /** Exercises that can still be added to the plan */
    val availableExercises: List<Exercise> = emptyList(),
    val choosingExercise: Boolean = false,
    val confirmingDelete: Boolean = false,
    val isSaving: Boolean = false,
    /** Name valid, at least one exercise, all targets valid and not saving */
    val canSave: Boolean = false,
    /** Set once, the route reacts and navigates */
    val result: RoutineEditorResult? = null,
)

sealed interface RoutineEditorResult {
    data object Saved : RoutineEditorResult
    data object Deleted : RoutineEditorResult
    data object NotFound : RoutineEditorResult
}

sealed interface RoutineEditorEvent {
    data class NameChanged(val text: String) : RoutineEditorEvent
    data object RequestAddExercise : RoutineEditorEvent
    data object DismissAddExercise : RoutineEditorEvent
    data class AddExercise(val exerciseId: String) : RoutineEditorEvent
    data class RemoveExercise(val exerciseId: String) : RoutineEditorEvent
    data class MoveUp(val exerciseId: String) : RoutineEditorEvent
    data class MoveDown(val exerciseId: String) : RoutineEditorEvent
    data class SetsChanged(val exerciseId: String, val sets: Int) : RoutineEditorEvent
    data class MinRepsChanged(val exerciseId: String, val text: String) : RoutineEditorEvent
    data class MaxRepsChanged(val exerciseId: String, val text: String) : RoutineEditorEvent
    data class DurationChanged(val exerciseId: String, val text: String) : RoutineEditorEvent
    data object Save : RoutineEditorEvent
    data object RequestDelete : RoutineEditorEvent
    data object DismissDelete : RoutineEditorEvent
    data object ConfirmDelete : RoutineEditorEvent
}
