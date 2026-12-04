package com.example.grindstone.ui.workout

import com.example.grindstone.data.Exercise
import com.example.grindstone.data.SetValue
import java.time.LocalDate
import java.time.LocalTime

enum class PickerMode { Exercises, Routines }

data class WorkoutUiState(
    val isLoading: Boolean = true,
    val exercises: List<Exercise> = emptyList(),
    val pickerMode: PickerMode = PickerMode.Exercises,
    val routines: List<RoutineSummary> = emptyList(),
    /** The running workout, null when none runs */
    val activeWorkout: ActiveWorkout? = null,
    /** A routine waiting for the user to confirm that it replaces the running workout */
    val confirmingReplaceRoutineId: String? = null,
    val selectedExerciseId: String? = null,
    val repsInput: String = "",
    val weightInput: String = "",
    val durationInput: String = "",
    /** Null while the field is valid or still empty */
    val repsError: InputError? = null,
    val weightError: InputError? = null,
    val durationError: InputError? = null,
    val canAddSet: Boolean = false,
    /** Newest day first; sets within a day newest first */
    val days: List<DayGroup> = emptyList(),
) {
    val selectedExercise: Exercise? get() = exercises.find { it.id == selectedExerciseId }
}

data class RoutineSummary(val id: String, val name: String, val exerciseCount: Int)

data class ActiveWorkout(val sessionId: String, val name: String, val items: List<PlanItem>)

/** Newest first within a day */
data class DayGroup(val date: LocalDate, val entries: List<LogEntry>) {
    val sets: List<LoggedSet> get() = entries.filterIsInstance<LoggedSet>()
}

sealed interface LogEntry

data class LoggedSet(
    val id: String,
    val exercise: Exercise,
    val value: SetValue,
    val time: LocalTime,
) : LogEntry

/** Delimiter in the log: the workout started here, sets above it belong to it */
data class WorkoutMarker(val sessionId: String, val routineName: String, val time: LocalTime) : LogEntry

sealed interface WorkoutEvent {
    data class SelectExercise(val exerciseId: String) : WorkoutEvent
    data class RepsChanged(val text: String) : WorkoutEvent
    data class WeightChanged(val text: String) : WorkoutEvent
    data class DurationChanged(val text: String) : WorkoutEvent
    data object AddSet : WorkoutEvent
    data class SelectPickerMode(val mode: PickerMode) : WorkoutEvent
    data class StartRoutine(val routineId: String) : WorkoutEvent
    data object ConfirmReplace : WorkoutEvent
    data object DismissReplace : WorkoutEvent
    data object FinishWorkout : WorkoutEvent
    data class DeleteSet(val setId: String) : WorkoutEvent
}
