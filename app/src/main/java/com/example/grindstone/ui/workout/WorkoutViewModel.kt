package com.example.grindstone.ui.workout

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.grindstone.data.Exercise
import com.example.grindstone.data.ExerciseRepository
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.RoutineRepository
import com.example.grindstone.data.RoutineWithExercises
import com.example.grindstone.data.SessionRepository
import com.example.grindstone.data.SessionWithExercises
import com.example.grindstone.data.SetValue
import com.example.grindstone.data.WorkoutRepository
import com.example.grindstone.data.WorkoutSession
import com.example.grindstone.data.WorkoutSet
import com.example.grindstone.data.value
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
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
    routineRepository: RoutineRepository,
    private val sessionRepository: SessionRepository,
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
    private val pendingRoutineId = MutableStateFlow<String?>(null)

    /** The stored data the screen shows, grouped to stay within combine's typed overloads */
    private data class Stored(
        val exercises: List<Exercise>,
        val sets: List<WorkoutSet>,
        val routines: List<RoutineWithExercises>,
        val sessions: List<WorkoutSession>,
        val active: SessionWithExercises?,
    )

    private val stored = combine(
        exerciseRepository.observeExercises(),
        workoutRepository.observeSets(),
        routineRepository.observeRoutines(),
        sessionRepository.observeSessions(),
        sessionRepository.observeActiveSession(),
        ::Stored,
    )

    private val pickerMode = savedStateHandle.getStateFlow(KEY_PICKER_MODE, PickerMode.Exercises.name)
        .map { name -> PickerMode.entries.find { it.name == name } ?: PickerMode.Exercises }

    val uiState: StateFlow<WorkoutUiState> = combine(
        stored,
        savedStateHandle.getStateFlow<String?>(KEY_SELECTED_EXERCISE, null),
        form,
        pickerMode,
        pendingRoutineId,
    ) { stored, selectedId, form, pickerMode, pendingRoutineId ->
        buildState(stored, selectedId, form, pickerMode, pendingRoutineId)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkoutUiState())

    fun onEvent(event: WorkoutEvent) {
        when (event) {
            is WorkoutEvent.SelectExercise -> savedStateHandle[KEY_SELECTED_EXERCISE] = event.exerciseId
            is WorkoutEvent.RepsChanged -> form.update { it.copy(reps = event.text) }
            is WorkoutEvent.WeightChanged -> form.update { it.copy(weight = event.text) }
            is WorkoutEvent.DurationChanged -> form.update { it.copy(duration = event.text) }
            WorkoutEvent.AddSet -> addSet()
            is WorkoutEvent.DeleteSet -> viewModelScope.launch { workoutRepository.deleteSet(event.setId) }
            is WorkoutEvent.SelectPickerMode -> savedStateHandle[KEY_PICKER_MODE] = event.mode.name
            is WorkoutEvent.StartRoutine -> requestStart(event.routineId)
            WorkoutEvent.ConfirmReplace -> pendingRoutineId.value?.let(::start)
            WorkoutEvent.DismissReplace -> pendingRoutineId.value = null
            WorkoutEvent.FinishWorkout -> viewModelScope.launch { sessionRepository.finishActiveSession() }
        }
    }

    /** Replacing a running workout needs a confirmation first */
    private fun requestStart(routineId: String) {
        if (uiState.value.activeWorkout == null) start(routineId) else pendingRoutineId.value = routineId
    }

    private fun start(routineId: String) {
        pendingRoutineId.value = null
        viewModelScope.launch {
            if (!sessionRepository.startSession(routineId)) return@launch
            val first = sessionRepository.observeActiveSession().first()?.items?.firstOrNull()
            if (first != null) savedStateHandle[KEY_SELECTED_EXERCISE] = first.exerciseId
        }
    }

    private fun addSet() {
        val state = uiState.value
        val exercise = state.selectedExercise ?: return
        val value = form.value.toSetValue(exercise.type) ?: return
        // Inputs are kept so the next (usually identical) set is one tap away
        viewModelScope.launch { workoutRepository.addSet(exercise.id, value) }
        val plan = state.activeWorkout?.items?.map {
            if (it.exercise.id == exercise.id) it.copy(setsDone = it.setsDone + 1) else it
        } ?: return
        nextPlanExercise(plan, exercise.id)?.let { savedStateHandle[KEY_SELECTED_EXERCISE] = it }
    }

    private fun buildState(
        stored: Stored,
        selectedId: String?,
        form: Form,
        pickerMode: PickerMode,
        pendingRoutineId: String?,
    ): WorkoutUiState {
        val exercises = stored.exercises
        val exercisesById = exercises.associateBy { it.id }
        val reps = SetInput.parseReps(form.reps)
        val weight = SetInput.parseWeightKg(form.weight)
        val duration = SetInput.parseDurationSeconds(form.duration)
        val selected = exercises.find { it.id == selectedId } ?: exercises.firstOrNull()
        return WorkoutUiState(
            isLoading = false,
            exercises = exercises,
            pickerMode = pickerMode,
            routines = stored.routines.map { RoutineSummary(it.routine.id, it.routine.name, it.items.size) },
            activeWorkout = stored.active?.let { activeWorkout(it, stored.sets, exercisesById) },
            confirmingReplaceRoutineId = pendingRoutineId?.takeIf { id -> stored.routines.any { it.routine.id == id } },
            selectedExerciseId = selected?.id,
            repsInput = form.reps,
            weightInput = form.weight,
            durationInput = form.duration,
            repsError = reps.visibleError(),
            weightError = weight.visibleError(),
            durationError = duration.visibleError(),
            canAddSet = selected != null && form.toSetValue(selected.type) != null,
            days = groupByDay(stored.sets, stored.sessions, exercisesById),
        )
    }

    /** Progress counts the sets logged since the workout started, whatever the plan was before */
    private fun activeWorkout(
        active: SessionWithExercises,
        sets: List<WorkoutSet>,
        exercisesById: Map<String, Exercise>,
    ): ActiveWorkout {
        val done = sets.filter { it.createdAt >= active.session.startedAt }.groupingBy { it.exerciseId }.eachCount()
        val items = active.items.mapNotNull { item ->
            exercisesById[item.exerciseId]?.let { PlanItem(it, item.target, done[it.id] ?: 0) }
        }
        return ActiveWorkout(active.session.id, active.session.routineName, items)
    }

    /** Sets and workout markers merged newest first, a day with only a marker still gets its header */
    private fun groupByDay(
        sets: List<WorkoutSet>,
        sessions: List<WorkoutSession>,
        exercisesById: Map<String, Exercise>,
    ): List<DayGroup> {
        val zone = clock.zone
        fun Long.dateTime() = Instant.ofEpochMilli(this).atZone(zone)
        val setEntries = sets.mapNotNull { set ->
            exercisesById[set.exerciseId]?.let { exercise ->
                val dateTime = set.createdAt.dateTime()
                Triple(set.createdAt, dateTime.toLocalDate(), LoggedSet(set.id, exercise, set.value(), dateTime.toLocalTime()))
            }
        }
        val markerEntries = sessions.map { session ->
            val dateTime = session.startedAt.dateTime()
            Triple(session.startedAt, dateTime.toLocalDate(), WorkoutMarker(session.id, session.routineName, dateTime.toLocalTime()))
        }
        // The sort is stable and sets come first, so a set logged the instant a workout starts stays above its marker
        return (setEntries + markerEntries)
            .sortedByDescending { it.first }
            .groupBy({ it.second }) { it.third }
            .map { (date, entries) -> DayGroup(date, entries) }
    }

    /** An empty field disables "Add set" but is not shown as an error */
    private fun Parsed<*>.visibleError(): InputError? =
        (this as? Parsed.Invalid)?.error?.takeUnless { it == InputError.Empty }

    companion object {
        const val KEY_SELECTED_EXERCISE = "selectedExerciseId"
        const val KEY_PICKER_MODE = "pickerMode"
    }
}
