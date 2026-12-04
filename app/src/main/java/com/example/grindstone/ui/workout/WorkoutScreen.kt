package com.example.grindstone.ui.workout

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.grindstone.R
import com.example.grindstone.data.Exercise
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.SEEDED_EXERCISES
import com.example.grindstone.data.SetTarget
import com.example.grindstone.data.SetValue
import com.example.grindstone.ui.exercise.muscleNameRes
import com.example.grindstone.ui.theme.GrindstoneTheme
import kotlinx.coroutines.flow.filterIsInstance
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

object WorkoutTestTags {
    const val SET_LIST = "set_list"
    const val REPS_INPUT = "reps_input"
    const val WEIGHT_INPUT = "weight_input"
    const val DURATION_INPUT = "duration_input"
    const val SELECTED_EXERCISE_MUSCLES = "selected_exercise_muscles"
    const val NEW_EXERCISE_CHIP = "new_exercise_chip"
    const val EDIT_EXERCISE_BUTTON = "edit_exercise_button"
    const val ADD_SET_BUTTON = "add_set_button"
    const val EMPTY_STATE = "empty_state"
    const val PICKER_MODE_EXERCISES = "picker_mode_exercises"
    const val PICKER_MODE_ROUTINES = "picker_mode_routines"
    const val NEW_ROUTINE_CHIP = "new_routine_chip"
    const val ROUTINES_EMPTY = "routines_empty"
    const val SELECTED_EXERCISE_NAME = "selected_exercise_name"
    const val PLAN_CARD = "plan_card"
    const val EDIT_WORKOUT_BUTTON = "edit_workout_button"
    const val FINISH_WORKOUT_BUTTON = "finish_workout_button"
    const val REPLACE_DIALOG = "replace_dialog"
    const val REPLACE_CONFIRM_BUTTON = "replace_confirm_button"
    const val REPLACE_DISMISS_BUTTON = "replace_dismiss_button"
    fun exerciseChip(exerciseId: String) = "exercise_chip_$exerciseId"
    fun dayHeader(date: LocalDate) = "day_header_$date"
    fun setRow(setId: String) = "set_row_$setId"
    fun deleteSet(setId: String) = "delete_set_$setId"
    fun routineRow(routineId: String) = "routine_row_$routineId"
    fun editRoutine(routineId: String) = "edit_routine_$routineId"
    fun planRow(exerciseId: String) = "plan_row_$exerciseId"
    fun workoutMarker(sessionId: String) = "workout_marker_$sessionId"
}

/** Stateful entry point: wires the Hilt ViewModel to the stateless [WorkoutScreen] */
@Composable
fun WorkoutRoute(
    viewModel: WorkoutViewModel = hiltViewModel(),
    onCreateExercise: () -> Unit,
    onEditExercise: (String) -> Unit,
    onCreateRoutine: () -> Unit,
    onEditRoutine: (String) -> Unit,
    onEditActiveWorkout: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    WorkoutScreen(
        state = state,
        onEvent = viewModel::onEvent,
        onCreateExercise = onCreateExercise,
        onEditExercise = onEditExercise,
        onCreateRoutine = onCreateRoutine,
        onEditRoutine = onEditRoutine,
        onEditActiveWorkout = onEditActiveWorkout,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(
    state: WorkoutUiState,
    onEvent: (WorkoutEvent) -> Unit,
    onCreateExercise: () -> Unit,
    onEditExercise: (String) -> Unit,
    onCreateRoutine: () -> Unit,
    onEditRoutine: (String) -> Unit,
    onEditActiveWorkout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    // Dragging the list closes the keyboard, which would otherwise leave no room to scroll the sets
    LaunchedEffect(listState, focusManager) {
        listState.interactionSource.interactions
            .filterIsInstance<DragInteraction.Start>()
            .collect { focusManager.clearFocus() }
    }
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .testTag(WorkoutTestTags.SET_LIST),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "mode") {
                PickerModeToggle(state.pickerMode, onEvent)
            }
            item(key = "picker") {
                when (state.pickerMode) {
                    PickerMode.Exercises ->
                        ExercisePicker(state.exercises, state.selectedExercise, onEvent, onCreateExercise, onEditExercise)
                    PickerMode.Routines -> RoutinePicker(state.routines, onEvent, onCreateRoutine, onEditRoutine)
                }
            }
            state.activeWorkout?.let { workout ->
                item(key = "plan") {
                    PlanCard(workout, state.selectedExerciseId, onEvent, onEditActiveWorkout)
                }
            }
            val selected = state.selectedExercise
            if (state.pickerMode == PickerMode.Routines && selected != null) {
                item(key = "selected") {
                    Text(
                        text = exerciseName(selected),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag(WorkoutTestTags.SELECTED_EXERCISE_NAME),
                    )
                }
            }
            item(key = "inputs") {
                SetInputs(state, onEvent)
            }
            item(key = "add") {
                Button(
                    onClick = { onEvent(WorkoutEvent.AddSet) },
                    enabled = state.canAddSet,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(WorkoutTestTags.ADD_SET_BUTTON),
                ) {
                    Text(stringResource(R.string.add_set))
                }
            }
            if (!state.isLoading && state.days.isEmpty()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.empty_state),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(vertical = 32.dp)
                            .testTag(WorkoutTestTags.EMPTY_STATE),
                    )
                }
            }
            state.days.forEach { day ->
                item(key = "day_${day.date}") {
                    DayHeader(day.date)
                }
                items(
                    day.entries,
                    key = { entry ->
                        when (entry) {
                            is LoggedSet -> entry.id
                            is WorkoutMarker -> "marker_${entry.sessionId}"
                        }
                    },
                ) { entry ->
                    when (entry) {
                        is LoggedSet -> SetRow(entry, onDelete = { onEvent(WorkoutEvent.DeleteSet(entry.id)) })
                        is WorkoutMarker -> WorkoutMarkerRow(entry)
                    }
                }
            }
        }
        state.confirmingReplaceRoutineId?.let { routineId ->
            ReplaceWorkoutDialog(
                runningName = state.activeWorkout?.name.orEmpty(),
                newName = state.routines.find { it.id == routineId }?.name.orEmpty(),
                onEvent = onEvent,
            )
        }
    }
}

