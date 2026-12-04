package com.example.grindstone.ui.routine

import android.content.res.Configuration
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.grindstone.R
import com.example.grindstone.data.Exercise
import com.example.grindstone.data.ExerciseType
import com.example.grindstone.data.SEEDED_EXERCISES
import com.example.grindstone.ui.exercise.ExerciseNameInput
import com.example.grindstone.ui.exercise.NameError
import com.example.grindstone.ui.theme.GrindstoneTheme
import com.example.grindstone.ui.workout.SetInput
import com.example.grindstone.ui.workout.durationErrorText
import com.example.grindstone.ui.workout.exerciseName

object RoutineEditorTestTags {
    const val CLOSE_BUTTON = "routine_close_button"
    const val TITLE = "routine_title"
    const val NAME_INPUT = "routine_name_input"
    const val EMPTY_HINT = "routine_empty_hint"
    const val ADD_EXERCISE_BUTTON = "routine_add_exercise_button"
    const val SAVE_BUTTON = "routine_save_button"
    const val DELETE_BUTTON = "routine_delete_button"
    const val DELETE_CONFIRM_BUTTON = "routine_delete_confirm_button"
    const val DELETE_DISMISS_BUTTON = "routine_delete_dismiss_button"
    const val PICKER_DIALOG = "routine_picker_dialog"
    const val PICKER_EMPTY = "routine_picker_empty"
    const val PICKER_CANCEL = "routine_picker_cancel"
    const val LOADING = "routine_loading"
    fun item(exerciseId: String) = "routine_item_$exerciseId"
    fun moveUp(exerciseId: String) = "routine_move_up_$exerciseId"
    fun moveDown(exerciseId: String) = "routine_move_down_$exerciseId"
    fun remove(exerciseId: String) = "routine_remove_$exerciseId"
    fun moreSets(exerciseId: String) = "routine_more_sets_$exerciseId"
    fun fewerSets(exerciseId: String) = "routine_fewer_sets_$exerciseId"
    fun sets(exerciseId: String) = "routine_sets_$exerciseId"
    fun minReps(exerciseId: String) = "routine_min_reps_$exerciseId"
    fun maxReps(exerciseId: String) = "routine_max_reps_$exerciseId"
    fun repsError(exerciseId: String) = "routine_reps_error_$exerciseId"
    fun duration(exerciseId: String) = "routine_duration_$exerciseId"
    fun pickExercise(exerciseId: String) = "routine_pick_$exerciseId"
}

/** Stateful entry point: closes once the editor reports any result */
@Composable
fun RoutineEditorRoute(
    viewModel: RoutineEditorViewModel = hiltViewModel(),
    onClose: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.result) { if (state.result != null) onClose() }
    RoutineEditorScreen(state = state, onEvent = viewModel::onEvent, onClose = onClose)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutineEditorScreen(
    state: RoutineEditorUiState,
    onEvent: (RoutineEditorEvent) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(
                            when (state.mode) {
                                EditorMode.Create -> R.string.new_routine
                                EditorMode.EditRoutine -> R.string.edit_routine_title
                                EditorMode.EditWorkout -> R.string.edit_workout_title
                            },
                        ),
                        modifier = Modifier.testTag(RoutineEditorTestTags.TITLE),
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag(RoutineEditorTestTags.CLOSE_BUTTON),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.close_editor_description),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.testTag(RoutineEditorTestTags.LOADING))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (state.mode != EditorMode.EditWorkout) NameField(state, onEvent)
                Text(
                    text = stringResource(R.string.routine_exercises_heading),
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.semantics { heading() },
                )
                if (state.items.isEmpty()) {
                    Text(
                        text = stringResource(R.string.routine_exercises_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag(RoutineEditorTestTags.EMPTY_HINT),
                    )
                }
                state.items.forEach { item -> ItemCard(item, onEvent) }
                OutlinedButton(
                    onClick = { onEvent(RoutineEditorEvent.RequestAddExercise) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(RoutineEditorTestTags.ADD_EXERCISE_BUTTON),
                ) {
                    Icon(painter = painterResource(R.drawable.ic_add), contentDescription = null)
                    Text(
                        text = stringResource(R.string.add_exercise_to_routine),
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                Button(
                    onClick = { onEvent(RoutineEditorEvent.Save) },
                    enabled = state.canSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag(RoutineEditorTestTags.SAVE_BUTTON),
                ) {
                    Text(stringResource(R.string.save_routine))
                }
                if (state.mode == EditorMode.EditRoutine) {
                    OutlinedButton(
                        onClick = { onEvent(RoutineEditorEvent.RequestDelete) },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag(RoutineEditorTestTags.DELETE_BUTTON),
                    ) {
                        Text(stringResource(R.string.delete_routine))
                    }
                }
            }
        }
        if (state.choosingExercise) ExercisePickerDialog(state.availableExercises, onEvent)
        if (state.confirmingDelete) DeleteDialog(state.name, onEvent)
    }
}

