package com.example.grindstone.ui.exercise

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.grindstone.data.Exercise
import com.example.grindstone.data.ExerciseRepository
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.Muscle
import com.example.grindstone.data.WorkoutRepository
import com.example.grindstone.ui.ExerciseEditorDestination
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ExerciseEditorViewModel @Inject constructor(
    private val exerciseRepository: ExerciseRepository,
    private val workoutRepository: WorkoutRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private data class Draft(
        val loaded: Boolean = false,
        /** The exercise as loaded for editing, the saved copy keeps its id and position */
        val stored: Exercise? = null,
        val name: String = "",
        val usesTranslatedName: Boolean = false,
        val type: ExerciseType = ExerciseType.WEIGHT_REPS,
        val primary: Muscle? = null,
        val secondary: Set<Muscle> = emptySet(),
        val confirmingDelete: Boolean = false,
        val isSaving: Boolean = false,
        /** The repository refused the name at save time, cleared by the next edit */
        val nameRejected: Boolean = false,
        val result: EditorResult? = null,
    )

    private val exerciseId: String? = savedStateHandle[ExerciseEditorDestination.KEY_EXERCISE_ID]
    private val draft = MutableStateFlow(Draft(loaded = exerciseId == null))

    val uiState: StateFlow<ExerciseEditorUiState> = combine(
        exerciseRepository.observeExercises(),
        workoutRepository.observeSets(),
        draft,
    ) { exercises, sets, draft ->
        val takenNames = exercises.filter { it.id != exerciseId }.mapNotNull { it.name }
        val nameError = if (draft.usesTranslatedName) null else ExerciseNameInput.error(draft.name, takenNames)
        val setCount = if (exerciseId == null) 0 else sets.count { it.exerciseId == exerciseId }
        ExerciseEditorUiState(
            isLoading = !draft.loaded,
            exerciseId = exerciseId,
            name = draft.name,
            usesTranslatedName = draft.usesTranslatedName,
            nameError = when {
                nameError == NameError.Empty -> null
                draft.nameRejected -> NameError.Duplicate
                else -> nameError
            },
            type = draft.type,
            typeLocked = setCount > 0,
            primaryMuscle = draft.primary,
            secondaryMuscles = draft.secondary,
            setCount = setCount,
            confirmingDelete = draft.confirmingDelete,
            isSaving = draft.isSaving,
            canSave = draft.loaded && nameError == null && !draft.nameRejected &&
                draft.primary != null && !draft.isSaving,
            result = draft.result,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseEditorUiState(isLoading = exerciseId != null, exerciseId = exerciseId))

    init {
        if (exerciseId != null) viewModelScope.launch { load(exerciseId) }
    }

    private suspend fun load(id: String) {
        val stored = exerciseRepository.observeExercises().first().find { it.id == id }
        draft.update {
            if (stored == null) {
                it.copy(loaded = true, result = EditorResult.NotFound)
            } else {
                it.copy(
                    loaded = true,
                    stored = stored,
                    name = stored.name.orEmpty(),
                    usesTranslatedName = stored.name == null,
                    type = stored.type,
                    primary = stored.primaryMuscle,
                    secondary = stored.secondaryMuscles,
                )
            }
        }
    }

    fun onEvent(event: ExerciseEditorEvent) {
        when (event) {
            is ExerciseEditorEvent.NameChanged ->
                draft.update { it.copy(name = event.text, usesTranslatedName = false, nameRejected = false) }
            is ExerciseEditorEvent.TypeSelected ->
                if (!uiState.value.typeLocked) draft.update { it.copy(type = event.type) }
            is ExerciseEditorEvent.PrimaryMuscleSelected ->
                draft.update { it.copy(primary = event.muscle, secondary = it.secondary - event.muscle) }
            is ExerciseEditorEvent.SecondaryMuscleToggled -> toggleSecondary(event.muscle)
            ExerciseEditorEvent.Save -> save()
            ExerciseEditorEvent.RequestDelete -> if (exerciseId != null) draft.update { it.copy(confirmingDelete = true) }
            ExerciseEditorEvent.DismissDelete -> draft.update { it.copy(confirmingDelete = false) }
            ExerciseEditorEvent.ConfirmDelete -> delete()
        }
    }

    private fun toggleSecondary(muscle: Muscle) = draft.update {
        when {
            muscle == it.primary -> it
            muscle in it.secondary -> it.copy(secondary = it.secondary - muscle)
            else -> it.copy(secondary = it.secondary + muscle)
        }
    }

    private fun save() {
        val state = uiState.value
        val current = draft.value
        val primary = state.primaryMuscle ?: return
        if (!state.canSave) return
        draft.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val savedId = if (current.stored == null) {
                exerciseRepository.createExercise(state.name.trim(), state.type, primary, state.secondaryMuscles)
            } else {
                val updated = current.stored.copy(
                    name = if (state.usesTranslatedName) null else state.name.trim(),
                    type = state.type,
                    primaryMuscle = primary,
                    secondaryMuscles = state.secondaryMuscles,
                )
                if (exerciseRepository.updateExercise(updated)) updated.id else null
            }
            draft.update {
                if (savedId != null) it.copy(result = EditorResult.Saved(savedId)) else it.copy(isSaving = false, nameRejected = true)
            }
        }
    }

    private fun delete() {
        val id = exerciseId ?: return
        draft.update { it.copy(confirmingDelete = false) }
        viewModelScope.launch {
            exerciseRepository.deleteExercise(id)
            draft.update { it.copy(result = EditorResult.Deleted) }
        }
    }
}