@Composable
private fun PickerModeToggle(mode: PickerMode, onEvent: (WorkoutEvent) -> Unit) {
    val modes = listOf(
        Triple(PickerMode.Exercises, R.string.picker_mode_exercises, WorkoutTestTags.PICKER_MODE_EXERCISES),
        Triple(PickerMode.Routines, R.string.picker_mode_routines, WorkoutTestTags.PICKER_MODE_ROUTINES),
    )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        modes.forEachIndexed { index, (option, label, tag) ->
            SegmentedButton(
                selected = option == mode,
                onClick = { onEvent(WorkoutEvent.SelectPickerMode(option)) },
                shape = SegmentedButtonDefaults.itemShape(index, modes.size),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag(tag),
            ) {
                Text(stringResource(label))
            }
        }
    }
}

@Composable
private fun RoutinePicker(
    routines: List<RoutineSummary>,
    onEvent: (WorkoutEvent) -> Unit,
    onCreateRoutine: () -> Unit,
    onEditRoutine: (String) -> Unit,
) {
    Column {
        Text(
            text = stringResource(R.string.routine_picker_label),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() },
        )
        if (routines.isEmpty()) {
            Text(
                text = stringResource(R.string.routines_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .testTag(WorkoutTestTags.ROUTINES_EMPTY),
            )
        }
        routines.forEach { routine ->
            ListItem(
                headlineContent = { Text(routine.name) },
                supportingContent = {
                    Text(pluralStringResource(R.plurals.routine_exercise_count, routine.exerciseCount, routine.exerciseCount))
                },
                trailingContent = {
                    IconButton(
                        onClick = { onEditRoutine(routine.id) },
                        modifier = Modifier.testTag(WorkoutTestTags.editRoutine(routine.id)),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit),
                            contentDescription = stringResource(R.string.edit_routine_description, routine.name),
                        )
                    }
                },
                modifier = Modifier
                    .clickable(
                        onClickLabel = stringResource(R.string.start_routine_description, routine.name),
                        role = Role.Button,
                        onClick = { onEvent(WorkoutEvent.StartRoutine(routine.id)) },
                    )
                    .testTag(WorkoutTestTags.routineRow(routine.id)),
            )
        }
        AssistChip(
            onClick = onCreateRoutine,
            label = { Text(stringResource(R.string.new_routine)) },
            leadingIcon = {
                Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null)
            },
            modifier = Modifier.testTag(WorkoutTestTags.NEW_ROUTINE_CHIP),
        )
    }
}