@Composable
private fun NameField(state: RoutineEditorUiState, onEvent: (RoutineEditorEvent) -> Unit) {
    OutlinedTextField(
        value = state.name,
        onValueChange = { onEvent(RoutineEditorEvent.NameChanged(it)) },
        label = { Text(stringResource(R.string.routine_name_label)) },
        isError = state.nameError != null,
        supportingText = state.nameError?.let { error -> { Text(nameErrorText(error)) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(RoutineEditorTestTags.NAME_INPUT),
    )
}

@Composable
private fun nameErrorText(error: NameError): String = when (error) {
    NameError.Empty -> stringResource(R.string.exercise_name_error_empty)
    NameError.Duplicate -> stringResource(R.string.routine_name_error_duplicate)
    NameError.TooLong -> pluralStringResource(
        R.plurals.exercise_name_error_too_long,
        ExerciseNameInput.MAX_LENGTH,
        ExerciseNameInput.MAX_LENGTH,
    )
}

@Composable
private fun ItemCard(item: EditableItem, onEvent: (RoutineEditorEvent) -> Unit) {
    val id = item.exercise.id
    val name = exerciseName(item.exercise)
    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(RoutineEditorTestTags.item(id)),
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { onEvent(RoutineEditorEvent.MoveUp(id)) },
                    enabled = item.canMoveUp,
                    modifier = Modifier.testTag(RoutineEditorTestTags.moveUp(id)),
                ) {
                    Icon(painterResource(R.drawable.ic_arrow_up), stringResource(R.string.move_up_description, name))
                }
                IconButton(
                    onClick = { onEvent(RoutineEditorEvent.MoveDown(id)) },
                    enabled = item.canMoveDown,
                    modifier = Modifier.testTag(RoutineEditorTestTags.moveDown(id)),
                ) {
                    Icon(painterResource(R.drawable.ic_arrow_down), stringResource(R.string.move_down_description, name))
                }
                IconButton(
                    onClick = { onEvent(RoutineEditorEvent.RemoveExercise(id)) },
                    modifier = Modifier.testTag(RoutineEditorTestTags.remove(id)),
                ) {
                    Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.remove_exercise_description, name))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onEvent(RoutineEditorEvent.SetsChanged(id, item.sets - 1)) },
                    enabled = item.sets > RoutineInput.MIN_SETS,
                    modifier = Modifier.testTag(RoutineEditorTestTags.fewerSets(id)),
                ) {
                    Icon(painterResource(R.drawable.ic_remove), stringResource(R.string.fewer_sets_description, name))
                }
                Text(
                    text = pluralStringResource(R.plurals.routine_sets_value, item.sets, item.sets),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .widthIn(min = 80.dp)
                        .testTag(RoutineEditorTestTags.sets(id)),
                )
                IconButton(
                    onClick = { onEvent(RoutineEditorEvent.SetsChanged(id, item.sets + 1)) },
                    enabled = item.sets < RoutineInput.MAX_SETS,
                    modifier = Modifier.testTag(RoutineEditorTestTags.moreSets(id)),
                ) {
                    Icon(painterResource(R.drawable.ic_add), stringResource(R.string.more_sets_description, name))
                }
            }
            if (item.exercise.type == ExerciseType.WEIGHT_REPS || item.exercise.type == ExerciseType.REPS) {
                RepRangeFields(item, onEvent)
            } else {
                OutlinedTextField(
                    value = item.duration,
                    onValueChange = { onEvent(RoutineEditorEvent.DurationChanged(id, it)) },
                    label = { Text(stringResource(R.string.routine_duration_label)) },
                    isError = item.durationError != null,
                    supportingText = item.durationError?.let { error -> { Text(durationErrorText(error)) } },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(RoutineEditorTestTags.duration(id)),
                )
            }
        }
    }
}

