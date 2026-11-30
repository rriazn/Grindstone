package com.example.grindstone.ui.workout

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.grindstone.data.Exercise
import com.example.grindstone.data.ExerciseRepository
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.SetValue
import com.example.grindstone.data.WorkoutRepository
import com.example.grindstone.data.WorkoutSet
import com.example.grindstone.data.value
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class WorkoutViewModel @Inject constructor(
    exerciseRepository: ExerciseRepository,
    private val workoutRepository: WorkoutRepository,
    private val clock: Clock,
    private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private data class Form(val reps: String = "", val weight: String = "", val duration: String = "")

    /** The value to log for [type] from its visible fields only, or null while they are invalid */
    private fun Form.toSetValue(type: ExerciseType): SetValue? {
        val reps = (SetInput.parseReps(reps) as? Parsed.Valid)?.value
        val weight = (SetInput.parseWeightKg(weight) as? Parsed.Valid)?.value
        val seconds = (SetInput.parseDurationSeconds(duration) as? Parsed.Valid)?.value
        return when (type) {
            ExerciseType.WEIGHT_REPS -> if (reps != null && weight != null) SetValue.WeightReps(reps, weight) else null
            ExerciseType.REPS -> reps?.let { SetValue.Reps(it) }
            ExerciseType.CARDIO, ExerciseType.STRETCHING -> seconds?.let { SetValue.Duration(it) }
        }
    }

    private val form = MutableStateFlow(Form())

    val uiState: StateFlow<WorkoutUiState> = combine(
        exerciseRepository.observeExercises(),
        workoutRepository.observeSets(),
        savedStateHandle.getStateFlow<String?>(KEY_SELECTED_EXERCISE, null),
        form,
    ) { exercises, sets, selectedId, form ->
        buildState(exercises, sets, selectedId, form)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkoutUiState())

    fun onEvent(event: WorkoutEvent) {
        when (event) {
            is WorkoutEvent.SelectExercise -> savedStateHandle[KEY_SELECTED_EXERCISE] = event.exerciseId
            is WorkoutEvent.RepsChanged -> form.update { it.copy(reps = event.text) }
            is WorkoutEvent.WeightChanged -> form.update { it.copy(weight = event.text) }
            is WorkoutEvent.DurationChanged -> form.update { it.copy(duration = event.text) }
            WorkoutEvent.AddSet -> addSet()
            is WorkoutEvent.DeleteSet -> viewModelScope.launch { workoutRepository.deleteSet(event.setId) }
        }
    }

    private fun addSet() {
        val exercise = uiState.value.selectedExercise ?: return
        val value = form.value.toSetValue(exercise.type) ?: return
        // Inputs are kept so the next (usually identical) set is one tap away
        viewModelScope.launch { workoutRepository.addSet(exercise.id, value) }
    }

    private fun buildState(
        exercises: List<Exercise>,
        sets: List<WorkoutSet>,
        selectedId: String?,
        form: Form,
    ): WorkoutUiState {
        val reps = SetInput.parseReps(form.reps)
        val weight = SetInput.parseWeightKg(form.weight)
        val duration = SetInput.parseDurationSeconds(form.duration)
        val selected = exercises.find { it.id == selectedId } ?: exercises.firstOrNull()
        return WorkoutUiState(
            isLoading = false,
            exercises = exercises,
            selectedExerciseId = selected?.id,
            repsInput = form.reps,
            weightInput = form.weight,
            durationInput = form.duration,
            repsError = reps.visibleError(),
            weightError = weight.visibleError(),
            durationError = duration.visibleError(),
            canAddSet = selected != null && form.toSetValue(selected.type) != null,
            days = groupByDay(sets, exercises.associateBy { it.id }),
        )
    }

    /** [sets] arrive newest first and groupBy keeps order, so days stay newest first */
    private fun groupByDay(sets: List<WorkoutSet>, exercisesById: Map<String, Exercise>): List<DayGroup> {
        val zone = clock.zone
        return sets
            .mapNotNull { set -> exercisesById[set.exerciseId]?.let { Triple(set, it, Instant.ofEpochMilli(set.createdAt).atZone(zone)) } }
            .groupBy({ (_, _, dateTime) -> dateTime.toLocalDate() }) { (set, exercise, dateTime) ->
                LoggedSet(set.id, exercise, set.value(), dateTime.toLocalTime())
            }
            .map { (date, daySets) -> DayGroup(date, daySets) }
    }

    /** An empty field disables "Add set" but is not shown as an error */
    private fun Parsed<*>.visibleError(): InputError? =
        (this as? Parsed.Invalid)?.error?.takeUnless { it == InputError.Empty }

    companion object {
        const val KEY_SELECTED_EXERCISE = "selectedExerciseId"
    }
}