@Composable
private fun PlanCard(
    workout: ActiveWorkout,
    selectedId: String?,
    onEvent: (WorkoutEvent) -> Unit,
    onEditWorkout: () -> Unit,
) {
    OutlinedCard(modifier = Modifier
        .fillMaxWidth()
        .testTag(WorkoutTestTags.PLAN_CARD)) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp, end = 4.dp),
            ) {
                Text(
                    text = workout.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() },
                )
                IconButton(
                    onClick = onEditWorkout,
                    modifier = Modifier.testTag(WorkoutTestTags.EDIT_WORKOUT_BUTTON),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = stringResource(R.string.edit_workout_description, workout.name),
                    )
                }
                TextButton(
                    onClick = { onEvent(WorkoutEvent.FinishWorkout) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(WorkoutTestTags.FINISH_WORKOUT_BUTTON),
                ) {
                    Text(stringResource(R.string.finish_workout))
                }
            }
            workout.items.forEach { item ->
                PlanRow(item, selected = item.exercise.id == selectedId, onSelect = {
                    onEvent(WorkoutEvent.SelectExercise(item.exercise.id))
                })
            }
        }
    }
}

@Composable
private fun PlanRow(item: PlanItem, selected: Boolean, onSelect: () -> Unit) {
    ListItem(
        headlineContent = { Text(exerciseName(item.exercise)) },
        supportingContent = { Text(planSummary(item)) },
        leadingContent = if (item.isDone) {
            {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = stringResource(R.string.plan_done_description),
                )
            }
        } else {
            null
        },
        colors = ListItemDefaults.colors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        ),
        modifier = Modifier
            .selectable(selected = selected, role = Role.Tab, onClick = onSelect)
            .testTag(WorkoutTestTags.planRow(item.exercise.id)),
    )
}

/** "1/3 sets · 8–12 reps", the second part is left out when the plan sets no target */
@Composable
private fun planSummary(item: PlanItem): String {
    val minutesFormat = remember {
        NumberFormat.getNumberInstance().apply { maximumFractionDigits = SetInput.MAX_DURATION_DECIMALS }
    }
    val target = item.target
    val progress = pluralStringResource(R.plurals.plan_progress, target.sets, item.setsDone, target.sets)
    val min = target.minReps
    val max = target.maxReps
    val seconds = target.durationSeconds
    val detail = when {
        item.exercise.type == ExerciseType.WEIGHT_REPS || item.exercise.type == ExerciseType.REPS -> when {
            min == null || max == null -> null
            min == max -> pluralStringResource(R.plurals.set_summary_reps, min, min)
            else -> stringResource(R.string.plan_reps_range, min, max)
        }
        seconds != null -> stringResource(R.string.set_summary_duration, minutesFormat.format(seconds / 60.0))
        else -> null
    }
    return if (detail == null) progress else stringResource(R.string.plan_item_summary, progress, detail)
}

@Composable
private fun WorkoutMarkerRow(marker: WorkoutMarker) {
    val timeFormatter = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag(WorkoutTestTags.workoutMarker(marker.sessionId)),
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f))
        Text(
            text = stringResource(R.string.workout_started, marker.routineName, marker.time.format(timeFormatter)),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 12.dp),
        )
        HorizontalDivider(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ReplaceWorkoutDialog(runningName: String, newName: String, onEvent: (WorkoutEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(WorkoutEvent.DismissReplace) },
        title = { Text(stringResource(R.string.replace_workout_title)) },
        text = { Text(stringResource(R.string.replace_workout_message, runningName, newName)) },
        confirmButton = {
            TextButton(
                onClick = { onEvent(WorkoutEvent.ConfirmReplace) },
                modifier = Modifier.testTag(WorkoutTestTags.REPLACE_CONFIRM_BUTTON),
            ) {
                Text(stringResource(R.string.replace_workout_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onEvent(WorkoutEvent.DismissReplace) },
                modifier = Modifier.testTag(WorkoutTestTags.REPLACE_DISMISS_BUTTON),
            ) {
                Text(stringResource(R.string.delete_dismiss))
            }
        },
        modifier = Modifier.testTag(WorkoutTestTags.REPLACE_DIALOG),
    )
}

@Composable
private fun ExercisePicker(
    exercises: List<Exercise>,
    selected: Exercise?,
    onEvent: (WorkoutEvent) -> Unit,
    onCreateExercise: () -> Unit,
    onEditExercise: (String) -> Unit,
) {
    Column {
        Text(
            text = stringResource(R.string.exercise_picker_label),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            exercises.forEach { exercise ->
                FilterChip(
                    selected = exercise.id == selected?.id,
                    onClick = { onEvent(WorkoutEvent.SelectExercise(exercise.id)) },
                    label = { Text(exerciseName(exercise)) },
                    modifier = Modifier.testTag(WorkoutTestTags.exerciseChip(exercise.id)),
                )
            }
            AssistChip(
                onClick = onCreateExercise,
                label = { Text(stringResource(R.string.new_exercise)) },
                leadingIcon = {
                    Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null)
                },
                modifier = Modifier.testTag(WorkoutTestTags.NEW_EXERCISE_CHIP),
            )
        }
        if (selected != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = musclesText(selected),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(WorkoutTestTags.SELECTED_EXERCISE_MUSCLES),
                )
                IconButton(
                    onClick = { onEditExercise(selected.id) },
                    modifier = Modifier.testTag(WorkoutTestTags.EDIT_EXERCISE_BUTTON),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_edit),
                        contentDescription = stringResource(R.string.edit_exercise_description, exerciseName(selected)),
                    )
                }
            }
        }
    }
}