@Composable
private fun RepRangeFields(item: EditableItem, onEvent: (RoutineEditorEvent) -> Unit) {
    val id = item.exercise.id
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = item.minReps,
                onValueChange = { onEvent(RoutineEditorEvent.MinRepsChanged(id, it)) },
                label = { Text(stringResource(R.string.routine_min_reps_label)) },
                isError = item.repsError != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                modifier = Modifier
                    .weight(1f)
                    .testTag(RoutineEditorTestTags.minReps(id)),
            )
            OutlinedTextField(
                value = item.maxReps,
                onValueChange = { onEvent(RoutineEditorEvent.MaxRepsChanged(id, it)) },
                label = { Text(stringResource(R.string.routine_max_reps_label)) },
                isError = item.repsError != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier = Modifier
                    .weight(1f)
                    .testTag(RoutineEditorTestTags.maxReps(id)),
            )
        }
        item.repsError?.let { error ->
            Text(
                text = repsErrorText(error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(start = 16.dp, top = 4.dp)
                    .testTag(RoutineEditorTestTags.repsError(id)),
            )
        }
    }
}

@Composable
private fun repsErrorText(error: RepRangeError): String = when (error) {
    RepRangeError.NotANumber -> stringResource(R.string.routine_reps_error_not_a_number)
    RepRangeError.OutOfRange ->
        stringResource(R.string.routine_reps_error_out_of_range, SetInput.MIN_REPS, SetInput.MAX_REPS)
    RepRangeError.MinAboveMax -> stringResource(R.string.routine_reps_error_min_above_max)
}

@Composable
private fun ExercisePickerDialog(exercises: List<Exercise>, onEvent: (RoutineEditorEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(RoutineEditorEvent.DismissAddExercise) },
        title = { Text(stringResource(R.string.add_exercise_dialog_title)) },
        text = {
            if (exercises.isEmpty()) {
                Text(
                    text = stringResource(R.string.add_exercise_dialog_empty),
                    modifier = Modifier.testTag(RoutineEditorTestTags.PICKER_EMPTY),
                )
            } else {
                LazyColumn {
                    items(exercises, key = { it.id }) { exercise ->
                        ListItem(
                            headlineContent = { Text(exerciseName(exercise)) },
                            modifier = Modifier
                                .clickable { onEvent(RoutineEditorEvent.AddExercise(exercise.id)) }
                                .testTag(RoutineEditorTestTags.pickExercise(exercise.id)),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onEvent(RoutineEditorEvent.DismissAddExercise) },
                modifier = Modifier.testTag(RoutineEditorTestTags.PICKER_CANCEL),
            ) {
                Text(stringResource(R.string.delete_dismiss))
            }
        },
        modifier = Modifier.testTag(RoutineEditorTestTags.PICKER_DIALOG),
    )
}

@Composable
private fun DeleteDialog(name: String, onEvent: (RoutineEditorEvent) -> Unit) {
    AlertDialog(
        onDismissRequest = { onEvent(RoutineEditorEvent.DismissDelete) },
        title = { Text(stringResource(R.string.delete_routine_confirm, name)) },
        text = { Text(stringResource(R.string.delete_routine_message)) },
        confirmButton = {
            TextButton(
                onClick = { onEvent(RoutineEditorEvent.ConfirmDelete) },
                modifier = Modifier.testTag(RoutineEditorTestTags.DELETE_CONFIRM_BUTTON),
            ) {
                Text(stringResource(R.string.delete_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onEvent(RoutineEditorEvent.DismissDelete) },
                modifier = Modifier.testTag(RoutineEditorTestTags.DELETE_DISMISS_BUTTON),
            ) {
                Text(stringResource(R.string.delete_dismiss))
            }
        },
    )
}

@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun RoutineEditorPreview() {
    val bench = SEEDED_EXERCISES.single { it.id == "bench_press" }
    val dip = SEEDED_EXERCISES.single { it.id == "dip" }
    GrindstoneTheme(dynamicColor = false) {
        RoutineEditorScreen(
            state = RoutineEditorUiState(
                mode = EditorMode.EditRoutine,
                name = "Push day",
                items = listOf(
                    EditableItem(bench, 3, "8", "12", "", null, null, canMoveUp = false, canMoveDown = true),
                    EditableItem(dip, 2, "", "", "", null, null, canMoveUp = true, canMoveDown = false),
                ),
                canSave = true,
            ),
            onEvent = {},
            onClose = {},
        )
    }
}
