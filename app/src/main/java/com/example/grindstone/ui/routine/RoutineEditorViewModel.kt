package com.example.grindstone.ui.routine

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.grindstone.data.Exercise
import com.example.grindstone.data.ExerciseRepository
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.RoutineItem
import com.example.grindstone.data.RoutineRepository
import com.example.grindstone.data.SessionRepository
import com.example.grindstone.data.SetTarget
import com.example.grindstone.ui.RoutineEditorDestination
import com.example.grindstone.ui.exercise.ExerciseNameInput
import com.example.grindstone.ui.exercise.NameError
import com.example.grindstone.ui.workout.InputError
import com.example.grindstone.ui.workout.Parsed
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
class RoutineEditorViewModel @Inject constructor(
    exerciseRepository: ExerciseRepository,
    private val routineRepository: RoutineRepository,
    private val sessionRepository: SessionRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private data class ItemDraft(
        val exerciseId: String,
        val sets: Int = DEFAULT_SETS,
        val minReps: String = "",
        val maxReps: String = "",
        val duration: String = "",
    )

    private data class Draft(
        val loaded: Boolean = false,
        val name: String = "",
        val items: List<ItemDraft> = emptyList(),
        val choosingExercise: Boolean = false,
        val confirmingDelete: Boolean = false,
        val isSaving: Boolean = false,
        /** The repository refused the name at save time, cleared by the next edit */
        val nameRejected: Boolean = false,
        val result: RoutineEditorResult? = null,
    )

    private val routineId: String? = savedStateHandle[RoutineEditorDestination.KEY_ROUTINE_ID]
    private val editsWorkout: Boolean = savedStateHandle[RoutineEditorDestination.KEY_EDITS_ACTIVE_WORKOUT] ?: false
    private val mode = when {
        editsWorkout -> EditorMode.EditWorkout
        routineId != null -> EditorMode.EditRoutine
        else -> EditorMode.Create
    }
    private val draft = MutableStateFlow(Draft(loaded = mode == EditorMode.Create))

    val uiState: StateFlow<RoutineEditorUiState> = combine(
        exerciseRepository.observeExercises(),
        routineRepository.observeRoutines(),
        draft,
    ) { exercises, routines, draft ->
        val exercisesById = exercises.associateBy { it.id }
        // Items of an exercise deleted meanwhile just disappear
        val drafts = draft.items.filter { it.exerciseId in exercisesById }
        val items = drafts.mapIndexed { index, item ->
            toEditable(exercisesById.getValue(item.exerciseId), item, index > 0, index < drafts.lastIndex)
        }
        val takenNames = routines.filter { it.routine.id != routineId }.map { it.routine.name }
        val nameError = if (mode == EditorMode.EditWorkout) null else ExerciseNameInput.error(draft.name, takenNames)
        RoutineEditorUiState(
            isLoading = !draft.loaded,
            mode = mode,
            name = draft.name,
            nameError = when {
                nameError == NameError.Empty -> null
                draft.nameRejected -> NameError.Duplicate
                else -> nameError
            },
            items = items,
            availableExercises = exercises.filter { e -> drafts.none { it.exerciseId == e.id } },
            choosingExercise = draft.choosingExercise,
            confirmingDelete = draft.confirmingDelete,
            isSaving = draft.isSaving,
            canSave = draft.loaded && nameError == null && !draft.nameRejected && items.isNotEmpty() &&
                items.all { it.repsError == null && it.durationError == null } && !draft.isSaving,
            result = draft.result,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RoutineEditorUiState(isLoading = mode != EditorMode.Create, mode = mode))

    init {
        if (mode != EditorMode.Create) viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val items = if (mode == EditorMode.EditWorkout) {
            sessionRepository.observeActiveSession().first()?.let { active ->
                "" to active.items.map { RoutineItem(it.exerciseId, it.target) }
            }
        } else {
            routineRepository.observeRoutines().first().find { it.routine.id == routineId }?.let { found ->
                found.routine.name to found.items.map { RoutineItem(it.exerciseId, it.target) }
            }
        }
        draft.update {
            if (items == null) {
                it.copy(loaded = true, result = RoutineEditorResult.NotFound)
            } else {
                it.copy(loaded = true, name = items.first, items = items.second.map(::toDraft))
            }
        }
    }

    private fun toDraft(item: RoutineItem): ItemDraft {
        val target = item.target
        return ItemDraft(
            exerciseId = item.exerciseId,
            sets = target.sets,
            // An exact target lives in the first field only
            minReps = target.minReps?.toString().orEmpty(),
            maxReps = if (target.minReps == target.maxReps) "" else target.maxReps?.toString().orEmpty(),
            duration = target.durationSeconds?.let(RoutineInput::formatMinutes).orEmpty(),
        )
    }

    private fun toEditable(exercise: Exercise, item: ItemDraft, canMoveUp: Boolean, canMoveDown: Boolean): EditableItem {
        val usesReps = exercise.type.usesReps()
        val reps = if (usesReps) RoutineInput.parseRepRange(item.minReps, item.maxReps) else RepRange.None
        val duration = if (usesReps) Parsed.Valid(null) else RoutineInput.parseTargetDuration(item.duration)
        return EditableItem(
            exercise = exercise,
            sets = item.sets,
            minReps = item.minReps,
            maxReps = item.maxReps,
            duration = item.duration,
            repsError = (reps as? RepRange.Invalid)?.error,
            durationError = (duration as? Parsed.Invalid)?.error?.takeUnless { it == InputError.Empty },
            canMoveUp = canMoveUp,
            canMoveDown = canMoveDown,
        )
    }

    private fun ExerciseType.usesReps() = this == ExerciseType.WEIGHT_REPS || this == ExerciseType.REPS

    fun onEvent(event: RoutineEditorEvent) {
        when (event) {
            is RoutineEditorEvent.NameChanged ->
                draft.update { it.copy(name = event.text, nameRejected = false) }
            RoutineEditorEvent.RequestAddExercise -> draft.update { it.copy(choosingExercise = true) }
            RoutineEditorEvent.DismissAddExercise -> draft.update { it.copy(choosingExercise = false) }
            is RoutineEditorEvent.AddExercise -> draft.update {
                if (it.items.any { item -> item.exerciseId == event.exerciseId }) {
                    it.copy(choosingExercise = false)
                } else {
                    it.copy(items = it.items + ItemDraft(event.exerciseId), choosingExercise = false)
                }
            }
            is RoutineEditorEvent.RemoveExercise ->
                draft.update { it.copy(items = it.items.filterNot { item -> item.exerciseId == event.exerciseId }) }
            is RoutineEditorEvent.MoveUp -> move(event.exerciseId, -1)
            is RoutineEditorEvent.MoveDown -> move(event.exerciseId, 1)
            is RoutineEditorEvent.SetsChanged ->
                edit(event.exerciseId) { it.copy(sets = RoutineInput.clampSets(event.sets)) }
            is RoutineEditorEvent.MinRepsChanged -> edit(event.exerciseId) { it.copy(minReps = event.text) }
            is RoutineEditorEvent.MaxRepsChanged -> edit(event.exerciseId) { it.copy(maxReps = event.text) }
            is RoutineEditorEvent.DurationChanged -> edit(event.exerciseId) { it.copy(duration = event.text) }
            RoutineEditorEvent.Save -> save()
            RoutineEditorEvent.RequestDelete ->
                if (mode == EditorMode.EditRoutine) draft.update { it.copy(confirmingDelete = true) }
            RoutineEditorEvent.DismissDelete -> draft.update { it.copy(confirmingDelete = false) }
            RoutineEditorEvent.ConfirmDelete -> delete()
        }
    }

    private fun edit(exerciseId: String, change: (ItemDraft) -> ItemDraft) = draft.update {
        it.copy(items = it.items.map { item -> if (item.exerciseId == exerciseId) change(item) else item })
    }

    private fun move(exerciseId: String, by: Int) = draft.update {
        val from = it.items.indexOfFirst { item -> item.exerciseId == exerciseId }
        val to = from + by
        if (from < 0 || to !in it.items.indices) {
            it
        } else {
            it.copy(items = it.items.toMutableList().apply { add(to, removeAt(from)) })
        }
    }

    /** The plan as stored: fields that do not fit the exercise's type are dropped */
    private fun plan(state: RoutineEditorUiState): List<RoutineItem> = state.items.map { item ->
        val target = if (item.exercise.type.usesReps()) {
            val range = RoutineInput.parseRepRange(item.minReps, item.maxReps) as? RepRange.Valid
            SetTarget(item.sets, range?.min, range?.max)
        } else {
            val seconds = (RoutineInput.parseTargetDuration(item.duration) as? Parsed.Valid)?.value
            SetTarget(item.sets, durationSeconds = seconds)
        }
        RoutineItem(item.exercise.id, target)
    }

    private fun save() {
        val state = uiState.value
        if (!state.canSave) return
        val name = state.name.trim()
        val items = plan(state)
        draft.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            val saved = when (mode) {
                EditorMode.Create -> routineRepository.createRoutine(name, items) != null
                EditorMode.EditRoutine -> routineRepository.updateRoutine(checkNotNull(routineId), name, items)
                EditorMode.EditWorkout -> {
                    sessionRepository.updateActivePlan(items)
                    true
                }
            }
            draft.update {
                if (saved) it.copy(result = RoutineEditorResult.Saved) else it.copy(isSaving = false, nameRejected = true)
            }
        }
    }

    private fun delete() {
        val id = routineId ?: return
        draft.update { it.copy(confirmingDelete = false) }
        viewModelScope.launch {
            routineRepository.deleteRoutine(id)
            draft.update { it.copy(result = RoutineEditorResult.Deleted) }
        }
    }

    companion object {
        const val DEFAULT_SETS = 3
    }
}