@Composable
private fun musclesText(exercise: Exercise): String {
    val primary = stringResource(muscleNameRes(exercise.primaryMuscle))
    if (exercise.secondaryMuscles.isEmpty()) return stringResource(R.string.exercise_muscles_primary_only, primary)
    val secondary = exercise.secondaryMuscles
        .sortedBy { it.ordinal }
        .map { stringResource(muscleNameRes(it)) }
        .joinToString(", ")
    return stringResource(R.string.exercise_muscles, primary, secondary)
}

@Composable
private fun SetInputs(state: WorkoutUiState, onEvent: (WorkoutEvent) -> Unit) {
    val type = state.selectedExercise?.type ?: return
    val addWhenDone = KeyboardActions(onDone = { if (state.canAddSet) onEvent(WorkoutEvent.AddSet) })
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (type == ExerciseType.WEIGHT_REPS || type == ExerciseType.REPS) {
            val repsIsLast = type == ExerciseType.REPS
            OutlinedTextField(
                value = state.repsInput,
                onValueChange = { onEvent(WorkoutEvent.RepsChanged(it)) },
                label = { Text(stringResource(R.string.reps_label)) },
                isError = state.repsError != null,
                supportingText = state.repsError?.let { error -> { Text(repsErrorText(error)) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = if (repsIsLast) ImeAction.Done else ImeAction.Next,
                ),
                keyboardActions = if (repsIsLast) addWhenDone else KeyboardActions.Default,
                modifier = Modifier
                    .weight(1f)
                    .testTag(WorkoutTestTags.REPS_INPUT),
            )
        }
        if (type == ExerciseType.WEIGHT_REPS) {
            OutlinedTextField(
                value = state.weightInput,
                onValueChange = { onEvent(WorkoutEvent.WeightChanged(it)) },
                label = { Text(stringResource(R.string.weight_label)) },
                isError = state.weightError != null,
                supportingText = state.weightError?.let { error -> { Text(weightErrorText(error)) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = addWhenDone,
                modifier = Modifier
                    .weight(1f)
                    .testTag(WorkoutTestTags.WEIGHT_INPUT),
            )
        }
        if (type == ExerciseType.CARDIO || type == ExerciseType.STRETCHING) {
            OutlinedTextField(
                value = state.durationInput,
                onValueChange = { onEvent(WorkoutEvent.DurationChanged(it)) },
                label = { Text(stringResource(R.string.duration_label)) },
                isError = state.durationError != null,
                supportingText = state.durationError?.let { error -> { Text(durationErrorText(error)) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = addWhenDone,
                modifier = Modifier
                    .weight(1f)
                    .testTag(WorkoutTestTags.DURATION_INPUT),
            )
        }
    }
}

@Composable
private fun repsErrorText(error: InputError): String = when (error) {
    InputError.OutOfRange ->
        stringResource(R.string.reps_error_out_of_range, SetInput.MIN_REPS, SetInput.MAX_REPS)
    InputError.Empty, InputError.NotANumber, InputError.TooManyDecimals ->
        stringResource(R.string.reps_error_not_a_number)
}

@Composable
private fun weightErrorText(error: InputError): String = when (error) {
    InputError.OutOfRange -> stringResource(
        R.string.weight_error_out_of_range,
        SetInput.MIN_WEIGHT_KG,
        SetInput.MAX_WEIGHT_KG,
    )
    InputError.TooManyDecimals -> pluralStringResource(
        R.plurals.error_too_many_decimals,
        SetInput.MAX_WEIGHT_DECIMALS,
        SetInput.MAX_WEIGHT_DECIMALS,
    )
    InputError.Empty, InputError.NotANumber -> stringResource(R.string.weight_error_not_a_number)
}

@Composable
internal fun durationErrorText(error: InputError): String = when (error) {
    InputError.OutOfRange -> stringResource(R.string.duration_error_out_of_range, SetInput.MAX_DURATION_MINUTES)
    InputError.TooManyDecimals -> pluralStringResource(
        R.plurals.error_too_many_decimals,
        SetInput.MAX_DURATION_DECIMALS,
        SetInput.MAX_DURATION_DECIMALS,
    )
    InputError.Empty, InputError.NotANumber -> stringResource(R.string.duration_error_not_a_number)
}

@Composable
private fun DayHeader(date: LocalDate) {
    val formatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL) }
    Column(modifier = Modifier.padding(top = 16.dp)) {
        Text(
            text = date.format(formatter),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .semantics { heading() }
                .testTag(WorkoutTestTags.dayHeader(date)),
        )
        HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun SetRow(set: LoggedSet, onDelete: () -> Unit) {
    val numberFormat = remember {
        NumberFormat.getNumberInstance().apply { maximumFractionDigits = SetInput.MAX_WEIGHT_DECIMALS }
    }
    val minutesFormat = remember {
        NumberFormat.getNumberInstance().apply { maximumFractionDigits = SetInput.MAX_DURATION_DECIMALS }
    }
    val timeFormatter = remember { DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT) }
    val name = exerciseName(set.exercise)
    val summary = when (val value = set.value) {
        is SetValue.WeightReps ->
            stringResource(R.string.set_summary, value.reps, numberFormat.format(value.weightKg))
        is SetValue.Reps -> pluralStringResource(R.plurals.set_summary_reps, value.reps, value.reps)
        is SetValue.Duration ->
            stringResource(R.string.set_summary_duration, minutesFormat.format(value.seconds / 60.0))
    }
    ListItem(
        headlineContent = { Text(name) },
        supportingContent = { Text(summary) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(set.time.format(timeFormatter), style = MaterialTheme.typography.labelMedium)
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag(WorkoutTestTags.deleteSet(set.id)),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = stringResource(R.string.delete_set_description, name, summary),
                    )
                }
            }
        },
        modifier = Modifier.testTag(WorkoutTestTags.setRow(set.id)),
    )
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WorkoutScreenPreview() {
    val today = LocalDate.of(2026, 10, 7)
    val squat = SEEDED_EXERCISES.single { it.id == "squat" }
    val pullUp = SEEDED_EXERCISES.single { it.id == "pull_up" }
    GrindstoneTheme(dynamicColor = false) {
        WorkoutScreen(
            state = WorkoutUiState(
                isLoading = false,
                exercises = SEEDED_EXERCISES,
                selectedExerciseId = "squat",
                repsInput = "5",
                weightInput = "102,5",
                canAddSet = true,
                pickerMode = PickerMode.Routines,
                routines = listOf(RoutineSummary("r1", "Leg day", 2), RoutineSummary("r2", "Pull day", 3)),
                activeWorkout = ActiveWorkout(
                    sessionId = "w1",
                    name = "Leg day",
                    items = listOf(
                        PlanItem(squat, SetTarget(3, 5, 8), setsDone = 2),
                        PlanItem(SEEDED_EXERCISES.single { it.id == "leg_press" }, SetTarget(2), setsDone = 0),
                    ),
                ),
                days = listOf(
                    DayGroup(
                        today,
                        listOf(
                            LoggedSet("2", squat, SetValue.WeightReps(5, 102.5), LocalTime.of(18, 42)),
                            LoggedSet("1", squat, SetValue.WeightReps(5, 100.0), LocalTime.of(18, 37)),
                            WorkoutMarker("w1", "Leg day", LocalTime.of(18, 30)),
                            LoggedSet("0", pullUp, SetValue.WeightReps(8, 0.0), LocalTime.of(7, 5)),
                        ),
                    ),
                ),
            ),
            onEvent = {},
            onCreateExercise = {},
            onEditExercise = {},
            onCreateRoutine = {},
            onEditRoutine = {},
            onEditActiveWorkout = {},
        )
    }
}
