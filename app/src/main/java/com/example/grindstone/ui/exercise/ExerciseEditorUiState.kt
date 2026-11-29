package com.example.grindstone.ui.exercise

import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.Muscle

data class ExerciseEditorUiState(
    /** Editing: true until the exercise is loaded */
    val isLoading: Boolean = false,
    /** Null = creating */
    val exerciseId: String? = null,
    val name: String = "",
    /** Built-in with no stored name and the field not typed in yet */
    val usesTranslatedName: Boolean = false,
    /** Empty is never shown */
    val nameError: NameError? = null,
    val type: ExerciseType = ExerciseType.WEIGHT_REPS,
    /** Editing an exercise that has logged sets */
    val typeLocked: Boolean = false,
    val primaryMuscle: Muscle? = null,
    val secondaryMuscles: Set<Muscle> = emptySet(),
    /** Logged sets of the edited exercise */
    val setCount: Int = 0,
    val confirmingDelete: Boolean = false,
    val isSaving: Boolean = false,
    /** Name valid, primary chosen and not saving */
    val canSave: Boolean = false,
    /** Set once, the route reacts and navigates */
    val result: EditorResult? = null,
)

sealed interface EditorResult {
    data class Saved(val exerciseId: String) : EditorResult
    data object Deleted : EditorResult
    data object NotFound : EditorResult
}

sealed interface ExerciseEditorEvent {
    data class NameChanged(val text: String) : ExerciseEditorEvent
    data class TypeSelected(val type: ExerciseType) : ExerciseEditorEvent
    data class PrimaryMuscleSelected(val muscle: Muscle) : ExerciseEditorEvent
    data class SecondaryMuscleToggled(val muscle: Muscle) : ExerciseEditorEvent
    data object Save : ExerciseEditorEvent
    data object RequestDelete : ExerciseEditorEvent
    data object DismissDelete : ExerciseEditorEvent
    data object ConfirmDelete : ExerciseEditorEvent
}
